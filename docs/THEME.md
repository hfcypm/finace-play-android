# Finace Play Android 主题实现与切换

本文档记录本项目的深/浅主题（day/night）实现方式、偏好存储、启动初始化、
资源组织与两处切换入口的完整链路，并附验证方法与扩展指南。
架构总览见 [ARCHITECTURE.md](ARCHITECTURE.md)。

---

## 1. 设计要点

1. **与 Web 1:1 对齐**：主题偏好键名 `terminal_theme`、取值 `dark`/`light`、
   默认值深色，均与 Web 终端 `localStorage` 语义一致（见 `FinancePrefs` 类注释）。
2. **应用自治、固定模式**：启动时按偏好调用 `AppCompatDelegate.setDefaultNightMode`
   明确设为 `MODE_NIGHT_YES`/`MODE_NIGHT_NO`，**不跟随系统**深色模式
   （不用 `MODE_NIGHT_FOLLOW_SYSTEM`）。系统切换深色不会改变本应用，与 Web 终端行为一致。
3. **令牌双份、页面零分支**：颜色以 `fp_*` 语义令牌统一登记在
   `core:designsystem`，`values/`（浅）与 `values-night/`（深）同名双份；
   页面与样式只引用令牌名，切换靠 Android 资源限定符自动生效，业务代码无主题分支。
4. **切换即时全栈生效**：切换走 `setDefaultNightMode`，栈内 Activity 全部重建，
   不需要重启应用（P2 起的既定行为，两处入口均如此）。

## 2. 偏好存储（`core:datastore`）

文件：`core/datastore/.../FinancePrefs.java`；键名常量在
`core/common/.../RouteKeys.java`（`KEY_THEME = "terminal_theme"`）。

- 存储介质：SharedPreferences 文件 `finace_play_preferences`（`MODE_PRIVATE`），
  与自选股、基址、RPM 等偏好共用同一文件、同一访问类。
- 读取 `FinancePrefs.getTheme(ctx)`：取偏好值并归一化——`"light"` → `"light"`，
  其余一切（含缺失、非法值）→ `"dark"`（安全默认）。
- 写入 `FinancePrefs.setTheme(ctx, theme)`：`apply()` 异步落盘。
- 主题**不进入内存会话**：`applyToSession()` 只灌入基址到 `ApiSession`；
  主题的唯一消费方是 Application 启动初始化与两个切换入口。

## 3. 启动初始化（`:app` 组合根）

文件：`app/.../FinacePlayApplication.java`，`onCreate()` 开头第一段（早于主题相关的
任何 Activity 创建）：

```java
String theme = FinancePrefs.getTheme(this);
AppCompatDelegate.setDefaultNightMode(
    "light".equals(theme) ? AppCompatDelegate.MODE_NIGHT_NO : AppCompatDelegate.MODE_NIGHT_YES);
```

因为设置发生在首个 Activity 之前且 `windowBackground` 已按主题着色
（见 §4），冷启动首帧即正确主题，无闪白/闪黑跳变。

## 4. 资源层（`core:designsystem`）

主题本体：`res/values/themes.xml` 的 `Theme.FinacePlay`
（parent = `Theme.Material3.DayNight.NoActionBar`），语义属性映射到 `fp_*` 令牌，
例如 `colorPrimary → @color/fp_accent`、`colorSurface → @color/fp_card`、
`colorOnSurfaceVariant → @color/fp_text_secondary`、`colorOutline → @color/fp_line_strong`、
`android:windowBackground → @drawable/fp_bg_app`；同时声明 `chipStyle`、
`titleTextAppearance` 与透明系统栏（edge-to-edge 占位由 `FinanceActivity` 消费 insets 实现）。

颜色令牌双份对照（关键项，完整表见两文件）：

| 令牌 | 深（默认，`values-night/colors.xml`） | 浅（`values/colors.xml`） |
|---|---|---|
| `fp_bg` | `#04060B` | `#F4F6FB` |
| `fp_card` | `#0B1220` | `#FFFFFF` |
| `fp_line` / `fp_line_strong` | `#1C2536` / `#29344A` | `#E7EAF0` / `#D4D8E0` |
| `fp_text_primary` | `#E6EDF7` | `#0F172A` |
| `fp_text_secondary` | `#8B9BB4` | `#475569` |
| `fp_accent` | `#22D3EE` | `#0891B2` |
| `fp_up` / `fp_down` | `#F43F5E` / `#10B981` | `#E11D48` / `#059669` |
| `fp_gold` / `fp_error` | `#F5A623` / `#F87171` | `#B45309` / `#DC2626` |

约定与注意事项：

- **禁止在布局/代码中写死 hex 色值**：写死颜色不随主题切换，是本项目最常见的
  “某块没变色”根源。布局引用 `@color/fp_*` 或主题属性（`?attr/colorSurface` 等），
  代码取色用 `ContextCompat.getColor` 取令牌或解析主题属性。
- 涨跌色在两种模式下都保持**红涨绿跌**语义，只是明度按模式调整。
- 背景层 `fp_bg_app`（layer-list：`fp_bg` 底色 + glow 位图 + 网格 tile 位图）引用令牌
  `fp_bg` 自动切换底色；位图在 `drawable-night-nodpi/` 有夜间变体。
- 文本样式 `Fp.Text.*` 系列统一引用 `fp_text_primary/secondary` 等令牌。
- 系统栏图标明暗：`FinanceActivity.applySystemBarInsets()` 读取当前 `uiMode`
  的 night 掩码，深色用浅色图标、浅色用深色图标（`setAppearanceLightStatusBars(!night)`）。

## 5. 切换入口与流程

全仓只有两个切换入口，二者都是同一套两步动作（**落盘 + 生效缺一不可**）：

```java
FinancePrefs.setTheme(this, next);                       // ① 持久化（重启后保持）
AppCompatDelegate.setDefaultNightMode(                   // ② 当前进程立即生效
    "light".equals(next) ? AppCompatDelegate.MODE_NIGHT_NO
                         : AppCompatDelegate.MODE_NIGHT_YES);
```

1. **设置页**（`feature:meta` `SettingsActivity`）：ChipGroup `chipTheme`
   （浅色/深色两枚 Chip），页面初始化时回显当前偏好；选中回调即执行两步动作。
   代码注释明确记录：P2 起立即切换、栈内 Activity 重建，不再要求重启应用。
2. **主页工具栏**（`:app` `MainActivity` 菜单项 `action_theme`）：读取当前偏好翻转后
   执行同样两步动作，是全局的快速切换开关。

切换时序与状态影响：

- Manifest 未给任何 Activity 声明 `configChanges="uiMode"`，因此
  `setDefaultNightMode` 变化会触发**栈内全部 Activity 重建**（以新资源配置重走
  `onCreate` 装载，轮询随生命周期重启）。
- 已持久化状态（自选股、设置、基址等）不受影响；未保存的瞬时 UI 状态
  （输入框未提交文本、列表滚动位置等未做状态保存的部分）会随重建丢失——
  这是有意取舍：全栈一致性优先于保留瞬时状态。

## 6. 关联设置：字号（相邻、同页签、不同机制）

设置页同一卡片组里的字号档位（`terminal_font_size`：`sm/md/lg/xl`，因子
0.9/1.0/1.1/1.2，见 `FinancePrefs.fontFactor`）与主题相邻但机制不同，便于对照：

- 生效点在 `FinanceActivity.attachBaseContext`：读取偏好（注意——此处是直接读
  SharedPreferences 原始键，未走 `FinancePrefs.getFontSize` 的归一化校验），
  在系统无障碍 `fontScale` 基础上相对缩放后以 `createConfigurationContext` 注入。
- 设置页切换字号：`setFontSize` 落盘 + 仅 `recreate()` 当前 Activity
  （与主题的全栈重建不同），并刷新预览文案的倍率显示。

## 7. 模块落点速查

| 职责 | 文件 |
|---|---|
| 偏好读写（主题/字号/自选股/基址/RPM） | `core/datastore/.../FinancePrefs.java` |
| 偏好键名常量 | `core/common/.../RouteKeys.java`（`KEY_THEME` 等） |
| 启动初始化（固定 day/night 模式） | `app/.../FinacePlayApplication.java` |
| 主题样式与 `Fp.Text.*` | `core/designsystem/.../values/themes.xml` |
| 颜色令牌（浅/深双份） | `core/designsystem/.../values/colors.xml`、`values-night/colors.xml` |
| 窗口背景层 | `core/designsystem/.../drawable/fp_bg_app.xml` |
| 设置页切换入口（ChipGroup） | `feature/meta/.../SettingsActivity.java` |
| 主页工具栏切换入口 | `app/.../MainActivity.java`（`action_theme`） |
| 系统栏图标明暗、字号注入 | `core/ui/.../FinanceActivity.java` |

## 8. 验证方法

手工验证（无自动化主题测试，见下）：

1. 设置页与主页工具栏各切换一次：应立即全栈变色（栈底页面返回后也为新主题）。
2. 杀进程重启：主题保持（验证 `apply()` 落盘 + 启动初始化两步齐全；
   若只改其中一步，本条必失败——这正是 §5 强调两步的原因）。
3. 系统切换深色模式后进入应用：应无变化（验证固定模式、不跟随系统）。
4. 任意页面检查状态栏/导航栏图标明暗与背景匹配（验证 §4 的 icon appearance）。

已知缺口：全仓无主题切换的自动化测试。若补测，Robolectric 侧在
`DetailEntrySmokeTest` 旁用例化（`FinancePrefs.setTheme` + `shadows` 断言
Activity 重建与 `uiMode` 掩码变化）即可锁定契约。

## 9. 扩展指南

- **新增颜色**：在 `values/colors.xml` 与 `values-night/colors.xml` 中同名各加一份
  `fp_*` 令牌，页面只引用令牌名；只加一份时另一模式会回退到 default 值，
  即两模式同色、新令牌在另一模式下形同虚设（不报错、但切换无效果）。
- **新增主题档**（如“跟随系统”）：需同步改四处——`FinancePrefs.getTheme` 归一化、
  `FinacePlayApplication` 模式映射、以及两个切换入口的写入值域；
  跟随系统对应 `MODE_NIGHT_FOLLOW_SYSTEM`。
- **新增切换入口**：照抄 §5 两步动作，不要自创只调其一的写法。
- **排查“某块不变色”**：先 grep 该布局/代码里的写死 hex（`#[0-9A-Fa-f]{6,8}`），
  再查是否直接 `new Color(...)`/`Color.parseColor`；根源基本都在这两类。
