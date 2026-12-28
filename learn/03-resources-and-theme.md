# 03 · 资源与主题系统（大规模换肤怎么做才不翻车）

## 学习目标

- 理解 `core:designsystem` 的组织方式：颜色（日/夜）、主题、尺寸、drawable、文字样式各在哪。
- 掌握本项目「Web 设计稿 → Android 资源」的映射方法（规格表以 Web 的 CSS 为准）。
- 理解换肤工程中最重要的一条纪律：**只改表现，不动结构**——如何用脚本校验「ID 集合没变」。

## 前置知识

- Android 资源限定符（`values`/`values-night`）、`shape drawable`、9-patch 不需要。
- 浏览过 CSS 变量/工具类样式会更好（仅用于对照规格，不需要会写 React）。

## 源码导读

| 路径 | 内容 |
|---|---|
| `core/designsystem/src/main/res/values/colors.xml` | 浅色色板（`fp_*` 前缀） |
| `core/designsystem/src/main/res/values-night/colors.xml` | 深色色板（同名覆盖） |
| `core/designsystem/src/main/res/values/themes.xml` | 应用主题、按钮样式（`Fp.Button.Primary/Secondary`）、文字样式 |
| `core/designsystem/src/main/res/drawable/fp_bg_*.xml` | 卡片、徽章、按钮、分隔线等 shape drawable |
| 各 feature 的 `res/layout/*.xml` | 布局文件（颜色/文字一律引用资源，禁止硬编码字面量） |
| `core/ui/.../FinanceActivity.java` | 少数无法用 XML 表达的表现（见第 04 章 SwipeRefresh 颜色） |

## 核心知识点

### 1. designsystem 是「纯资源」模块，资源即 API

该模块没有 Java 代码，对外暴露的就是资源名。约定：任何颜色引用必须写 `@color/fp_text_primary`
这类语义名，不写 `#FF3B30` 之类字面量；日夜两套色板同名覆盖，写代码时只见一个名字。
好处是换肤只改两份颜色表（加个别 drawable），全仓 26 个布局一行不动。

命名约定（便于检索与防冲突）：

| 前缀 | 含义 |
|---|---|
| `fp_bg_*` | 背景类 drawable/颜色（页面底、卡片、按钮、标签） |
| `fp_text_*` | 文字颜色（primary/secondary/tertiary） |
| `fp_line` | 边框/分隔线颜色 |
| `fp_accent*` | 强调色（涨跌的红绿通过语义色表达，不写死） |
| `Fp.Button.*` / `Fp.Text.*` | 控件样式/文字样式（style 名用点分段） |

### 2. Web→Android 的规格映射（以 CSS 为唯一事实源）

本项目 UI 对标一个 Web 项目（`fiance-play`）。换肤不是凭感觉「调好看点」，而是把 Web 的设计令牌逐项翻译：

| Web (CSS/组件) | Android 对应物 | 本项目取值示例 |
|---|---|---|
| 页面底色变量 | `@color/fp_bg` | 浅/深各一份 |
| 卡片：白 .035→.012 渐变 + 1px 边 + 16dp 圆角 + 内边距 | `fp_bg_card.xml`（`layer-list`/渐变 shape）+ `android:padding` | 圆角 16dp、描边 1dp `fp_line` |
| 顶栏高 `h-16` | Toolbar 容器高度 | 64dp |
| 页面容器 `px-4 py-6` | 滚动内容区 padding | 16dp 横、24dp 纵 |
| 标题 24px / 副标题 13px / 面包屑 11px | `Fp.Text.PageTitle` 等文字样式 | sp 值对应 |
| 按钮高 | `Fp.Button.Primary minHeight` | Primary 40dp / Secondary 36dp |
| 表头 11px、单元格 12.5px、`px-3 py-2.5` | 行模板文字样式 + padding | 见 `DisplayRow` 渲染 |
| 涨红跌绿语义 | `@color/fp_up` / `fp_down` | 业务代码不写字面量 |

翻译时坚持「令牌对令牌」：Web 里叫 `text-tertiary` 的，Android 就设 `fp_text_tertiary`；
哪天 Web 改了令牌值，Android 只改色板。反过来如果在某个布局里写死字面量，就等于开了一个没人维护的分支。

### 3. 结构冻结纪律：表现可以全改，ID 和分组不能动

这是大规模换肤最容易翻车的地方：Java 代码通过 `findViewById` 和 `android:tag` 与布局强耦合
（例如每个数据区块是一个带 tag 的 `SectionView`，见第 05 章）。
换肤重排版时若改了 ID，编译能过、运行崩（下一章的事故就是这类）。

本项目的标准做法是**脚本化校验**，换肤前后对比两件事：

1. **ID 集合相等**：每个布局提取全部 `@+id/…`，换肤前后做集合差集，必须为空。
2. **关键计数不变**：`SectionView` 数量、错误/进度占位 tag 数量、徽章数量逐个布局核对。

```bash
# 示例：对比某布局换肤前后的 ID 集合（git show 取旧版本）
git show HEAD~1:feature/stock/src/main/res/layout/activity_stock_detail.xml \
  | grep -o '@+id/[A-Za-z0-9_]*' | sort -u > /tmp/old.ids
grep -o '@+id/[A-Za-z0-9_]*' feature/stock/src/main/res/layout/activity_stock_detail.xml \
  | sort -u > /tmp/new.ids
diff /tmp/old.ids /tmp/new.ids   # 期望：无输出
```

除集合外还要人工守护**结构语义**：Web 的 DOM 顺序（移动端单列时折叠顺序）要映射为
Android 布局的书写顺序——视觉上 GridLayout 两列，源码里第一块在左第二块在右，折叠后阅读顺序才对。

### 4. 少数表现无法用 XML 表达时怎么办

有些属性 XML 里没有（例如本项目所用版本 `SwipeRefreshLayout` 没有 `app:setColorSchemeColors`），
正确做法是回到 Java：在 `FinanceActivity.setContentView(View)` 里遍历子树统一施加（第 04 章有完整案例）。
原则是：**XML 优先，Java 只补 XML 做不到的部分**，避免「样式散落在代码字符串里、无法检索」。

## 设计取舍

- **为什么不抄 Web 的像素值而是抄令牌？** 像素级模仿在小屏/大字体下必然破版；令牌映射保留设计意图，
  响应式与无障碍（字体缩放）仍有发挥空间。
- **为什么坚持 Java 代码零随样式改动？** 换肤若必须改 Java，回归面就从「看一眼」变成「全量点测」。
  本项目一次完整换肤做到「53 个资源文件、0 个 Java 文件」，这就是结构冻结纪律的收益。
- **渐变卡片用 drawable 而非自定义 View 绘制？** drawable 可被布局直接引用、深浅色自动切换、零代码；
  代价是复杂渐变要拼 `layer-list`，但本项目卡片样式简单，收益大于成本。

## 动手练习

1. 打开 `values/colors.xml` 与 `values-night/colors.xml`，抄下同名颜色在浅/深色的取值差异，说明为什么「同名双份」比「写两套布局」更划算。
2. 找一个布局文件，用上面的脚本对比它与 `git show` 上一个版本（如上次结构调整前）的 ID 集合。
3. 在任意布局里搜索硬编码颜色 `#`，确认全仓布局是否还有字面量颜色——若有，评估它该归为哪个令牌。

## 自测问题

1. designsystem 同时提供浅色与深色，布局文件里引用颜色时写哪个名字？靠什么机制选到正确的那份？
2. 换肤时 ID 集合校验通过，还能出哪些运行时问题？（提示：下一章。）
3. `Fp.Button.Primary` 的高度是哪里定义的？布局里再写固定高度有什么坏处？

## 下一章预告

上一章埋了个钩子：ID 对上了，为什么还会崩？答案在布局膨胀的机制里——
[04 布局膨胀与真实踩坑](04-view-inflation.md) 会把两个真实线上崩溃讲透。
