# 14 · 实战改造：ARouter 源码级内嵌与路由重构

## 背景与目标

项目原有路由是「字符串类名 Intent」的轻量层（`Router` + `FinanceNavigator` 接口，见第 01、05 章）：
够用，但没有编译期路由表、没有拦截器/服务接口的扩展点，新页面都要手动在清单、常量表两处登记。

目标：以**源码级**引入阿里 ARouter——源码内嵌进仓库成为核心通用路由模块，改造其注册机制以适配本项目的
模块结构与架构门禁，同时保持 `FinanceNavigator` 接口、深链与 Extras 契约不变（feature 代码零改动）。

## 为什么是「内嵌源码」而不是「引个依赖」

| 方案 | 问题 |
|---|---|
| Maven 依赖 `arouter-api:1.5.2` + gradle 插件 | 注册依赖插件字节码扫描，私有化/多模块场景下不可控；插件与本仓约定插件体系冲突 |
| 自己重写一个「小 ARouter」 | 路由表生成、拦截器链、降级、Uri 构建都要重走一遍，风险与工时都高 |
| **源码内嵌 + 定点改造（本方案）** | 注册机制、生成代码契约完全可控；全部改动点可列清单（`core/router-api/NOTICE`），上游同步可 diff |

结论：框架的「骨架」价值高、复杂度集中在注册与代码生成两个点——内嵌正是为了精准改造这两点。

## 模块布局（与上游一一对应）

| 本仓模块 | 上游来源 | 说明 |
|---|---|---|
| `:core:router-annotations`（纯 JVM） | `arouter-annotation` | `@Route/@Autowired/@Interceptor/@Param` + RouteMeta 等模型 |
| `:core:router-compiler`（纯 JVM） | `arouter-compiler` | 三个处理器（Route/Autowired/Interceptor），JavaPoet 生成路由表 |
| `:core:router-api`（Android 库） | `arouter-api` | 运行时：`ARouter` 门面、`LogisticsCenter` 注册中心、`Postcard` 导航卡、`Warehouse` 索引 |

包名统一迁移 `com.alibaba.android.arouter` → `com.finaceplay.android.core.arouter`（含生成代码常量、consumer 规则、处理器注册表）。

## 核心改造点（对上游的全部修改，仅三处）

1. **注册注入点源码化**：上游靠 `arouter-gradle-plugin` 在构建期把 `register(...)` 调用字节码注入
   `LogisticsCenter.loadRouterMap()`。内嵌版直接在该方法体写明注册清单——每个带 `@Route` 的 feature 模块
   注册其生成根类 `ARouter$$Root$$<module>`，末尾 `markRegisteredByPlugin()`。`register()` 本身按类名反射、
   逐个容错（根类缺失只记日志），回退扫描路径保留但不再走。这是「去插件化」的唯一关键改动。
2. **处理器注册去 AutoService**：删 three `@AutoService`，手写 `META-INF/services/javax.annotation.processing.Processor`
   （老版 auto-service 在 JDK 17 上有兼容风险，手写零依赖且可审计）。
3. **处理器接线进约定插件**：`AndroidFeatureConventionPlugin` 统一为 feature 模块加
   `annotationProcessor(:core:router-compiler)` 与选项 `AROUTER_MODULE_NAME=<project name>`。
   模块名即生成根类的后缀，与注册清单一一对应——新增模块带 `@Route` 后，记得在 `loadRouterMap()` 加一行。

## 与本项目现有体系的适配

- **接口不变**：`FinanceNavigator` 九个方法签名不动，`RouterNavigator` 仍是唯一实现，
  只是内部改为经 `Router` 的 ARouter 路径导航；feature 模块对路由框架无感（仍只能调 navigator）。
- **双保险导航**：`Router` 维护「Activity 全类名 ↔ 路径」映射（22 条），先 `ARouter.build(path).navigation(ctx)`，
  返回 null（未命中/未初始化）时回退字符串类名 Intent——迁移期与 Release 混淆后都有兜底。
- **标的分类不动**：`Router.classify()`（个股/基金/指数/期货/期权后缀规则）原样保留在 Router，
  分类结果由「类名」改为同时可解析为路径。
- **深链不变**：清单里的 `finaceplay://stock|index|fund|futures|option?code=` 五个 intent-filter 与
  `RouteKeys` extras 契约原样保留；页面仍经基类解析参数。ARouter 的 Uri 构建作为后续增强点预留。
- **初始化**：`FinacePlayApplication` 中 `ARouter.getInstance().init(this)`（debug 打开日志/调试模式）。

## 架构门禁如何为编译器开绿灯

`verifyArchitecture` 遍历**全部** configuration 的 project 依赖，`annotationProcessor` 边也会被检查。
处理原则：编译器是「构建期工具」而非运行时依赖——规则上给 featureCore 放行 `router-compiler`，
同时保持运行时依赖面干净（feature 不直接依赖 router-api 的运行时类，只经 core:ui 的 navigator）。
任何放行都要写明范围与理由，禁止借工具边偷渡运行时依赖。

## Release 与混淆

生成根类靠 `Class.forName` 反射注册，R8 会把它们当死代码删掉——必须保：`router-api` 的
`consumer-rules.pro`（随上游内嵌并改包）保留 routes 包构造器、`@Autowired` 字段类与 ISyringe/IProvider 实现。
在 app 侧的 proguard 文件里提一句引用即可，**不要在 release 验证通过后顺手「清理未用规则」**。

## 新增一个页面的标准动作（清单）

1. Activity 上加 `@Route(path = "/<group>/<name>", name = "中文名")`，组名与路径登记到 `Router.PATH_*` 与 `pathForActivity`。
2. 若该 feature 模块此前无任何 `@Route`：在 `LogisticsCenter.loadRouterMap()` 加一行根类注册。
3. 清单注册 Activity（保持现有显式注册习惯）；如需深链再配 intent-filter 并沿用 RouteKeys 参数。
4. 本地/CI 跑进入测试冒烟确认膨胀无虞；涉及跨模块调用时优先扩展 `FinanceNavigator` 接口而非直调 ARouter。

## 已知边界（未迁移项，均为有意保留）

- `@Autowired` 字段注入未启用：页面参数仍走 `RouteKeys` extras，基类解析不变；
  启用时优先从详情页 5 页试点（字段 + `ARouter.getInstance().inject(this)`）。
- 拦截器/服务（Provider）扩展点已随源码就位但未使用：需要登录拦截、埋点拦截时再在对应模块以 `@Interceptor` 落地，
  并在 `loadRouterMap()` 同步注册其 Interceptors 根类。
- 上游同步流程：以上游新 commit 为准，对 `core/router-*` 做三方对比（包名替换 + 本章三改造点），
  NOTICE 里记录了基线 commit，同步后更新之。

## 实战修正记录（接入时真实踩到的两个坑）

1. **api 模块必须给自己跑处理器**：`ARouter` 的内部服务（拦截器服务、Autowired 服务）以 `@Route("/arouter/service/...")`
   注册在 api 模块自身。裸内嵌 without processor 时，这些 Provider 不存在，`_ARouter.afterInit()` 拿不到拦截器服务，
   首次导航即 NPE。正解与上游一致：router-api 同样加 annotationProcessor（moduleName 取自有名字 `arouterapi`），
   并在 `loadRouterMap()` 里**第一位**注册其根类。教训：框架的自举服务也是路由表的一部分，内嵌时不能只搬类、不搬生成路径。
2. **navigation() 的返回值不可作成功信号**：对 Activity 目标，`navigation()` 在拦截器路径下恒返回 null（异步回调续行），
   成功启动也返回 null；用「!= null」判断会误判失败并触发回退 Intent，造成二次启动（页面栈里多一层）。
   正确姿势是用 `NavigationCallback` 的 `onArrival/onLost`。已由 Robolectric 测试锁定：
   「经 RouterNavigator 只启动一个目标 Activity」与「路由表直解 /stock/detail 触发 onArrival」。
   教训：接入框架先读核心方法的返回语义与异步模型，再写的判据；黑盒调用 + 返回值猜测是最常见的翻车点。

返回 [README 总览](README.md)。
