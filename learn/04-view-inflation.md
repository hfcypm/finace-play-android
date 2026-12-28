# 04 · 布局膨胀机制与两个真实崩溃

## 学习目标

- 理解从 `setContentView(R.layout.x)` 到 View 树构建的完整链路：`LayoutInflater` → `ViewGroup.generateLayoutParams()`。
- 说清为什么「子 View 缺少 `layout_height`」在编译期毫无征兆、运行期必崩，
  以及为什么把它写进 style 里**无效**。
- 知道本项目把 Robolectric 测试（第 11 章）加回来正是为了防这类崩溃。

## 前置知识

- 写过 LinearLayout/FrameLayout 布局；知道 `match_parent`/`wrap_content`。
- 知道 `Resources.getLayout()` 与二进制 XML（aapt2 编译产物）的大致概念即可，深的部分 client 本章补。

## 源码导读

| 路径 | 内容 |
|---|---|
| `feature/stock/src/main/res/layout/activity_stock_detail.xml` | 事故布局（按钮区块） |
| `core/designsystem/src/main/res/values/themes.xml` | `Fp.Button.Primary/Secondary`（minHeight 来源） |
| `core/ui/.../FinanceActivity.java` | `setContentView` 重写、`setupToolbar` 的 tag 标题机制 |
| `app/src/test/java/com/finaceplay/android/DetailEntrySmokeTest.java` | 防回归测试 |

## 核心知识点

### 1. 膨胀时发生了什么

`setContentView(layoutRes)` → `LayoutInflater.inflate()` 读取二进制 XML，逐个实例化 View，
并调用**父布局的 `generateLayoutParams(attrs)`** 把子 View 的 `layout_width/height` 等属性
解析成 `ViewGroup.LayoutParams` 对象。关键点：

- 这一步需要**从 XML 属性表里直接读**宽高值，缺失就抛
  `UnsupportedOperationException: You must supply a layout_height attribute.`，
  被 `LayoutInflater` 包装成 `InflateException: Binary XML file line #N …`。
- **通过 `style="@style/Fp.Button.Secondary"` 引入的样式属性不参与 LayoutParams 解析。**
  样式里的 `android:minHeight` 能影响 View 自身的最小高度，但补不上 `layout_height` 这个必填项。
  这是很多人的直觉盲区：「样式里写了高度，布局里就可以省」——错。

### 2. 事故一：删掉的 27 个 `layout_height`（进入个股崩溃）

复盘（完整时间线见第 12 章）：

1. 某次样式清理为去掉按钮固定 48dp 高（改为 `minHeight` 控制），脚本批量删除了按钮上的
   `android:layout_height="48dp"`，留下了 `layout_width` 和一个空行。
2. 编译、资源链接、Lint 全绿——aapt2 不强制子 View 高度必填，Lint 也没有针对此项的检查。
3. 用户点进个股详情（该页有 2 个这样的按钮）→ 膨胀到第 80 行附近抛 `InflateException` → 崩溃。
   全仓共 **27 个按钮、13 个布局文件**中招，表现为「多个页面进不去」。

修复：给所有 LinearLayout 子 View 补 `android:layout_height="wrap_content"`（高度由样式 `minHeight` 生效，视觉与原设计一致），
并用脚本全量扫描自证零残余：

```python
import glob, xml.etree.ElementTree as ET
A = '{http://schemas.android.com/apk/res/android}'
def local(t): return t.rsplit('}', 1)[-1]
for f in sorted(glob.glob('**/res/layout/*.xml', recursive=True)):
    def walk(el):
        if local(el.tag) in ('LinearLayout', 'FrameLayout', 'SwipeRefreshLayout', 'NestedScrollView'):
            for ch in el:
                for dim in ('layout_width', 'layout_height'):
                    if ch.get(A + dim) is None:
                        print(f, local(el.tag), local(ch.tag), ch.get(A + 'id', ''), dim)
        for ch in el:
            walk(ch)
    walk(ET.parse(f).getroot())
# 输出为空 = 无残余缺失项
```

修复还必须配防回归测试：静态扫描只能证「这次手工清零」，下次有人删属性脚本不会报警。
所以新增 Robolectric 冒烟测试真实创建全部 23 个 Activity（第 11 章），从此这类崩溃在合并前就会红灯。

### 3. 事故二：不存在的 XML 属性 `app:setColorSchemeColors`

同一时期的另一个坑：给 `SwipeRefreshLayout` 写了
`app:setColorSchemeColors="…"`，而本项目所用版本的 SwipeRefreshLayout **根本没有这个自定义属性**，
aapt 链接直接失败。修复是回到代码侧：

```java
// FinanceActivity.setContentView(View) 重写：遍历子树统一设置刷新配色
@Override public void setContentView(View view) {
    applySwipeRefreshColors(view);   // 递归 find SwipeRefreshLayout 并 setColorSchemeColors(...)
    super.setContentView(view);
}
```

> 通用教训：写 XML 自定义属性前先确认属性在哪一版库中被引入；「文档/博客里有」≠「你锁定的版本有」。
> 拿不准时，编译一次就是最快的验证——但更稳的是查 attrs.xml 的声明。

### 4. 顺带一提：本项目的标题 tag 机制

`setupToolbar("贵州茅台")` 会在 decorView 子树找 `android:tag="fp_page_title"` 的视图，
把文本写进页面内标题并清掉 Toolbar 自带标题（因为对标 Web 页面后，页面里已有 PageHeader/Hero 标题，
顶栏只是壳）；找不到 tag 时回退到旧行为（写 Toolbar 标题）。
技巧点：**用 tag 做「可选挂载点」**，让基类逻辑适配两种页面形态而不改页面代码。
副作用也要警惕：全树 `findViewWithTag` 在 onCreate 调用一次即可，不要在高频回调里反复全树搜索。

## 设计取舍

- **为什么不靠 Lint 兜底？** Android Lint 确有布局检查，但没有「LayoutParams 必填维度」这类检查能覆盖
  父容器差异（LinearLayout 必填方向维度、Frame 类容器双必填）。自己写 20 行扫描脚本 + Robolectric 进入测试，是成本最低的组合。
- **修复用 `wrap_content` 而不是恢复 48dp？** 原设计意图就是「高度跟随内容与 minHeight」，48dp 是旧值；
  恢复它会改变视觉与设计令牌（第 03 章），属于错误修复。修复要恢复的是「必填属性存在」这一契约，不是旧数值。

## 动手练习

1. 新建一个临时布局：在 vertical LinearLayout 里放一个没有 `layout_height` 的 Button（样式里给它 minHeight），
   用 Robolectric 或真机运行，记录 InflateException 的完整堆栈，指出抛错的帧。
2. 把 `layout_height` 改为在样式中定义、布局中仍省略，再跑一次——确认仍然崩，并解释为什么。
3. 用本章的扫描脚本对全仓再跑一遍（应当输出为空）；然后故意删掉某文件的一个 `layout_height`，
   确认脚本能报出文件+控件名。把这段脚本保存下来，它值得进你的工具箱。

## 自测问题

1. `style` 里写 `layout_height` 为什么救不了缺失的 XML 属性？缺失的后果在哪一帧代码抛出？
2. LinearLayout（vertical）子 View 必须带哪个维度？horizontal 呢？FrameLayout 呢？
3. `setColorSchemeColors` 为什么不能写在 XML 里？本项目的替代做法是什么？

## 下一章预告

膨胀只是入口。页面能显示之后，数据如何进到每个区块、列表如何高效更新、轮询如何不泄漏——
[05 UI 基础设施层](05-ui-infrastructure.md)。
