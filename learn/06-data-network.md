# 06 · 数据层（上）：模型、网络传输与结构化错误

## 学习目标

- 理解本项目的三段式数据通路：`JSON ──Mapper──▶ POJO ──(repository)──▶ UI 状态`，以及每段的类分布。
- 掌握信封编解码（EnvelopeCodec）、查询编码（QueryCodec）、端点守卫（EndpointGuard）的职责切分。
- 理解 `ApiError` 结构化错误分类与 `EventLogger` 事件埋点的设计意图。

## 前置知识

- OkHttp 基本用法（Request/Response、拦截器可选）。
- JSON 基础（字段、嵌套对象、数组）。不需要 Gson/Jackson 经验细节，本章会讲清取舍。

## 源码导读

| 路径 | 内容 |
|---|---|
| `core/model/.../*Models.java` | 按业务域的 POJO（如 `StockModels`、`FundModels`） |
| `core/model/.../*Mappers.java` | JSON 树 → POJO 的映射（`StockMappers` 等） |
| `core/network/.../FinanceApiClient.java` | 统一请求入口（拼 URL、记账、分类错误） |
| `core/network/.../OkHttpTransport.java` | OkHttp 传输实现 |
| `core/network/.../EnvelopeCodec.java` | 响应信封解包（业务码/消息/数据） |
| `core/network/.../QueryCodec.java` | 查询参数编码 |
| `core/network/.../EndpointGuard.java` | 端点白名单/合法性守卫 |
| `core/common/.../ApiError.java` | 结构化错误类型与分类 |
| `core/common/.../EventLogger.java` | 事件日志抽象 |
| `core/common/.../ApiSession.java` | 会话（密钥、接口基址、请求头装配） |

## 核心知识点

### 1. 模型层：POJO + Mapper 按域成对，模型是可变 POJO

每个业务域在 `core:model` 有两个文件：`XxxModels`（数据类）与 `XxxMappers`（映射函数集合）。
模型是普通可变 POJO（public 字段或 getter/setter），不做不可变设计，原因很现实：
服务端返回字段多、结构以「展示位」为中心（行情快照、K 线点位数组等），
可变 POJO 让 Mapper 的填充代码直白且无反射成本。

通路约定：

```text
OkHttpTransport  →  原始 JSON 文本
EnvelopeCodec    →  解信封，得到业务 data 子树（Map/List 结构）
XxxMappers       →  data 子树 → XxxModels POJO
Repository       →  POJO 组装成 UI 可用的状态（第 08 章）
```

Mapper 只依赖 JDK 类型（Map/List/String/Number），不碰 Android——所以整层可在 JVM 单测里
喂固定 JSON fixture 验证（第 11 章）。「模型层零 Android 依赖」是纯 JVM 测试能覆盖半个项目的根因。

### 2. 传输层：FinanceApiClient 是唯一出口

业务代码不直接调 OkHttp 拼 URL；一律走 `FinanceApiClient`：
它拼装完整 URL、附加会话头、经 `OkHttpTransport` 发出、把响应交给 `EnvelopeCodec` 解包，
最后要么返回业务数据树，要么把失败归类成 `ApiError`（见下）。
这样「一次请求」必经的治理点只有一个：记账（请求预算，见第 07 章）、埋点、端点合法性。

### 3. EnvelopeCodec：先解信封，再谈业务

服务端统一返回信封 `{code, message, data}`。`EnvelopeCodec` 只做一件事：
校验并解包——HTTP 层成功但业务码非预期时，抛/返回业务错误而不是让上层对着半截的 data 猜。
信封层与业务层分离的收益是：新增端点不用各自处理错误码格式。

### 4. QueryCodec 与一个著名的坑：`URLEncoder.encode(String, Charset)` 在 Android 不存在

查询参数编码本是例行公事，却酿成本项目**投产前最严重的一次崩溃**：
JDK 10+ 的 `URLEncoder.encode(String, Charset)` 重载在 Android 运行时不存在
（Android 的 libcore 只提供 `encode(String, String)`），编译期（用 JDK 编译）毫无报错，
一运行到 ApiBrowser 的 curl 复制功能就抛 `NoSuchMethodError`。

细节与防线见第 12 章；这里记住规则：**凡 JDK 8 之后新增的便捷 API，上 Android 前先查 API，
或至少写 AndroidCompatSourceTest 这类源码扫描测试**（第 11 章）。本项目的修复是改用
`URLEncoder.encode(s, "UTF-8")` 字符串重载。

### 5. EndpointGuard：把「打到哪条端点」做成硬约束

`EndpointGuard` 规定只有在端点目录中登记过的路径可以真实发出（白名单校验），
防止拼接错误或缓存策略误配时把请求打到任意地址。配合 `EndpointCatalog`（第 07 章的 130 端点目录），
它是「端点即契约」的执行者：端点不存在于目录，代码写错也发不出去，在最靠近网络边界的地方失败。

### 6. ApiError：错误要可分类，而非只是一句 toast 文案

`ApiError` 带错误码、分类（网络/业务/限流/校验等）与来源信息，`classify(...)` 统一归类。
UI 拿到它可以做差异化处理：网络错误提示重试、限流错误提示稍后、业务错误直接展示 message。
反例是各 repository 自己拼字符串抛 `RuntimeException`——最终每个页面都要重新猜「这错能不能重试」。

### 7. EventLogger：埋点做成接口，默认实现可替换

请求、错误分类、缓存命中等关键节点统一经 `EventLogger` 记事件。接口化让单测能注入假实现断言
「这次失败被正确分类并计数」，生产实现可落到日志文件或上报（当前为进程内实现）。
规则：**凡是治理逻辑（限流、缓存）依赖的信号，走接口，不要在各处打 Log。**

## 设计取舍

- **为什么不引 Retrofit + 注解接口？** 本项目端点多达 130 个且需要集中的缓存分层/限流治理
  （第 07 章），手写统一入口的治理点更集中；Retrofit 的拦截器也能做，但端点目录化管理与生成常量
  （`Endpoints`）的契约风格更贴合「目录即 SSOT」。这是取舍不是优劣——端点少而标准时 Retrofit 更快。
- **为什么 Mapper 手写而非引 Gson/Moshi 注解？** 服务端字段与模型字段命名/结构并非一一对应，
  且字段多为展示位；手写映射可精确控制默认值与空值兜底，且零反射、无混淆规则维护成本。
  代价是字段全集变化时 Mapper 要跟着改——这正是测试 fixture（第 11 章）要盯住的变化点。
- **POJO 可变而非不可变/record？** 展示型数据以「填满字段」为主要操作，可变 POJO 的 Mapper 代码量明显更少；不可变模型适合领域逻辑重的场景，这里不是。

## 动手练习

1. 找一个域的 Mapper（如 `StockMappers`），喂一段同域的真实 JSON，指出哪些字段做了兜底（缺失/类型不符时给什么）。
2. 在 `FinanceApiClient` 里跟踪一次请求：URL 在哪拼、会话头在哪加、失败在哪转成 `ApiError`。
3. 对自己负责的旧项目搜一遍 `URLEncoder.encode(.*, Charset` 与其它 JDK 11+ 便捷 API（`String.isBlank`、`List.of` 等），评估 Android 兼容性（对照 desugar 支持表）。

## 自测问题

1. 数据通路四段各由谁负责？哪一段保证了「模型层零 Android 依赖」？
2. `EnvelopeCodec` 解包失败与业务码非 0 时，上层分别收到什么？
3. `ApiError` 至少要区分哪几类？UI 拿到限流类错误时应该怎么做，和网络错误有何不同？

## 下一章预告

数据通路搭好不等于流量可控。130 个端点如何分级缓存、每个用户每分钟能打多少次、密钥换了缓存怎么隔离——
[07 缓存分层与请求预算](07-cache-and-budget.md)。
