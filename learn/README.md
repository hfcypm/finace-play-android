# Finace Play Android 学习手册

> 面向已有 5~6 年经验的 Android 开发者：你已经会写 Activity、RecyclerView、OkHttp，
> 这套文档不重复基础语法，而是带你读懂一个**17 模块、Java 手写 UI（无 Compose）、
> 带架构门禁与真实事故复盘**的完整项目——重点学它在模块边界、数据层、缓存限流、
> 安全发布、测试工程化上的取舍，以及那些线上才暴露的问题是怎么被发现和防住的。

## 怎么用这套文档

- 每章结构统一：**学习目标 → 前置知识 → 源码导读（真实路径）→ 核心知识点 → 设计取舍 → 动手练习 → 自测问题**。
- 章节按难度递增：先看懂「项目长什么样、怎么编译过」，再进入 UI 基础设施与数据层，
  最后是架构、安全与测试工程化。第 12 章是事故复盘，建议最后读——它解释了前面很多设计的来由。
- 文档中的路径均以仓库根为起点，可直接打开对照源码阅读。代码行号会漂移，请以类名/方法名检索为准。

## 学习路线图（从易到难）

| 级别 | 章节 | 主题 | 一句话的价值 |
|---|---|---|---|
| L1 看清项目 | [01 项目全景与模块地图](01-project-map.md) | 17 个模块分三层、依赖方向 | 先建立地图，再谈细节 |
| L1 看清项目 | [02 Gradle 构建体系](02-gradle-build-system.md) | 版本目录、约定插件、镜像仓库、架构门禁任务 | 构建脚本本身就是架构的一部分 |
| L2 资源与视图 | [03 资源与主题系统](03-resources-and-theme.md) | designsystem、Web→Android 换肤流程、ID/结构冻结原则 | 大规模换肤时如何不改坏功能 |
| L2 资源与视图 | [04 布局膨胀与真实踩坑](04-view-inflation.md) | `layout_height` 必填、不存在的属性、标题 tag 劫持 | 两个真实线上崩溃的原理 |
| L3 UI 基础设施 | [05 UI 基础设施层](05-ui-infrastructure.md) | FinanceActivity、SectionView、DiffUtil 列表、轮询、图表 | 无 Compose 时怎么搭一套可复用的 UI 基建 |
| L4 数据层 | [06 模型、网络传输与错误](06-data-network.md) | POJO+Mapper、信封编解码、端点守卫、结构化错误、事件日志 | 数据从网络到 UI 的完整链路 |
| L4 数据层 | [07 缓存分层与请求预算](07-cache-and-budget.md) | 130 端点四级缓存、有界 LRU、RPM 限流热更新 | 金融行情类 App 的流量治理 |
| L5 架构核心 | [08 组合根、模块边界与 ViewModel 迁移](08-architecture.md) | AppContainer/AppServices、verifyArchitecture 规则、渐进迁移 | 架构不是画图，是可执行的门禁 |
| L5 架构核心 | [09 安全与发布加固](09-security-and-release.md) | 嵌入密钥加解密、网络安全配置、签名回退、R8 | 密钥放在哪、发布怎么防裸奔 |
| L6 进阶特性 | [10 深链、无障碍与动态设置](10-advanced-features.md) | Deep Link、字体缩放/主题即时生效、图表 TalkBack | 老手容易忽略的完整性细节 |
| L6 工程化 | [11 测试与 CI 工程化](11-testing-and-ci.md) | JVM 单测、Robolectric 进入测试、CI 日志注解透出 | 没有真机的情况下怎么测崩溃 |
| 总结 | [12 事故复盘清单](12-incident-retrospectives.md) | 五次真实崩溃/失败的根因与防线 | 前面所有设计的来由 |
| 架构师评审 | [13 文档缺口与 core 可复用性审计](13-architecture-review.md) | P0~P2 缺口清单、core 逐模块搬/不搬判定、五步搬迁法 | 从「读懂项目」升到「评审与移植项目」 |
| 实战改造 | [14 NavCore 通用路由：ARouter 源码内嵌与宿主驱动注册](14-arouter-vendored-router.md) | 内嵌改造、去插件化注册、约定插件接线、与 FinanceNavigator/深链适配（新项目指南见 core/ROUTER.md） | 看一次完整的「引入大型框架并泛化」是怎么落地的 |

## 项目全景（先有个印象）

```mermaid
flowchart TD
    subgraph APP["app（壳层）"]
        A[MainActivity<br/>FinacePlayApplication]
    end
    subgraph FEATURE["feature/*（9 个业务模块）"]
        F1[dashboard] --- F2[market] --- F3[stock]
        F4[indices] --- F5[fund] --- F6[derivatives]
        F7[specials] --- F8[news] --- F9[meta]
    end
    subgraph CORE["core/*（7 个基础模块）"]
        C5[data] --> C2[model]
        C5 --> C4[network]
        C4 --> C1[common]
        C2 --> C1
        C3[datastore] --> C1
        C6[designsystem]
        C7[ui] --> C6
        C7 --> C1
    end
    A --> FEATURE
    A --> CORE
    FEATURE --> CORE
```

依赖规则一句话：**feature 只能依赖 core；app 可以依赖 core 与 feature；core 内部按分层单向依赖；feature 之间禁止互依。**
这不是口号——根 `build.gradle` 的 `verifyArchitecture` 任务会在每次 CI 第一个执行，违规直接红灯（见第 02、08 章）。

## 技术栈速览

| 维度 | 选择 | 备注 |
|---|---|---|
| 语言 | Java（无 Kotlin、无 Compose） | view 体系手写布局，UI 基建自研 |
| 构建 | Gradle + 版本目录 + build-logic 约定插件 | `FAIL_ON_PROJECT_REPOS`、阿里云镜像带组过滤 |
| 网络 | OkHttp + 自研信封/查询编解码 | 端点目录统一登记、缓存分层、RPM 预算 |
| 数据 | 内存有界缓存（512 条 LRU）+ SharedPreferences | 暂无磁盘缓存/DataStore（见第 07 章取舍） |
| 架构 | 组合根 AppContainer + 服务定位器 AppServices（fail-fast） | ViewModel 正在从 Activity 渐进迁移 |
| 测试 | JVM 单测 + Robolectric 23 页进入测试 | CI 五级流水线：架构→测试→Lint→Release→Debug |
| 安全 | 调试包内嵌密钥解密、Release 空桩、R8、网络安全配置 | 见第 09 章 |

## 阅读建议（按经验裁剪）

- **时间有限（只读重点）**：01（地图）→ 04（膨胀踩坑）→ 07（缓存限流）→ 08（架构门禁）→ 12（复盘）。这五章覆盖了本项目最有价值的东西。
- **想动手改代码**：按顺序读到 08，每章的「动手练习」都对应真实源码，最后一章的练习是把一项「已推迟事项」真正做完。
- **面试向**：每章末尾的自测问题即高频考点；第 12 章的每个事故都是一道「讲讲你踩过的坑」的满分模板。

下一步 → [01 项目全景与模块地图](01-project-map.md)
