# 新 Android 项目接入 Framework 迁移指南

> 适用对象：准备创建一个全新 Android 项目，并希望复用本仓库 `core/` 下通用能力的开发者。
>
> 当前文档基于 `main` 分支现有模块和 `sample/published-host` 的独立 Maven Consumer 验证整理。示例以 Java 17、Groovy Gradle DSL 为主。本文不是“零配置接入”承诺；每个宿主仍需核对 Android SDK、AGP、Gradle、AndroidX 和依赖版本。

## 1. 先理解接入目标

目标不是把 Finance App 整个搬进新项目，而是只消费需要的 Framework AAR/JAR：

```text
new-android-project/
├── app/                       # 新项目自己的宿主
├── feature/                   # 新项目自己的业务模块
├── core/                      # 可选：新项目自己的业务基础模块
└── settings.gradle

          │ Maven coordinates
          ▼
Reusable Framework artifacts
├── core-config
├── core-kernel
├── core-store
├── core-runtime
├── core-network-core
├── core-network-okhttp       # 可选
├── core-uikit
└── core-router-*             # 可选
```

新项目继续拥有自己的 Application、Activity/Fragment、Manifest、主题、导航、DI、业务模型、Repository、网络鉴权和业务规则。Framework 是按需引入的基础能力，不是一个接管整个 App 的大 SDK。

## 2. 哪些模块可以迁移

### 2.1 通用 Framework 模块

| 模块 | 产物 | 适用场景 | 接入注意点 |
|---|---|---|---|
| `:core:config` | JAR | 统一宿主配置、Logger、TimeSource、debug 配置 | JVM 模块；宿主负责创建和持有配置 |
| `:core:kernel` | JAR | 通用 Result、错误和日志基础类型 | JVM 模块；按需接入 |
| `:core:store` | JAR | 有界缓存、请求合并等基础能力 | JVM 模块；明确容量、TTL、并发和失效策略 |
| `:core:runtime` | AAR | 生命周期感知任务调度、PollingController | 需要 AndroidX Lifecycle；宿主传入策略并管理任务句柄 |
| `:core:network-core` | JAR | 通用 HTTP Request/Response、Transport、取消和策略契约 | 不绑定具体 HTTP 客户端；宿主可自行实现 Transport |
| `:core:network-okhttp` | JAR | 直接使用 OkHttp 作为 NetworkTransport 实现 | 可选；宿主若已有其他网络栈，可以不引入 |
| `:core:uikit` | AAR | UiRow/Adapter 和基础图表 View | 宿主负责业务数据映射、文案、颜色和主题 |
| `:core:router-annotations` | JAR | NavCore 路由注解与元数据 | 仅使用 NavCore 时引入 |
| `:core:router-compiler` | JAR | 编译期生成 NavCore 路由表 | 配置到 annotationProcessor，不是运行时依赖 |
| `:core:router-api` | AAR | NavCore 路由运行时 | 可选；不要与现有导航框架重复引入 |

以上模块均为可选项。不要为了“完整接入 Framework”而一次性添加所有依赖。

### 2.2 不要作为通用 Framework 引入的 Finance 模块

以下模块仍包含产品语义，不应直接复制到无关新项目：

- `:core:common`：Finance endpoints、市场日历、Finance 格式化和业务缓存策略；
- `:core:model`：Finance 股票、基金、期货等领域模型和接口响应映射；
- `:core:network`：FinanceApiClient、API 协议、预算和 response envelope；
- `:core:data`：Finance repositories、AppServices；
- `:core:datastore`：FinancePrefs；
- `:core:designsystem`：Finance 产品主题、颜色和资源；
- `:core:ui`：FinanceActivity、产品导航和业务面板；
- `:feature:*`：Finance 产品功能模块。

判断标准是依赖和业务语义，不是目录是否叫 `core`。


## 2.3 各模块详细说明与接入决策

本节用于帮助新项目判断“为什么需要这个模块、它提供什么、宿主需要做什么、什么情况下不应该引入”。不要只根据模块名称决定是否接入。

### A. core:config — 宿主配置契约

**解决的问题**

不同 App 都需要日志和时间来源，但不应该要求所有 App 使用同一个日志库、全局单例或系统时钟。config 将这些宿主能力收敛成不可变对象，让 Framework 组件通过显式依赖获得配置。

**当前公开能力**

- FrameworkConfig：不可变配置对象，通过 builder() 创建。
- FrameworkConfig.Logger：宿主日志适配接口，包含日志等级、tag、message 和 Throwable。
- FrameworkConfig.TimeSource：宿主时间来源，提供毫秒时间戳。
- debug：调试开关。
- 默认 Logger 是 no-op；默认 TimeSource 使用系统时间。

**宿主接入示例**

~~~java
FrameworkConfig.Logger logger =
        (level, tag, message, error) ->
                android.util.Log.println(
                        mapAndroidPriority(level),
                        tag,
                        message + (error == null ? "" : " : " + error));

FrameworkConfig config = FrameworkConfig.builder()
        .debug(BuildConfig.DEBUG)
        .logger(logger)
        .timeSource(System::currentTimeMillis)
        .build();
~~~

mapAndroidPriority 由宿主自行实现。不要把 token、密码、完整 Authorization header 或个人敏感数据写进日志。

**适合场景**

- Framework 不应直接依赖 Logcat、Timber 或某个第三方日志 SDK；
- 测试中需要注入固定时间，避免依赖真实系统时钟；
- 多个 Framework 能力需要共享同一套 debug/logging 约定。

**不负责的事情**

它不是 DI 容器，不负责初始化 Application，不保存网络配置，也不自动成为全局单例。宿主决定对象的创建、作用域和传递方式。

**接入检查**

- [ ] Logger 已接入宿主日志系统并做敏感字段脱敏；
- [ ] TimeSource 使用毫秒作为统一时间单位；
- [ ] 测试可注入固定时间；
- [ ] 不把 FrameworkConfig 当作跨进程持久化配置。

### B. core:kernel — 通用基础类型

**解决的问题**

多个模块如果各自定义 Result、错误或通用日志原语，会出现类型重复、错误语义不一致和模块之间互相适配的问题。kernel 用来承载平台无关、低层级、可被多个模块复用的基础类型。

**边界**

- 纯 JVM / Java 17；
- 不依赖 Android Context、Activity、View；
- 不依赖 Finance 业务模型、接口 DTO 或 endpoint；
- 不应反向依赖 runtime、uikit、router 或具体网络实现。

**什么时候引入**

当新项目明确需要复用 kernel 对外公开的 Result / error / logging primitives，或其他 Framework 模块的传递依赖已经要求它时再引入。不要为了“看起来完整”而一次性添加所有底层模块。

**使用注意**

- 将它视为基础契约，而不是业务领域模型仓库；
- 业务错误码、订单状态、用户状态等仍应由新项目定义；
- 不要在 kernel 中加入 Android UI 文案、HTTP endpoint 或产品特定枚举；
- 升级时重点检查公共类型的构造方式、空值语义、错误分类和序列化兼容性。

### C. core:store — 有界缓存与请求合并原语

**解决的问题**

缓存和并发请求合并是常见基础能力，但缓存键、TTL、容量和失效时机具有业务语义。store 提供可复用的基础原语，宿主仍然决定缓存什么、缓存多久、何时失效。

**模块关系**

当前模块通过 api project(":core:kernel") 暴露 kernel 类型，因此消费 store 时需要确认 Maven POM 已正确声明 kernel 传递依赖；不要只复制 store 的 JAR 而漏掉它的 API 依赖。

**典型使用场景**

- 多个页面同时请求同一个资源，希望在同一时间窗口复用一次在途请求；
- 需要对内存缓存设置容量边界，避免缓存无限增长；
- 需要把缓存机制与具体 API Client 分离。

**宿主必须明确的策略**

- Cache key 是否包含用户、租户、语言、环境和权限范围；
- TTL、最大容量和淘汰策略；
- 用户登出、切换账号、权限变化时如何清理；
- 请求失败是否缓存、是否允许 stale data；
- 并发取消时，一个调用方取消是否会影响其他等待者。

**安全提醒**

不要把不同账号的数据放在同一个未隔离的缓存命名空间。不要把 access token 或密码作为普通缓存值。涉及隐私或金融数据时，先确认内存缓存的生命周期和清理要求。

**接入检查**

- [ ] key 有明确的用户/租户隔离策略；
- [ ] 容量和过期策略有上限；
- [ ] 账号切换/登出会清理相应数据；
- [ ] 对并发合并、失败、取消和淘汰行为有测试。

### D. core:runtime — 生命周期感知调度

**解决的问题**

页面轮询、时钟刷新等周期任务容易在 Activity/Fragment 停止后继续运行，或者页面销毁后仍然持有回调。runtime 提供基于 AndroidX Lifecycle 的调度控制器，避免每个页面重复编写 Handler 与生命周期监听逻辑。

**当前核心类型**

- PollingController：任务调度入口；
- Scheduler：底层延迟执行/移除任务的抽象；
- IntervalPolicy：根据任务 key、请求间隔和当前时间决定实际间隔；返回非正数可暂停；
- ClockFormatter：把时间戳格式化为显示字符串；
- TimeSource：提供当前时间；
- TaskHandle：允许调用方取消任务并查询取消状态。

**生命周期语义**

- 公开方法要求在主线程调用；
- LifecycleOwner 进入 STARTED 后任务恢复；
- LifecycleOwner 进入 STOPPED 后任务暂停；
- LifecycleOwner DESTROYED 后任务永久取消；
- schedule(...) 返回 TaskHandle，业务不再需要时应主动 cancel；
- 旧 start(...) 保留为兼容便利 API，但新接入优先使用可取消的 schedule(...)。

**示意代码**

~~~java
PollingController controller = new PollingController(
        getViewLifecycleOwner(),
        scheduler,
        intervalPolicy,
        clockFormatter,
        timeSource);

PollingController.TaskHandle handle =
        controller.schedule(
                () -> viewModel.refresh(),
                30_000L,
                "home-feed");

// 页面/功能不再需要该任务时：
handle.cancel();
~~~

scheduler、intervalPolicy、clockFormatter、timeSource 由宿主按实际 API 契约提供；如使用默认 Handler 构造器，则可减少适配，但测试性和策略控制也会相应减少。

**适合场景**

- Activity/Fragment 页面可见期间的刷新；
- 页面内时钟或轻量 UI 状态更新；
- 需要按任务 key 动态调整刷新间隔的前台任务。

**不适合场景**

- 需要设备重启后仍保证执行的持久任务；
- 需要 App 退到后台仍持续运行的长任务；
- 精确闹钟、可靠延迟工作或大规模后台同步。

这些场景应评估 WorkManager、AlarmManager 或合适的系统后台执行机制，不能把生命周期轮询当成后台任务框架。

**接入检查**

- [ ] 使用正确的 LifecycleOwner（Fragment View 场景优先 viewLifecycleOwner）；
- [ ] 页面退出时取消不再需要的 TaskHandle；
- [ ] 所有调用在主线程；
- [ ] 任务本身具备幂等/防重入能力；
- [ ] 不把耗时网络/磁盘工作直接放在主线程回调中；
- [ ] 测试使用 fake Scheduler / TimeSource，不依赖真实等待。

### E. core:network-core — 与 HTTP 客户端无关的网络契约

**解决的问题**

新项目可能使用 OkHttp、Cronet 或自研 HTTP 栈，但上层模块不应直接依赖某一种客户端。network-core 把请求、响应、异步执行和取消抽象成通用契约。

**当前契约组成**

- NetworkRequest：请求方法、URL、headers、body 和 timeout 等请求输入；
- NetworkResponse：HTTP 状态码、响应 headers 和原始 bytes；
- NetworkTransport：执行请求的传输接口；
- NetworkCallback：异步成功/失败回调；
- NetworkCall：请求取消句柄；
- RetryPolicy：重试策略契约；重试判断/间隔由宿主决定，不应误认为框架自动重试。

**推荐接入方式**

如果宿主已经有网络客户端，可以自己实现 NetworkTransport，把 Framework 请求对象映射到现有客户端；如果宿主希望使用本仓 OkHttp adapter，再额外引入 network-okhttp。

**它不负责的事情**

- base URL 和 endpoint 管理；
- 登录态、Token 刷新和鉴权；
- JSON/Proto 等序列化与反序列化；
- DTO、领域模型和 Repository；
- 统一错误码映射；
- 缓存、重试执行、熔断、限流和网络可用性策略。

不要把它误解成 Retrofit 替代品或开箱即用的业务 API SDK。它是可供宿主适配的底层传输契约。

**安全和可靠性**

- 仅允许可信 endpoint；对外部输入 URL 做校验，防止 SSRF/任意地址访问；
- 处理好请求体和响应体大小限制；
- 取消是尽力而为，不代表服务端一定没有收到请求；
- 对 POST 等非幂等操作，重试前必须判断服务端幂等机制；
- 不要在日志中输出 Authorization、Cookie 或敏感 body；
- 明确回调线程，必要时由宿主切换到 UI 线程。

### F. core:network-okhttp — 可选 OkHttp 传输适配器

**解决的问题**

为已经选择 OkHttp 的宿主提供 NetworkTransport 实现，避免每个项目重复写 request/response 映射和异步取消包装。

**当前行为**

- 实现 network-core 的 NetworkTransport；
- 支持通过构造器注入宿主的 OkHttpClient；
- 将通用 request 的 method、URL、headers、body、timeout 映射到 OkHttp；
- 使用 OkHttp 异步 enqueue；
- 将 HTTP 状态、headers、body bytes 转换成 NetworkResponse；
- 返回 NetworkCall，底层取消对应 OkHttp Call。

**接入建议**

优先把宿主已经配置好的 OkHttpClient 注入 adapter，而不是无条件使用默认构造器。这样宿主可以保留连接池、TLS、代理、证书校验、DNS、拦截器和超时基线。

~~~java
OkHttpClient client = hostConfiguredOkHttpClient;
NetworkTransport transport = new OkHttpNetworkTransport(client);
~~~

上面只展示构造关系；具体 import 和请求构造请以当前版本 sources JAR 为准。

**与宿主网络栈共存**

如果宿主使用 Retrofit，通常 Retrofit 本身也可能基于 OkHttp。不要为了使用这个 adapter 再创建第二套互不共享连接池和拦截器的 OkHttpClient。评估能否复用现有 client，或直接实现 NetworkTransport 连接已有调用层。

**不负责的事情**

Adapter 不替宿主决定 token 刷新、重试、缓存、JSON 解析、API 错误模型或业务日志策略。HTTP 4xx/5xx 属于收到的 HTTP response，不应未经约定就当作传输层 IOException。

### G. core:uikit — 与业务领域无关的 Android View 组件

**解决的问题**

把可以跨业务复用的基础展示组件从 Finance 页面中抽离，让新项目可以复用列表行和轻量图表，而不必引入 Finance Activity、主题、行情模型或业务格式化器。

**当前组件**

| 组件 | 主要用途 | 宿主输入/负责内容 |
|---|---|---|
| UiRow / UiRowAdapter | 两列信息行、列表展示和 payload 更新 | 文案、数值字符串、tone 颜色、点击语义 |
| LineChartView | 多序列时间/数值折线展示 | 数据点、系列、颜色、坐标/显示格式 |
| CandleChartView | OHLCV 蜡烛图和选中回调 | 开高低收量数据、颜色和选中行为 |
| SparklineView | 紧凑趋势线 | 数值序列、颜色和显示样式 |
| DonutChartView | 带权重的环形分段 | 分段权重、颜色和图例文案 |

**接入方式**

这是 Android AAR，宿主需要有兼容的 Android 构建环境，并解析其 AndroidX RecyclerView API 依赖。它是传统 Android View 工具包，不是 Jetpack Compose 组件库。

**设计边界**

- 输入应是已整理的展示数据/原始数值，而不是 Finance 股票、基金等业务模型；
- 文案、货币、日期、小数位和百分比格式由宿主决定；
- 颜色由宿主传入，不假定 Finance 品牌色或全局 Theme；
- 无内置导航、DI、网络请求或业务点击路由；
- 无障碍描述、内容说明和本地化文案应由宿主补齐。

**适合场景**

- 需要 RecyclerView 中通用的两列数据行；
- 需要简单趋势线、折线、蜡烛或环形图；
- 希望复用 View 绘制实现，但保留宿主的数据层和设计系统。

**不适合场景**

- 项目全部使用 Compose 且不准备嵌入 Android View；
- 需要高度定制的交互图表、复杂坐标轴、缩放/拖拽/无障碍体验；
- 组件外观必须严格遵循某个完整设计系统但尚未提供主题适配。

### H. NavCore 三件套：router-annotations、router-compiler、router-api

这三个模块构成一套可选的编译期路由方案，不能把它们理解为三个互不相关的普通库。

#### H1. router-annotations — 路由声明契约

提供页面/服务/拦截器等编译期注解和元数据类型。业务模块通过注解声明路由，不需要在运行时手动维护所有页面字符串注册表。

- 类型是编译期声明契约；
- 业务模块需要能在编译期看到对应注解；
- 不负责 Activity 启动、路由查找或导航执行；
- 若只想用 Navigation Component 或自研路由，则完全不需要它。

#### H2. router-compiler — 注解处理器

在 Java 编译阶段读取 annotations 中的声明，生成模块级路由根类/服务元数据。

- 通过 annotationProcessor 配置，不是普通运行时 implementation；
- 每个业务模块需要提供 NAVCORE_MODULE_NAME，并保证名称与生成根类注册一致；
- 当前生成根类命名规则为 NavCore$Root$<moduleName>；
- 需要保留处理器 service registration 资源和增量处理器声明；
- 不应只在 app 模块配置 processor：带有路由注解的业务模块必须实际运行处理器。

#### H3. router-api — 路由运行时

负责运行时路由查找、参数传递、页面跳转、拦截器/服务解析和依赖注入入口。它依赖 annotations，并且自身也有内部生成根类，不能随意删掉其处理器配置。

**初始化顺序是关键**

1. 业务模块编译生成各自根类；
2. 宿主组合根收集/显式引用这些根类；
3. 先注册模块根类；
4. 再调用 NavCore 初始化；
5. 页面调用导航 API。

当前仓库的 RouterBootstrap 是宿主侧薄封装，示例在 core/ROUTER.md；它不是说每个外部宿主自动就有该类。移植时按指南复制/实现宿主自己的 bootstrap，并核对当前公开 API。

**何时值得采用**

- 多业务模块需要统一路由声明和跨模块导航；
- 希望编译期生成注册表，减少散落的手工字符串映射；
- 愿意在宿主组合根承担模块根注册和初始化。

**何时不值得采用**

- 项目很小，页面少，现有导航已足够；
- 已经全面采用 Navigation Component，迁移成本大于收益；
- 不希望维护 annotation processor / Java 编译配置。

**接入注意事项**

- processor 必须放在每个声明路由的 Java 模块；
- 生成根类的 module name 必须和宿主注册清单一致；
- 初始化前不能调用 NavCore singleton；
- 必须先 register roots 再 init；
- 不要用 navigation() 的返回值单独判断导航成功，遵循 callback 语义；
- Release 必须验证 consumer-rules 和 R8；
- 深链参数必须在页面层校验，不能直接信任外部输入。

### 2.4 依赖选择建议

| 新项目需求 | 推荐模块 |
|---|---|
| 只需要统一 Logger / Clock / debug 配置 | config |
| 多模块共享基础 Result / error 类型 | kernel（或由其他模块传递引入） |
| 需要内存缓存/请求合并原语 | store + kernel |
| 页面可见时定时刷新 | runtime |
| 想定义统一 HTTP transport 契约 | network-core |
| 现有网络栈是 OkHttp，且希望复用 adapter | network-core + network-okhttp |
| 只需要通用列表行/轻量图表 | uikit |
| 想使用 NavCore 编译期路由 | router-annotations + router-compiler + router-api |
| 已有成熟网络/导航/DI/Compose 体系 | 只挑适配得上的模块，不要整体替换 |

**依赖原则：** Maven POM 中的传递依赖应由发布元数据表达。宿主不应为了修复缺失的传递依赖而长期手动添加一堆底层模块；如果发布 POM 不完整，应修复 Framework 发布配置，而不是让每个消费者各自打补丁。

## 3. 接入前准备

### 3.1 工具链基线

当前独立 Maven Consumer 样例使用以下配置：

| 项目 | 样例基线 |
|---|---|
| JDK | 17 |
| Android Gradle Plugin | 8.9.0 |
| compileSdk / targetSdk | 35 |
| minSdk | 26 |
| Java source/target | 17 |
| Core Library Desugaring | 开启，`desugar_jdk_libs:2.1.4` |
| AndroidX | 开启 |

这些是当前样例的验证环境，不代表所有宿主必须完全采用同一版本。接入时应优先检查所选 AAR 的 metadata、宿主 minSdk 和 AGP 兼容要求。不要通过关闭 AAR metadata 检查来掩盖真实兼容问题。

### 3.2 先选择接入方式

当前仓库提供的是本地/CI Maven 发布，不是 Maven Central 或公共远程 Maven 服务。

- **本地开发/验证**：从 Framework 仓库执行发布任务，新项目通过本地 Maven 仓库消费。
- **团队共享/正式项目**：先把经过审核的版本发布到团队可访问的远程 Maven 仓库，再配置仓库凭据和版本策略。当前仓库尚未替你完成这一步。

不要把开发者电脑上的绝对路径写死到项目的正式配置中。

## 4. 方式 A：通过 Maven 坐标接入（推荐）

这是最接近真实外部项目的方式，也正是 `sample/published-host` 用来验证的路径。

### 4.1 在 Framework 仓库生成发布产物

在 Framework 仓库根目录执行：

```bash
./gradlew publishFrameworkToBuildRepository
```

默认发布坐标：

```text
group   = io.github.hfcypm.finaceplay
version = 0.1.0-SNAPSHOT
repo    = <framework-repository>/build/framework-repository
```

需要指定版本时：

```bash
./gradlew publishFrameworkToBuildRepository -PframeworkVersion=0.1.0-alpha01
```

发布任务只生成本地构建仓库内容，不会上传到 Maven Central 或其他远程仓库。

### 4.2 新项目配置 Maven 仓库

在新项目的 `settings.gradle` 中配置依赖仓库。下面用 Gradle 属性传入 Framework 仓库位置，避免把某台电脑的绝对路径写入版本控制：

```groovy
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        def frameworkRepoDir = providers.gradleProperty("frameworkRepoDir")
            .orElse("../finace-play-android/build/framework-repository")
            .get()

        maven { url = uri(frameworkRepoDir) }
        google()
        mavenCentral()
    }
}
```

上面的相对路径仅是示例。请根据两个仓库在本机的实际目录关系修改，或者在新项目的 `gradle.properties` / 命令行中设置：

```properties
frameworkRepoDir=/your/local/path/finace-play-android/build/framework-repository
```

也可以通过命令行覆盖：

```bash
./gradlew -PframeworkRepoDir=/your/local/path/finace-play-android/build/framework-repository :app:assembleDebug
```

如果使用 CI，先 checkout/准备 Framework 发布仓库，再通过 CI 环境变量或 Gradle 属性传入路径。不要假设新项目会自动继承 Framework 仓库的 `gradle.properties`。

### 4.3 添加最小依赖集合

在宿主模块的 `app/build.gradle` 中只添加当前业务真正需要的模块：

```groovy
dependencies {
    // 最小通用配置能力
    implementation "io.github.hfcypm.finaceplay:core-config:0.1.0-SNAPSHOT"

    // 只有需要生命周期调度时才引入
    implementation "io.github.hfcypm.finaceplay:core-runtime:0.1.0-SNAPSHOT"

    // 只有需要通用 View / 图表时才引入
    implementation "io.github.hfcypm.finaceplay:core-uikit:0.1.0-SNAPSHOT"
}
```

如果新项目要使用网络契约：

```groovy
dependencies {
    implementation "io.github.hfcypm.finaceplay:core-network-core:0.1.0-SNAPSHOT"

    // 只有决定使用 Framework 提供的 OkHttp adapter 时才添加
    implementation "io.github.hfcypm.finaceplay:core-network-okhttp:0.1.0-SNAPSHOT"
}
```

如果使用 NavCore：

```groovy
dependencies {
    implementation "io.github.hfcypm.finaceplay:core-router-api:0.1.0-SNAPSHOT"
    annotationProcessor "io.github.hfcypm.finaceplay:core-router-compiler:0.1.0-SNAPSHOT"
}
```

路由注解/运行时依赖关系请同时遵循 [NavCore 独立接入指南](ROUTER.md)。路由是可选方案；已经使用 Navigation Component 或自研路由的项目不需要为了 Framework 而迁移。

### 4.4 检查 Android 构建配置

如果引入 Android AAR（例如 runtime、uikit、router-api），请对照 AAR metadata 检查宿主设置。当前独立 Consumer 样例采用：

```groovy
android {
    compileOptions {
        sourceCompatibility JavaVersion.VERSION_17
        targetCompatibility JavaVersion.VERSION_17
        coreLibraryDesugaringEnabled true
    }

    buildFeatures {
        buildConfig true
    }
}

dependencies {
    coreLibraryDesugaring "com.android.tools:desugar_jdk_libs:2.1.4"
}
```

只有当宿主 AGP/AAR metadata 要求时才需要对应配置；如果宿主已经启用，不要重复声明。不要盲目降低 minSdk 或覆盖第三方依赖版本。

### 4.5 构建验证

```bash
./gradlew :app:assembleDebug
./gradlew :app:lintDebug
```

第一次接入建议再执行：

```bash
./gradlew :app:dependencies
./gradlew :app:check
```

重点检查：
- Maven 坐标是否解析到预期版本；
- POM 是否带入预期传递依赖；
- 是否出现 AndroidX/Support、OkHttp 或 Kotlin 依赖版本冲突；
- AAR metadata 是否满足宿主 minSdk / AGP；
- Release 变体的 R8/consumer rules 是否正确；
- 不使用的可选模块是否被意外引入。

## 5. 方式 B：源码工程集成

源码集成适合 Framework 与宿主需要同步调试、或者还没有可访问 Maven 仓库的早期开发阶段。

1. 只复制需要的模块目录，不复制整个 Finance App；
2. 检查模块自身的 `build.gradle`、版本目录别名和外部依赖；
3. 在新项目 `settings.gradle` 中 include 对应模块；
4. 用 `implementation project(":core:...")` 引入；
5. 按宿主的 Gradle/AGP 版本修正插件和依赖版本；
6. 执行独立构建、Lint 和测试。

例如：

```groovy
include(":core:config")
include(":core:runtime")
include(":core:uikit")
```

源码接入时，不能只复制 Java 文件而漏掉资源、Manifest、consumer-rules、许可证和模块构建脚本。对长期复用而言，优先使用版本化 Maven 产物，避免每个宿主维护一份分叉源码。

## 6. 宿主初始化与职责分配

### 6.1 配置原则

Framework 不应该偷偷读取 Finance App 的 Application、BuildConfig、全局单例或私有配置。宿主负责创建所需配置，并将 Logger、TimeSource 等能力显式提供给 Framework。

配置代码应以当前发布版本的公开 API / sources JAR 为准。升级 Framework 后先检查构造器、Builder、默认值和线程约束，不要把 Finance App 内部的初始化代码直接复制到新项目。

### 6.2 各模块由谁负责

| 能力 | Framework 提供 | Host 负责 |
|---|---|---|
| 配置 | 通用配置契约和默认实现 | 创建配置、注入 Logger/TimeSource |
| Runtime | 生命周期调度能力 | 提供 LifecycleOwner、间隔策略、任务启停时机 |
| Network | 请求/响应/Transport 契约；可选 OkHttp adapter | base URL、鉴权、序列化、错误映射、重试执行策略和业务接口 |
| Store | 通用缓存/请求合并原语 | Key 设计、TTL、容量、失效和数据安全边界 |
| UI Kit | 通用 View / Adapter | 业务数据映射、展示文案、颜色、主题和交互 |
| Router | 可选 NavCore 能力 | 路由路径、页面注册、参数模型、Manifest 和导航策略 |

**特别注意：** 引入 `network-core` 不等于已经拥有一套完整业务 API Client；引入 `uikit` 也不等于宿主自动获得 Finance 的主题和页面。Framework 不替宿主决定业务策略。

## 7. 新项目推荐工程结构

以下只是推荐组织方式，不要求照搬：

```text
new-android-project/
├── app/                       # Application、Manifest、组合根
├── core/
│   ├── network/               # 新项目自己的 API client / serialization
│   ├── data/                  # 新项目自己的 repository
│   └── designsystem/          # 新项目自己的品牌与主题
├── feature/
│   ├── login/
│   ├── home/
│   └── profile/
├── gradle/
│   └── libs.versions.toml
├── settings.gradle
└── build.gradle
```

不要把 Framework 的通用模块和新项目自己的业务模块混为一谈。业务模型、API DTO、鉴权和产品缓存规则留在新项目。

## 8. 独立接入验收清单

接入完成后，至少逐项确认：

- [ ] 新项目不依赖 Finance 的 `:app`、`:feature:*` 或产品专用 core 模块；
- [ ] 通过 Maven 坐标消费时，不使用 Framework 的 `project(...)` 依赖；
- [ ] 只引入实际需要的 Framework 模块；
- [ ] 新项目可以独立 sync、assemble、lint；
- [ ] Debug 和 Release 均能编译，R8 不会误删所需代码；
- [ ] AndroidX、minSdk、AGP、Gradle 和 desugaring 约束已核对；
- [ ] 宿主仍掌握 Application、生命周期、主题、导航和 DI；
- [ ] 网络鉴权、base URL、序列化、重试、错误映射仍由宿主负责；
- [ ] 不会把 API Key、用户凭据或敏感请求参数写入日志；
- [ ] 关键模块有宿主侧单元测试/集成测试；
- [ ] 许可证、NOTICE、consumer rules 和传递依赖已审查；
- [ ] 记录 Framework 版本，升级时按迁移说明回归。

推荐在 CI 中保留独立 Maven Consumer 构建。Finance 主 App 构建成功，并不能证明 Framework 对外部宿主可用。

## 9. 常见问题排查

| 症状 | 常见原因 | 排查方向 |
|---|---|---|
| Could not find artifact | Maven 仓库路径错误，或尚未执行 publish | 检查 `frameworkRepoDir`，重新发布并确认坐标目录存在 |
| Could not resolve dependency | group/artifact/version 拼写不一致 | 对照发布任务和本指南中的坐标 |
| `checkDebugAarMetadata` 失败 | minSdk、desugaring 或 AAR metadata 不兼容 | 阅读完整错误，按 AAR 要求调整宿主配置 |
| AndroidX 相关错误 | 宿主未启用 AndroidX 或版本冲突 | 检查宿主自己的 `gradle.properties` 与依赖树 |
| Duplicate class | 宿主与 adapter 引入了重复/冲突依赖 | 执行 `:app:dependencies`，确认依赖来源 |
| Release 崩溃但 Debug 正常 | R8 规则或反射/生成代码保留问题 | 检查模块 consumer rules 和 Release 真机测试 |
| 路由页面找不到 | processor 未执行、模块根类未注册或模块名不匹配 | 按 [NavCore 指南](ROUTER.md) 检查处理器与注册顺序 |
| UI 颜色/尺寸不一致 | UI Kit 不接管宿主主题 | 宿主显式提供颜色、文案和展示数据 |

排障时先保留完整 Gradle 错误上下文，不要第一时间通过排除依赖或关闭检查来绕过问题。

## 10. 版本、升级与发布边界

当前默认版本是 `0.1.0-SNAPSHOT`，用于本地/CI 集成验证，不应被当作稳定生产版本。正式跨团队复用前还需要：

1. 为原创 Framework 代码确定许可证；
2. 稳定公开 API，并建立二进制兼容性基线；
3. 在至少一个独立于本仓示例的真实项目中验证；
4. 明确版本、弃用、迁移和 Release Notes 规则；
5. 审查 POM 传递依赖、consumer rules、第三方许可证和发布凭据。

升级时不要只改版本号。先阅读 Release Notes / Migration Guide，再执行独立 Consumer 的 Debug、Release、Lint 和测试。

## 11. 当前仓库可参考的验证工程

- `:sample:host`：主 Gradle 工程内的独立宿主，验证源码模块边界；
- `sample/published-host/`：独立 Gradle build，通过 Maven 坐标消费发布产物；
- `core/REUSE.md`：模块复用分层与边界；
- `core/ROUTER.md`：NavCore 独立接入和使用说明；
- `docs/FRAMEWORK_PUBLISHING.md`：Maven 发布与正式发布门槛；
- `docs/FRAMEWORK_ARCHITECTURE.md`：整体架构、模块职责和宿主边界。

本指南应随模块公开 API、版本基线和 Consumer 验证结果同步维护。若文档示例与某个发布版本的真实 API 不一致，以该版本 sources JAR 和实际构建结果为准，并及时修正文档。
