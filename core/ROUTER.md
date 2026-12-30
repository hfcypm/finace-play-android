# NavCore 通用路由：新项目接入与使用指南

> NavCore 是内嵌并改造自阿里 ARouter（上游 commit `08b926a`，Apache-2.0，见
> `core/router-api/NOTICE` 与 `LICENSE-arouter`）的**项目无关通用路由框架**：
> 包名 `io.navcore.router`，不含任何业务信息，任意 Android 项目均可源码引入、丝滑移植。
> 本文档是新项目接入的唯一入口；finace-play 本仓的适配方式见 `learn/14-arouter-vendored-router.md`。

## 1. 它包含什么（三个模块）

| 模块 | 类型 | 职责 |
|---|---|---|
| `:core:router-annotations` | 纯 JVM | 注解（`@Route`/`@Autowired`/`@Interceptor`/`@Param`）与路由模型（RouteMeta 等） |
| `:core:router-compiler` | 纯 JVM 注解处理器 | 编译期扫描 `@Route`，生成路由表类 `NavCore$$Root$$<module>`、拦截器表、Provider 表 |
| `:core:router-api` | Android 库 | 运行时：门面 `NavCore`、注册中心 `LogisticsCenter`、导航卡 `Postcard`、拦截器链、参数注入服务 |

与上游的差异（保持可移植性的关键改造）：

1. **宿主驱动注册**：上游靠 Gradle 插件字节码注入注册代码；NavCore 改为宿主在组合根显式调用
   `LogisticsCenter.registerModuleRoots(...)` 注册生成根类（类型安全、无插件、无 Dex 扫描）；
   宿主侧推荐再包一层薄封装 `RouterBootstrap.init(...)`——框架根置首、注册顺序、调试开关与幂等
   在封装类内收敛，组合根只传本应用的业务根类清单。框架核心不知道任何模块名、路径或业务概念。
2. **处理器零 AutoService**：`META-INF/services` 手写注册，JDK 17 友好。
3. **品牌中立**：包名、生成类名、日志 TAG、内部服务路径全部为 `io.navcore.router` / `NavCore` 体系。

## 2. 接入步骤（新项目，从零开始）

### 2.1 引入三个模块源码

把 `core/router-annotations`、`core/router-compiler`、`core/router-api` 三目录拷入新项目
（保持相对路径），在根 `settings.gradle` 注册：

```groovy
include(":core:router-annotations")
include(":core:router-compiler")
include(":core:router-api")
```

不需要改任何包名（已是中立的 `io.navcore.router.*`）。

### 2.2 版本目录补依赖（compiler 生成代码用）

```toml
# gradle/libs.versions.toml
[versions]
javapoet = "1.8.0"   # 与上游验证过的版本一致（纯字符串生成，JDK17 安全）

[libraries]
javapoet = { group = "com.squareup", name = "javapoet", version.ref = "javapoet" }
# gson 若无现成坐标，照常新增：com.google.code.gson:gson（compiler 写 provider map 用）
```

router-compiler / router-api 的 `build.gradle` 均已自带所需声明（`libs.javapoet`、`libs.gson`、
`libs.androidx.core`、`libs.androidx.fragment`），无现成版本目录的项目按名补齐即可。

### 2.3 给每个业务模块接通处理器（两种方式，二选一）

**方式 A：约定插件统一接线（推荐，多模块项目）**——在模块的 convention 插件中统一加两行，
各业务模块零配置：

```java
deps.add("annotationProcessor", deps.project(Map.of("path", ":core:router-compiler")));
target.getExtensions().configure(LibraryExtension.class, ext ->
    ext.getDefaultConfig().getJavaCompileOptions().getAnnotationProcessorOptions().getArguments()
        .put("NAVCORE_MODULE_NAME", target.getName()));   // 模块名 = 生成根类后缀，注册时要对齐
```

要点：

- AGP 8.x 起 processor 选项位于 `javaCompileOptions.annotationProcessorOptions`
  （老 `getAnnotationProcessorOptions()` 在 DefaultConfig 上已不存在，编译报错以此为准）。
- 模块名会经处理器消毒（仅保留 `[0-9a-zA-Z_]`），生成的根类为 `NavCore$$Root$$<moduleName>`，
  位于包 `io.navcore.router.routes`。

**方式 B：逐模块手写（小型/单模块项目）**——每个要被路由的模块：

```groovy
android {
    defaultConfig {
        javaCompileOptions {
            annotationProcessorOptions {
                arguments += ["NAVCORE_MODULE_NAME": "yourmodule"]
            }
        }
    }
}
dependencies {
    annotationProcessor project(":core:router-compiler")
    implementation project(":core:router-api")   // 页面调用导航 API 时需要
}
```

注意：`router-api` 自身已接好处理器（moduleName `navcoreapi`）以生成内部服务表，
拷贝后不要删除其 `build.gradle` 里的处理器声明。

### 2.4 组合根注册 + 初始化（Application，顺序不可颠倒）

```java
public final class App extends Application {
    @Override public void onCreate() {
        super.onCreate();
        // 框架根自动居首、注册→init 顺序与幂等都由 RouterBootstrap 内部收敛：
        // 组合根只列本应用的业务模块根类（模块名与 NAVCORE_MODULE_NAME 一致）。
        RouterBootstrap.init(this, BuildConfig.DEBUG,
            NavCore$$Root$$user.class,
            NavCore$$Root$$order.class);
    }
}
```

`RouterBootstrap` 是宿主层薄封装类（约 30 行，照抄到你的宿主模块即可；本仓在 `core:ui`）。
框架根置首、注册顺序、调试开关、幂等都在类内收敛，组合根不再手排顺序、也不会排错：

```java
public final class RouterBootstrap {
    private static boolean initialized;

    public static synchronized void init(Application application, boolean debug, Class<?>... moduleRoots) {
        if (initialized || application == null) return;
        initialized = true;
        int extra = moduleRoots == null ? 0 : moduleRoots.length;
        Class<?>[] roots = new Class<?>[extra + 1];
        roots[0] = NavCore$$Root$$navcoreapi.class;            // 框架自身根永远居首
        if (extra > 0) System.arraycopy(moduleRoots, 0, roots, 1, extra);
        LogisticsCenter.registerModuleRoots(roots);            // ① 注册全部生成根类
        if (debug) { NavCore.openLog(); NavCore.openDebug(); } // ② 调试开关
        NavCore.init(application);                             // ③ 静态 init（切勿 getInstance().init(...)）
    }
}
```

多模块宿主可再进一步免维护：本仓 `:app` 用 `scanRouteRoots` Gradle 任务在构建期扫描各
feature 模块的 javac 输出（`intermediates/javac` 下的 `NavCore$$Root$$*` 类文件），
生成 `AppRouteRoots.ALL` 常量清单，组合根实际只写一行
`RouterBootstrap.init(this, BuildConfig.DEBUG, AppRouteRoots.ALL)`——新增带 `@Route`
的模块被 `:app` 依赖后自动纳入扫描，注册清单零改动（实现见 `app/build.gradle`，
含 AGP 8.9 变体 API 的避坑记录）。这里的显式类引用写法保留给模块少、或无构建扫描的宿主。

组合根侧 import（显式写法时）：宿主模块的 `RouterBootstrap` 与各生成根类 `io.navcore.router.routes.NavCore$$Root$$<module>`
（宿主 app 模块需依赖各业务模块，类引用编译期可见——这正是类型安全注册的收益；类名含 `$$` 是合法 Java 标识符）。
`LogisticsCenter`/`NavCore` 的 import 只出现在 `RouterBootstrap` 内部。

**为什么顺序是「先注册、再 init」**：init 内部的 `loadRouterMap()` 会排空注册队列并标记已注册、
跳过 Dex 扫描；init 之后再注册的根类不会被自动装载。框架的内部拦截器/Autowired 服务在 init 的
收尾阶段即被解析（`afterInit`），所以 `navcoreapi` 根类必须最先注册——该不变量由 `RouterBootstrap` 在类内保证。

## 3. 定义路由与导航（日常使用）

### 3.1 定义页面路由

```java
import io.navcore.router.facade.annotation.Route;

// 路径常量集中登记在宿主路径表类（如本仓 core:ui 的 RoutePaths），改路径只改这一处
public final class RoutePaths {
    private RoutePaths() { }
    public static final String USER_PROFILE = "/user/profile";   // path 至少两段：/<分组>/<页面>
}

@Route(path = RoutePaths.USER_PROFILE, name = "个人主页")
public class ProfileActivity extends AppCompatActivity { ... }
```

- 分组（第一段）决定路由表的懒加载粒度，建议按业务域命名（只在你的项目内有意义，框架无感知）。
- 路径字面量集中登记在宿主的路径常量类（本仓为 `core:ui` 的 `RoutePaths`），页面用
  `@Route(path = RoutePaths.XXX)` 引用常量、禁止散落字面量——改路径只改一处，全部引用方编译期可见。
- 一个模块的全部 `@Route` 生成同一个根类。**新模块第一次加 `@Route` 时，记得回 2.4 注册清单补一行**，
  否则该模块所有页面导航都会丢（症状见 §6）。

### 3.2 基本导航与传参

```java
NavCore.getInstance()
    .build(RoutePaths.USER_PROFILE)
    .withString("userId", "42")
    .withInt("tab", 0)
    .navigation(this);          // this = 当前 Activity（或任意 Context，非 Activity 自动加 NEW_TASK）
```

参数键由目标页约定（建议在宿主侧用常量类统一管理，与框架无关）。

### 3.3 成功/失败判定（必须看回调，别看返回值）

`navigation()` 对页面目标**成功也返回 null**（拦截器异步路径），只用返回值判断会误判并二次启动。
使用回调：

```java
postcard.navigation(context, new NavigationCallback() {
    @Override public void onFound(Postcard p) { /* 命中路由（拦截前） */ }
    @Override public void onLost(Postcard p) { /* 未命中：做你的回退 */ }
    @Override public void onArrival(Postcard p) { /* 已启动目标页 */ }
    @Override public void onInterrupt(Postcard p) { /* 被拦截器中断 */ }
});
```

无拦截器时整条链同步执行，回调在本次调用内即触发；引入拦截器后 `onArrival` 可能异步到达，回退逻辑要容忍该语义。

### 3.4 深链（Uri）导航

```java
NavCore.getInstance().build(Uri.parse("yourapp://user/profile?userId=42")).navigation(ctx);
```

框架从 Uri 提取路径段与查询参数（字符串/int/布尔自动识别）。Manifest 侧为目标页保留
`intent-filter`（VIEW+BROWSABLE+自定义 scheme）即可与既有深链策略共存。
**安全提示**：外部可达的深链参数必须在目标页做格式校验后使用，不得拼接到敏感操作。

### 3.5 参数注入 @Autowired（可选）

```java
@Autowired(name = "userId") String userId;
@Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    NavCore.getInstance().inject(this);   // 按字段注入 extras
}
```

不使用注入时页面照常读 Intent extras，与导航传参完全兼容（本仓即走 extras 契约）。

### 3.6 拦截器与服务（扩展点）

```java
@Interceptor(priority = 5, name = "登录拦截")
public class LoginInterceptor implements IInterceptor {
    @Override public void process(Postcard postcard, InterceptorCallback callback) {
        if (!loggedIn) { /* 跳登录页后 callback.onInterrupt(new HandlerException(...)); return; */ }
        callback.onContinue(postcard);
    }
    @Override public void init(Context context) { }
}
```

- 新增拦截器模块时，其 `NavCore$$Interceptors$$<module>` 根类同样要在 2.4 的 `RouterBootstrap.init` 清单加一行（底层 `registerModuleRoots` 按类型自动分发）。
- 服务（跨模块接口+实现）用 `@Route(path="/svc/<name>")` + `IProvider` 实现，
  调用方用 `NavCore.getInstance().navigation(IXxxService.class)` 按接口类型获取——接口放共享模块、实现放业务模块。
- 降级：未注册任何 `DegradeService` 时导航失败仅回调 `onLost`；注册后由其统一兜底。

## 4. Release / 混淆

`router-api` 的 `consumer-rules.pro` 已随源码内嵌（保留生成根类与注入目标类名），
约定插件会自动把它并入消费方构建。注意：

- 不要在 app 侧再写一份「清理未使用规则」，尤其别放开 routes 包。
- 宿主用类型引用注册根类后，R8 仍可能收缩未被导航代码触达的根类方法——consumer 规则中的构造器保留正为此存在。
- 发布前真机走一条导航冒烟（Robolectric 只覆盖 debug 变体）。

## 5. 测试建议

页面冒烟可用 Robolectric 真实创建（宿主 Application 的注册+init 会在测试进程执行）；
导航回归断言「只启动一个目标 Activity 且 extras 正确」：

```java
@Test public void navigatorStartsTargetExactlyOnce() {
    SomeActivity host = Robolectric.buildActivity(SomeActivity.class).create().start().resume().get();
    RouterNavigator.INSTANCE.openDetail(host, "42");          // 宿主自己的导航封装
    ShadowLooper.idleMainLooper();
    Intent started = Shadows.shadowOf(host).getNextStartedActivity();
    assertEquals(TargetActivity.class.getName(), started.getComponent().getClassName());
    assertNull(Shadows.shadowOf(host).peekNextStartedActivity());  // 无二次启动
}
```

## 6. 故障速查

| 症状 | 根因 | 修法 |
|---|---|---|
| `InitException: Invoke init(context) first!` | 在 init 前调用了 `getInstance()`（含误写 `getInstance().init(...)`) | 2.4：经 `RouterBootstrap.init` 先注册、再静态 `NavCore.init(this)` |
| 编译期 `Annotation processor '...RouteProcessor' not found` | `META-INF/services` 与增量处理器注册表里的 FQN 与实际包名不一致（改包名时漏改资源文件） | 同步 `services/javax.annotation.processing.Processor` 与 `gradle/incremental.annotation.processors` 两处类名 |
| 导航无反应、`onLost` | 模块根类未注册，或注册名与 `NAVCORE_MODULE_NAME` 对不上 | 显式写法在 2.4 清单补行；扫描写法确认该模块被宿主依赖且 `scanRouteRoots` 已执行；核对生成类 `NavCore$$Root$$<name>` 实际存在（看模块 generated sources） |
| 页面叠两层（同目标启动两次） | 用 `navigation()` 返回值判成功，成功也为 null → 误走回退 Intent | 改用 §3.3 回调判定 |
| 首次导航 NPE（拦截器服务） | `navcoreapi` 根类未注册（走 `RouterBootstrap` 时不会发生，框架根自动置首） | 确认 router-api 自带处理器声明未被删（内部服务表靠它生成） |
| Release 导航丢失（Debug 正常） | consumer 规则被覆盖/删除，生成类被 R8 收缩 | 恢复 `consumer-rules.pro`，勿在 app 侧覆盖 |
| processor 选项不生效（根类名不对） | AGP 8 用了已移除的 `getAnnotationProcessorOptions()` 或键名写错 | 用 `javaCompileOptions...arguments`，键名 `NAVCORE_MODULE_NAME` |

## 7. 维护与上游同步

- 源码基线 commit 记录在 `core/router-api/NOTICE`；同步上游时三方对比（包名替换 + §1 的三点改造），
  更新基线 commit 与本节。
- 本框架的公开面：注解、处理器选项键、生成类命名规则、`LogisticsCenter.registerModuleRoots`、
  `NavCore` 门面与回调语义——改动须走版本意识：先在本仓 CI（导航回归测试）验证再合入。

## 8. 与 finace-play 本仓的对应关系

本仓类型引用注册在 `FinacePlayApplication` 经 `RouterBootstrap.init` 传 `AppRouteRoots.ALL`
（`scanRouteRoots` 任务构建期扫描生成；框架根由 bootstrap 自动置首），
路径统一登记在 `core:ui` 的 `RoutePaths`（`@Route` 引用常量，唯一管理处）、回退导航在 `Router`，
`FinanceNavigator` 接口保持不变；细节见 `learn/14-arouter-vendored-router.md`。

## 9. 手把手演练：从建模块到第一次跳转（逐步代码）

> 目标：跟完本节，你会得到「一个新业务模块的页面被另一页面通过 NavCore 打开」的完整闭环。
> 每步给出**完整代码片段**与**预期结果**，可以直接粘贴运行。示例以模块名 `user`、页面
> `ProfileActivity`、路径 `/user/profile` 为例；换成你自己的名字即可，骨架不变。

### 准备：确认目录就位

```text
your-app/
├─ core/
│  ├─ router-annotations/   ← 已拷贝（§2.1）
│  ├─ router-compiler/      ← 已拷贝
│  └─ router-api/           ← 已拷贝
├─ feature/
│  └─ user/                 ← 本节新建
└─ app/                     ← 宿主（组合根）
```

### 步骤 1：在 settings.gradle 注册三个框架模块

```groovy
// settings.gradle（追加）
include(":core:router-annotations")
include(":core:router-compiler")
include(":core:router-api")
include(":feature:user")          // ← 本节新建的业务模块
```

### 步骤 2：给 user 模块建 build.gradle（手写接线版）

> 用本仓约定插件体系的项目，这两处接线已被 `AndroidFeatureConventionPlugin` 统一完成，下文
> 带 ★ 的两行可省略；非约定插件项目请照抄本步。

```groovy
// feature/user/build.gradle
plugins {
    id 'com.android.library'
}

android {
    namespace "com.example.feature.user"
    compileSdk 35

    defaultConfig {
        minSdk 24
        javaCompileOptions {
            annotationProcessorOptions {
                // ★ 把模块名喂给处理器：生成根类 NavCore$$Root$$user 的后缀来源
                arguments += ["NAVCORE_MODULE_NAME": "user"]
            }
        }
    }
}

dependencies {
    implementation project(":core:router-api")              // 页面要用 @Route 注解与（可选）注入服务
    annotationProcessor project(":core:router-compiler")     // ★ 编译期生成路由表
}
```

⚠️ 常见错误：模块名写错（如与注册清单对不上）→ §6「onLost」；用老式
`defaultConfig.annotationProcessorOptions` → AGP 8 编译不过，用上面的 `javaCompileOptions` 写法。

### 步骤 3：写下第一个被路由的页面

```java
// feature/user/src/main/java/com/example/feature/user/ProfileActivity.java
package com.example.feature.user;

import android.os.Bundle;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import io.navcore.router.facade.annotation.Route;

// 路径常量集中登记在宿主路径表（见 §3.1），页面与发起方引用同一常量
public final class RoutePaths {
    private RoutePaths() { }
    public static final String USER_PROFILE = "/user/profile";   // path 至少两段：/<分组>/<页面>
}

@Route(path = RoutePaths.USER_PROFILE, name = "个人主页")
public class ProfileActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        TextView tv = new TextView(this);
        // 参数就是普通 Intent extras：导航方用 .withString("userId", ...) 传入
        tv.setText("userId = " + getIntent().getStringExtra("userId"));
        setContentView(tv);
    }
}
```

再到宿主清单登记该页面（框架只负责「打开」，系统仍需要清单声明）：

```xml
<!-- app/src/main/AndroidManifest.xml -->
<activity android:name="com.example.feature.user.ProfileActivity" android:exported="true" />
```

### 步骤 4：确认生成路由表真的产出了（关键自检）

编译一次该模块，然后找生成文件：

```bash
./gradlew :feature:user:assembleDebug
find . -name "NavCore\$\$Root\$\$user.java" -path "*generated*"
```

预期存在 `.../generated/.../io/navcore/router/routes/NavCore$$Root$$user.java`，内容骨架为：

```java
package io.navcore.router.routes;

public final class NavCore$$Root$$user implements IRouteRoot {
    @Override
    public void loadInto(Map<String, Class<? extends IRouteGroup>> routes) {
        routes.put("user", NavCore$$Group$$user.class);   // 分组 = path 第一段
    }
}
```

**找不到生成文件 = 处理器没跑起来**：先查步骤 2 的两行接线与选项键名
`NAVCORE_MODULE_NAME`，不要往下走注册步骤。

### 步骤 5：在 Application（组合根）注册并初始化

```java
// app/src/main/java/com/example/App.java
package com.example;

import android.app.Application;

import io.navcore.router.routes.NavCore$$Root$$user;        // 本节模块（模块名与步骤 2 一致）
// RouterBootstrap 为宿主层封装类（代码见 §2.4，照抄到宿主模块）：注册 + 调试开关 + init 一次收敛，框架根自动居首

public final class App extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        // ①②③ 全在 bootstrap 内（框架根居首 → 注册 → init）；切勿 getInstance().init(...)
        RouterBootstrap.init(this, BuildConfig.DEBUG,
            NavCore$$Root$$user.class);
    }
}
```

宿主模块需直接依赖业务模块（`implementation project(":feature:user")`），生成的根类才可见。
（模块多了嫌清单长？宿主可用本仓的 `scanRouteRoots` 式构建期扫描自动生成根类清单，见 §2.4。）

### 步骤 6：在任意页面发起跳转

```java
// 调用方（任意 Activity 的点击回调里）
NavCore.getInstance()
    .build(RoutePaths.USER_PROFILE)         // 与步骤 3 的 @Route 引用同一路径表常量
    .withString("userId", "42")             // 与目标页读取的 extras 键对应
    .navigation(this, new NavigationCallback() {
        @Override public void onFound(Postcard p) { /* 命中路由 */ }
        @Override public void onLost(Postcard p) {
            // 未命中时的兜底写这里，例如 Toast 提示或你自己的旧 Intent 回退
        }
        @Override public void onArrival(Postcard p) { /* 已成功打开 */ }
        @Override public void onInterrupt(Postcard p) { /* 被拦截器拦下 */ }
    });
```

这里 `this` 是发起页的 Activity。运行后应直接进入 ProfileActivity 并显示 `userId = 42`。

⚠️ 记住：**不要用 `navigation()` 的返回值判断成功**（页面目标成功也可能返回 null）——
成败一律看回调（§3.3、§6）。

### 步骤 7：验证清单（逐项打勾）

- [ ] 步骤 4 找到 `NavCore$$Root$$user.java` 生成文件；
- [ ] 真机/模拟器启动后，logcat 搜 `NavCore::` 能看到初始化与路由装载日志
      （`adb logcat | grep NavCore`；注册生效时走「按清单装载」分支，不再扫 Dex）；
- [ ] 点下入口，ProfileActivity 打开且参数正确，页面栈里**只有一层**目标页（无二次启动）；
- [ ] 临时把路径写错一个字符（如 `/user/profil`），确认回调走 `onLost` 且应用不崩——这就是兜底位置。

### 步骤 8：加第二个模块时，只改三处

以新增 `order` 模块为例，骨架与步骤 2~5 完全相同，差异只有：

1. `NAVCORE_MODULE_NAME` 改为 `"order"`（步骤 2 的选项值）；
2. 先在 `RoutePaths` 登记本模块路径常量（如 `ORDER_LIST = "/order/list"`），页面以 `@Route(path = RoutePaths.ORDER_LIST)` 引用；
3. Application 注册清单多一行 `NavCore$$Root$$order.class`（此时编译器会要求该类存在——
   先让该模块编译过、生成根类，再在宿主引用，顺序自然成立）。

其余一切（初始化、导航写法、回调语义）原样复用。

### 演练常见翻车点（按出现顺序）

1. **生成的根类找不到** → 处理器没接上：查 `annotationProcessor` 依赖与 `NAVCORE_MODULE_NAME` 键名；
2. **App 编译不过（找不到 NavCore$$Root$$ 类）** → 该模块还没成功编译出生成代码，或模块名对不上；
3. **点击无反应、日志报无路由** → 注册清单漏了该模块一行（步骤 5），或 `navcoreapi` 没居首导致内部服务缺失；
4. **页面叠了两层** → 在回调外又手写了一次 `startActivity`，或用了返回值判断（步骤 6 的警告）；
5. **Debug 正常、Release 进不去** → 动了 consumer 规则（§4），恢复 `router-api/consumer-rules.pro` 的保留项。

走完本节，你已经掌握该框架接入与日常使用的全部主路径；拦截器、服务、注入等高级用法见 §3.5~3.6。

## 10. 页面级模型参数：用一个 MODEL 作为参数传递的架构

> 需求形态：「进详情页时不只传 code/title 字符串，而是传一个页面级模型对象（这一屏的快照），
> 用类型安全的参数模型贯通导航」。本节是该扩展的标准架构，已在本仓落地（StockDetailParam 为例），照此办理即可。

### 10.1 架构：三层分离，各司其职

```text
┌─ 框架层 io.navcore.router（通用，零业务）────────────────────────┐
│  PageParam（契约接口 extends Parcelable）                       │
│  PageParams（统一读写：KEY、typed read、null 安全）             │
└──────────────────────────────────────────────────────────────────┘
┌─ 宿主层（本项目 core:ui，随项目而变）───────────────────────────┐
│  XxxParam（具体参数模型：StockDetailParam…）                     │
│  Router.openWithParam / openXxxDetail（导航门面）                │
│  FinanceNavigator.openXxxDetail（feature 只依赖此接口）          │
└──────────────────────────────────────────────────────────────────┘
┌─ 页面层（feature）──────────────────────────────────────────────┐
│  XxxActivity：先读参数模型，读不到再回退 extras/深链参数         │
└──────────────────────────────────────────────────────────────────┘
```

关键原则：**参数模型 ≠ 领域模型 ≠ API 模型**。参数模型是「导航瞬间这一屏需要什么」的快照
（标识符、标题、少量枚举），放在宿主层；领域/API 模型留在数据层（core:model 等纯 JVM 模块，
也无法 Parcelable）。框架层只定义契约与读写机制，不认识任何具体参数类。

### 10.2 参数模型长什么样（以 StockDetailParam 为模板）

```java
public final class StockDetailParam implements PageParam {
    public static final int VERSION = 1;          // 序列化首位版本号，演进时递增并按版分支读
    public final String code;
    public final String title;
    public final String assetType;
    // …构造、Parcel 读写（version→code→title→assetType 顺序固定）、CREATOR
}
```

契约要点（写进类注释，评审时逐条核对）：

- 必须是 `Parcelable` 且提供公开 `CREATOR`；字段顺序即版本契约，**只增尾部字段**，不改已有顺序；
- 体积远低于 Binder 上限（经验 <50KB）：禁止塞长列表、Bitmap、回调等运行时对象；
- 字段给非空兜底（null→""），目标页判断「参数是否有效」只需看关键字段（如 code 非空）。

### 10.3 发送方：经类型安全门面导航（两行）

```java
// feature 侧（只见接口，不见框架）：
navigator.openStockDetail(this, new StockDetailParam(q.thscode, q.name, ""));

// 门面实现（RouterNavigator → Router.openWithParam）：
//   NavCore.build(path) → PageParams.write(postcard, param) → navigation（回调判成功）
//   未命中回退 Intent 时同样 PageParams.write(intent, param)，行为一致。
```

新增一页的参数导航 = 参数模型类 + 门面方法（接口+实现各一）+ 页面消费三处，框架层零改动。

### 10.4 消费方：参数优先、extras 兜底（双入口兼容）

```java
StockDetailParam param = PageParams.read(getIntent(), StockDetailParam.class);
code = param != null && !param.code.isEmpty() ? param.code : extraCode();
String title = param != null && !param.title.isEmpty() ? param.title : extraTitle();
```

为什么必须兜底：深链（§3.4）等外部入口天然只能带字符串参数，Parcelable 模型传不过来——
目标页必须能在「只有 extras」时同样工作。站内走模型、站外走 extras，两条路共用同一套装载逻辑。

### 10.5 选型：Parcelable 参数 vs 令牌仓库 vs 只传 ID

| 方式 | 适用 | 风险 |
|---|---|---|
| **Parcelable 参数模型（本节）** | 快照小（标识+标题+枚举），站内跳转 | 体积上限；版本演进需纪律（§10.2） |
| 只传 ID、目标页自取数 | 数据新鲜度要求高、或参数会变更 | 首屏需等待装载（以本项目各详情页的占位→数据渲染承接） |
| 令牌仓库（内存 Map 存模型、传 token 字符串） | 模型 > Binder 上限或含不可序列化引用 | 进程死亡即失效、多窗口/重建易踩坑、需手动清理防泄漏——**慎用**，仅作最后手段 |

默认选第一行；数据再大也优先「传 ID + 目标页装载」，其次才是参数模型扩字段，最后才考虑令牌仓库。

### 10.6 落地清单（新增一个页面的参数模型时）

1. 宿主层新建 `XxxParam implements PageParam`（含 VERSION 与 CREATOR）；
2. `Router` 加模型字段映射路径 + `openWithParam` 已通用则只加门面方法，`FinanceNavigator` 加同名接口方法；
3. 目标页 `onCreate` 按 §10.4 消费（参数优先、extras 兜底）；
4. 调用点改传模型；全量迁移完成后删除 `(code, title)` 字符串签名（本仓已完成，见 §10.7），
    深链等外部入口继续走 extras 兜底路径不受影响；
5. 补两类测试：参数-only Intent 渲染断言、门面导航参数完整性与单次启动断言（样例见 app 测试
   `stockDetailReadsPageParamOnlyIntent` / `navigatorOpenStockDetailDeliversParam`）。

### 10.7 全量迁移现状（finace-play 仓，2026-12）

全部站内跳转已切换为页面级参数模型，字符串签名已移除：

| 类别 | 参数模型 | 入口 |
|---|---|---|
| 五详情页 | Stock/Fund/Index/Futures/OptionDetailParam | `FinanceNavigator.openXxxDetail` |
| 标的统一入口 | TickerParam（Router 内分类转换为目标页参数；HK 走 EntryParam + extras 镜像） | `openTicker` |
| 文章/公告/搜索 | ArticleParam / NoticeParam / SearchParam | `openArticle/openNotice/openSearch` |
| 主页面/列表页 | EntryParam（source/tab，统一契约，页面当前忽略载荷） | `Router.openEntry`（底部导航等） |

消费侧全部为「参数优先、extras 兜底」：站内导航带参数模型，站外深链只有 extras，
两条路径同一套装载逻辑。参数-only 创建与分类分发的回归测试在 app 的 DetailEntrySmokeTest 中锁定。


## 11. Third-party attribution and redistribution

NavCore is a downstream source adaptation of Alibaba ARouter under Apache-2.0. Preserve the module LICENSE and NOTICE in both source and binary distributions. Every Java source file carries a downstream modification header; retain original upstream attribution comments. The upstream baseline and downstream changes are recorded in each module NOTICE. Do not imply Alibaba endorsement. See `docs/THIRD_PARTY_NOTICES.md`.
