# Finace Play Android 架构文档

本文档记录本项目的模块边界、运行时数据流、关键设计决策与最近几轮架构迭代。
**约定：行为/结构变更的 PR 必须同步更新本文档对应章节**（尤其是模块依赖、缓存策略、
状态发布模式与密钥处理方式）。本轮代码审计与 P0–P2 改进记录见
[ARCHITECTURE_REVIEW_AND_ROADMAP.md](ARCHITECTURE_REVIEW_AND_ROADMAP.md)。

---

## 1. 设计原则

1. **Web 1:1 行为契约**：本应用是 Web 终端 `fiance-play` 的原生移植。接口路径、响应信封、
   缓存档位、轮询节流、错误文案、偏好键名（`terminal_theme` 等）均与 Web 对齐，前后端行为差异
   必须是有意识的记录在案的决定，而不是移植漂移。
2. **真实数据优先**：缺失值显示 `--`，绝不显示 0 或伪造数据；受限接口（`code 2004` 等）
   显示真实错误状态（`LiveGate`），不以演示数据冒充行情。涨跌色遵循红涨绿跌。
3. **密钥只在内存**：API Key 与 Web 的 sessionStorage 语义一致——只存在于进程内存会话中，
   不落盘、不进 Git（见 §11 安全模型）。
4. **行为保持的重构**：架构迭代（拆分、抽 ViewModel）以“逻辑逐字搬移 + 测试锁定”为准绳，
   每票单独 CI 验证后再进入下一票，避免大爆炸式重写。
5. **无框架优先**：纯 Java 17 + XML/ViewBinding，不引入 Kotlin/Hilt/Room/Glide 等重型栈；
   迁移到 Kotlin/Compose 是规划中的绞杀式演进（见 §17），不是当前前提。

## 2. 系统总览

```mermaid
flowchart TD
    subgraph APP["app（组合根）"]
        A1["FinacePlayApplication<br/>主题/会话播种/AppServices 初始化"]
        A2["MainActivity<br/>主页栅格/时钟/跑马灯"]
    end
    subgraph FEAT["feature/*（9 个业务模块）"]
        F1["dashboard / market / stock"]
        F2["indices / fund / derivatives"]
        F3["specials / news / meta"]
    end
    subgraph COREUI["core:ui"]
        U1["FinanceActivity（工具栏/系统栏 inset/字号）<br/>PollingController（生命周期轮询）"]
        U2["SectionView / RowAdapter / 图表<br/>Router + FinanceNavigator"]
    end
    subgraph COREDATA["core:data + core:datastore"]
        D1["AppContainer 组合根<br/>+ AppServices 门面"]
        D2["9 个领域仓库 + StockBoardClient<br/>LiveStore 缓存分发"]
        D3["FinancePrefs（SharedPreferences）"]
    end
    subgraph CORENET["core:network → core:common/model"]
        N1["FinanceApiClient（编排）<br/>EndpointGuard / EnvelopeCodec<br/>QueryCodec / RequestBudget / Transport"]
        N2["EndpointCatalog（130 端点+缓存档位）<br/>ApiSession / ApiError / CachePolicy"]
        N3["领域模型与归一化 Mapper"]
    end
    UP["上游行情 API<br/>fuyao.aicubes.cn（默认）"]
    A2 --> F1 & F2 & F3
    F1 & F2 & F3 --> U1 & U2 --> D1
    D2 --> N1
    D1 --> D2 & D3
    N1 --> N2 & N3
    N1 --> UP
```

技术栈（见 `gradle/libs.versions.toml`）：Gradle 8.13、AGP 8.9.0、JDK 17、
compile/target SDK 35、minSdk 26；AppCompat 1.7.x、Material 1.12.0、Gson 2.11.0、
OkHttp 4.12.0、AndroidX Lifecycle 2.8.7。代码量约 1.5 万行 Java。

## 3. 模块地图与依赖规则

| 模块 | 类型 | 职责 | 关键类 |
|---|---|---|---|
| `:app` | android.application | Application、启动页、Manifest（21 个 Activity 集中注册） | `FinacePlayApplication`、`MainActivity` |
| `:core:common` | jvm.library | 端点目录、格式化、错误模型、缓存/轮询策略、日历、内存会话、内嵌密钥解密 | `EndpointCatalog`、`ApiSession`、`ApiError`、`CachePolicy`、`Format`、`EmbeddedKey` |
| `:core:model` | jvm.library | 各域响应归一化器与模型（纯 JVM） | `*Mappers`、`MarketModels` 等 |
| `:core:network` | jvm.library | HTTP 编排与契约校验（准入/信封/预算/重试） | `FinanceApiClient` + 四个拆分类（§6） |
| `:core:datastore` | android.library | 偏好持久化 | `FinancePrefs` |
| `:core:data` | jvm.library | 领域仓库、`LiveStore`、全市场分页、公告 PDF、组合根/门面 | `BaseRepository`、9 个 `*Repository`、`AppContainer`、`AppServices`（门面） |
| `:core:designsystem` | android.library | 颜色/字号/间距令牌、主题、全部 drawable | `values*/colors.xml`、`fps_*` 资源 |
| `:core:ui` | android.library | 页面基类、区块面板、行适配器、四种图表、字符串类名路由 | `FinanceActivity`、`PollingController`、`SectionView`、`Ui`、`Router` |
| `:feature:dashboard` | android.library | 工作台 | `DashboardActivity` |
| `:feature:market` | android.library | 行情中心、自选股 | `MarketActivity`、`WatchlistActivity` |
| `:feature:stock` | android.library | 个股详情（7 标签页） | `StockDetailActivity` |
| `:feature:indices` | android.library | 指数与板块、指数详情 | `IndicesActivity`、`IndexDetailActivity` |
| `:feature:fund` | android.library | 基金列表与详情（10 标签页） | `FundActivity`/`FundViewModel`、`FundDetailActivity`/`FundDetailViewModel` |
| `:feature:derivatives` | android.library | 期货/期权与详情 | `FuturesActivity`、`OptionsActivity` 等 |
| `:feature:specials` | android.library | 特色数据（涨停池、龙虎榜、热股、异动、竞价、筹码形态等） | `SpecialsActivity` |
| `:feature:news` | android.library | 快讯/专题/公告/文章 | `NewsActivity`、`ArticleActivity`、`NoticeActivity` |
| `:feature:meta` | android.library | 搜索、新股、数据导出、API 浏览器、设置 | `SearchActivity`、`IpoActivity`、`DumpActivity`、`ApiBrowserActivity`、`SettingsActivity` |

**依赖规则由根 `build.gradle` 的 `verifyArchitecture` 任务强制**（CI 首步执行）：

- `:app` 可依赖全部 core 与 feature；
- feature 只能依赖 `core:common/model/data/datastore/designsystem/ui`，**不能**依赖
  其他 feature、也不能直连 `:core:network`（网络层只经仓库层使用）；
- core 内部边白名单：`model/network/datastore → common`，
  `data → common/model/network`，`designsystem → common`，
  `ui → common/model/designsystem/data`。
  注意 `core:ui → core:data` 是历史组合边（`FinanceActivity` 暴露 `AppServices` 给页面），
  已知债务，见 §16。

跨 feature 跳转一律经 `:core:ui` 的 `FinanceNavigator` 接口，`Router` 以字符串类名拼
Intent 实现，`:app` 侧装配——feature 之间不产生编译期依赖。

## 4. 构建系统

- **约定插件**（`build-logic/convention`，均为 Java 实现）：`finace.android.application`、
  `finace.android.library(.viewbinding)`、`finace.android.feature`（声明 feature 可见的
  core 面 + 常用三方库 + JUnit）、`finace.android.jvm.library`。SDK 版本、Java 17、
  编译选项、测试依赖统一收敛于此，模块 `build.gradle` 只保留命名与必要差异。
- **版本目录**：`gradle/libs.versions.toml` 集中版本与别名；新增三方依赖先加目录条目，
  再在约定插件中按需下发（LiveData 即如此，见 §13）。
- **仓库镜像**：`settings.gradle` 中插件仓库与依赖仓库均把阿里云镜像放在最前
  （`repository/google`（带与官方一致的分组过滤）、`repository/public`、
  `repository/gradle-plugin`），官方源（Google、Google 的中央镜像、
  `mavenCentral()`、`gradlePluginPortal()`）保留为回退；`FAIL_ON_PROJECT_REPOS`
  保证镜像配置只存在于 settings 一处。镜像缺包时 Gradle 自动落到下一仓库。
- **任务**：`verifyArchitecture`（架构守护）、`testDebugUnitTest`（各模块 JVM 单测）、
  `:app:lintDebug`、`:app:assembleDebug`。完整命令见 README。
- **签名**：debug/release 均使用仓内固定调试密钥 `keystore/debug.keystore`
  （公开调试密钥，密码 `android`，PKCS12），保证各构建（含 CI 每次 runner）签名一致、
  可覆盖安装。正式发布前须换用自有 release 密钥（走 CI Secrets），真实发布密钥不得入库。
  release 已开启 R8 + 资源收缩，签名走 `releaseKey`：CI 通过环境变量
  （`FINANCE_RELEASE_KEYSTORE` / `_STORE_PASSWORD` / `_KEY_ALIAS` / `_KEY_PASSWORD`）
  注入正式密钥，未注入时回退固定调试密钥（仅内部测试分发）。

## 5. 启动与组合根

`FinacePlayApplication.onCreate` 依次完成：

1. 按 `FinancePrefs.getTheme` 设 AppCompat 日/夜模式（默认深色，与 Web 一致）；
2. `FinancePrefs.applyToSession` 把持久化基址/RPM 灌入 `ApiSession`；
3. 密钥播种：本地构建的 `BuildConfig.FINANCE_API_KEY` 非空时用它，否则解密内嵌密文
   （`EmbeddedKey`，§11）；`FINANCE_BASE_URL` 同理播种基址（内置官方默认，见 §7）；
4. `AppServices.init(mainExecutor)` 初始化进程级服务。

`AppContainer`（`:core:data`）是唯一组合根：由 Application 创建，持有 `EventLogger`、
`FinanceApiClient`、`LiveStore`、`StockBoardClient`、9 个领域仓库与 `NoticePdfClient`。
`AppServices` 退化为委托门面供页面以 `services().fund()` 取仓库，内部一律转发组合根；
未初始化时 `get()` 直接抛错（不再静默懒初始化——旧实现可能在错误线程用直通执行器
兜底装配）。`ApiSession` 仍为静态内存会话（读写加校验见 §7），其接口化在 §16 待办。

`FinanceActivity`（全部 21 个页面基类）负责：进程服务初始化、`attachBaseContext` 按
`terminal_font_size` 缩放 `fontScale`、Edge-to-edge 系统栏占位（消费 `systemBars` inset
给内容根容器加 padding，工具栏下移留高；状态/导航栏图标明暗随夜模式切换）、工具栏与
返回、轮询/时钟调度（委托 `PollingController`，§12）。

## 6. 网络层（core:network）

`FinanceApiClient` 在最近一轮迭代中按职责拆分，**本类只做编排**，原静态入口保留为委托，
现有调用方零改动：

| 类 | 职责 |
|---|---|
| `FinanceApiClient` | 编排：`callRaw`（准入→预算→传输→信封→单次重试）、`getCheckedResult/getData`、`buildUrl`、`fetchBytes`（公告 PDF 字节透传） |
| `EndpointGuard.permitted` | 准入：只允许目录登记路径；参数 ≤40 个、查询串 ≤16384；参数名 `[a-zA-Z][\w-]{0,63}`；禁止 `api_key/token/authorization`；`limit/size/page_size` 须 1–1000 整数；`offset/page` ≤9 位数字（`timeline-list` 的 `offset=first` 例外） |
| `EnvelopeCodec.parseEnvelope/checked` | 信封 `{code,message,request_id,data}` 校验：有 `code` 且（`code!=0` 或有 `data`）为结构有效，HTTP 2xx 且 `code==0` 才 `ok`；无效时按状态生成文案；`checked` 把非 ok 响应分类为 `ApiError` 抛出 |
| `QueryCodec` | 查询串编解码：跳过 null/空值、键排序、UTF-8 百分号编码（空格 `%20`）；`stringParams/sortedKeys` 规范化 |
| `RequestBudget` | 每凭据摘要 60 秒窗口预算（默认 300 次/分钟，可用系统属性覆盖），超限抛 `RATE`；窗口表上限 512 防内存膨胀 |
| `Transport` / `OkHttpTransport` | 传输抽象与 OkHttp 实现（超时 45–50s 面向长请求；单元测试用 MockWebServer 注入假传输） |

重试语义：`callRaw` 对可重试错误（`ApiError.isRetryable`）退避重试 1 次
（`RATE` 类 1250ms，其余 350ms），网络超时映射 `TIMEOUT`；业务错误不重试、按原始响应
返回交由 `checked` 统一分类。请求头注入 `x-api-key`（会话内存中的 Key）与 `accept`。
每次尝试以「路径 + attempt + 毫秒 + 结果（ok/错误种类/状态/信封码/request_id）」写入
`EventLogger` 环形缓冲（不含请求头与查询值），数据导出页可查看，用于故障定位。

### 错误模型 `ApiError`（core:common）

信封码/HTTP 状态/服务端文案回落为 `Kind`，UI 据此分流（`LiveState` 状态与 `Ui` 横幅）：

| Kind | 触发 | UI 语义 |
|---|---|---|
| `CREDENTIALS` | 2001/401；或文案命中 api-key 类字样（线上服务端缺 Key 实际返回 2003，靠文案识别） | 未配置/无效凭据 |
| `RESTRICTED` | 2004；裸 2003；文案“AI 客户端专用”/403 | 权限受限（金色提示，不示假数据） |
| `RATE` | 4001/429 | 限流，可重试（退避） |
| `QUOTA` | 文案 `daily_limited` | 当日额度耗尽，停止重试 |
| `REQUEST` | 1001–1004 参数错误、3001/3002/3004 不存在/未就绪/不支持、准入拒绝、基址未配置 | 请求不可达/参数问题，文案直达 |
| `TIMEOUT` | 超时/`5002` | 超时，可重试 |
| `NETWORK` | `5001/5003`、IO 失败 | 网络失败，可重试 |

## 7. 会话与配置（ApiSession / FinancePrefs）

- `ApiSession`：进程内存单例。`baseUrl` 默认官方地址 `https://fuyao.aicubes.cn`；
  历史占位符主机（迁移前默认值）会在读/写时迁移到官方默认，避免“未配置地址”死锁；
  `apiKey` 仅内存；`credentialScope()` 为预算分桶键（Key 摘要）。
- `FinancePrefs`（SharedPreferences，与 Web localStorage 键一一对应）：
  `terminal_theme`（dark 默认）、`terminal_font_size`（sm/md/lg/xl → 0.9/1.0/1.1/1.2）、
  `terminal_watchlist`、基址、每分钟预算。设置页可改基址/RPM/主题/字号并清 Key。

## 8. 端点目录与缓存/轮询策略（core:common）

`EndpointCatalog` 与 Web 的 `endpoints.ts` 同步生成：130 个端点 ×
`domain/path/title/page/exampleQuery/restricted`，并按域聚合 `DomainMeta`（8 域）。
最近迭代为每条登记增加了类型化元数据 **`cacheTier`**：

| 档位 | TTL | 端点数 | 典型 |
|---|---|---|---|
| `LONG_12H` | 12h | 5 | 交易日历、标的列表 |
| `HOUR_1H` | 1h | 22 | 财务三表、基金资料/经理、持仓报告期 |
| `FIVE_MIN` | 5min | 17 | 历史 K 线/净值、期权日 K |
| `REALTIME_15S` | 15s | 86 | 行情快照、资金流、资讯列表 |

`CachePolicy.cacheMs(path)` 查表优先（`tierOf`），未登记/动态拼接路径回退
`EndpointCatalog.classify`——旧路径分类规则（日历/标的 12h、financials/portfolio/
profile/managers 1h、historical/daily/nav 5min）只保留这一份实现，目录档位正是按这套
规则逐条生成的，两条路径结果等价（单测对 130 条逐条断言一致性）。

路径常量类 `Endpoints`（130 条）由目录逐条生成，仓储与页面统一引用常量不再散写字面量，
拼错在编译期暴露；动态路径（如财务报表 kind）走白名单映射。一致性由 `EndpointsTest` 锁定。

`refreshInterval` 只节流 A 股轮询：北京时间工作日 09:15–11:35 / 13:00–15:05 之外降频至
“距下一时段”与 15 分钟上限的较大值；期货与 7×24 快讯保持调用方节奏；`requested<=0` 返回 -1（不自动刷新）。

## 9. 数据层（core:data）

- **`LiveStore`**：内存查询缓存与状态分发（对应 Web TanStack Query 语义）——键 =
  路径 + 排序查询串 + `rangeDays`（时间窗只在真正发请求时由 `CachePolicy.resolveRange`
  计算，不进键的滚动部分）；同键并发去重合并；成功数据在 `staleMs` 内复用；刷新失败保留
  旧数据并置 `STALE`；`RESTRICTED` 与普通错误严格区分；回调一律经主线程执行器投递。
  缓存键由 `BaseRepository` 统一拼入凭据摘要（切 Key/地址不串旧数据，`StockBoardClient`
  同），条目数 LRU 上限 512、IO 线程池有界 16，命中/完成/失败写入诊断日志。
- **`BaseRepository`**：仓库基类（对应 Web 各域 `queries.ts` 的 `useLive` 封装）：
  `query(path, params, fallback, mapper, callback, force, rangeDays)`，
  映射器接收完整信封 `raw`。子类只声明端点、参数与对应的 `core:model` 归一化器。
- **领域仓库**：`Market/Stock/Indices/Fund/Derivatives/Specials/News/MetaRepository`
  与 `StockBoardClient`（全市场行情分页：1000/页、≤64 页、≤3 并发聚合）、
  `NoticePdfClient`（公告 PDF 透传，重定向逐跳白名单校验）。
- **模型层**（`core:model`，纯 JVM）：每域 `*Models`（普通公开字段 POJO）+
  `*Mappers` 归一化器，统一经 `Format` 读数：`null` 保留为 null（UI 显示 `--`），
  `JsonElement` 解包由 `Format.num/isNum` 收敛（一处历史坑：直接对元素取数得 NaN，已用回归测试锁定）。

状态类型 `LiveState<T>`（`IDLE/LOADING/LIVE/STALE/ERROR/RESTRICTED` + 数据/错误/更新时间）
是全应用统一的面板状态契约，`SectionView` 与各页面均按此渲染。

## 10. UI 层与设计系统

- **`:core:designsystem`**：双主题语义令牌（深色终端底 `#04060b`、面板层级、line/line-strong、
  红涨绿跌、accent/accent-2/gold/violet、文本三级）+ 卡片（16dp 圆角、20dp 内边距、16dp 间距）
  等尺寸令牌 + 全部 drawable（渐变主按钮、分段 Chip、应用发光网格背景 `fp_bg_app`、
  状态徽章柔色底、虚线空状态框等），与 Web 手机版 CSS 变量一一对位。
- **`:core:ui`**：
  - `FinanceActivity`：基类（见 §5）；
  - `PollingController`：生命周期感知轮询/时钟。轮询首次与每轮间隔都走
    `CachePolicy.refreshInterval`；页面 STOP 自动暂停（取消待调度）、START 恢复、
    DESTROY 清理；时钟立即刷新后每秒跳动。调度器可注入（`Scheduler` 接口），
    单测用假调度器 + 手写假生命周期驱动（真实 `LifecycleRegistry` 依赖 Android
    主线程检查，纯 JVM 单测不可用）。替代了旧的手写 Handler 自调度 + `destroyed` 布尔；
  - `SectionView`：按 `android:tag`（非 id）定位标题/徽章/进度/错误区——同一布局多次
    复用同一区块组件时重复 id 会破坏 ViewBinding，故区块模板统一用 tag；
  - `DisplayRow` / `RowAdapter`：通用行模型（标题/副标题/右值/脚注/色调/跳转载荷）；
  - `Ui`：状态徽章文案与色调（已获取·时间/刷新失败·上次成功/权限受限/接口不可用/努力加载中…）、
    `applyLive`（有数据金色横幅、无数据虚线空状态盒）、数字等宽、Toast、时间格式化；
  - 图表：`LineChartView`、`CandleChartView`、`SparklineView`、`DonutChartView`（自研视图，
    含十字线选择回调）；
  - 路由：`FinanceNavigator` 接口 + `RouterNavigator` 字符串类名 Intent（参数键集中在
    `RouteKeys`：`EXTRA_CODE/EXTRA_THCODE/EXTRA_TITLE/EXTRA_SEQ`）。

## 11. 安全模型

密钥有三级来源，优先级从高到低：

1. **本地文件**：`finance.local.properties`（gitignore，模板见 `.example`）→ 构建时注入
   `BuildConfig.FINANCE_API_KEY / FINANCE_BASE_URL`，启动时播种入内存会话；
2. **内嵌密文（仅 debug 构建）**：`EmbeddedKey` 已迁至 `:app` 的 debug 源码集，
   release 构建使用同名空桩——release 包既不含密文也不含解密口令，正式分发只能走
   设置页填入自己的 Key。格式仍为 `EmbeddedKey.BLOB` =
   `Base64( salt[16] ‖ iv[16] ‖ HMAC-SHA256[32] ‖ ciphertext )`。派生：
   PBKDF2-HMAC-SHA256（口令内置于代码、20 万次迭代、512bit 输出拆前/后 32 字节为
   AES-256-CTR 密钥与 HMAC 密钥，Encrypt-then-MAC 先验签再解密；篡改密文解密返回空）。
   无本地文件时（debug/CI 构建）自动解密播种，使下载即用的包也能测数据；
3. **设置页输入**：用户在应用内填写的 Key 只存内存，进程结束即失效（与 Web 一致）。

威胁模型必须清醒：解密口令随 APK 发布，本质是**混淆而非保密**——拿到 APK 即可提取明文。
含内嵌密文的安装包应按“自带密钥”对待，对外分发前应轮换 Key。仓库与产物中不得出现明文
（本地文件 gitignored；日志不打印 Key；`x-api-key` 之外的参数名被准入层拦截）。

签名安全同理见 §4：仓内密钥为公开调试密钥，仅限内部分发；正式密钥经环境变量注入。
网络层另有显式 `network_security_config`（明文禁用、仅回环例外），设置页改基址时
非官方 https 主机需强提示确认（该主机将收到内存中的 API Key）。

## 12. 页面层状态模式

### 12.1 遗留模式（多数页面）：回调直连渲染

仓库 `LiveState.Callback` 直接驱动区块渲染（`SectionView.update`、`RowAdapter.setRows`、
图表 `setSeries`）。简单直接，但加载逻辑与视图操作耦合在 Activity 内，页面重建靠仓库
缓存兜底，单元测试难以覆盖页面逻辑。仍在向 §12.2 推广中。

### 12.2 ViewModel + UiState 模式（基金列表/详情已推广）

- **ViewModel** 只依赖领域仓库（构造注入，`Factory` 手动装配，保持无 DI 框架风格），
  持有模式/查询/行数据与各区块状态，对外发布不可变 `UiState`（`LiveData`）；
- **Activity** 只负责渲染与控件事件：输入解析/校验、标签页可见性、图表取色组装、
  `render(UiState)` 分发到各区块；行构建与文案构建在 ViewModel（纯函数式逻辑）；
- **语义守则**（自基金两页沉淀，推广时复用）：
  - 首次加载用 `start()/loadIfNeeded()` 守卫（VM 存活于配置变更，不重复发请求）；
  - 标签页懒加载记录在 VM（`loadedTabs`），下拉刷新清表强制重拉；
  - 下拉选项（报告期、回测指标）用序号守卫，只在列表变化时重绑，避免选择回调环；
  - 搜索过滤在状态层算 `visibleRows`，渲染无条件用之；横幅“有数据”判定用未过滤行数；
  - 状态发布在仓库回调线程语义下必须是主线程（`LiveStore` 回调已经主线程投递）；
- **可测性**：VM 单测用子类假仓库同步回调（`FundRepository`/`MetaRepository` 因此去掉
  `final`），并以 `ArchTaskExecutor` 替身让 `LiveData.setValue` 在 JVM 可用。
  已覆盖：精选列表发布/搜索过滤/募集模式、详情页十标签页中的概况发布、业绩懒加载、
  持仓日期与历史、经理默认选中、回测参数与结果。

推广路线（绞杀式，逐页替换、行为等价、每页附单测）：~~`stock`~~（已完成，`StockViewModel`
+ 单测：报价/K 线发布、页签懒加载与刷新、名称回退、复权切换、批量对比解析）
→ `specials`（多标签页区块多）→ `market`/`indices` → `dashboard` → `derivatives/news/meta`。
期间 §12.1 与 §12.2 共存是预期状态。

## 13. 测试架构

- **JVM 单元测试**（CI 与本地 `./gradlew testDebugUnitTest :core:common:test :core:model:test ...`）：
  - `:core:common`：`Format/Fields` 容错读数、端点目录计数（130/8/13）、缓存档位与
    目录元数据逐条一致性、市场时段节流、`EmbeddedKey` 解密形状与篡改失败；
  - `:core:model`：各域 Mapper 归一化（含曾出错的数值解包回归）；
  - `:core:network`：MockWebServer 集成——准入规则、信封解析、`x-api-key` 头注入、2004→受限；
  - `:core:common`：`DiagnosticsTest`（诊断缓冲、LiveState 结构化错误、基址校验）、
    `EndpointsTest`（常量与目录集合一致）；
  - `:core:data`：`LiveStore` TTL 复用/LRU 淘汰/失败保旧；
  - `:core:ui`：`PollingController` 假调度/假生命周期驱动的状态机；
  - `:feature:fund` / `:feature:stock`：三页 ViewModel 测试（§12.2），
    假仓库同步回调并以 `ArchTaskExecutor` 替身驱动 LiveData。
- **架构守护**：`verifyArchitecture` 在 CI 首步，规则见 §3。
- **代码检查**：`:app:lintDebug`（`abortOnError`，含资源/文本硬编码等项已按基线豁免清单管理）。
- **本地接口冒烟**：`scripts/api-smoke.sh` 读取本地密钥文件，对 26 个页面的端点做真实
  鉴权请求并汇总（受限/警告/失败分级）——只在本地工作区运行，不进 CI。
- **CI**（`.github/workflows/ci.yml`）：`verifyArchitecture` → JVM 单测 →
  `:app:lintDebug` → `lintRelease` + `assembleRelease`（R8 冒烟）→ `assembleDebug`，
  并上传 debug/release APK 产物；每个推送/PR 都跑，合并以此为门禁。
  release 包不含内嵌密钥类源码（debug 源码集隔离），正式签名经环境变量注入。
- 缺口（见 §16）：无仪器化 UI 测试、无截图测试、无真实设备回归；页面行为主要靠
  单测 + 人工真机点检。

## 14. 近期架构迭代记录

| 提交 | 内容 |
|---|---|
| `13db43c` | UI 全面靠齐 Web 手机版：深玻璃令牌、16dp 圆角卡片、流光网格背景、64dp 顶栏、分段标签、SourceBadge 文案/柔色、渐变主按钮、行/输入密度对齐 |
| `9fd0874` / `6c2885b` | Edge-to-edge 系统栏占位（基类消费 inset）；自适应启动图标（渐变背景 + 上行 K 线 + monochrome 层）及 roundIcon 修复 |
| `f778368` | 固定仓内调试签名（解决 CI 每版签名变化导致无法覆盖安装），版本升至 1.0.1 |
| `cbdf5e4` | 内嵌加密 API Key（§11）：仓库只存密文，启动时解密播种 |
| `90ecf47` | 端点缓存元数据结构化（`CacheTier` 查表）+ `FinanceApiClient` 按职责拆分（本轮第一票） |
| `f5121a6` / `bb4eeb9` | 生命周期感知 `PollingController` 抽取 + 假生命周期单测 |
| `776246a` | ViewModel+UiState 试点（`FundActivity`）：LiveData 经约定插件下发，仓库类去 `final` 以便测试 |
| `ece95fb` | 同模式推广到 `FundDetailActivity`（915→~530 行，分区块 UiState） |
| `24cfd85` | 阿里云 Maven 镜像优先（google/public/gradle-plugin），官方源回退 |
| `222307a` | P0 硬化：EventLogger 诊断 + LiveState 结构化错误保留、RPM 设置热生效（含此前只落盘不生效的缺陷修复）、基址 https 校验与非官方主机确认、`EmbeddedKey` 仅 debug 源码集（release 空桩剥离密文/口令）、网络安全配置、release 环境签名 + R8，CI 增加 lintRelease/assembleRelease |
| `2be4a16` | P1 基础设施：`AppContainer` 组合根 + `AppServices` 门面（取消错误线程懒初始化）、统一有界线程池（LiveStore 16 / 板块 6+3 / 基金批量 4）、LiveStore LRU 512 上限与命中日志、缓存键绑定凭据摘要、130 端点路径常量化（含一致性单测）与报表类型白名单 |
| `6b2b618`/`dfb6952` | ViewModel+UiState 推广至个股详情（`StockViewModel`，Activity 渲染层化）+ 单测 |
| `01c6fb8`/`9442e5f` | P2 升级：RowAdapter 改 ListAdapter+DiffUtil 增量刷新、RecyclerView 状态保存恢复、字号相对系统倍率、主题/字号即时生效、五详情页深链、图表无障碍摘要 |

## 15. 新端点 / 新页面接入指南

**新增端点**：① 在 `EndpointCatalog` 登记（域/路径/标题/页面/示例查询/受限标记），
并按 §8 规则标 `cacheTier`；② 在对应领域仓库加方法（参数经 `params(...)`、映射器指向
`core:model` 归一化器）；③ 无现成模型时先在 `core:model` 建模型与 Mapper 并补单测；
④ 页面侧按区块用 `LiveState` 渲染，缺值显示 `--`。注意动态拼接路径（如批量端点）必须
先在目录登记，否则准入层拒绝。

**改造/新增页面**：优先按 §12.2 的 ViewModel+UiState 模式：VM 持仓库与状态、发布快照；
Activity 只渲染与接控件事件；标签页懒加载、下拉序号守卫、过滤在状态层完成；
假仓库单测覆盖加载与状态发布。导航用 `FinanceNavigator`，禁止 feature 间直跳。

## 16. 已知限制与债务（按优先级）

1. **组合根已立、会话仍静态**：`AppServices` 已退为 `AppContainer` 门面且未初始化即失败；
   `ApiSession` 仍为全局可变静态量，无作用域/测试替身点。方向：会话接口化并随
   每页 ViewModel 推广收敛；仓库接口化（替代子类假实现）按域逐个推进。
2. **回调式状态（部分页已迁移）**：基金两页 + 个股详情已 VM 化（LiveData），其余页面仍为
   `LiveState.Callback` 直连视图、无取消语义（离开页面请求不取消）。方向：按 §12.2 逐页推广，
   并给底层 OkHttp 调用补取消句柄；Flow 随 Kotlin 迁移（§17）。
3. **无磁盘缓存**：`LiveStore` 纯内存（已加 512 条 LRU 上限与有界线程池），进程死亡冷启动
   无历史数据。方向：慢变档位（12h/1h）落 Room 或文件缓存（需存原始信封以保持映射管线一致）。
4. **目录靠人肉同步**：`EndpointCatalog` 手工镜像 Web 的 `endpoints.ts`，有漂移风险。
   方向：脚本从 Web 源码生成 + CI 漂移校验。
5. **发布工程（半成品）**：release 已开 R8+资源收缩、签名支持环境变量注入正式密钥
   （未注入回退内部调试密钥）；尚缺正式密钥实际注入、AAB/分包与启动性能基线。
   方向：CI Secrets 正式签名、AAB、Baseline Profile。
6. **`core:ui → core:data` 组合边**：分层破洞（见 §3），目标态由组合根注入消除。
7. **自研图表**：四种图表为手写 View，交互/无障碍深度有限；Compose 迁移时评估换 Vico 等库。
8. **测试缺口**：JVM 单测已覆盖核心策略/目录一致性/网络/轮询/三页 ViewModel/LiveStore，
   仍无仪器化/截图测试，真机回归靠人工。方向：Paparazzi 截图（双主题×字号档）
   + 每页一条仪器化冒烟；其余域 Mapper 契约 fixture 待补。
9. **渲染重复执行**：VM 模式下任意区块发布都会触发整页 `render`（幂等但会重置部分
   瞬态，如 K 线点击提示）。页面更大时可按区块记忆上次状态做增量渲染。
10. **小部件未接**（深链已部分接入）：五详情页支持 `finaceplay://` 深链直达；
    通知点击、资讯深链、桌面小部件仍未接。

## 17. 演进路线

- **P1 数据层**：慢变档位落盘缓存（Room 或信封文件缓存）；行情榜单改 Paging；
  仓库方法签名逐步收敛为 `Result<T, ApiError>` 密封结果（替代抛异常+回调双轨）。
- **P2 页面层**：按 §12.2 逐页推广 ViewModel（顺序见 §12.2）；`AppServices` 改组合根注入；
  `core:ui → core:data` 边消除后收紧架构守护。
- **P3 语言与 UI 框架（绞杀式）**：`core:common/model`（纯 JVM）先行 Kotlin 化 →
  `network/data` → 图表与设计系统 → feature 逐页 Compose。原则：每页迁完即上线验收，
  Web 行为等价为红线，不搞大爆炸重写；Java 17 的 sealed/record 能力在此之前可继续用于
  错误模型等局部收敛。

## 附录：常用命令与关键文件

```bash
./gradlew verifyArchitecture                 # 架构边界守护
./gradlew :app:assembleDebug                 # 构建调试 APK
./gradlew testDebugUnitTest :core:common:test :core:model:test :core:data:test :core:network:test
./gradlew :app:lintDebug                     # Lint
bash scripts/api-smoke.sh                    # 本地真实接口冒烟（需 finance.local.properties）
```

| 关注点 | 文件 |
|---|---|
| 模块边界规则 | 根 `build.gradle`（`verifyArchitecture`） |
| 约定插件 | `build-logic/convention/src/main/java/.../buildlogic/` |
| 仓库与镜像 | `settings.gradle`、`gradle/libs.versions.toml` |
| 端点与缓存档位 | `core/common/.../EndpointCatalog.java`、`CachePolicy.java` |
| 网络拆分 | `core/network/.../{FinanceApiClient,EndpointGuard,EnvelopeCodec,QueryCodec,RequestBudget}.java` |
| 组合根/会话 | `app/.../FinacePlayApplication.java`、`core/data/.../AppServices.java`、`core/common/.../ApiSession.java` |
| 密钥 | `core/common/.../EmbeddedKey.java`、`finance.local.properties.example` |
| 页面状态模式 | `feature/fund/.../FundViewModel.java`、`FundDetailViewModel.java`、`PollingController.java` |
| CI | `.github/workflows/ci.yml` |
