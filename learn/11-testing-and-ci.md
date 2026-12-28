# 11 · 测试与 CI 工程化（没有真机时怎么测崩溃）

## 学习目标

- 说清本项目的测试分层：纯 JVM 单测、源码扫描测试、Robolectric 页面进入测试各自防什么。
- 理解 CI 五级流水线的顺序（架构→测试→Lint→Release→Debug）与每级失败时如何透出原因。
- 知道 Robolectric 测试 suite 的两个必备设置（`includeAndroidResources`、sdk=35），以及非传递 R 的处理。

## 前置知识

- JUnit 4 基本写法。Robolectric 只需知道它在 JVM 上模拟 Android 运行时。
- GitHub Actions 基本概念（job/step/if:always）即可，细节本章讲设计而非语法。

## 源码导读

| 路径 | 内容 |
|---|---|
| `core/common|model|data|network/src/test/` | 纯 JVM 单测（目录、缓存、限流、映射、错误分类等） |
| `app/src/test/.../AndroidCompatSourceTest`（core 侧对应测试） | 源码兼容性扫描（防 JDK-only API） |
| `app/src/test/java/com/finaceplay/android/DetailEntrySmokeTest.java` | Robolectric 23 页进入测试 |
| `app/build.gradle` | `unitTests.includeAndroidResources = true`、`testImplementation libs.robolectric` |
| `gradle/libs.versions.toml` | `robolectric = "4.14.1"`（测试专用） |
| `.github/workflows/ci.yml` | 五级流水线 + 失败注解透出 |

## 核心知识点

### 1. 分层总览：一类问题一种测试，不追求一种测试测全部

| 层 | 跑在哪 | 防什么 | 本项目例子 |
|---|---|---|---|
| 纯 JVM 单测 | 无 Android 运行时 | 逻辑：映射、缓存过期/淘汰、限流窗口、错误分类 | `EndpointCatalog`、`LiveStore`、`RequestBudget`、各 Mapper fixture |
| 源码扫描测试 | 读源文件文本 | 平台 API 兼容（编译用 JDK、运行用 Android 的落差） | 扫描 `URLEncoder.encode(xxx, Charset)`、`String.isBlank` 等 JDK-only API |
| Robolectric 进入测试 | JVM 上模拟 Android | 膨胀/生命周期首帧崩溃（第 04 章那类） | 23 个 Activity 真实 `create().start().resume()` |

分层的价值是失败定位速度：逻辑错在第一层秒红，兼容错在文本扫描，膨胀错在第三层——
不让所有问题都挤在「真机点一遍」的黑盒里。

### 2. Robolectric 进入测试的完整配置（照着抄，别踩坑）

```java
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {35})                 // 与 compileSdk 对齐，测的才是你发布的运行时
public class DetailEntrySmokeTest {
    @Test public void stockDetailCreatesAndShowsHeroTitle() {
        StockDetailActivity a = create(StockDetailActivity.class, "600519.SH", "贵州茅台");
        TextView name = a.findViewById(idOf(a, "tv_stock_name"));
        assertEquals("贵州茅台", name.getText().toString());
    }
}
```

关键配置与坑：

- **app 模块必须**开 `testOptions.unitTests.includeAndroidResources = true`，
  否则资源表残缺，膨胀随机报资源找不到。
- **非传递 R**：AGP 默认 nonTransitiveRClass，app 模块编译期拿不到 feature 的 `R.id`。
  测试里用 `getIdentifier(name,"id",packageName)` 按名解析（本文 `idOf` 工具法），不要为测试去改全仓 R 设置。
- 测试只断言「进入成功并渲染首帧内容存在」，不测网络（后台线程真实请求也不等待结果）；
  同步路径与主线程回调（`ShadowLooper.idleMainLooper()`）才是它要锁定的面。
- 退出后注意 `UnExecutedRunnablesException` 类噪声：测试结束前 idle 主 looper，避免它被误报成失败原因。

### 3. CI 五级流水线：顺序即成本设计

```
verifyArchitecture(20s) → testDebugUnitTest+core单测 → lintDebug → lintRelease+assembleRelease(R8) → assembleDebug
```

- 架构校验含版本目录解析在内，**任何配置期错误在第一步暴露**，省掉后面四步的墙钟时间；
  这也是它天然成为「健康探针」的原因——先跑最便宜、最能暴露全局问题的检查。
- 单元与 Lint 分开：Lint 失败不掩盖测试结果，反之亦然（都 `--continue` 到最后汇总再决策合并）。
- Release 在 Debug 之前：R8/收缩问题最难定位，应在产物上传之前暴露；Debug APK 只是兜底验收件。

### 4. 日志透出技巧：让失败自己说话（注解级回显）

CI 日志下载在某些网络下会失败（EOF）。本项目在每个关键步骤失败时，用 shell 把日志里的关键行
（`FAILURE`、`Exception`、`FAILED`…）转写成 `::error` 注解：
检查运行的注解 API 随即可读，相当于让流水线在挂掉时把「死因摘要」贴在门口。
单测失败再额外用一步 `if: always()` 解析 `TEST-*.xml` 输出堆栈前 60 行。
这套手法的适用面很广：**凡是「CI 挂了但我拿不到日志」的问题，先给步骤加自我诊断回显**，
比反复重跑赌运气有效得多（第 12 章有一次实战记录）。

### 5. 产物与覆盖的诚实账

- 每次成功构建上传 Release/Debug APK，可直接装机复现（CI 产物即测试证据）。
- 未竟事项（已推迟，见第 08 章）：截图测试、真机 Release 冷启动冒烟、mapper 大规模 fixture。
  写进文档而非假装已覆盖——明确边界是工程文档的基本诚实。

## 设计取舍

- **为什么不用仪器测试（真机/模拟器）做进入测试？** 模拟器在 CI 上启动慢、易抖动（分钟级到十分钟）；
  Robolectric 秒级起、确定性高，足够覆盖膨胀/首帧这类崩溃。真机只保留给 Release 冷启动抽查这一小步。
- **为什么源码扫描测试而非 lint 检查？** 兼容 API 黑名单是团队知识（本项目踩过的具体方法），
  源码扫描零配置、增删条目直观；lint 自定义检查更强大但成本高。规模到了再迁。
- **CI 与本地同命令**：步骤里的命令（`./gradlew verifyArchitecture` 等）都能在本地复现，
  开发者不用在「CI 专用脚本」里猜本地行为。

## 动手练习

1. 本地删掉某布局的一个 `layout_height`，跑 Robolectric 进入测试，观察失败信息是否指向正确页面与行号；恢复。
2. 阅读 `ci.yml` 的失败回显段，指出它防的是哪类「拿不到日志」故障；把同款模板套到你自己的项目里。
3. 检查 core 模块中哪些类还未被 JVM 单测覆盖，选一个纯逻辑类（如 `Format`），补 3 个边界用例。

## 自测问题

1. Robolectric 测试为什么必须开 `includeAndroidResources`？关掉它症状是什么？
2. 非传递 R 出现后，测试如何拿到 feature 的 view id？改成 transitive R 的代价是什么？
3. 五级流水线中哪一步最便宜且最能暴露全局问题？它若失败，后面几步还有意义跑吗？

## 下一章预告

测试层写完了，最后一章把五次真实事故逐一复盘——它们是前面所有「为什么」的出处：
[12 事故复盘清单](12-incident-retrospectives.md)。
