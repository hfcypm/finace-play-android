# 09 · 安全与发布加固

## 学习目标

- 理解本项目「密钥只在调试包真实解密、Release 为空桩」的变体设计及其动因。
- 知道 `network_security_config.xml` 如何分环境收口明文流量。
- 理解签名回退（debug keystore 兜底）与正式签名注入的边界，及 R8 开启后要盯什么。

## 前置知识

- Android 构建变体（debug/release source set）与 BuildConfig。
- 基本密码学概念（KDF、分组加密模式）——只需理解「为什么用 PBKDF2+盐」，不需要推导。

## 源码导读

| 路径 | 内容 |
|---|---|
| `app/src/debug/.../EmbeddedKey.java` | 调试变体真实解密器（PBKDF2-HMAC-SHA256 → AES-256） |
| `app/src/release/.../EmbeddedKey.java` | 发布变体空桩（同一 API，返回空） |
| `finance.local.properties`（gitignored，不在仓库） | 本地注入密钥材料与接口基址 |
| `build-logic/.../AndroidBuildConfig.java` | BuildConfig 字段的统一生成点 |
| `app/src/main/res/xml/network_security_config.xml` | 明文流量策略 |
| `keystore/debug.keystore` | 仓库内调试签名（仅兜底） |
| `app/build.gradle` | `minifyEnabled/shrinkResources`、签名配置、versionCode |

## 核心知识点

### 1. 密钥注入的优先级链

接口密钥/基址来自三级来源，优先级递减：环境变量/本地文件（`finance.local.properties`，不进仓库）→ 构建变体嵌入 → 无。
`AndroidBuildConfig` 是唯一生成点：它把最终值写进 `BuildConfig` 字段，业务代码只读字段，不读文件不猜环境。
本地文件被 gitignore 是硬要求——密钥一旦进仓库历史，删除提交也救不回来（要轮换密钥）。

### 2. 变体级解密器：debug 真解密，release 空桩

同名类 `EmbeddedKey` 在两个变体下各一份实现：

- **debug**：持有混淆后的密文与盐，运行时以 PBKDF2-HMAC-SHA256 派生 AES-256 密钥解密，得到真实接口密钥。
- **release**：同 API 的空桩，返回空字符串。Release 包不带任何可解密的密钥材料；
  正式密钥在发布流水线经环境变量注入（CI secrets），产物不落仓库。

为什么这样分？调试包是「发给自己人看崩溃日志」的，密钥泄露面可控；Release 包面向外部，任何
「写死在 APK 里的密钥」都等于公开——混淆只是抬高门槛，不是保密。把「真解密」限制在 debug 变体，
是把风险面压到最小的无奈之举，但它也是明确的产品边界：**当前 Release 产物不可直接对外分发密钥功能**，
这是文档要如实标注的现状，而非bug。

> 密码学要点（面试常考）：口令/弱材料不能直接当 AES 密钥，PBKDF2 借「慢」提高暴力破解成本（迭代次数是关键参数）；
> 盐的唯一性防彩虹表；模式上选带完整性保护的构造（如 GCM）而非裸 ECB——手工实现时优先用标准库的成熟原语，别自创模式。

### 3. network_security_config：明文只留给回环

`network_security_config.xml` 默认禁止明文 HTTP，仅对 `localhost`/回环地址放行
（方便本地联调抓包）。安全默认值在 XML 里显式声明，任何新域名要加明文都必须改这份清单并走评审——
把「顺手加个 http 接口」变成一次自觉的例外申请。

### 4. 签名：仓库内 debug keystore 只是兜底

`keystore/debug.keystore` 入仓的目的是「没配正式签名时 CI 也能出可安装的产物」，
CI 环境有 secrets 时用正式签名覆盖。必须清醒：debug 签名的包**不可**覆盖安装到正式签名下发的应用，
也不能上架。把这条写在 README/发布清单里，比指望每个人记得强。

### 5. R8 与资源收缩：开启后要验什么

Release 开 `minifyEnabled` + `shrinkResources` 之后，风险点集中在三处：

1. **反射/序列化触点**：类名/字段名被改名后，凡靠名字找类（如某些 JSON 库、Parcelable）的地方要加 keep 规则。
2. **资源引用**：只被代码以字符串拼名引用的资源会被收缩删掉，要用 `res/raw` keep 或 tools:keepContent 兜底。
3. **版本号与调试开关**：Release 必须关掉会向外发日志的开关；`versionCode` 递增纪律写进发布检查单。

验证方法：Release 包安装后走一遍关键路径（这就是 CI 里 assembleRelease + 进入测试的意义，
但注意 Robolectric 跑的是 debug 变体——Release 冷启仍建议真机冒烟一次，见第 11 章的「未竟事项」）。

## 设计取舍

- **为什么不把密钥放服务端、客户端只拿短时令牌？** 那是终局形态（客户端零长期密钥），需要后端配合发令牌接口。
  本项目当前条件未具备，变体分离是「不 worse than 现状」的最优步；文档把终局路线标出来，
  后续迭代按它推进，而不是把临时方案说成最终方案。
- **为什么手动 PBKDF2 而非引现成加密库？** 标准库（`SecretKeyFactory`/`Cipher`）已提供全部原语，
  自行拼装的增量只有「参数选择」；引库的价值在模式封装。本项目选标准库最小集，理由是可审计、零供应链面。
- **签名 why fallback 到 debug 而非让 CI 失败**：没有签名秘密时让构建失败是更安全的默认，但会阻塞无密钥环境的
  贡献者验证（PR 预览）。取舍是「产物明显是调试包（包名/版本号可辨）+ 文案标注」换取可验证性——
  前提是对外分发前必须人工复核签名来源。

## 动手练习

1. 对照两个变体的 `EmbeddedKey.java`，列出它们的公开 API 是否完全一致；不一致的后果是什么？
2. 在 `network_security_config.xml` 里新增一个明文域名，观察自己是否会犹豫——把这份「犹豫」翻译成一条团队规范。
3. 检查 Release 构建的 keep 规则文件，找一处为反射保留的规则，解释若删掉会在哪触发故障。

## 自测问题

1. 为什么 Release 的 `EmbeddedKey` 必须是空桩而不是「也解密、只是混淆更强」？
2. PBKDF2 里盐和迭代次数各防什么？
3. debug 签名兜底的包直接更新到正式应用上会发生什么？

## 下一章预告

安全收口之后看特性完整性：深链、动态字体/主题、无障碍——
[10 深链、无障碍与动态设置](10-advanced-features.md)。
