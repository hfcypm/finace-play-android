# 14 · 实战改造：NavCore 通用路由（ARouter 源码内嵌与宿主驱动注册）

> 新项目接入与使用的完整指南见仓库 `core/ROUTER.md`（模块地图、接线步骤、API 用法、故障速查）。
> 本章讲的是这次改造的**设计决策过程**：为什么内嵌、改造点为何是这三个、本项目如何适配。

## 背景与目标

项目原有路由是「字符串类名 Intent」的轻量层（`Router` + `FinanceNavigator` 接口，见第 01、05 章）：
够用，但没有编译期路由表、没有拦截器/服务接口的扩展点，新页面都要手动在清单、常量表两处登记。

目标升级：以**源码级**引入阿里 ARouter 框架，改造为项目无关的核心通用路由 **NavCore**
（包名 `io.navcore.router`）——任意项目可整套搬走；同时适配本项目现有导航体系
（`FinanceNavigator` 接口、深链、Extras 契约不变，feature 代码零改动）。

## 为什么是「内嵌源码」而不是「引个依赖」

| 方案 | 问题 |
|---|---|
| Maven 依赖 `arouter-api` + gradle 插件 | 注册依赖插件字节码扫描，私有化/多模块场景下不可控；插件与本仓约定插件体系冲突 |
| 自己重写一个「小 ARouter」 | 路由表生成、拦截器链、降级、Uri 构建都要重走一遍，风险与工时都高 |
| **源码内嵌 + 定点改造（本方案）** | 注册机制、生成代码契约完全可控；全部改动点可列清单（`core/router-api/NOTICE`），上游同步可 diff |

结论：框架「骨架」价值高、复杂度集中在注册与代码生成两个点——内嵌正是为了精准改造这两点。

## 模块布局（与上游一一对应，品牌中立化后）

| 本仓模块 | 上游来源 | 说明 |
|---|---|---|
| `:core:router-annotations`（纯 JVM） | `arouter-annotation` | `@Route/@Autowired/@Interceptor/@Param` + RouteMeta 等模型 |
| `:core:router-compiler`（纯 JVM） | `arouter-compiler` | 三个处理器（Route/Autowired/Interceptor），JavaPoet 生成路由表 |
| `:core:router-api`（Android 库） | `arouter-api` | 运行时：`NavCore` 门面、`LogisticsCenter` 注册中心、`Postcard` 导航卡、`Warehouse` 索引 |

品牌迁移：`com.alibaba.android.arouter` → `io.navcore.router`，类名 `ARouter` → `NavCore`，
生成根类 `NavCore$$Root$$<module>`，处理器选项键 `NAVCORE_MODULE_NAME`，内部服务路径 `/navcore/service/*`。
命名刻意不含任何业务信息——框架模块里出现项目名或业务词，就是可移植性的头号敌人（第 13 章审计标准）。

## 核心改造点（对上游的全部修改）

1. **注册宿主驱动化（最关键）**：上游靠 `arouter-gradle-plugin` 在构建期把 `register(...)` 调用字节码注入
   `LogisticsCenter.loadRouterMap()`。NavCore 删除插件依赖并外置该职责：框架核心只提供通用入口
   `LogisticsCenter.registerModuleRoots(Class<?>...)`——宿主组合根再包一层薄封装（本项目是
   `FinacePlayApplication` 经 `core:ui` 的 `RouterBootstrap.init(...)`，只传业务模块根类），
   以**类引用**注册；框架自身的 `navcoreapi` 由封装类自动置首（理由见坑 1），
   `loadRouterMap()` 仅排空队列并标记已注册、跳过 Dex 扫描。收益是三重的：无构建插件、
   类型安全（改名编译期即报错）、框架核心零模块名知识（搬去任何项目不用改核心一行）。
2. **处理器注册去 AutoService**：删三个 `@AutoService`，手写 `META-INF/services/javax.annotation.processing.Processor`
   与增量处理注册表（老版 auto-service 在 JDK 17 上有兼容风险，手写零依赖且可审计）。
   注意改包名时这两个资源文件最容易漏改（不在 `.java` 清单里）——本次接入就栽过一次。
3. **处理器接线进约定插件**：`AndroidFeatureConventionPlugin` 统一为 feature 模块加
   `annotationProcessor(:core:router-compiler)` 与选项 `NAVCORE_MODULE_NAME=<project name>`
   （AGP 8.x 的选项位置已迁到 `javaCompileOptions`，老 API 编译不过）。模块名即生成根类的后缀，
   与宿主注册清单一一对应。

## 与本项目现有体系的适配

- **接口不变**：`FinanceNavigator` 九个方法签名不动，`RouterNavigator` 仍是唯一实现，
  只是内部改为经 `Router` 的 NavCore 路径导航；feature 模块对路由框架无感（仍只能调 navigator）。
- **双保险导航**：`Router` 维护「Activity 全类名 ↔ 路径」映射（22 条），优先 NavCore 导航，
  未命中回退字符串类名 Intent——迁移期与 Release 混淆后都有兜底。
- **标的分类不动**：`Router.classify()`（个股/基金/指数/期货/期权后缀规则）原样保留在 Router，
  分类结果由「类名」改为同时可解析为路径。
- **深链不变**：清单里的 `finaceplay://stock|index|fund|futures|option?code=` 五个 intent-filter 与
  `RouteKeys` extras 契约原样保留；页面仍经基类解析参数。框架的 Uri 构建作为后续增强点预留。
- **初始化**：`FinacePlayApplication` 在组合根完成「注册清单 → `NavCore.init(this)`」两步（debug 打开日志）。

## 架构门禁如何为编译器开绿灯

`verifyArchitecture` 遍历**全部** configuration 的 project 依赖，`annotationProcessor` 边也会被检查。
处理原则：编译器是「构建期工具」而非运行时依赖——规则上给 featureCore 放行 `router-compiler`，
同时保持运行时依赖面干净（feature 不直接依赖 router-api 的运行时类，只经 core:ui 的 navigator）。
任何放行都要写明范围与理由，禁止借工具边偷渡运行时依赖。

## Release 与混淆

生成根类靠反射装载，直接引用注册后更稳，但 R8 仍可能收缩未触达的方法——`router-api` 的
`consumer-rules.pro`（随上游内嵌并改包）保留 routes 包构造器与注入/服务实现。
在 app 侧提一句引用即可，**不要在 release 验证通过后顺手「清理未用规则」**。

## 新增一个页面的标准动作（清单）

> 新项目从零接入请直接跟 `core/ROUTER.md` §9「手把手演练」：建模块 → 接处理器 → 写页面 →
> 自检生成根类 → 组合根注册 → 发起导航，每步含完整代码与预期结果。

1. Activity 上加 `@Route(path = RoutePaths.XXX, name = "中文名")`：先在 `core:ui` 的 `RoutePaths` 登记路径常量
   （全仓唯一管理处），并在 `Router.pathForActivity` 补类名↔路径映射。
2. 若该 feature 模块此前无任何 `@Route`：无需手动注册——`FinacePlayApplication` 只传
   `AppRouteRoots.ALL`，清单由 `:app` 的 `scanRouteRoots` 任务构建期扫描各 feature 的
   javac 输出自动生成；模块被 `:app` 依赖（implementation）后即纳入扫描。
3. 清单注册 Activity（保持现有显式注册习惯）；如需深链再配 intent-filter 并沿用 RouteKeys 参数。
4. 本地/CI 跑进入测试冒烟确认膨胀无虞；涉及跨模块调用时优先扩展 `FinanceNavigator` 接口而非直调 NavCore。

## 实战修正记录（接入时真实踩到的坑）

1. **api 模块必须给自己跑处理器**：框架的内部服务（拦截器服务、Autowired 服务）以 `@Route("/navcore/service/...")`
   注册在 api 模块自身。裸内嵌 without processor 时，这些 Provider 不存在，`_NavCore.afterInit()` 拿不到拦截器服务，
   首次导航即 NPE。正解与上游一致：router-api 同样加 annotationProcessor（moduleName `navcoreapi`），
   并在宿主注册清单中**第一位**注册其根类。教训：框架的自举服务也是路由表的一部分，内嵌时不能只搬类、不搬生成路径。
2. **navigation() 的返回值不可作成功信号**：对 Activity 目标，`navigation()` 在拦截器路径下恒返回 null（异步回调续行），
   成功启动也返回 null；用「!= null」判断会误判失败并触发回退 Intent，造成二次启动（页面栈里多一层）。
   正确姿势是用 `NavigationCallback` 的 `onArrival/onLost`。已由 Robolectric 测试锁定：
   「经 RouterNavigator 只启动一个目标 Activity」与「路由表直解 /stock/detail 触发 onArrival」。
   教训：接入框架先读核心方法的返回语义与异步模型，再写判据；黑盒调用 + 返回值猜测是最常见的翻车点。
3. **改包名最容易漏资源文件**：处理器注册表（`META-INF/services`、gradle 增量注册表）与 consumer 规则不在 `.java` 清单里，
   按后缀批量替换会漏。接入后先全仓搜旧包名（含无扩展名文件）再编译。

## 扩展：页面级模型参数（PageParam）

当 `(code, title)` 字符串参数不够用、想传「一屏快照模型」时，架构分三层（框架契约 → 宿主模型与门面 → 页面消费），
框架层新增通用契约 `PageParam`/`PageParams`（Parcelable），宿主层定义具体参数模型（如 `StockDetailParam`）
与类型安全的导航门面，页面按「参数优先、extras 兜底」消费以兼容深链。完整设计、选型表与落地清单见 `core/ROUTER.md` §10。

## 已知边界（未迁移项，均为有意保留）

- `@Autowired` 字段注入未启用：页面参数仍走 `RouteKeys` extras，基类解析不变；
  启用时优先从详情页 5 页试点（字段 + `NavCore.getInstance().inject(this)`）。
- 拦截器/服务（Provider）扩展点已随源码就位但未使用：需要登录拦截、埋点拦截时再在对应模块以 `@Interceptor` 落地，
  并在组合根同步注册其 Interceptors 根类。
- 上游同步流程：以上游新 commit 为准，对 `core/router-*` 做三方对比（包名替换 + 本章三改造点），
  NOTICE 里记录了基线 commit，同步后更新之。完整接入/排障手册见 `core/ROUTER.md`。

返回 [README 总览](README.md)。
