# 08 · 架构核心：组合根、模块边界与 ViewModel 迁移

## 学习目标

- 理解 `AppContainer`（组合根）的职责与 `AppServices`（fail-fast 服务定位）的配合方式。
- 能复述 `verifyArchitecture` 的三条依赖规则，并知道它为什么必须放在 CI 第一步。
- 理解本项目从「Activity 直连 repository」向「ViewModel 持有业务、Activity 只渲染」的渐进迁移路径与先后顺序。

## 前置知识

- 依赖注入的基本概念（哪怕只用过手动 `new` 懒单例）。
- ViewModel 的定位（持有界面状态、存活于配置变更）——本项目是 Java 版 ViewModel，
  知道 `ViewModel`/`ViewModelProvider` 即可，不需要 Compose 经验。

## 源码导读

| 路径 | 内容 |
|---|---|
| `core/data/.../AppContainer.java` | 组合根：构造并持有全部共享组件 |
| `core/data/.../AppServices.java` | fail-fast 服务门面（未初始化即大声失败） |
| `core/data/.../BaseRepository.java` 及各域 Repository | 刻画「repository + 后台执行器」的模板 |
| `app/.../FinacePlayApplication.java` | 唯一允许装配根的入口（初始化顺序在此） |
| `core/datastore/.../FinancePrefs.java` | 持久化（基址校验、RPM）——被组合根持有 |
| `feature/fund/.../FundViewModel.java`、`FundDetailViewModel.java`、`feature/stock/.../StockViewModel.java` | 已迁移的 ViewModel 范本 |
| 根 `build.gradle` | `verifyArchitecture` 规则实现 |

## 核心知识点

### 1. AppContainer：只有一个对象知道「全部组件怎么拼起来」

`FinacePlayApplication.onCreate` 里做的事只有一件：`new AppContainer(...)` 并交给 `AppServices`。
Container 内部按依赖顺序构造：会话（ApiSession）→ 传输/端点守卫 → 请求预算 →
LiveStore → 各域 repository → FinancePrefs。执行器（网络线程池）也在此创建并明确上限：
长生命周期线程必须有界、命名、且只在此处创建——散落各 repository 的 `newFixedThreadPool` 是失控的温床。

```java
// 概念形态：依赖图只在这一处显形
AppContainer container = new AppContainer(context, prefs, session);
```

### 2. AppServices：fail-fast 的服务定位门面

业务代码不直接碰 Container，而是经 `AppServices` 取组件。它的关键设计是 **fail-fast**：
未初始化就抛显式异常（且信息里写明「应在 Application 初始化」），而不是返回 null 让 NPE 在几帧之后炸。
很多老项目的「偶发 NPE」本质上是初始化顺序问题；fail-fast 把问题推回发生地，排查时间从小时级降到分钟级。

取舍说明：严格 DI 框架（Hilt 等）能替代这层，但本项目体量下「手写组合根 + 门面」已足够，
且省了一套注解处理与生成代码的认知负担；规模到临界点再迁移不迟（这也是文档要教的判断力）。

### 3. verifyArchitecture 的三条规则（与第 02 章呼应，这里看全貌）

1. **`:app` 可以依赖 core 与全部 feature**（它是组装层）。
2. **feature 只能依赖 core**（且只能依赖被允许的 core 边）；feature 之间、feature→app 一律禁止。
3. **core 内部按声明的分层边单向流动**（data→model/network→common 等），反向或越层都算违规。

任务遍历 Gradle 项目依赖图逐条比对，违规清单一次性打印。为什么还要这一层、模块编译不可见性不够吗？
因为 Gradle 允许声明但编译期不可见的边（比如只在测试_configuration里用），以及重构时误加的边——
门禁的存在让「架构图」从文档变成每次提交都要过的检查。它在 CI 第一位执行（第 11 章），
20 秒内让违规无处遁形。

### 4. 从 Activity 直连到 ViewModel：迁移顺序与方法

本项目大部分页面仍由 Activity 直接调 repository 并渲染；fund 与 stock 已迁到 ViewModel。
迁移的理由不是「Kotlin MVVM 时髦」，而是具体收益：轮询/请求状态不绑死单一 Activity 实例、
配置变更不重复拉数据、业务逻辑可 JVM 测试。迁移方法（以 fund/stock 为范本）：

1. **抽状态**：把 Activity 里「数据字段 + 加载/错误流程」整理成 ViewModel 的状态字段与方法。
2. **留渲染**：Activity 只剩 `observe → render(state)` 与点击回调转发到 VM。
3. **保契约**：repository 接口与数据形状不变，只换调用方——所以可一页一页灰度，不必大爆炸重构。
4. **补测试**：迁移的那页先有单测（假 repository），再合入。

迁移尚未覆盖：其余页面的 repository 仍直接依赖具体类，接口化（repo 接口 + 假实现）是下一步清单。
这本身是很好的练习题（见文末）。

### 5. FinancePrefs：配置的校验点

接口基址、RPM 等用户可配项集中在 `FinancePrefs`，写入时校验（如基址合法性），
热生效项（RPM）经 `RequestBudget.setLimit` 注入（第 07 章）。原则：**所有外部输入在进入系统的第一处被校验**，
之后内部代码可放心使用。双基址/多密钥切换则回落为「进程级重建会话」，实现简单且缓存按凭据隔离（第 07 章）保证无残留。

## 设计取舍

- **手写组合根 vs DI 框架**：体量 ~100 文件时手写更透明；引入 Hilt 的收益在团队 >1 人、模块间装配变复杂后才显现。
  先手写、显式化依赖图，是能「抄作业且看得懂」的路线。
- **渐进迁移 vs 一次性 MVVM 重构**：一次性重构期间分支不可合并、风险集中；逐页迁移让每一步都可独立上线与回滚。
  判断标准：能按页拆分的重构永远不要整体做。
- **门禁规则写在根 build.gradle 而非单独脚本**：跟随模块图演进，同一构建内即可调整；脚本化则需要维护第二套环境。

## 动手练习

1. 在 `AppContainer` 里画出依赖链（谁依赖谁），指出若把请求预算提前到会话之前初始化会有什么问题。
2. 故意在 `AppServices` 的某个 getter 里删掉 fail-fast 检查返回 null，用真实单测（或进入测试）观察失败形态，再恢复——体会「错误推回发生地」的价值。
3. 选一页尚未迁移的详情页，照第 4 节的四步为它写出迁移计划（状态字段、渲染点、repo 接口、测试注入口），先不写代码。

## 自测问题

1. 组合根与服务门面各管什么？为什么不让业务代码直接拿 Container？
2. verifyArchitecture 的三条规则是什么？它在 CI 的顺序为什么排第一？
3. ViewModel 迁移的四步是什么？为什么不能一次全迁？

## 下一章预告

架构讲「组件怎么拼」，下一章讲「拼好之后怎么不裸奔」——密钥、网络安全、签名与 R8，
[09 安全与发布加固](09-security-and-release.md)。
