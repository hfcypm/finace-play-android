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
