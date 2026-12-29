# Finace Play Android 架构审计与 P0–P2 改进计划

> 审计对象：`hfcypm/finace-play-android` 的 `main` 分支。  
> 本文记录架构评审结论、本轮已实施改进与后续演进任务。  
> 静态代码审计不等于真机性能测试或安全渗透测试；代码最终以 CI 验证为准。

## 1. 总体评价

项目已形成较清晰的多模块结构，具备独立的网络、数据、模型、UI 与业务 Feature 模块，并有架构依赖校验、JVM 单元测试、Lint 和 GitHub Actions CI。

主要优势：

- **模块边界**：`:core:common`、`:core:model`、`:core:network`、`:core:data` 与 `:feature:*` 分工明确，`verifyArchitecture` 自动约束 Gradle 项目依赖。
- **网络治理**：`FinanceApiClient` 已拆分准入校验、查询编码、响应信封解析、请求预算和底层传输。
- **数据状态**：`LiveStore` 提供 TTL、同键请求合并、失败保留旧数据和 LRU 缓存。
- **生命周期**：`PollingController` 在页面 STOP/START/DESTROY 时暂停、恢复和清理轮询。
- **页面演进**：基金与个股详情已开始使用 ViewModel + UiState，采用渐进迁移而非大规模重写。
- **工程质量**：已有 JVM 测试、MockWebServer、Lint、架构守护和 CI 构建流程。

**总体判断：** 架构基础良好。当前更值得投入的是凭据与发布安全、并发背压、依赖可测试性、页面状态边界和自动化回归，而不是继续增加抽象层或推倒重写。

## 2. 风险分级与本轮处理状态

| 级别 | 风险 / 改进项 | 状态 |
|---|---|---|
| P0 | Release 不应打包本地 API Key | **已实施**：Key 只注入 Debug，Application 也增加 Debug 门禁 |
| P0 | Release 不得回退使用仓库内公开 Debug Keystore | **已实施**：Release 打包要求完整正式签名环境变量及真实 keystore 文件 |
| P0 | 自带密钥 Debug APK 的风险 | **已明确**：内嵌密文仍可被逆向，Debug 包仅限受控内部测试 |
| P1 | LiveStore IO 队列容量无界 | **已实施**：4 个核心线程、最多 8 个线程、128 个排队任务 |
| P1 | 队列满时不得把网络任务回退到主线程 | **已实施**：AbortPolicy + 显式拒绝结果，不使用 CallerRunsPolicy |
| P1 | 任务被拒绝时页面不能因异常崩溃 | **已实施**：缓存请求和一次性请求均回调可识别错误，并补充单测 |
| P1 | AppServices 全局门面、静态会话与构造注入边界 | **待后续**：按页面/仓库逐步迁移 |
| P1 | ViewModel 大型 UiState 和整页重复 render | **待后续**：按区块拆状态并补行为等价测试 |
| P1 | 页面离开后底层请求取消 | **待后续**：从 Transport/Repository 到 ViewModel 建立可取消句柄 |
| P2 | CI 权限遵循最小权限 | **已实施**：Contents 权限从 write 收紧为 read |
| P2 | 无正式签名材料时仍执行 Release Lint，但不生成误导性 Release APK | **已实施**：CI 检测签名 Secrets；缺失时跳过打包 |
| P2 | UI / 截图 / 真机回归覆盖不足 | **待后续**：先补关键路径仪器化冒烟 |
| P2 | 慢变数据磁盘缓存、Paging、端点目录漂移校验 | **待后续**：按数据一致性与收益逐项推进 |

## 3. P0：凭据与 Release 安全

### 3.1 API Key 变体隔离

本轮改动：

- `finance.local.properties` 中的 `finance.api.key` 仅注入 Debug BuildConfig。
- DefaultConfig 和 Release BuildConfig 的 `FINANCE_API_KEY` 均为空字符串。
- Application 仅在 `BuildConfig.DEBUG` 为 true 时读取 BuildConfig Key 或解密 Debug 内嵌密文。
- Release 包仍允许用户在设置页输入自己的 Key；该 Key 仅保存在进程内存中。

**安全边界：** Android APK 是不可信客户端。任何随 APK 分发的密钥（包括加密后再由 APK 解密的密钥）都可被提取。客户端 EndpointGuard、RPM 和混淆不能代替服务端鉴权、配额与权限控制。生产共享密钥应保存在服务端，由服务端代理上游 API；客户端应使用用户级或短期凭据。

### 3.2 Release 签名

本轮改动：

- 不再将仓库中的 `keystore/debug.keystore` 作为 Release 签名回退。
- Release 打包必须同时配置：
  - `FINANCE_RELEASE_KEYSTORE_BASE64`（keystore 文件的 Base64 内容，CI 解码到 runner 临时目录）
  - `FINANCE_RELEASE_STORE_PASSWORD`
  - `FINANCE_RELEASE_KEY_ALIAS`
  - `FINANCE_RELEASE_KEY_PASSWORD`
- 任一变量缺失、keystore 文件不存在时，Release 打包任务应失败。
- CI 缺少正式签名 Secrets 时仍执行 `lintRelease`，但跳过 Release APK 打包；Release artifact 不再作为必需产物。

配置 GitHub Secrets 时，将 keystore 文件 Base64 编码后保存为 `FINANCE_RELEASE_KEYSTORE_BASE64`；CI 在 runner 临时目录解码并设置 `FINANCE_RELEASE_KEYSTORE` 路径。不要把 keystore 或密码提交到仓库。

## 4. P1：并发背压与数据层

### 4.1 LiveStore 有界执行器

本轮默认 IO 执行器参数：

- Core pool：4
- Maximum pool：8
- Queue capacity：128
- Rejection：`AbortPolicy`

这是初始保护阈值，不是经过生产压测得出的最优参数。后续应结合接口限流、页面并发、平均请求耗时和设备内存调整。

**为什么不使用 CallerRunsPolicy？** `LiveStore.load()` 可能由主线程触发。队列满时 CallerRuns 会在调用线程执行网络任务，造成 UI 卡顿甚至 ANR，因此不能作为此处的降级策略。

### 4.2 过载反馈

当队列已满时：

- 不让 `RejectedExecutionException` 逃逸到 Activity / ViewModel。
- 对已有缓存数据返回 STALE 状态并保留旧数据。
- 无旧数据时返回 ERROR 状态和“请求队列繁忙，请稍后重试”。
- 一次性请求同样返回错误状态。

新增单测覆盖缓存请求与一次性请求的过载拒绝行为。

### 4.3 后续并发治理

建议下一阶段补充：

1. **请求取消**：Transport 返回 Call/RequestHandle；Repository 暴露取消句柄；ViewModel 在切换标的或销毁时取消过期请求。
2. **请求优先级**：当前屏幕可见的报价与图表优先于后台预加载。
3. **指标观测**：记录队列长度、活跃线程数、拒绝次数、请求耗时分位数；日志不得包含 API Key 或完整敏感查询。
4. **并发测试**：验证同键合并、并发刷新、失效与完成回调之间的竞态。

## 5. P1：依赖注入与页面状态

### 5.1 AppContainer / AppServices

现状是 `AppContainer` 已集中创建单例客户端、缓存和 Repository，`AppServices` 作为兼容门面供页面访问。这比任意位置懒初始化更可控，但全局服务定位器仍使页面依赖不够显式。

建议渐进迁移：

1. 新页面由 Factory 在组合根创建 ViewModel，并通过构造函数传入所需 Repository。
2. 为高价值 Repository 定义接口或可替换数据源，减少通过继承具体类构造假仓库的做法。
3. 单页迁移完成后，为其增加 ViewModel 单测，再删除该页面对 `services()` 的直接访问。
4. 最后评估是否需要 Hilt/Dagger；当前手动 DI 已足够，不应为引入框架而引入框架。

### 5.2 UiState 分区

个股详情页状态覆盖报价、K 线、竞价、资金流、估值、财务、公告、资讯等区块。后续可将状态按区块组合为不可变子状态，例如：

- `QuoteUiState`
- `KlineUiState`
- `CapitalFlowUiState`
- `FinancialUiState`
- `NewsUiState`

优先减少无关区块的重绘与状态构造复杂度；不要为了拆分而机械创建大量 ViewModel。每次拆分需保留原有加载、懒加载、刷新、错误和空数据语义，并补回归测试。

## 6. P2：测试与 CI

建议测试分层：

| 层级 | 建议覆盖 |
|---|---|
| JVM 单测 | 缓存 TTL/LRU/请求合并/过载拒绝、ViewModel 状态与懒加载规则 |
| 网络契约测试 | 参数准入、信封解析、鉴权头、错误分类、超时和重试 |
| 仪器化冒烟 | 首页打开、股票搜索、个股详情、切换页签、下拉刷新 |
| 截图测试 | 深浅主题 × 常用字号档，重点页面布局回归 |
| 真机回归 | 弱网/断网恢复、前后台切换、长列表滚动、连续切换标的 |

CI 原则：

- PR 必须执行架构守护、JVM 单测和 Debug Lint。
- Release Lint 可以在无签名 Secrets 时执行。
- 只有具备正式签名材料时才执行 Release 打包并上传 Release artifact。
- GitHub Actions 权限维持最小必要范围。
- 不在 PR 日志中打印 Secrets、签名材料或 API Key。

## 7. 推荐实施顺序

### 第一批（本 PR）
- [x] Debug / Release API Key 隔离
- [x] Release 签名强制校验
- [x] LiveStore 有界队列与过载错误
- [x] 过载行为单测
- [x] CI 最小权限与 Release 条件打包

### 第二批（下一 PR）
- [ ] 请求取消句柄从网络层贯穿 Repository
- [ ] 新增页面采用构造注入 ViewModel Factory
- [ ] 选一个复杂页面拆分区块 UiState
- [ ] 加入一条 Android 仪器化冒烟测试

### 第三批
- [ ] UI 截图基线
- [ ] 慢变缓存持久化与失效策略
- [ ] 行情列表 Paging
- [ ] EndpointCatalog 与 Web 端点目录自动漂移校验
- [ ] 关键页面性能与 IO 队列压测

## 8. 本地验证命令

```bash
./gradlew verifyArchitecture
./gradlew :core:store:test
./gradlew testDebugUnitTest :core:common:test :core:model:test :core:data:test :core:network:test
./gradlew :app:lintDebug
./gradlew :app:lintRelease
./gradlew :app:assembleDebug
```

Release 打包只有在正式签名文件和四个 `FINANCE_RELEASE_*` 环境变量均配置后执行：

```bash
./gradlew :app:assembleRelease
```

## 9. CI 问题修复记录

首轮 CI 在 `:app:scanRouteRootsDebug` 失败。Gradle 8.13 检测到扫描任务把
`:feature:dashboard` 与 `:feature:derivatives` 的
`compileDebugUnitTestJavaWithJavac` 输出也包含在输入目录中，但扫描任务只依赖主变体
`compileDebugJavaWithJavac`，因此触发 implicit dependency 校验错误。

**修复方式：** 不扩大依赖到所有 UnitTest 编译任务，而是将扫描输入从整个
`intermediates/javac` 父目录缩小为主变体专属目录：

`intermediates/javac/<buildType>/compile<BuildType>JavaWithJavac/classes`

这样扫描任务只读取主变体生成的路由根类，不会误读单元测试编译输出。Debug/Release
仍分别依赖各 Feature 对应的主变体 Java 编译任务。

## 10. 验收说明

本次通过 GitHub 源码 API 提交代码变更；当前执行环境未实际 clone 仓库，也未运行 Gradle 构建、Lint 或 Android 真机测试。因此，代码变更应以 CI 结果为最终验收依据。若 CI 发现编译或行为问题，应在合并前修复。
