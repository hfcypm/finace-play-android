package com.finaceplay.android.core.ui;

import android.content.Context;
import android.content.Intent;

import io.navcore.router.PageParam;
import io.navcore.router.PageParams;
import io.navcore.router.facade.Postcard;
import io.navcore.router.facade.callback.NavigationCallback;
import io.navcore.router.launcher.NavCore;
import com.finaceplay.android.core.common.RouteKeys;

/**
 * 跨模块路由（NavCore 源码级内嵌驱动，见 core/router-api/NOTICE）：
 * 各 feature 详情/列表页以 @Route(path = RoutePaths.XXX) 注册到生成路由表（NavCore$$Root$$<module>），
 * 路径字面量统一登记在 {@link RoutePaths}（唯一管理处）；本类负责「标的分类 → 路径」
 * 映射与导航执行；NavCore 未命中或未初始化时回退到
 * 字符串类名 Intent 的旧路径（绞杀者过渡，保证深链与清单注册行为不变）。
 * 标的分类规则与 Web shell 一致：期权后缀→期权、期货交易所后缀→期货、
 * .OF→基金、.TI / 000xxx.SH / 399xxx.SZ / 899xxx.BJ→指数，其余→股票。
 
 *
 * Finance 产品 UI 与导航层：该类型属于当前 Finance 应用的页面承载、参数传递、导航适配或兼容展示组件。Activity/导航与生命周期由宿主集成，页面参数对象应保持轻量且只表达页面输入；通用可复用图表/列表能力优先沉淀在 core:uikit。该模块依赖 Finance 产品 UI 语义，不等同于宿主无关的基础 UI Framework。
 */
public final class Router {
    public static final String ACT_DASHBOARD = "com.finaceplay.android.feature.dashboard.DashboardActivity";
    public static final String ACT_MARKET = "com.finaceplay.android.feature.market.MarketActivity";
    public static final String ACT_WATCHLIST = "com.finaceplay.android.feature.market.WatchlistActivity";
    public static final String ACT_STOCK = "com.finaceplay.android.feature.stock.StockDetailActivity";
    public static final String ACT_INDICES = "com.finaceplay.android.feature.indices.IndicesActivity";
    public static final String ACT_INDEX_DETAIL = "com.finaceplay.android.feature.indices.IndexDetailActivity";
    public static final String ACT_FUND = "com.finaceplay.android.feature.fund.FundActivity";
    public static final String ACT_FUND_DETAIL = "com.finaceplay.android.feature.fund.FundDetailActivity";
    public static final String ACT_FUTURES = "com.finaceplay.android.feature.derivatives.FuturesActivity";
    public static final String ACT_FUTURES_DETAIL = "com.finaceplay.android.feature.derivatives.FuturesDetailActivity";
    public static final String ACT_OPTIONS = "com.finaceplay.android.feature.derivatives.OptionsActivity";
    public static final String ACT_OPTION_DETAIL = "com.finaceplay.android.feature.derivatives.OptionDetailActivity";
    public static final String ACT_SPECIALS = "com.finaceplay.android.feature.specials.SpecialsActivity";
    public static final String ACT_NEWS = "com.finaceplay.android.feature.news.NewsActivity";
    public static final String ACT_ARTICLE = "com.finaceplay.android.feature.news.ArticleActivity";
    public static final String ACT_NOTICE = "com.finaceplay.android.feature.news.NoticeActivity";
    public static final String ACT_SEARCH = "com.finaceplay.android.feature.meta.SearchActivity";
    public static final String ACT_IPO = "com.finaceplay.android.feature.meta.IpoActivity";
    public static final String ACT_HK = "com.finaceplay.android.feature.meta.HkIpoActivity";
    public static final String ACT_DUMP = "com.finaceplay.android.feature.meta.DumpActivity";
    public static final String ACT_API_BROWSER = "com.finaceplay.android.feature.meta.ApiBrowserActivity";
    public static final String ACT_SETTINGS = "com.finaceplay.android.feature.meta.SettingsActivity";

    /** Activity 全类名 → 路由路径；未登记返回 null（调用方走 Intent 回退）。 */
    public static String pathForActivity(String activityClass) {
        if (ACT_DASHBOARD.equals(activityClass)) return RoutePaths.DASHBOARD;
        if (ACT_MARKET.equals(activityClass)) return RoutePaths.MARKET;
        if (ACT_WATCHLIST.equals(activityClass)) return RoutePaths.WATCHLIST;
        if (ACT_STOCK.equals(activityClass)) return RoutePaths.STOCK_DETAIL;
        if (ACT_INDICES.equals(activityClass)) return RoutePaths.INDICES;
        if (ACT_INDEX_DETAIL.equals(activityClass)) return RoutePaths.INDEX_DETAIL;
        if (ACT_FUND.equals(activityClass)) return RoutePaths.FUND;
        if (ACT_FUND_DETAIL.equals(activityClass)) return RoutePaths.FUND_DETAIL;
        if (ACT_FUTURES.equals(activityClass)) return RoutePaths.FUTURES;
        if (ACT_FUTURES_DETAIL.equals(activityClass)) return RoutePaths.FUTURES_DETAIL;
        if (ACT_OPTIONS.equals(activityClass)) return RoutePaths.OPTIONS;
        if (ACT_OPTION_DETAIL.equals(activityClass)) return RoutePaths.OPTION_DETAIL;
        if (ACT_SPECIALS.equals(activityClass)) return RoutePaths.SPECIALS;
        if (ACT_NEWS.equals(activityClass)) return RoutePaths.NEWS;
        if (ACT_ARTICLE.equals(activityClass)) return RoutePaths.ARTICLE;
        if (ACT_NOTICE.equals(activityClass)) return RoutePaths.NOTICE;
        if (ACT_SEARCH.equals(activityClass)) return RoutePaths.SEARCH;
        if (ACT_IPO.equals(activityClass)) return RoutePaths.IPO;
        if (ACT_HK.equals(activityClass)) return RoutePaths.HK_IPO;
        if (ACT_DUMP.equals(activityClass)) return RoutePaths.DUMP;
        if (ACT_API_BROWSER.equals(activityClass)) return RoutePaths.API_BROWSER;
        if (ACT_SETTINGS.equals(activityClass)) return RoutePaths.SETTINGS;
        return null;
    }

    private static Postcard postcard(String path) {
        if (path == null) return null;
        try {
            return NavCore.getInstance().build(path);
        } catch (Exception ignored) {
            return null;
        }
    }

    /**
     * @return true 表示已由 NavCore 打开目标页；false 表示应走 Intent 回退。
     * 注意：NavCore 的 navigation() 对 Activity 目标成功也返回 null（拦截器异步路径），
     * 成功与否只能看回调：onArrival=已启动，onLost/onInterrupt=未命中。
     * 无拦截器时整条链同步执行（UI 线程调用），onArrival 在本次调用内即触发。
     */
    private static boolean navigate(Context context, Postcard postcard) {
        if (postcard == null) return false;
        final boolean[] arrived = {false};
        final boolean[] lost = {false};
        try {
            postcard.navigation(context, new NavigationCallback() {
                @Override public void onFound(Postcard p) { }
                @Override public void onLost(Postcard p) { lost[0] = true; }
                @Override public void onArrival(Postcard p) { arrived[0] = true; }
                @Override public void onInterrupt(Postcard p) { lost[0] = true; }
            });
        } catch (Exception ignored) {
            return false;
        }
        return arrived[0] && !lost[0];
    }

    private Router() {
    }

    public static Intent intent(Context context, String activityClass) {
        Intent i = new Intent();
        i.setClassName(context.getPackageName(), activityClass);
        return i;
    }

    /** 主页面/列表页入口：统一 EntryParam 契约（来源/入口位）。 */
    public static void openEntry(Context context, String activityClass, EntryParam param) {
        openWithParam(context, activityClass, param != null ? param : EntryParam.of("entry"));
    }

    public static String classify(String thscode, String assetType) {
        String code = thscode == null ? "" : thscode.trim().toUpperCase();
        String type = assetType == null ? "" : assetType.toLowerCase();
        if (type.contains("option") || type.contains("期权")) return ACT_OPTION_DETAIL;
        if (type.contains("futures") || type.contains("期货")) return ACT_FUTURES_DETAIL;
        if (type.contains("fund") || type.contains("基金") || code.endsWith(".OF")) return ACT_FUND_DETAIL;
        if (type.contains("hk") || type.contains("港股")) return ACT_HK;
        if (type.contains("index") || type.contains("指数") || isIndexCode(code)) return ACT_INDEX_DETAIL;
        if (code.matches(".*\\.(SHF|DCE|CFE|CZC|INE|GFEX)$")) return ACT_FUTURES_DETAIL;
        if (code.endsWith(".TI")) return ACT_INDEX_DETAIL;
        return ACT_STOCK;
    }

    public static boolean isIndexCode(String code) {
        if (code == null) return false;
        String c = code.trim().toUpperCase();
        return c.matches("000\\d{3}\\.SH|399\\d{3}\\.SZ|899\\d{3}\\.BJ|932\\d{3}\\.(SH|SZ|BJ)|\\d{6}\\.TI");
    }

    /**
     * 页面级模型参数导航（类型安全）：经参数传递整屏快照。
     * 未命中路由时回退 Intent（同样携带参数），保证与旧路径行为一致。
     * 页面统一用 PageParams.read 消费参数（深链等外部入口无参数时回退 extras）。
     */
    public static void openWithParam(Context context, String activityClass, PageParam param) {
        Postcard postcard = postcard(pathForActivity(activityClass));
        if (postcard != null && param != null) {
            PageParams.write(postcard, param);
            if (navigate(context, postcard)) return;
        }
        Intent i = intent(context, activityClass);
        PageParams.write(i, param);
        context.startActivity(i);
    }

    /** 个股详情参数模型的快捷入口。 */
    public static void openStockDetail(Context context, StockDetailParam param) {
        openWithParam(context, ACT_STOCK, param);
    }

    /**
     * 标的入口（参数模型版）：按 classify 分发到目标详情页并转换为目标页的参数模型。
     * HK 等列表页目标走 EntryParam 统一契约，并镜像 code/title extras 兜底。
     */
    public static void openTicker(Context context, TickerParam param) {
        if (param == null) return;
        String target = classify(param.thscode, param.assetType);
        PageParam targetParam;
        if (ACT_STOCK.equals(target)) {
            targetParam = new StockDetailParam(param.thscode, param.title, param.assetType);
        } else if (ACT_FUND_DETAIL.equals(target)) {
            targetParam = new FundDetailParam(param.thscode, param.title);
        } else if (ACT_INDEX_DETAIL.equals(target)) {
            targetParam = new IndexDetailParam(param.thscode, param.title);
        } else if (ACT_FUTURES_DETAIL.equals(target)) {
            targetParam = new FuturesDetailParam(param.thscode, param.title);
        } else if (ACT_OPTION_DETAIL.equals(target)) {
            targetParam = new OptionDetailParam(param.thscode, param.title);
        } else {
            // 列表页目标（ACT_HK）：EntryParam + code/title extras 镜像。
            Postcard postcard = postcard(pathForActivity(target));
            if (postcard != null) {
                PageParams.write(postcard, EntryParam.of("ticker"));
                postcard.withString(RouteKeys.EXTRA_CODE, param.thscode);
                postcard.withString(RouteKeys.EXTRA_TITLE, param.title);
                if (navigate(context, postcard)) return;
            }
            Intent i = intent(context, target);
            PageParams.write(i, EntryParam.of("ticker"));
            i.putExtra(RouteKeys.EXTRA_CODE, param.thscode);
            i.putExtra(RouteKeys.EXTRA_TITLE, param.title);
            context.startActivity(i);
            return;
        }
        openWithParam(context, target, targetParam);
    }

    public static void openArticle(Context context, ArticleParam param) {
        openWithParam(context, ACT_ARTICLE, param);
    }

    public static void openNotice(Context context, NoticeParam param) {
        openWithParam(context, ACT_NOTICE, param);
    }
}
