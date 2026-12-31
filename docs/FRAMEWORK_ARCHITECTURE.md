# Android Framework 总体架构说明

> 文档范围：本仓库从 Finance Android 产品工程向可复用 Android Framework 演进后的整体架构、模块边界、宿主接入、发布验证与治理原则。
> 当前基线：main 分支；基于已合并的 Framework 改造和已通过的 GitHub Actions 验证整理。
> 本文描述当前仓库结构与设计目标；可复用不等于所有 API 已稳定，也不代表已发布到 Maven Central 等公共仓库。

## 1. 建设目标

本项目不是把 Finance App 包装成一个巨型 SDK，而是逐步从产品工程中识别稳定、通用、可独立验证的能力，抽取为小颗粒、低耦合、可选接入的 Android Framework 模块。

目标宿主包括已有 Java 或 Kotlin 的 Android 应用。宿主可以继续使用自己的：

- Application、Activity / Fragment 和进程生命周期；
- UI 技术栈、主题、设计规范和页面组织方式；
- 网络库、鉴权、序列化、错误码和重试策略；
- 导航框架、依赖注入方案和业务数据模型；
- 缓存规则、线程策略、日志系统和时间来源。

Framework 提供可组合的基础能力与明确接口，不接管宿主应用的整体架构。

### 1.1 渐进式接入

宿主可以只接入需要的能力，例如只使用通用网络契约、只使用生命周期调度，或只使用 UI Kit 图表组件。不要求一次性引入全部模块，也不要求替换宿主现有技术栈。

“无缝平移”不代表零配置、零适配。不同项目的 minSdk、AGP / Gradle、AndroidX 版本、依赖冲突和产品约定不同，接入方仍需满足明确的兼容要求并完成必要集成。

## 2. 总体架构

\`\`\`text
┌────────────────────────────────────────────────────────────┐
│                    Host Android Application                │
│                                                            │
│  Host Application / Activity / Theme / Navigation          │
│  Host DI / Repositories / Business Models / Auth / Policy  │
│                                                            │
│  ┌──────────── Optional Framework Capabilities ──────────┐ │
│  │ core:config       Host configuration contracts        │ │
│  │ core:kernel       Result / error / logging primitives  │ │
│  │ core:store        Bounded cache / request coalescing   │ │
│  │ core:runtime      Lifecycle-aware scheduling           │ │
│  │ core:network-core HTTP transport contracts             │ │
│  │ core:network-okhttp Optional OkHttp adapter             │ │
│  │ core:uikit        Domain-neutral UI components          │ │
│  │ core:router-*     Optional NavCore routing modules      │ │
│  └────────────────────────────────────────────────────────┘ │
└────────────────────────────────────────────────────────────┘

       Independent source host       Published Maven consumer
       :sample:host                   sample/published-host
       project dependencies           Maven coordinates only
       boundary / integration test    publication / AAR test

┌──────────────────── Finance Product Layer ─────────────────┐
│ :app                                                      │
│ :feature:*                                                 │
│ :core:common / model / network / data / datastore          │
│ :core:designsystem / ui                                    │
└───────────────────────────────────────────────────────────┘
\`\`\`

上图表达依赖方向和职责分区，不表示每个宿主必须使用全部模块。Finance 产品层可以使用 Framework 基础能力，但 Framework 通用模块不能反向依赖 Finance 产品层。

## 3. 模块职责与接入分层

### 3.1 可复用基础模块

| 模块 | 技术形态 | 职责 | 是否必须接入 |
|---|---|---|---|
| core:config | Java 17 / JVM | 不可变宿主配置，Logger、TimeSource、debug 等 | 否 |
| core:kernel | Java 17 / JVM | 通用结果、错误、日志等基础契约 | 否 |
| core:store | Java 17 / JVM | 有界缓存、请求合并等基础能力 | 否 |
| core:runtime | Android Library | 生命周期感知调度，注入 Scheduler、时钟和策略 | 否 |
| core:network-core | Java 17 / JVM | 与后端无关的请求、响应、异步传输和取消契约 | 否 |
| core:network-okhttp | Java 17 / JVM adapter | 基于 OkHttp 的可选 NetworkTransport 实现 | 否 |
| core:uikit | Android Library | 通用列表行模型/适配器和基础图表 View | 否 |
| core:router-annotations | JVM | NavCore 路由注解与元数据 | 否 |
| core:router-compiler | JVM annotation processor | 路由代码生成 | 否 |
| core:router-api | Android Library | NavCore 运行时路由 API | 否 |

上述模块由 Gradle Maven Publish 配置生成本地 Maven 发布产物。当前 CI 验证发布集合共 10 个模块，默认坐标为：

- Group：io.github.hfcypm.finaceplay
- Version：0.1.0-SNAPSHOT

router 模块是可选路由方案，不应强制所有宿主迁移到 NavCore。路由相关第三方来源与 Apache 2.0 声明见 core/ROUTER.md 和 docs/THIRD_PARTY_NOTICES.md。

### 3.2 Finance 产品模块（不是通用 Framework API）

| 模块 | 当前职责 | 为什么仍属于产品层 |
|---|---|---|
| core:common | Finance endpoint、字段、格式化、市场日历、缓存策略等 | 包含 Finance API 与市场业务语义 |
| core:model | 各业务域响应模型和映射 | 绑定股票、基金、期货、新闻等业务 |
| core:network | FinanceApiClient、请求准入、预算、信封解析 | 绑定 Finance API 协议与端点 |
| core:data | Finance repositories、数据组合与 AppServices | 绑定 Finance 数据源和产品服务 |
| core:datastore | FinancePrefs | 存储产品主题、字号、自选等偏好 |
| core:designsystem | Finance 产品色彩、主题、Drawable | 属于产品视觉规范 |
| core:ui | FinanceActivity、产品导航、业务面板和旧图表 | 绑定 Finance 页面与导航 |
| feature:* | Dashboard、Market、Stock、Fund 等功能 | 直接承载产品功能 |

不能因为模块目录叫 core 就默认它是通用库。判断是否可抽取，应检查依赖、公开 API、数据模型和策略是否包含产品语义。

## 4. 关键模块设计

### 4.1 Host Configuration：core:config

Framework 不应偷偷读取某个产品的 Application、BuildConfig 或全局单例。宿主通过显式配置提供必要能力，例如：

\`\`\`java
FrameworkConfig config = FrameworkConfig.builder()
    .debug(BuildConfig.DEBUG)
    .logger(hostLogger)
    .timeSource(hostClock)
    .build();
\`\`\`

配置对象不可变，宿主负责创建并决定生命周期。默认配置应保持安全、轻量，例如 no-op logger 和系统时间源。

### 4.2 Runtime：core:runtime

PollingController 提供生命周期感知的任务调度：

- 宿主持有 LifecycleOwner，Framework 不创建或接管 Activity；
- 任务在生命周期停止时暂停，在恢复时按策略继续；
- LifecycleOwner 销毁时清理任务；
- Scheduler、时间源、间隔策略和格式化能力可由宿主注入；
- 任务句柄支持显式取消；
- 使用 fake scheduler / fake time source 编写确定性测试，不依赖真实等待。

已有旧 API 保留兼容入口，供原有 Finance 页面渐进迁移。新宿主优先使用显式注入和可取消句柄。

### 4.3 Network Contracts：core:network-core 与 core:network-okhttp

core:network-core 定义通用网络契约：

- NetworkRequest / NetworkResponse；
- NetworkTransport；
- 异步回调与 NetworkCall 取消句柄；
- RetryPolicy 等策略接口。

它不负责决定业务 API 的鉴权、序列化、重试执行、缓存、端点白名单或错误码含义。

core:network-okhttp 是可选实现，提供 OkHttp transport。宿主可以使用它，也可以自行实现 NetworkTransport 接口接入其他网络栈。

原有 core:network 仍是 Finance 专用客户端，不是通用 network-core 的替代名称，也不能被通用 Framework 模块依赖。

### 4.4 UI Kit：core:uikit

当前 UI Kit 提供：

- UiRow / UiRowAdapter；
- LineChartView；
- CandleChartView；
- SparklineView；
- DonutChartView。

边界约束：

- UI Kit 接收宿主准备好的展示文本、基础数值、颜色和回调；
- 不负责解析 Finance API 响应或持有 Finance Model；
- 不依赖 Finance Format、市场日历、产品导航、全局主题或产品资源；
- 宿主决定如何把自己的业务对象映射为 UI Kit 所需的展示数据。

原 core:ui 中的旧图表和列表组件继续服务现有页面。抽取 UI Kit 不等于一次性迁移所有 Finance 页面；后续应按页面逐步迁移，并通过行为/截图回归保证兼容。

### 4.5 Kernel / Store

core:kernel 承载平台无关的基础契约；core:store 依赖 kernel，提供有界缓存和请求合并能力。

并发与缓存策略必须明确边界：

- 缓存容量、TTL、Key 作用域由使用场景决定；
- 执行队列必须有界，过载应返回可识别结果；
- 不得在主线程执行网络或磁盘任务作为队列满时的隐式降级；
- 请求合并、失效、并发刷新和取消需要对应测试；
- 日志不能输出 API Key、凭据或敏感查询值。

### 4.6 Router：core:router-*

NavCore 是可选的路由能力集合。宿主可以选择使用，也可以保留已有 Navigation Component、自研路由或其他导航体系。

引入路由模块前应核对注解处理器配置、R8 / consumer rules、初始化时机、路由参数兼容和许可证要求。不要把路由库作为所有 Framework 模块的强制传递依赖。

## 5. 架构边界与依赖规则

核心原则是依赖由业务层指向基础能力，不能由基础能力反向依赖产品。

1. Framework 通用模块不得依赖 :app 或 :feature:*。
2. Framework 通用模块不得引用 Finance endpoint、Finance Model、FinanceApiClient、FinancePrefs 或市场交易策略。
3. 宿主拥有 Application、Manifest 入口、主题、导航和进程生命周期。
4. Auth、base URL、retry、cache TTL、序列化、错误映射、日志脱敏、线程与调度策略由宿主明确提供或配置。
5. Framework 不强制使用 Hilt/Dagger、特定 UI toolkit 或特定 HTTP 客户端。
6. 兼容迁移优先采用 adapter / facade，不在同一次改造中进行大规模包名重写。
7. 新模块必须有清晰公开 API、依赖说明、测试和独立宿主验证，才能被视为可复用能力。

根工程的 verifyArchitecture 任务会检查 Gradle ProjectDependency 边界。它是自动化防线，但不能替代对 Java/Kotlin import、反射、运行时服务定位和业务语义的人工审查。

## 6. 宿主接入方式

### 6.1 源码工程集成：:sample:host

:sample:host 是主 Gradle build 内的独立 Android Application 模块，用来证明一个不含 Finance 业务的宿主能够只依赖必要的基础模块。

它当前只依赖：

- :core:config
- :core:runtime
- :core:uikit

它不依赖 :app、:feature:*、Finance repositories、Finance endpoints 或 Finance models。

### 6.2 Maven 坐标集成：sample/published-host/

sample/published-host/ 是独立 Gradle build，不是主工程的 included project。它通过 Maven 坐标解析 Framework 发布产物，而不是通过 project(...) 依赖。

当前消费的坐标包括：

\`\`\`groovy
implementation "io.github.hfcypm.finaceplay:core-config:0.1.0-SNAPSHOT"
implementation "io.github.hfcypm.finaceplay:core-runtime:0.1.0-SNAPSHOT"
implementation "io.github.hfcypm.finaceplay:core-uikit:0.1.0-SNAPSHOT"
implementation "io.github.hfcypm.finaceplay:core-network-core:0.1.0-SNAPSHOT"
implementation "io.github.hfcypm.finaceplay:core-network-okhttp:0.1.0-SNAPSHOT"
\`\`\`

独立宿主需要自行声明自己的 Gradle 属性和 Android 构建要求，不能假定会继承主工程配置。当前验证样例包含：

- sample/published-host/gradle.properties：启用 AndroidX；
- Java 17 compile options；
- Core Library Desugaring；
- AGP 8 下需要时显式启用 BuildConfig；
- desugar_jdk_libs:2.1.4。

这些配置不是可以机械复制到所有宿主的固定模板。真实接入时，应根据 Framework AAR metadata、宿主 AGP/minSdk 和依赖版本检查兼容性。

### 6.3 CI 产出的 Finance APK 与 Sample Framework APK

CI 中看到的两个 APK 都是 Android Application 的安装包，但用途不同。**Sample Framework APK 不是 Framework 库本身，而是一个依赖 Framework 能力的示例宿主应用（Sample Host）。**

| 构建产物 | 对应工程 | 定位 | 用途 |
|---|---|---|---|
| Finance APK | 主工程 `:app` | 正式产品应用 | 验证 Finance 产品自身可以正常构建和运行 |
| Sample Framework APK | `:sample:host` | 独立示例宿主应用 | 验证不依赖 Finance 业务代码的 Android 宿主，能否使用 Framework 的基础模块并正常构建 |

Sample Framework APK 当前通过主 Gradle 工程中的 `:sample:host` 生成。这个宿主只按需依赖 `:core:config`、`:core:runtime` 和 `:core:uikit`，不依赖 `:app`、`:feature:*`、Finance repositories、Finance endpoints 或 Finance models。它的价值是把 Framework 放到一个不包含 Finance 业务的宿主环境中，检查模块边界和实际集成是否成立。

还要区分另一个验证工程：`sample/published-host/`。它是独立 Gradle build，通过 Maven 坐标消费已经发布到本地构建仓库的 AAR/JAR，而不是通过主工程的 `project(...)` 依赖。它验证的是发布产物能否被外部工程解析、编译和打包。它与主工程内的 `:sample:host` 是两种不同层次的集成验证。

因此，CI 产物的含义是：

- **APK**：可安装运行的宿主示例或 Finance 产品应用，不是 Framework 发布库；
- **AAR**：Android Framework Library 的实际发布产物；
- **JAR**：纯 JVM Framework 模块的实际发布产物；
- **Sources JAR**：对应模块的源码归档，便于消费方查看和调试。

可以把整体关系理解为：Framework 模块（AAR/JAR）提供可复用能力；Finance App 和 Sample Host 是两个不同的宿主消费者。Sample Host 不是最终产品，也不是一个必须被第三方安装的 SDK 外壳，它是用于持续验证 Framework 独立集成能力的工程样例。

**建议长期保留 Sample Host 和 Maven Consumer 验证。** 只证明 Finance App 能构建，并不能证明 Framework 真正脱离 Finance 业务后仍然可复用；独立宿主验证正是这项架构承诺的质量门禁。

## 7. Maven 发布策略

当前发布流程只写入本地/CI 构建目录：

- Group：io.github.hfcypm.finaceplay
- 默认 Version：0.1.0-SNAPSHOT
- Repository：build/framework-repository
- Android Library：Release AAR + Sources JAR；
- JVM Library：JAR + Sources JAR；
- POM 包含模块坐标和基础 SCM 元数据。

执行：

\`\`\`bash
./gradlew publishFrameworkToBuildRepository
\`\`\`

指定版本：

\`\`\`bash
./gradlew publishFrameworkToBuildRepository -PframeworkVersion=0.1.0-alpha01
\`\`\`

这不是 Maven Central 或其他远程 Maven 仓库发布。公共发布仍需完成：

1. 明确原创 Framework 代码的仓库级许可证；不能把 NavCore 的 Apache 2.0 许可证推断为整个项目许可证；
2. 稳定公开 API 并建立兼容性基线；
3. 至少一个独立于当前样例的真实 Consumer 进行集成验证；
4. 发布说明、版本策略、弃用和迁移规则；
5. 检查第三方依赖、POM 传递依赖、consumer rules 和发布凭据治理。

详细操作见 docs/FRAMEWORK_PUBLISHING.md。

## 8. CI 与质量门禁

当前 CI 不只编译主 App，而是覆盖 Framework 的发布与消费链路。

主要步骤：

1. 检查 Framework / Feature / App 的 Gradle 依赖边界；
2. 执行 publishFrameworkToBuildRepository；
3. 检查 10 个 Maven publication 的 POM、Sources JAR，以及对应 Android AAR / JVM JAR；
4. 使用独立 Gradle build，通过 Maven 坐标解析并执行 Consumer 的 assembleDebug 与 lintDebug；
5. 执行 JVM 单元测试；
6. 执行主 App、样例宿主和 UI Kit Android Lint；
7. 执行 Release Lint；
8. 执行主 App 与样例宿主 Debug APK 构建并上传产物。

本轮 CI 修复形成的关键工程经验：

- 独立 Gradle build 不会自动继承主工程的 gradle.properties；
- Android AAR metadata 可能要求 Consumer 启用 Core Library Desugaring；
- AGP 版本可能影响 BuildConfig 的默认生成行为，Consumer 需要时应显式开启；
- Snapshot 发布产物可能采用带时间戳的文件名，CI 应按坐标目录和通配模式定位，而不是假定固定文件名；
- 根工程 Application 与 :app 子项目是不同结构，执行 Gradle task 前必须先确认真实 project path；
- Lint 规则（例如 DiffUtil 内容比较）也属于发布质量门禁；
- 日志应打印错误上下文，而不只是单行匹配结果。

### 8.1 本地建议验证命令

\`\`\`bash
./gradlew verifyArchitecture
./gradlew :core:config:test :core:runtime:test
./gradlew :core:network-core:test :core:network-okhttp:test
./gradlew :sample:host:assembleDebug :sample:host:lintDebug
./gradlew publishFrameworkToBuildRepository
./gradlew -p sample/published-host assembleDebug lintDebug
./gradlew testDebugUnitTest :core:store:test :core:common:test :core:model:test
./gradlew :app:lintDebug :core:uikit:lintDebug
./gradlew :app:assembleDebug :sample:host:assembleDebug
\`\`\`

建议按 CI 相同顺序执行，特别是先发布到本地 Maven 仓库，再构建独立 Consumer。仅执行主工程 compile 或 sample source-host 构建，不能替代 Maven Consumer 验证。

## 9. 当前技术基线与兼容性

当前仓库构建基线包括：

- Java 17；
- Android Gradle Plugin 8.9.0；
- compileSdk / targetSdk 35；
- minSdk 26；
- AndroidX Lifecycle 2.8.7（runtime 相关）；
- AndroidX Annotation 1.9.1；
- OkHttp 4.12.0（可选网络适配器）。

具体版本以 Version Catalog、Convention Plugin 和各模块 Gradle 配置为准。当前 CI 固定验证 AGP 8.9.0、Gradle Wrapper 8.13、JDK 17、compileSdk/targetSdk 35、minSdk 26；Android emulator smoke matrix 覆盖 API 26 与 API 35。该矩阵是当前已配置的验证范围，不代表对其他 AGP、Gradle、JDK 或 OEM ROM 作兼容承诺。外部宿主接入前仍应核对 AAR metadata 与 AndroidX 依赖解析要求。

## 10. 后续演进路线

### P0：稳定契约与发布安全

- 已建立十个 Maven 模块的 committed API baseline，并在 CI 中执行二进制签名对比；
- 已补充公共 API 语义审查和十个模块级接入指南；Java nullability 的机器可读注解策略仍待单独收敛；
- 已增加 Maven POM 直接依赖审计，并新增解析后 compile/runtime 传递依赖图审计；
- 已为 NavCore 发布 AAR 保留 generated route roots / injector consumer rules，新增 minified Release instrumentation smoke；
- 原创 Framework 代码许可证仍需仓库所有者选择；未完成前禁止首次远程公开发布。

### P1：真实宿主接入与生命周期验证

- 十个公开模块各自提供 Maven 坐标、Java 最小示例、线程/生命周期/取消/错误语义和 R8 说明；
- 独立 Maven Consumer 覆盖 NavCore + OkHttp 组合、宿主自有 HttpURLConnection transport，以及单模块 config-only 接入；
- minified Maven Consumer instrumentation test 验证生成路由在 R8 后仍可发现，并驱动 Activity CREATED/RESUMED 生命周期转换；
- CI 计划在 Android emulator API 26 和 35 上执行；只有两个矩阵任务成功后才算验收通过；
- 宿主自有 NetworkTransport 的取消竞态仍由宿主适配器测试负责。

### P2：版本、供应链与发布治理

- 已定义 SemVer、release notes、弃用窗口和迁移说明模板；
- 已添加 Dependabot 周期更新、PR dependency review 和 Gradle dependency graph submission；
- 已添加 CycloneDX SBOM、Maven SHA-256 checksum 与受保护的手动远程发布工作流；
- 首次远程 Maven 发布仍需许可证决策和 FRAMEWORK_MAVEN_* 凭据；Maven Central 额外要求签名和平台元数据；
- 继续积累真实外部宿主升级证据、性能/内存/线程/包体积基线和物理设备/OEM 覆盖。

## 11. 完成定义（Definition of Done）

一个模块只有同时满足以下条件，才建议对外宣称为可复用 Framework 模块：

- 不依赖 Finance App、Feature、Finance endpoint 或业务模型；
- 公开 API 有 committed binary baseline，语义、nullability、线程、生命周期和错误契约有文档；
- 依赖版本、线程模型、生命周期和取消语义明确；
- 有单元测试和边界/异常测试；
- 能被独立 Android Host 通过 Maven 坐标消费；
- POM、AAR/JAR、Sources JAR 和 consumer rules 正确；
- 不要求宿主提供仓库内的产品密钥或私有环境；
- 有 SemVer 版本、变更日志、弃用窗口和迁移策略；
- 原创代码许可证和第三方声明清晰，SBOM/依赖风险可追溯。

## 12. 相关文档

- docs/ANDROID_CI_GUIDE.md：结合本仓库 GitHub Actions 的 Android CI 学习手册；


- docs/ANDROID_FRAMEWORK_BLUEPRINT.md：Framework 初始蓝图与设计原则；
- docs/FRAMEWORK_PUBLISHING.md：Maven 本地/远程发布和消费说明；
- docs/FRAMEWORK_RELEASE_POLICY.md：SemVer、发布门禁、SBOM 和依赖安全治理；
- docs/FRAMEWORK_PUBLIC_API_REVIEW.md：公开 API 契约审查；
- docs/ARCHITECTURE.md：当前 Finance App 产品架构；
- docs/ARCHITECTURE_REVIEW_AND_ROADMAP.md：架构审计与 P0–P2 改进计划；
- core/REUSE.md：模块复用层级与接入边界；
- core/ROUTER.md：NavCore 路由模块及许可证说明；
- sample/README.md：独立源码宿主和 Maven Consumer 样例。
