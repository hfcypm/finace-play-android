# core 复用指南：哪些模块可以搬去别的项目，怎么搬

> 定位：把 `core/` 从「本项目基座」改造为**分层可复用资产**。
> 原则：可复用性由「导入的类型」决定（见 learn/13 章审计），改造按 绞杀者（strangler）方式进行——
> 先原地抽出中立模块并保持全部旧包名/API 不变（当前项目零代码改动可编译），
> 再逐项剥离领域概念，最后才改名发布。

## 分层总表（现状）

| 层 | 模块 | 内容 | 复用方式 |
|---|---|---|---|
| **Tier 0 · 直接复用** | `:core:kernel`（纯 JVM） | `ApiError`、`EventLogger`、`LiveState`、`RequestBudget` | 整模块拷贝/引入；新项目只需按自己后端调整错误分类（见路线图 1） |
| **Tier 0 · 直接复用** | `:core:store`（纯 JVM） | `LiveStore`（有界异步缓存，512 条 LRU） | 只依赖 kernel 三类型，整模块搬 |
| **Tier 0 · 直接复用** | `:core:router-annotations` / `:core:router-compiler` / `:core:router-api` | NavCore 通用路由（阿里 ARouter 内嵌改造，包名 `io.navcore.router`，宿主驱动注册） | 通用框架源码，整套搬；接入与使用指南见 `core/ROUTER.md` |
| **Tier 1 · 模式复用** | `:core:designsystem` | 语义色板/主题/drawable 体系 | 搬体系，整表换令牌值（颜色、圆角、字号、品牌前缀） |
| **Tier 1 · 模式复用** | `core:ui` 中的图表与列表件 | `RowAdapter`、`DisplayRow`、Line/Candle/Sparkline/Donut 图表、`SectionView` 骨架、`PollingController`（已解耦） | 逐个抽包发布（路线图 2）；类本身已项目无关或仅剩骨架耦合 |
| **Tier 1 · 模式复用** | 构建基建 | build-logic 约定插件、版本目录组织、`verifyArchitecture`、镜像组过滤 | 改模块名后整套搬 |
| **Tier 2 · 领域绑定（留在本仓）** | `:core:common` 余部 | `EndpointCatalog`(130 端点)、`Endpoints`、`CachePolicy`（A 股时段节流）、`CalendarDomain`（交易日历）、`ApiSession`、`Fields`、`Format` | 只搬「目录登记 + 四级 TTL」的模式，数据全换 |
| **Tier 2 · 领域绑定** | `:core:model`、`:core:network` 余部、`:core:data`、`:core:datastore` | POJO/Mappers、OkHttp 传输与信封约定、全部 Repository 与装配、`FinancePrefs` 字段 | 留在本仓；新项目按其后端重写，组织方式可抄 |

## 本次改造做了什么（v1：零破坏抽取）

1. **新增 `:core:kernel`**（纯 JVM，零项目依赖）：从 common 迁入 `ApiError/EventLogger/LiveState`，
   从 network 迁入 `RequestBudget`；`RequestBudget` 新增可注入 `ErrorFactory`
   （默认工厂逐字保持 4001 历史行为），限流错误类型从此可由使用方决定。
2. **新增 `:core:store`**（纯 JVM，仅依赖 kernel）：迁入 `LiveStore` 及其单测。
3. **兼容垫片**：`:core:common` 以 `api` 重导出 kernel，`:core:data` 以 `api` 重导出 store——
   全部既有导入（feature/app 代码）**一行不改**即可编译；直接使用者（network/data/model/ui）
   已补显式直依赖，长期看可逐步去掉对垫片的依赖。
4. **`PollingController` 解耦**：去掉对 `CachePolicy`（A 股时段节流）与 `CalendarDomain`（交易时段文案）的直接依赖，
   改为构造注入 `IntervalPolicy` / `ClockFormatter`；`FinanceActivity` 负责把本项目的领域策略注入回控制器，
   时钟文案方法迁回 `FinanceActivity.formatClockText`（输出不变）。旧两参构造器保留（恒等策略 + 纯日期时间）。
5. **门禁同步**：`settings.gradle` 注册新模块；根 `build.gradle` 的 `verifyArchitecture`
   新增 kernel（叶子）与 store（仅依赖 kernel）两行边规则，`featureCore` 放行二者。

包名刻意不变（仍在 `core.common`/`core.network`/`core.data` 下）——模块与包解耦是实现零破坏的手段。

## 在新项目里采用 Tier 0（两种方式）

**方式 A：源码引入（推荐起步）**——把 `core/kernel`、`core/store` 两个目录拷到新项目，
`settings.gradle` 加：

```groovy
include(":core:kernel")
include(":core:store")
```

各模块按需 `api project(":core:kernel")` / `api project(":core:store")`。
包名若想改（`core.common`→`core.kernel` 之类），搜全仓替换这三个前缀即可——类之间只有彼此引用，无外部类型牵连。

**方式 B：发布为内部 Maven 库（团队级复用时）**——先后决（触发条件：第二个真实项目接入且会长期共演进）：
给 kernel/store 的 convention 插件加 `maven-publish`，定版本号与发布流水线。
v1 阶段不发布，避免把未稳定的 API 冻进版本号语义。

## 路由层改造（NavCore 通用路由，2026-12 完成）

- 三模块内嵌上游 ARouter 源码并品牌中立化为 **NavCore**（包名 `io.navcore.router`，生成根类 `NavCore$$Root$$<module>`，
  选项键 `NAVCORE_MODULE_NAME`），不含任何业务信息；去掉 arouter-gradle-plugin：
  改为宿主组合根经 `core:ui` 的 `RouterBootstrap.init(...)` 以类引用注册全部生成根类（框架根 navcoreapi 由 bootstrap 自动置首）；
  本仓根类清单由 `:app` 的 `scanRouteRoots` 任务构建期扫描各 feature 的 javac 输出自动生成（`AppRouteRoots.ALL`），新增模块零改动，
  框架核心零模块名知识。新项目接入/使用/排障指南见 `core/ROUTER.md`。
- 处理器接线在 `AndroidFeatureConventionPlugin`：feature 模块统一加 annotationProcessor（router-compiler）
  与 `NAVCORE_MODULE_NAME=<project name>` 选项（AGP 8 走 `javaCompileOptions`）；架构门禁为编译器工具边开 featureCore 例外（仅 annotationProcessor 配置）。
- 路径统一登记在 `core:ui` 的 `RoutePaths`（唯一管理处，22 个 feature Activity 以 `@Route(path = RoutePaths.XXX)` 注册）；
  `Router` 负责类名↔路径映射并优先 NavCore 导航（回调判成功），
  未命中回退旧 Intent；全部站内跳转已迁移为页面级参数模型（`PageParam` 契约，§10），
  `FinanceNavigator` 为参数签名；深链的 intent-filter + RouteKeys extras 消费路径保留兜底。
- 拦截器/Provider 扩展点随源码保留；`@Autowired` 暂不迁移（保持 RouteKeys extras 契约）。
- Release 由 router-api 的 consumer-rules.pro 保护生成类（反射装载），勿在 app 侧覆盖删除。

## 路线图（按顺序，每步可独立上线）

1. **错误分类策略化（拆 ApiError 的后端味）**：kernel 的 `ApiError.classify` 改为委托可注入的
   `ErrorClassifier` 接口（默认实现仅按 HTTP 状态码分类）；本后端的 2001/2003/3001 等码表与中文文案
   移入 `:core:common` 的 `BackendErrorClassifier`，由组合根安装。测试同步拆分：内核测通用规则，common 测码表。
   （当前 classify 含本后端码表与文案，故 v1 仅整类搬迁——拷贝复用时请先做这一步再改码表。）
2. **`:core:uikit` 抽取**：把已项目无关的 `RowAdapter`、`DisplayRow`、四种图表、`SourceBadgeView`、
   `SectionView`（先剥离其对 `Format/LiveState` 的引用为回调）、已解耦的 `PollingController`
   与 `Ui` 工具迁入新 Android library 模块（包名不变，`FinanceActivity` 等应用耦合类留本仓）。
3. **包名 v2 整理**（breaking，需 codemod + 全仓回归）：`core.common.{ApiError,EventLogger,LiveState}`→`core.kernel.*`，
   `core.network.RequestBudget`→`core.kernel.*`，`core.data.LiveStore`→`core.store.LiveStore`。垫片与门禁同步更新。
4. **发布渠道**：内部 Maven（触发条件见方式 B）或 includeBuild 源码聚合（多项目并行开发时）。

## 兼容性纪律（改造期全程有效）

- Tier 0 模块的**公开 API 与包名在 v1 内冻结**；新能力只做增量（如 ErrorFactory），不改既有签名语义。
- 任何下沉动作必须以「旧模块 api 重导出」收尾，保证 feature/app 一行不改可编译，并跑通全仓 CI。
- 门禁规则与模块图同步提交，禁止先改代码后补规则的窗口期。
- 领域概念只在 Tier 2 出现；Tier 0/1 出现业务名词（如交易日历、某端点路径）即为评审一票否决项。
