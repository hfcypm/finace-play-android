# 10 · 进阶特性：深链、无障碍与动态设置

## 学习目标

- 理解本项目五类详情页的深链 scheme 设计，以及它与 `RouteKeys` 契约的关系。
- 理解字体缩放/主题「立即生效」的实现（attachBaseContext 注入 + 进程重建边界）。
- 说清自研图表的 TalkBack 摘要约定，为什么金融场景下这不是可选项。

## 前置知识

- 清单 intent-filter 与 `android:autoVerify` 不需要（本章不用 App Links 校验）。
- 知道 TalkBack 是视障用户屏幕阅读器即可。

## 源码导读

| 路径 | 内容 |
|---|---|
| `app/src/main/AndroidManifest.xml` | 五详情页的 deep link intent-filter |
| `core/common/.../RouteKeys.java` | 深链与内部跳转共用的参数键 |
| `core/ui/.../FinanceActivity.java` | `attachBaseContext` 字体注入、`extraCode/extraTitle` |
| `core/ui/.../LineChartView.java` 等 | 图表 contentDescription 摘要生成 |
| `core/ui/.../RowAdapter.java` | 行的无障碍文案（涨跌方向词） |
| `core/datastore/.../FinancePrefs.java` | 字体/主题/RPM 设置的持久化 |

## 核心知识点

### 1. 深链：五详情页各一个 scheme，参数仍走 RouteKeys

清单为 stock/index/fund/futures/option 注册 `finaceplay://stock?code=600519.SH` 等，
五页均为 exported 并声明对应 action/data。设计上注意两点：

- **深链参数与内部跳转共用契约**：进入详情后页面只认 `EXTRA_CODE/EXTRA_TITLE`，
  不区分来源是站内点击还是外部唤起——`FinanceActivity.extraCode()` 屏蔽差异。
- **深链是攻击面**：外部 App 可构造任意 `code` 唤起页面。页面侧对 code 只做格式校验后查询，
  不把它拼进任何结构化界面敏感操作；查询失败走统一错误态（第 05 章）。「deeplink 不设防」在金融类
  App 里等于把任意代码查询入口暴露给全网，评审时必须问这一句。

### 2. 字体缩放与主题：即时生效靠什么、不靠什么

设置页里的字体大小、深浅主题要求改完立即看到效果。实现要点：

- `FinanceActivity.attachBaseContext` 读取持久化配置，构造带缩放/主题的 `Configuration` 注入上下文。
  这是让 sp 与系统字体缩放脱钩、或做相对缩放比例的标准手法。
- **边界**：已创建的页面不会自动套用新配置。策略是配置变更后触发栈内页面按需重建
  （或下一页进入时生效），并在产品上明确预期——「设置里改、返回就生效」需要重建栈顶页，
  「下次启动生效」的实现成本低但体验差。本项目选在关键路径即时生效（重建当前栈），
  细节以 `FinancePrefs` 变更回调为准。
- 相对字体缩放（在系统值上乘系数）比绝对 sp 覆盖更友好：视障用户的系统设置不被应用私自忽略。

### 3. 图表无障碍：摘要必须由数据生成，不由文案背下来

自研图表（走势、K 线、占比）约定 `setContentDescription` 的值从绘图数据现算：
首尾值、极值、涨跌幅、区间天数拼成一句话。RowAdapter 行同步带方向词
（「贵州茅台，涨 2.31%，现价 1680」），避免只报颜色（色觉与读屏双盲区）。
要点有三：

1. 摘要是**数据函数**：数据一变摘要自动更新（与 onDraw 同源调用）。
2. 方向用**文字**而非只靠颜色：`fp_up/fp_down` 之外补「涨/跌」词。
3. 自定义 View 要声明**可聚焦**，否则 TalkBack 根本扫不到它——只 setContentDescription 不设 `focusable` 是常见半成品。

### 4. 设置的持久化点与热生效矩阵

| 设置 | 存储 | 生效方式 |
|---|---|---|
| 字体缩放 | FinancePrefs | 新页面 attachBaseContext 注入；当前页重建 |
| 深/浅主题 | FinancePrefs | 同上（资源系统按 night 限定符切换） |
| RPM 上限 | FinancePrefs → RequestBudget | `setLimit` 进程内热更新（第 07 章） |
| 接口基址/密钥 | FinancePrefs → 会话重建 | 进程级重装会话；缓存按凭据域隔离（第 07 章） |

这张表本身就是需求评审的产物：每加一项设置，先填「存哪、谁读、何时生效」，再写代码。

## 设计取舍

- **为什么不用 App Links（https 校验）做深链？** 自定义 scheme 实现简单、无域名校验成本；
  代价是 scheme 唯一性靠约定、可能被其它应用抢注。面向「自有生态内唤起」的场景可接受，
  对外拉新应升 App Links——取舍的前提是分发渠道，文档标注现状即可。
- **字体覆盖用相对缩放而非锁死 sp**：锁死会无视系统无障碍设置，是应用商店审核与用户感知双输；
  相对缩放保留用户主权又给产品留调节空间。
- **摘要拼中文句模板而非数值罗列**：读屏用户需要语义（方向、幅度、区间）而非一串数字；
  模板随图表类型各写一份，数据接口统一。

## 动手练习

1. 用 adb 广播/深链命令唤起个股详情页（`adb shell am start -a android.intent.action.VIEW -d 'finaceplay://stock?code=600519.SH'`），
   再用一个非法 code，观察错误态是否正确收口。
2. 打开 TalkBack（如有设备）或检查源码：任选一图表，追踪它的 contentDescription 由哪几个数据字段拼成，
   空数据时会不会报出误导性摘要。
3. 在设置页改字体缩放档位，记录哪些页面立即变化、哪些要重进——与本章矩阵逐行核对。

## 自测问题

1. 深链与站内跳转共用 `RouteKeys` 的好处是什么？深链安全的最小检查清单是哪几条？
2. `attachBaseContext` 注入配置为什么不能让已显示的页面自动变？本项目的生效策略是什么？
3. 图表 contentDescription 若直接采样首尾两点会漏掉什么信息？至少补哪两个统计量？

## 下一章预告

前面所有设计如果没有测试与流水线守着，三个月后就会被改回去——
[11 测试与 CI 工程化](11-testing-and-ci.md)。
