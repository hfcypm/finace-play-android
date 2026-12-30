package com.finaceplay.android.core.ui;

/**
 * 全仓路由路径的唯一管理处（single source of truth）。
 *
 * 页面通过 {@code @Route(path = RoutePaths.XXX)} 注册到本表，{@link Router} 的
 * 类名→路径映射同样引用这里的常量——路径字面量只能出现在这一个类里，
 * 改名只改一处、编译期即可发现所有引用方。
 *
 * 路径约定：{@code /<group>/<name>}，group 为首段（NavCore 按首段自动分组），
 * 路径保持小写驼峰风格，与深链 host 命名对应（manifest 的 finaceplay://host
 * 深链不经过本表，仍走 extras 兜底消费）。
 
 *
 * Finance 产品 UI 与导航层：该类型属于当前 Finance 应用的页面承载、参数传递、导航适配或兼容展示组件。Activity/导航与生命周期由宿主集成，页面参数对象应保持轻量且只表达页面输入；通用可复用图表/列表能力优先沉淀在 core:uikit。该模块依赖 Finance 产品 UI 语义，不等同于宿主无关的基础 UI Framework。
 */
public final class RoutePaths {
    private RoutePaths() {
    }

    // 首页 / 行情
    public static final String DASHBOARD = "/dashboard/main";
    public static final String MARKET = "/market/main";
    public static final String WATCHLIST = "/market/watchlist";
    public static final String STOCK_DETAIL = "/stock/detail";

    // 指数 / 基金
    public static final String INDICES = "/index/main";
    public static final String INDEX_DETAIL = "/index/detail";
    public static final String FUND = "/fund/main";
    public static final String FUND_DETAIL = "/fund/detail";

    // 衍生品
    public static final String FUTURES = "/futures/main";
    public static final String FUTURES_DETAIL = "/futures/detail";
    public static final String OPTIONS = "/options/main";
    public static final String OPTION_DETAIL = "/option/detail";

    // 专题 / 资讯
    public static final String SPECIALS = "/specials/main";
    public static final String NEWS = "/news/main";
    public static final String ARTICLE = "/news/article";
    public static final String NOTICE = "/news/notice";

    // 工具页（meta）
    public static final String SEARCH = "/meta/search";
    public static final String IPO = "/meta/ipo";
    public static final String HK_IPO = "/meta/hkIpo";
    public static final String DUMP = "/meta/dump";
    public static final String API_BROWSER = "/meta/apiBrowser";
    public static final String SETTINGS = "/meta/settings";
}
