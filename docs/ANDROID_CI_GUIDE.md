# Android CI 实战学习手册：从零理解 GitHub Actions

> 学习项目：Finance Android Framework  
> 对应配置：.github/workflows/ci.yml  
> 基线：以 main 分支当前配置为准  
> 目标：看懂 CI、理解每一步的目的、定位常见失败，并能审查 AI 对 CI 的修改。

---

## 1. CI 是什么？

CI 是 Continuous Integration（持续集成）。它把代码检查、测试和构建放到固定的自动化环境中执行。

传统流程通常是开发者在本机编译、测试，再提交代码。但每个人的 JDK、Android SDK、Gradle 缓存和本地配置可能不同。本地成功不代表其他环境也能成功。

~~~text
开发者 push / 创建 Pull Request
             |
             v
       GitHub 触发 Workflow
             |
             v
       准备 Linux / JDK / Gradle
             |
             v
       架构检查、发布验证
             |
             v
       独立 Consumer 集成构建
             |
             v
       单元测试、Android Lint
             |
             v
       APK 构建、上传 Artifacts
             |
             v
         success / failure
~~~

CI 的核心价值不是让 GitHub 显示绿色，而是让每次变更都经过可重复、可追踪的质量检查。

### CI 与 CD 的区别

| 类型 | 主要目标 | 本项目例子 |
|---|---|---|
| CI | 自动验证代码质量 | 架构检查、测试、Lint、APK 构建 |
| CD | 自动交付或部署 | 发布正式 Maven 版本、部署应用 |

当前项目的 Maven 步骤是发布到 CI/构建目录并验证产物，不等于发布到 Maven Central，也不代表已经建立完整 CD 流程。

## 2. GitHub Actions 的基本结构

GitHub Actions 是 GitHub 提供的自动化执行平台。Workflow 可以在 GitHub 提供的临时云端运行环境中执行命令。

本项目配置文件位于：

~~~text
.github/
  workflows/
    ci.yml
~~~

### Workflow、Job、Step

- **Workflow**：一整条自动化工作流。
- **Job**：工作流中的一个任务，运行在指定 Runner 上。
- **Step**：Job 中按顺序执行的步骤。

本项目当前的 Android CI Workflow 包含一个主要 Job：build-and-test。它依次执行架构检查、Maven 发布与依赖图验证、PR/API baseline 检查、三个独立 Maven Consumer、JVM 测试、Lint、Release 检查和 APK 构建。GitHub Hosted Runner 不承担 Android Emulator 启动任务；真实设备验收在 Mac 本地执行。

~~~text
Workflow: Android CI
  └── Job: build-and-test
       ├── Checkout repository
       ├── Set up JDK 17
       ├── Setup Gradle cache
       ├── Verify architecture boundaries
       ├── Verify framework Maven publications
       ├── Verify resolved Framework dependency graphs
       ├── Verify PR API compatibility / committed API baseline
       ├── Build published / minimal / one-module Maven consumers
       ├── Run JVM unit tests
       ├── Run Android Lint
       ├── Assemble Release / Release Lint
       ├── Assemble Debug APKs
       └── Upload APK artifacts
~~~

### 常见 YAML 字段

| 字段 | 含义 |
|---|---|
| name | Workflow、Job 或 Step 的显示名称 |
| on | 触发条件 |
| jobs | 定义任务集合 |
| runs-on | Job 使用的 Runner 环境 |
| steps | Job 中的步骤 |
| uses | 调用已有 Action |
| run | 执行 Shell 命令 |
| with | 向 Action 传入参数 |
| env | 设置环境变量 |
| if | 控制步骤执行条件 |

YAML 使用缩进表达层级。缩进错误可能导致配置无法解析，编辑时应保持一致的空格缩进。

### uses 与 run

~~~yaml
- name: Checkout repository
  uses: actions/checkout@v7

- name: Run unit tests
  run: ./gradlew testDebugUnitTest
~~~

uses 是调用已有 Action；run 是直接执行命令。可以把 Action 理解为别人封装好的自动化步骤。

## 3. CI 什么时候触发？

当前配置中的触发条件：

~~~yaml
on:
  push:
    branches: [ main, "arena/**" ]
  pull_request:
    branches: [ main, "framework/**" ]
~~~

- push：向匹配的分支推送提交时触发。
- pull_request：针对匹配的目标分支创建或更新 PR 时触发。

注意：pull_request.branches 匹配的是 PR 的**目标分支**，不是来源分支。分支过滤规则应以仓库当前 YAML 为准。

## 4. Runner、JDK 和 Gradle 环境

当前配置使用 ubuntu-latest，表示 Job 在 GitHub 提供的 Ubuntu Runner 上执行。可以把它理解成一台临时 Linux 构建机。

### 固定 JDK

~~~yaml
- name: Set up JDK 17
  uses: actions/setup-java@v6
  with:
    distribution: temurin
    java-version: 17
~~~

Android Gradle Plugin 和 Gradle 都依赖 Java 运行环境。固定 JDK 版本可以减少本地与 CI 的环境差异。

### Gradle 缓存

~~~yaml
- name: Setup Gradle cache
  uses: gradle/actions/setup-gradle@v6
~~~

缓存可以减少重复下载 Gradle 依赖、提高后续构建速度，但缓存不是正确性的保证。依赖变化、缓存失效时仍可能重新下载。

## 5. 逐步理解 Finance 项目的 CI

这一章是本手册重点。CI 不只是执行一次 assembleDebug，还要证明抽取出来的 Framework 具有独立性和可消费性。

### 5.1 Checkout：拉取代码

~~~yaml
- name: Checkout repository
  uses: actions/checkout@v7
~~~

把触发本次 CI 的仓库代码检出到 Runner 工作目录。没有代码，后续 Gradle 命令就没有项目可以构建。

### 5.2 架构边界检查

~~~bash
./gradlew verifyArchitecture
~~~

它检查模块依赖是否符合项目约定。例如，通用 Framework 模块不应该反向依赖 :app、:feature:*、FinanceApiClient、FinancePrefs、Finance Models 或 Finance 业务端点。

编译检查回答“代码能不能编译”；架构检查回答“模块依赖是否符合设计”。

架构任务主要检查已编码的规则，不能替代人工审查所有 import、反射、运行时服务定位和业务语义。

### 5.3 Maven 发布验证

~~~bash
./gradlew publishFrameworkToBuildRepository
~~~

本项目把可复用模块发布到本地构建仓库 build/framework-repository，默认坐标：

- Group：io.github.hfcypm.finaceplay
- Version：0.1.0-SNAPSHOT

CI 检查 10 个 Framework publication 的 POM、Sources JAR，以及对应 Android AAR / JVM JAR 是否生成。

| 产物 | 含义 |
|---|---|
| AAR | Android Library 发布包，包含 Android 资源、Manifest、字节码等 |
| JAR | JVM/Java 库归档 |
| Sources JAR | 对应模块的源码归档 |
| POM | Maven 元数据，描述坐标和依赖等信息 |
| APK | 可安装的 Android 应用，不是 Framework Library |

SNAPSHOT 发布文件可能带时间戳，不能假定文件名永远是固定的 core-config-0.1.0-SNAPSHOT.jar。本项目通过 Maven 坐标目录和文件模式查找实际产物。

### 5.4 独立 Maven Consumer

~~~bash
./gradlew -p sample/published-host assembleDebug assembleRelease lintDebug lintRelease verifyPublishedFrameworkDependencyGraph
~~~

这里的 -p 指定 Gradle 工程目录。命令进入 sample/published-host 这个独立 Gradle build 执行任务。

必须区分两个 Sample：

| 工程 | 依赖方式 | 验证目标 |
|---|---|---|
| :sample:host | 主工程中的 project(...) 依赖 | 验证通用模块可被主构建中的独立宿主使用 |
| sample/published-host/ | Maven 坐标 | 验证发布后的 AAR/JAR 能被独立工程解析和消费 |

独立 Consumer 不会自动继承主工程的 gradle.properties。它必须拥有自己的 AndroidX、Java、Desugaring 等构建配置。具体要求应根据 AAR metadata、AGP、minSdk 和依赖版本判断，不能盲目复制配置。

这一步是 Framework 架构的关键验收：模块在原仓库能编译，不代表发布后一定能被外部工程使用。

### 5.5 解析后的依赖图与 API Baseline

CI 不只检查源码能否编译，还要检查发布出去的依赖契约：

- `verifyFrameworkResolvedDependencies`：检查十个 Framework Maven 模块在实际解析后的 compile/runtime 依赖图，防止 POM 声明与真实依赖不一致。
- 三个独立 Consumer 分别验证完整能力组合、最小能力组合和只接入 `core-config` 的单模块组合。
- PR 会把当前分支发布产物与 PR base 的公开 API 对比；所有分支还会检查 `api-baseline/*.api` 已提交基线。
- CI 上传解析依赖报告和 API baseline snapshot，便于审查，不应把上传成功误认为设备运行成功。

#### Gradle 9 的依赖图审计边界

Gradle 9 对跨项目解析依赖配置施加了更严格的状态锁要求。不能在根项目的 Task Action 中直接遍历其他子项目的 `compileClasspath` / `runtimeClasspath` 并读取 `resolutionResult`；这种做法会在并行构建时触发：

```text
Resolution of the configuration ':core:config:compileClasspath'
was attempted without an exclusive lock.
```

当前实现采用两层任务：

1. 每个 Framework 子模块执行自己的 `verifyFrameworkResolvedDependenciesForModule`，只解析本模块的配置，并输出模块级 TSV 报告。
2. 根项目的 `verifyFrameworkResolvedDependencies` 只依赖这些子任务并汇总报告，不再跨项目解析配置。

这样保留了十个模块的 compile/runtime 依赖图审计，也保留 Gradle 并行执行能力。不要把 `org.gradle.parallel=false` 当成永久修复，也不要删除依赖图质量门禁。

### 5.6 Android 真机验收不在 GitHub Hosted CI 执行

当前 GitHub Hosted Runner 不作为 Android Emulator 的运行环境。此前 Emulator Job 曾因启动超时而失败，因此已从主 CI 和正式发布 Workflow 移除；不会通过增加等待或重试来掩盖 Runner 能力限制。

主 CI 仍执行发布 AAR/JAR、R8 minified Release Consumer 构建、JVM tests、Lint、API baseline 和依赖图检查。设备运行时验证由开发者在 Mac 上连接真实 Android 设备执行：

```bash
./gradlew publishFrameworkToBuildRepository
./gradlew -p sample/published-host connectedReleaseAndroidTest --stacktrace
```

正式 Framework Release workflow 要求提交一个 HTTPS 真机验收记录链接。这个输入只证明发布操作人提供了证据地址；Workflow 不会自动读取或认证证据内容，发布负责人仍必须审阅设备、系统版本、commit、测试结果。详细步骤见 [ANDROID_DEVICE_ACCEPTANCE.md](ANDROID_DEVICE_ACCEPTANCE.md)。


### 5.5 单元测试

~~~bash
./gradlew testDebugUnitTest \
  :core:config:test \
  :core:runtime:test \
  :core:network-core:test \
  :core:network-okhttp:test \
  --continue --stacktrace
~~~

单元测试验证具体逻辑是否符合预期，例如缓存读写、请求合并、调度取消和结果映射。

- 编译成功不代表逻辑正确。
- 测试通过只说明已执行的测试用例通过。
- 没有覆盖的功能仍可能存在缺陷。

--continue 允许 Gradle 在部分任务失败后继续执行其他可执行任务，方便一次 CI 收集更多失败信息；它不会把失败变成成功。

### 5.6 Android Lint

~~~bash
./gradlew :app:lintDebug \
  :sample:host:lintDebug \
  :core:uikit:lintDebug
~~~

Lint 是 Android 静态检查工具，可以发现潜在代码问题、资源问题、API 使用问题、兼容性和部分性能风险。

项目之前出现过 DiffUtilEquals 检查问题。对象内容比较应使用适当的值比较方式，例如：

~~~java
Objects.equals(a.tone, b.tone)
~~~

不要为了让 CI 变绿就随意关闭 Lint；应先理解告警，再修复代码或在有充分理由时做范围明确的抑制。

### 5.7 Release 检查与签名 Secrets

CI 从 GitHub Secrets 读取 Release 签名相关值，例如：

- FINANCE_RELEASE_KEYSTORE_BASE64
- FINANCE_RELEASE_STORE_PASSWORD
- FINANCE_RELEASE_KEY_ALIAS
- FINANCE_RELEASE_KEY_PASSWORD

如果这些值全部配置，CI 会执行 Release Lint 和 Release APK 打包；如果没有完整配置，则执行 Release Lint 并跳过签名 APK 打包。

签名文件和密码不能提交到仓库。Secrets 由 GitHub 在运行时注入，工作流不应把秘密值打印到日志中。

### 5.8 Debug APK 构建

~~~bash
./gradlew :app:assembleDebug :sample:host:assembleDebug
~~~

会构建 Finance App 和主工程中的 Sample Host。

| APK | 工程 | 用途 |
|---|---|---|
| Finance APK | :app | 验证正式产品应用可构建 |
| Sample Framework APK | :sample:host | 验证不依赖 Finance 业务的示例宿主可使用 Framework |

**Sample Framework APK 不是 Framework SDK 本身。** 它是一个依赖 Framework 能力的 Android 示例宿主。真正的库发布产物是 AAR/JAR。

### 5.9 上传 Artifacts

~~~yaml
- name: Upload Debug APK artifacts
  uses: actions/upload-artifact@v7
  with:
    name: android-debug-apks
    path: |
      app/build/outputs/apk/debug/app-debug.apk
      sample/host/build/outputs/apk/debug/host-debug.apk
    if-no-files-found: error
~~~

Artifact 是本次 Workflow 运行所保存的构建文件。上传后可以在 GitHub Actions 运行记录中下载。

if-no-files-found: error 表示预期文件缺失时让步骤失败，避免 CI 显示成功却没有生成应有 APK。

## 7. Shell：读懂 CI 中的命令

CI 的 run 通常通过 Shell 执行。我们的配置使用了若干 Bash 机制。

### 管道与 tee

~~~bash
./gradlew test 2>&1 | tee gradle-test.log
~~~

- |：把前一个命令的输出传给后一个命令。
- 2>&1：把标准错误合并到标准输出。
- tee：同时把内容输出到控制台并写入日志文件。

### pipefail

~~~bash
set -o pipefail
~~~

如果管道前面的 Gradle 失败，但后面的 tee 成功，单看管道最后一个命令可能误判。启用 pipefail 后，管道中命令失败会让整个管道报告失败。

### 常见严格模式

~~~bash
set -euo pipefail
~~~

- -e：未被特殊处理的命令失败时退出；
- -u：引用未定义变量时退出；
- -o pipefail：管道中任意命令失败时，管道整体失败。

### grep 与错误注解

项目会把完整日志保存下来，再通过 grep 筛选错误上下文，并输出 GitHub Actions 注解，例如：

~~~bash
echo "::error title=Gradle Test Failure::测试失败"
~~~

不要只截取一条错误行。Gradle 根因经常出现在 What went wrong、Caused by 附近，排查时应查看上下文和完整任务日志。

## 8. CI 失败时如何排查？

进入仓库 **Actions → Android CI → 对应运行记录**：

1. 确认失败的是哪个 Workflow / Job。
2. 找到第一个失败的 Step。
3. 展开日志，定位 FAILURE: Build failed、What went wrong、Caused by。
4. 查看错误前后的上下文，不要只看日志最后一行。
5. 判断属于代码、依赖、JDK/SDK、Gradle 配置、Lint、测试还是发布产物问题。
6. 修改最小必要范围。
7. 重新运行 CI，检查实际结果。

常见错误速查：

| 错误表现 | 常见排查方向 |
|---|---|
| Could not resolve | 仓库地址、网络、依赖坐标、版本 |
| Compilation failed | 编译错误、源码或生成代码 |
| Unresolved reference / symbol | 依赖缺失、包名或 API 不匹配 |
| SDK location not found | Android SDK 环境 |
| Manifest merger failed | Manifest 合并冲突 |
| Lint failed | 静态检查报告 |
| No matching variant | Gradle 变体属性不匹配 |
| Missing Maven artifact | 发布任务、坐标目录、文件匹配 |
| Test failed | 断言失败、测试环境或逻辑缺陷 |

### 本项目曾遇到的典型问题与经验

1. **Maven 发布任务找不到**：要验证 Gradle 任务是否实际注册，不能只确认脚本文件存在。
2. **SNAPSHOT 文件名带时间戳**：按目录和模式查找，不要硬编码固定文件名。
3. **独立 Consumer 缺少 AndroidX 配置**：独立 build 不会继承主工程的 Gradle 属性。
4. **AAR 要求 Core Library Desugaring**：根据 AAR metadata 和宿主工具链配置。2026-12-31 的 main CI 曾因 Framework AAR 要求 `desugar_jdk_libs >= 2.1.5`，而独立 `sample/published-host` 仍使用 2.1.4，导致 `:checkDebugAarMetadata` 失败；修复是让 Consumer 的 desugaring 版本满足已发布 AAR 的最低要求，而不是关闭 AAR metadata 检查。
5. **依赖版本超过当前 Android 工具链能力**：PR #64 首轮 CI 发现 `androidx.core:core(-ktx):1.20.0` 和 `okhttp-android:5.5.1` 要求 AGP 9.1.0 / compileSdk 37，而当前独立宿主是 AGP 8.9.0 / compileSdk 35。修复应先回退到与现有工具链兼容的 AndroidX Core 1.15.0 和 OkHttp 4.12.0，并在 Dependabot 中暂时阻止自动重新引入这些不兼容版本；未来升级时单独验证 AGP、Gradle Wrapper、compileSdk 和 Consumer。不要通过关闭 AAR metadata 检查绕过问题。
5. **AGP 8 下 BuildConfig 可能未生成**：模块确实需要时，明确开启 buildFeatures { buildConfig = true }。
6. **Lint 失败**：修复实际代码问题，不要通过关闭检查掩盖问题。
7. **Gradle task path 不匹配**：先确认工程结构和真实 project path。独立根工程应用不一定存在 :app 子项目。
8. **日志上下文不足**：筛选错误时保留前后文，必要时查看完整 Job 日志。

## 9. 如何审查 AI 写的 CI？

AI 可以帮助编写 YAML 和 Shell，但不能代替你判断 CI 是否正确。推荐流程：

~~~text
先读取 main 最新配置
        |
        v
解释当前 Workflow / Job / Step
        |
        v
明确本次修改目标和质量要求
        |
        v
修改最小必要范围
        |
        v
检查 YAML 与 Shell 语法
        |
        v
提交并运行 GitHub Actions
        |
        v
检查真实日志与最终结论
        |
        v
确认覆盖范围没有被削弱
~~~

审查 AI 修改时重点问：

- 有没有通过删除测试、关闭 Lint 或跳过任务来“修复”失败？
- 有没有降低架构边界检查？
- 有没有误删独立 Maven Consumer 验证？
- 有没有把失败命令的错误码吞掉？
- 有没有把密钥写入仓库或打印到日志？
- 有没有改变触发分支或 PR 目标分支规则？
- 有没有只做静态分析，却声称实际 CI 已通过？
- 是否检查了最新 main，避免覆盖其他提交者的修复？

### 可复用提示词

~~~text
请检查当前 Android CI。

1. 先读取 main 最新的 .github/workflows/ci.yml。
2. 解释当前 Workflow、Job、Step 和触发条件。
3. 根据 GitHub Actions 实际日志定位失败根因，不要猜测。
4. 不允许通过关闭测试、关闭 Lint、跳过架构检查或删除独立 Consumer 验证来制造绿色 CI。
5. 不要回退其他提交者已经完成的修复。
6. 只修改解决问题所必需的范围。
7. 说明每一处修改的原因和影响。
8. 提交后检查 GitHub Actions 的实际运行结果和日志。
9. 区分静态检查、实际执行和 CI 已通过三种状态。
10. 只有看到对应运行记录 conclusion=success，才能报告该次 CI 通过。
~~~

## 10. 动手练习

先观察，不急着改配置。打开 .github/workflows/ci.yml，完成下面问题：

### 练习一：基础结构

1. Workflow 名称是什么？
2. 哪些 push 分支会触发？
3. PR 的目标分支匹配规则是什么？
4. Runner 使用什么操作系统？
5. 使用哪个 JDK 版本？

### 练习二：Framework 发布

1. publishFrameworkToBuildRepository 做什么？
2. AAR 与 JAR 有什么区别？
3. POM 的作用是什么？
4. 为什么 SNAPSHOT 文件不能假定为固定文件名？

### 练习三：独立宿主

1. -p sample/published-host 表示什么？
2. :sample:host 与 sample/published-host 的依赖方式有什么区别？
3. 为什么 Maven Consumer 能提供比源码 project 依赖更强的发布验证？

### 练习四：构建产物

1. Artifact 是什么？
2. Finance APK 和 Sample Framework APK 分别验证什么？
3. Framework 真正的发布产物是什么？

## 11. 建议学习路线

| 阶段 | 内容 | 达成目标 |
|---|---|---|
| 1 | Workflow、Job、Step、触发条件 | 看懂 CI 结构 |
| 2 | YAML、Shell、Gradle 命令 | 看懂每一步执行内容 |
| 3 | 单元测试、Lint、Maven、Artifacts | 能分析常见失败 |
| 4 | 缓存、矩阵构建、发布策略、质量门禁 | 能设计和审查 CI |

不需要一开始就成为 DevOps 工程师。作为 Android 架构开发者，首先要能读懂 CI、识别不合理的修改、定位常见失败，并保证 Framework 的独立消费链路得到持续验证。

## 附录 A：项目常用命令

~~~bash
# 查看 Gradle 任务
./gradlew tasks

# 架构边界
./gradlew verifyArchitecture

# 发布 Framework 到本地构建仓库
./gradlew publishFrameworkToBuildRepository

# 主工程中的 Sample Host
./gradlew :sample:host:assembleDebug :sample:host:lintDebug

# 独立 Maven Consumer（先完成本地发布）
./gradlew -p sample/published-host assembleDebug lintDebug

# 单元测试
./gradlew testDebugUnitTest
./gradlew :core:config:test :core:runtime:test
./gradlew :core:network-core:test :core:network-okhttp:test

# Lint
./gradlew :app:lintDebug :core:uikit:lintDebug

# Debug APK
./gradlew :app:assembleDebug :sample:host:assembleDebug
~~~

## 附录 B：学习时需要记住的原则

**CI 的绿色状态只代表当前 Workflow 中实际执行的检查通过。** 它不代表所有功能没有 Bug，也不代表没有执行的任务已经验证。

对 Finance Framework 来说，重要的不只是 Finance App 能构建，还要验证：

- 通用模块没有越过架构边界；
- Maven AAR/JAR 和 POM 正确生成；
- 独立宿主能通过 Maven 坐标消费发布产物；
- 测试、Lint 和 APK 构建通过；
- 真机验收需要独立记录，不能把未执行的 Emulator / instrumentation 检查算作 CI 通过；
- 密钥与发布权限得到妥善管理。

这才是这套 CI 的核心价值。
