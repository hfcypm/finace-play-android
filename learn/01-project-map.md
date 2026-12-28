# 01 · 项目全景与模块地图

## 学习目标

- 能口头画出本项目的 17 个 Gradle 模块及依赖方向，并解释每一层的职责边界。
- 理解「页面模块与 Web 业务模块 1:1 对应」这一组织方式的取舍。
- 知道新功能应该落在哪个模块、跨模块需求该走哪条路。

## 前置知识

- Gradle 多模块基本概念（`settings.gradle`、project dependency）。
- Android 四大组件与 Activity 生命周期（只要求会用，本章不展开）。

## 源码导读

| 路径 | 内容 |
|---|---|
| `settings.gradle` | 全部模块声明、仓库管理（第 02 章细读） |
| `build.gradle`（根） | `verifyArchitecture` 门禁任务 |
| `app/src/main/AndroidManifest.xml` | 23 个 Activity 注册、5 个详情页深链 |
| `core/common/.../RouteKeys.java` | 跨模块跳转的 Intent Extra 键契约 |

## 核心知识点

### 1. 三层结构：app / feature / core

```
app                    ← 壳：Application、启动页（MainActivity）、测试宿主模块
 └─ feature/*  ×9      ← 页面：dashboard / market / stock / indices / fund
 │                        derivatives / specials / news / meta
     core/*    ×7      ← 基座：common / model / network / data / datastore
                          designsystem / ui
```

- **app**：只放 `FinacePlayApplication`（组合根初始化、会话种子）、`MainActivity`（启动分发）、构建变体差异代码（如第 09 章的密钥实现）。它同时是 Robolectric 测试的宿主模块（第 11 章）。
- **feature**：一个业务域一个模块，与对应 Web 项目的路由目录 1:1 对应。每个模块只有一个或几个 Activity，外加可选的 ViewModel（目前 fund、stock 已迁移，见第 08 章）。
- **core**：被所有 feature 复用的基座，又细分为数据侧（common/model/network/data/datastore）与表现侧（designsystem/ui）。

### 2. core 内部也不是一团：七个模块各守一摊

| 模块 | 职责 | 关键类 |
|---|---|---|
| `core:common` | 无 Android 依赖的纯 Java 契约层：端点目录、缓存策略、错误模型、格式化、会话 | `EndpointCatalog`、`Endpoints`、`ApiError`、`Format`、`ApiSession`、`EventLogger` |
| `core:model` | 服务端 JSON 镜像的 POJO 与 Mapper（JSON→模型） | `StockModels/StockMappers`、`FundModels/FundMappers` 等按域成对出现 |
| `core:network` | 传输层：OkHttp 封装、信封编解码、查询编码、端点守卫、请求预算 | `FinanceApiClient`、`EnvelopeCodec`、`QueryCodec`、`EndpointGuard`、`RequestBudget` |
| `core:data` | repository 层 + 内存缓存 + 组合根 | `AppContainer`、`AppServices`、`LiveStore`、各域 `XxxRepository` |
| `core:datastore` | 持久化：SharedPreferences 封装（接口地址校验、RPM 持久化等） | `FinancePrefs` |
| `core:designsystem` | 纯资源模块（0 个 Java 文件）：颜色、主题、尺寸、drawable、文字样式 | `res/values/*`、`res/drawable/fp_bg_*.xml` |
| `core:ui` | 表现基建：基类 Activity、SectionView、DiffUtil 列表、自研图表、轮询、路由 | `FinanceActivity`、`RowAdapter`、`SectionView`、`PollingController` |

注意一个关键细节：**feature 模块的 Java 代码直接引用 core 类**，但 core 之间有严格单向依赖
（data → model/network → common，ui → designsystem/common，datastore → common）。
`core:common` 保持零 Android 依赖，所以它和 model 的大部分代码都能跑 JVM 单测——这是第 11 章测试策略的前提。

### 3. feature 之间为什么禁止互依

行情页（market）点股票跳个股详情（stock）是真实业务需求，它怎么跨模块？
答案是**意图契约 + 路由层**：

- 页面间跳转的键名统一定义在 `RouteKeys`（`EXTRA_CODE`、`EXTRA_TITLE`），两边都只依赖 core:common，
  不产生模块依赖。
- `core:ui` 的 `Router`/`RouterNavigator` 做导航抽象，Activity 通过 `FinanceNavigator` 接口发跳转，
  具体落点由 app 层装配。

```java
// feature 侧（示意）：只认契约，不认对方的类
Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("finaceplay://stock?code=" + code));
navigator.start(i);
```

这样新增一个详情页只需要：新模块 + 清单注册 + 一个深链 scheme，现有 feature 一行不改。

### 4. 代码规模感

全仓约 100 个 main Java 文件、1.9 万行，23 个 Activity、26 个布局文件。
规模不大，但层次完整——这正是它适合当学习样本的原因：五个真实场景里会遇到的
分层、缓存、限流、安全、测试问题在这里都有最小可读的实现。

## 设计取舍

- **为什么不用一个 app 模块写到底（简单包结构）？** 单模块写起来最快，但页面会互相 import、改名牵一发动全身。本项目用模块边界把「不许互相依赖」变成编译期约束，再用 `verifyArchitecture` 补上 Gradle 层面的直接边校验（见第 08 章）。
- **为什么一个业务域一个模块，而不是按技术分层（ui/data/domain 三大模块）？** 业务域切分让「一个需求」的文件集中在一个模块内，跨域协作走契约；按层切分则会让每个需求横穿三个模块。金融类项目多为「按标的域组织」，前者更顺手。代价是 core 必须足够强壮，否则每个 feature 都在重复造轮子——这正是 core 层存在的意义。
- **为什么 designsystem 是纯资源模块？** 换肤（第 03 章）只需要改资源、不动 Java；把资源隔离成模块后，任何 feature 误引某个页面专有 drawable 都会在边界上显形（资源模块没有反向引用）。

## 动手练习

1. 打开 `settings.gradle`，对照本文的三层结构把 17 个模块在纸上画一遍，并标出每个模块的 Java 文件数（`find <module>/src/main -name '*.java' | wc -l`）。
2. 在 `AndroidManifest.xml` 里数出 Activity 总数（23），再按模块分组，确认与本文一致。
3. 故意在某个 feature 的 build.gradle 里加一条对另一个 feature 的依赖，本地跑 `./gradlew verifyArchitecture`，观察报错信息——然后删掉。这就是第 08 章要细读的门禁。

## 自测问题

1. feature 之间不能互依，那么「行情列表点股票进详情」是怎么实现的？说出契约类名和路由类名。
2. `core:common` 为什么必须保持零 Android 依赖？如果它引用了 `android.util.Log`，直接受影响的是什么？
3. `core:designsystem` 有 0 个 Java 文件，它靠什么被其他模块使用？

## 下一章预告

模块地图只是「谁依赖谁」。真正让这张图运转起来的，是 Gradle 的仓库管理、版本目录、
约定插件与那条架构门禁任务——[02 Gradle 构建体系](02-gradle-build-system.md)。
