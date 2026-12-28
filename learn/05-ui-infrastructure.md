# 05 · UI 基础设施层（无 Compose 时如何搭基建）

## 学习目标

- 说清 `FinanceActivity` 统一承担了哪些横切职责，以及它不该承担什么。
- 理解 `SectionView` 的「区块契约」：为什么每个数据区块都是它、字段如何被 Java 按位绑定。
- 掌握 `RowAdapter + DiffUtil` 的列表更新与 RecyclerView 状态恢复的本项目做法。
- 理解轮询（PollingController）与生命周期、可测性（fake 调度器）的关系。

## 前置知识

- Activity 生命周期、Handler、RecyclerView 基础（Adapter/ViewHolder）。
- 知道 DiffUtil 的 areItemsTheSame/AreContentsTheSame 概念（本章会落到代码）。

## 源码导读

| 路径 | 内容 |
|---|---|
| `core/ui/.../FinanceActivity.java` | 页面基类：工具栏、Extras、轮询、时钟、状态保存 |
| `core/ui/.../SectionView.java` | 数据区块容器（状态：加载中/内容/错误/空） |
| `core/ui/.../RowAdapter.java` | 通用列表适配器（ListAdapter + DiffUtil） |
| `core/ui/.../DisplayRow.java` | 列表行数据载体（文本/涨跌色/角标等） |
| `core/ui/.../PollingController.java` | 定时轮询调度抽象 |
| `core/ui/.../LineChartView.java`、`CandleChartView.java`、`SparklineView.java`、`DonutChartView.java`、`SourceBadgeView.java` | 自研图表/徽章 View |
| `core/ui/.../Ui.java` | 零散 UI 工具（颜色解析、dp/sp 换算等） |

## 核心知识点

### 1. FinanceActivity：只做横切，不做业务

所有 feature Activity 都继承它，它统一处理：

- **导航与路由**：持有 `FinanceNavigator`（`RouterNavigator.INSTANCE`），子类不直接 `new Intent` 跳外模块。
- **标题策略**：`setupToolbar(title)` 按第 04 章的 tag 机制写页面内标题或 Toolbar 标题。
- **参数契约**：`extraCode()` / `extraTitle()` 统一从 Intent 读 `RouteKeys` 常量，业务代码不再散落字符串字面量。
- **轮询与时钟**：`startPolling(task, intervalMs, path)` / `startClock(tv)`，并在 `onDestroy` 统一停机（见下文第 4 点）。
- **状态恢复**：`onSaveInstanceState/onRestoreInstanceState` 保存 RecyclerView 的 LayoutManager 状态与滚动位置。
- **字体基准**：`attachBaseContext` 注入字体缩放（第 10 章）。

刻意**不做**的：不发网络请求、不持有业务数据。Activity 的职责被收窄为「装配 + 渲染回调」，
这正是它能被 ViewModel 渐进接管（第 08 章）的前提。

### 2. SectionView：把「区块的四态」做成容器

行情类页面每个区块都有四种状态：加载中、成功有数据、成功无数据（空态）、失败（带重试）。
若每个页面手写四态布尔+互斥控制，必然漂移。本项目的做法：布局里每个区块就是一个 `SectionView`，
Java 端持有它的引用（字段声明处与布局一一对应），通过统一方法切换状态：

```java
// 各 feature 页面中（示意节选）
sectionQuote.showLoading();
sectionQuote.showContent();          // 内容子 View 可见
sectionQuote.showError(err, () -> reload());  // 错误态 + 重试回调
sectionQuote.showEmpty("暂无数据");
```

要点：

- **契约在布局里**：区块内部固定有 loading/content/error 三个子容器（按 tag/id 约定），
  换肤重排版时这三个容器的存在性是不可破坏的契约（第 03 章的计数校验正是对它）。
- **错误可重试**：错误态内置重试入口，回调回页面 reload，页面代码不需要对每个区块再写按钮。
- **业务数据不进 SectionView**：它只管容器状态，数据绑定仍在页面——容器与数据解耦，区块才能被任意页面复用。

### 3. RowAdapter + DiffUtil：一条列表管线

列表页（行情、指数、自选、基金货单列表等）共用 `RowAdapter`（`ListAdapter` 子类）：

- 数据形态统一为 `DisplayRow`（标题、数值、涨跌方向、副文本、角标…），页面侧只做「模型→DisplayRow」的映射。
- `ItemCallback` 按行唯一键判同（areItemsTheSame），内容判同比较文本与颜色字段，
  增量刷新（局部 notify）由 DiffUtil 自动算出，杜绝整表 `notifyDataSetChanged()` 的闪烁与丢状态。
- 行样式走资源（见第 03 章），所以换肤时列表页同样零 Java 改动。

状态恢复的细节（踩过坑）：早期尝试用 `Bundle` 的 `SparseArray` 保存多组列表状态，
但 compileSdk 35 移除了相关 API，构建期直接失败（第 12 章有完整复盘）。最终做法是
**并行 List<Integer> 或直接保存 LayoutManager 的 Parcelable 状态**——教训是：依赖平台 API 前先查目标 SDK 是否还提供。

### 4. PollingController：轮询与生命周期、与可测性的三方关系

行情页需要定时刷新。`PollingController` 把调度抽成一个小接口（基于 Handler 的实现为主实现），
基类在 `onDestroy` 时统一取消。设计上真正费思量的是**可测性**：

- 早期轮询实现直接摸 `LifecycleRegistry`，纯 JVM 单测里没有 Android 运行时，一跑就挂
  （`LifecycleRegistry` 需要主线程与 Android Now）。重构为「控制器只依赖接收 `Runnable` 的调度抽象」后，
  测试里注入一个 fake 调度器，JVM 即可覆盖暂停/恢复/销毁语义。
- 经验法则：**凡是碰 Android 运行时单例（Looper、LifecycleRegistry、Bundle 真实实现）的类，
  都应在构造时可被替换**，否则它注定进不了 JVM 测试，迟早成为覆盖盲区。

### 5. 自研图表 View 与无障碍

`LineChartView`（分时/走势）、`CandleChartView`（K 线）、`SparklineView`（迷你走势）、`DonutChartView`（占比）都是手写 `onDraw` 的自定义 View。
每个都实现同一约定：`setContentDescription(...)` 输出一句数据摘要（如「近30日收盘价从10.2涨至12.5，涨幅22%」），
让 TalkBack 用户也能「读图」。第 10 章会细讲无障碍约定。

## 设计取舍

- **为什么不用 DataBinding/ViewBinding 满屏飞？** 本项目以约定插件可选开启 ViewBinding 的模块；
  多数页面用基类 + `findViewById` 的显式字段绑定——啰嗦但契约清晰（字段声明就是布局清单，静态审查友好），且换肤时 ID 集合可机械校验（第 03 章）。
- **为什么基类不接管网络？** 基类接管请求看似省事，实则把「生命周期与请求绑定」分散到各页面无法统一治理（取消、去重、限流都在数据层，第 07 章）。基类只留装配与渲染，是为渐进迁移 ViewModel 铺路。
- **DiffUtil 的代价**：行判同错了会出现「内容串行」。对策是 DisplayRow 的唯一键取业务主键（如股票代码），不要取下标。

## 动手练习

1. 打开任意一个详情页 Activity，列出它持有的全部 `SectionView` 字段，并与布局中同名区块一一核对（数量、顺序）。
2. 找一个列表页，把它的行点击处理、DiffUtil 回调找出来，指出哪几行是「数据映射」、哪几行是「行为」。
3. 阅读 `PollingController` 的测试（搜 fake 调度器），口述：为什么主实现不能直接进 JVM 测试、替换点在哪。

## 自测问题

1. `FinanceActivity` 承担了哪六类横切职责？哪两类它刻意不做？
2. SectionView 的三子容器契约是什么？换肤校验时为什么要数它的数量？
3. JVM 单测里 `LifecycleRegistry` 为什么跑不起来？本项目用哪种抽象替换它？

## 下一章预告

UI 基建只管「怎么显示」。数据从哪来、什么形状、错了怎么报——[06 模型、网络传输与错误](06-data-network.md)。
