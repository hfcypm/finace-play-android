# 02 · Gradle 构建体系

## 学习目标

- 看懂本项目的 `settings.gradle` 三段式结构，理解「镜像仓库为什么要按组过滤」。
- 理解版本目录（Version Catalog）与 build-logic 约定插件如何消除 17 个模块的重复配置。
- 知道根 `build.gradle` 的 `verifyArchitecture` 任务做了什么、为什么值得在别的项目抄走。

## 前置知识

- Gradle 基本概念：project、configuration、plugin、task。
- 读过任意一个单模块 `build.gradle` 的经验即可。

## 源码导读

| 路径 | 内容 |
|---|---|
| `settings.gradle` | `pluginManagement`、`dependencyResolutionManagement`、模块 include |
| `gradle/libs.versions.toml` | 全部版本与依赖坐标的单一事实源 |
| `build-logic/convention/` | 约定插件源码（`includeBuild`引入） |
| `build-logic/convention/src/main/java/com/finaceplay/android/buildlogic/` | 4 个插件 + 辅助类 |
| 根 `build.gradle` | `verifyArchitecture` 任务定义 |
| 各模块 `build.gradle` | 实际使用约定插件后的样子（普遍只有十几行） |

## 核心知识点

### 1. settings.gradle：仓库只准在顶层定义，镜像必须带组过滤

```groovy
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)  // 子模块私自加仓库直接报错
    repositories {
        maven { url = uri("https://maven.aliyun.com/repository/google")
                content { includeGroupByRegex("androidx.*") /* … */ } }  // 阿里云 google 镜像只接管 androidx/google 组
        google { content { /* …同上… */ } }
        mavenCentral()
    }
}
```

两个设计点：

- **`FAIL_ON_PROJECT_REPOS`**：任何子模块再写 `repositories {}` 都会构建失败。依赖来源单点可控，
  也杜绝了「某个模块偷偷引了不安全仓库」这类供应链问题。代价是仓库变更必须改 settings 一处——这正是我们要的。
- **镜像按组过滤（content filtering）**：阿里云镜像排第一（国内网络下载快），但 google 镜像只声明接管
  `com.android.*`、`com.google.*`、`androidx.*`；其它组走官方回退。为什么？镜像并非全组同步：
  若任其接管所有组，某个组在镜像上缺失/延迟时失败方式会很怪；按组声明让失败可预期、回退路径明确。
  `pluginManagement` 里还有一层 gradle-plugin 镜像同理。

> 经验点：仓库顺序=优先级。镜像放前面是为速度，但必须用 `content` 把它的职责圈住，
> 否则镜像故障会以莫名其妙的「找不到包」形式爆发，排查成本极高。

### 2. 版本目录：版本只有一处定义

`gradle/libs.versions.toml` 集中登记全部 `[versions]` 与 `[libraries]`，模块里写
`implementation(libs.okhttp)`、`testImplementation(libs.robolectric)`，不再手写版本号。

本项目吃过一次亏：曾出现「library 条目已登记、version 条目丢失」→ `version.ref` 悬空，
整个构建在配置期就报 `Invalid catalog definition`（所有任务都跑不了，连 verify 都过不了）。
教训有二：① 版本目录是一个整体，改动后先跑一次最轻的任务（如 `verifyArchitecture`）验证配置期无误；
② 并行编辑同一文件容易互相覆盖——这也是 CI 第一步单独放在架构校验前、失败要给出具体原因的原因（第 11 章）。

### 3. build-logic 约定插件：17 个模块共用一套配置

`settings.gradle` 用 `includeBuild("build-logic")` 把 `build-logic/convention` 作为独立构建引入，
再在各模块 `build.gradle` 里 `apply` 插件。插件清单：

| 插件类 | 作用 |
|---|---|
| `AndroidLibraryConventionPlugin` | 库模块默认配置（compileSdk、minSdk、Java 版本、desugar 等） |
| `AndroidApplicationConventionPlugin` | app 模块专用（签名、minify/shrink、BuildConfig 注入） |
| `AndroidFeatureConventionPlugin` | feature 模块=库 + 自动允许依赖 core 层（与第 08 章门禁呼应） |
| `AndroidLibraryViewBindingConventionPlugin` | 需要 ViewBinding 的模块 |
| `JvmLibraryConventionPlugin` | 纯 JVM 模块（如 core:common/model 的部分目标） |

配套辅助类：`JavaAndroid`（统一 Java/Android 兼容配置）、`ProjectExtensions`（依赖声明助手）、
`AndroidBuildConfig`（密钥/接口地址等 BuildConfig 字段的单一装配点，见第 09 章）。

效果：模块 `build.gradle` 只剩插件选择与本模块特有配置，升级 compileSdk/AGP 只改一处。

### 4. verifyArchitecture：把架构图变成可执行规则

根 `build.gradle` 注册了一个自定义任务，遍历所有 project 的依赖边，逐条对照规则：

```groovy
// 规则大意（原文见根 build.gradle）：
boolean allowed = origin == ':app' ? (coreEdges.containsKey(target) || target.startsWith(':feature:'))
                                   : coreEdges.getOrDefault(origin, false) && coreEdges.containsKey(target)
// feature → 仅 core；core 以内按分层单向；无自环；其余一律违规
```

违规时抛出带完整清单的 `GradleException: Forbidden project dependencies: - :feature:stock -> …`。
它被放在 CI 流水线的**第一步**（第 11 章）：架构违规 20 秒内就红，不必等测试跑完才发现方向错了——
失败越早，上下文越新鲜，改起来越便宜。

## 设计取舍

- **为什么不用 Detekt/自定义 lint 检查依赖关系？** Gradle 项目依赖图现成，任务里遍历 `project.dependencies` 即可，零额外插件、零配置成本。缺点是只能查「声明了的边」，查不了代码里绕开 Gradle 的 import（那靠模块编译期不可见性兜底，两道防线互补）。
- **为什么约定插件用 Java 写而非 Kotlin DSL？** build-logic 本身跑在构建期，Java 无额外依赖、启动更快；团队里能读 Kotlin DSL 的人多，但约定插件是少数人维护的「平台代码」，稳定性优先。（这也是可选项，关键在于全仓统一。）
- **镜像回退的代价**：本地无网络时镜像优先能救急；但镜像同步延迟可能导致「新版本在官方有、镜像没有」——按组过滤 + 官方回退让这类问题不会变成硬失败。

## 动手练习

1. 把任一 feature 的 `build.gradle` 打开，数它实际写了几行配置；再打开它 apply 的约定插件，指出 compileSdk 具体在哪定义。
2. 在版本目录临时删掉某个 `[versions]` 条目，运行 `./gradlew help`（或 `verifyArchitecture`），观察「配置期失败」的报错形态，再恢复。
3. 给 `settings.gradle` 的某个镜像去掉 `content` 过滤，评价它对回退路径的影响（写在你的笔记里即可）。

## 自测问题

1. `FAIL_ON_PROJECT_REPOS` 失败时报错长什么样？它防的是哪类问题？
2. 版本目录里 `version.ref = "robolectric"` 悬空时，构建在哪一阶段失败？为什么连单元测试都跑不起来？
3. 约定插件有哪些？各管哪些模块？「核心库共用配置改一处」具体改哪个文件？

## 下一章预告

构建过关之后，项目是靠一整套资源（颜色/主题/drawable）来「长得像 Web」的——
[03 资源与主题系统](03-resources-and-theme.md) 讲换肤流程与「结构冻结」纪律。
