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
 * 各 feature 详情/列表页以 @Route(path) 注册到生成路由表（NavCore$$Root$$<module>），
 * 本类负责「标的分类 → 路径」映射与导航执行；NavCore 未命中或未初始化时回退到
 * 字符串类名 Intent 的旧路径（绞杀者过渡，保证深链与清单注册行为不变）。
 * 标的分类规则与 Web shell 一致：期权后缀→期权、期货交易所后缀→期货、
 * .OF→基金、.TI / 000xxx.SH / 399xxx.SZ / 899xxx.BJ→指数，其余→股票。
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

    // NavCore paths (must match @Route(path=...) on the activities; group = first segment).
    public static final String PATH_DASHBOARD = "/dashboard/main";
    public static final String PATH_MARKET = "/market/main";
    public static final String PATH_WATCHLIST = "/market/watchlist";
    public static final String PATH_STOCK_DETAIL = "/stock/detail";
    public static final String PATH_INDICES = "/index/main";
    public static final String PATH_INDEX_DETAIL = "/index/detail";
    public static final String PATH_FUND = "/fund/main";
    public static final String PATH_FUND_DETAIL = "/fund/detail";
    public static final String PATH_FUTURES = "/futures/main";
    public static final String PATH_FUTURES_DETAIL = "/futures/detail";
    public static final String PATH_OPTIONS = "/options/main";
    public static final String PATH_OPTION_DETAIL = "/option/detail";
    public static final String PATH_SPECIALS = "/specials/main";
    public static final String PATH_NEWS = "/news/main";
    public static final String PATH_ARTICLE = "/news/article";
    public static final String PATH_NOTICE = "/news/notice";
    public static final String PATH_SEARCH = "/meta/search";
    public static final String PATH_IPO = "/meta/ipo";
    public static final String PATH_HK_IPO = "/meta/hkIpo";
    public static final String PATH_DUMP = "/meta/dump";
    public static final String PATH_API_BROWSER = "/meta/apiBrowser";
    public static final String PATH_SETTINGS = "/meta/settings";

    /** Activity 全类名 → 路由路径；未登记返回 null（调用方走 Intent 回退）。 */
    public static String pathForActivity(String activityClass) {
        if (ACT_DASHBOARD.equals(activityClass)) return PATH_DASHBOARD;
        if (ACT_MARKET.equals(activityClass)) return PATH_MARKET;
        if (ACT_WATCHLIST.equals(activityClass)) return PATH_WATCHLIST;
        if (ACT_STOCK.equals(activityClass)) return PATH_STOCK_DETAIL;
        if (ACT_INDICES.equals(activityClass)) return PATH_INDICES;
        if (ACT_INDEX_DETAIL.equals(activityClass)) return PATH_INDEX_DETAIL;
        if (ACT_FUND.equals(activityClass)) return PATH_FUND;
        if (ACT_FUND_DETAIL.equals(activityClass)) return PATH_FUND_DETAIL;
        if (ACT_FUTURES.equals(activityClass)) return PATH_FUTURES;
        if (ACT_FUTURES_DETAIL.equals(activityClass)) return PATH_FUTURES_DETAIL;
        if (ACT_OPTIONS.equals(activityClass)) return PATH_OPTIONS;
        if (ACT_OPTION_DETAIL.equals(activityClass)) return PATH_OPTION_DETAIL;
        if (ACT_SPECIALS.equals(activityClass)) return PATH_SPECIALS;
        if (ACT_NEWS.equals(activityClass)) return PATH_NEWS;
        if (ACT_ARTICLE.equals(activityClass)) return PATH_ARTICLE;
        if (ACT_NOTICE.equals(activityClass)) return PATH_NOTICE;
        if (ACT_SEARCH.equals(activityClass)) return PATH_SEARCH;
        if (ACT_IPO.equals(activityClass)) return PATH_IPO;
        if (ACT_HK.equals(activityClass)) return PATH_HK_IPO;
        if (ACT_DUMP.equals(activityClass)) return PATH_DUMP;
        if (ACT_API_BROWSER.equals(activityClass)) return PATH_API_BROWSER;
        if (ACT_SETTINGS.equals(activityClass)) return PATH_SETTINGS;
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

    public static void start(Context context, String activityClass) {
        if (navigate(context, postcard(pathForActivity(activityClass)))) return;
        context.startActivity(intent(context, activityClass));
    }

    public static void start(Context context, String activityClass, String code, String title) {
        Postcard postcard = postcard(pathForActivity(activityClass));
        if (postcard != null) {
            if (code != null) postcard.withString(RouteKeys.EXTRA_CODE, code);
            if (title != null) postcard.withString(RouteKeys.EXTRA_TITLE, title);
            if (navigate(context, postcard)) return;
        }
        Intent i = intent(context, activityClass);
        if (code != null) i.putExtra(RouteKeys.EXTRA_CODE, code);
        if (title != null) i.putExtra(RouteKeys.EXTRA_TITLE, title);
        context.startActivity(i);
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
     * 已迁移页面用 PageParams.read 消费；未迁移页面不要使用本入口（只认常规 extras）。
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

    public static void openTicker(Context context, String thscode, String assetType, String title) {
        String target = classify(thscode, assetType);
        Postcard postcard = postcard(pathForActivity(target));
        if (postcard != null) {
            postcard.withString(RouteKeys.EXTRA_CODE, thscode == null ? "" : thscode);
            postcard.withString(RouteKeys.EXTRA_THCODE, thscode == null ? "" : thscode);
            if (title != null) postcard.withString(RouteKeys.EXTRA_TITLE, title);
            if (assetType != null) postcard.withString(RouteKeys.EXTRA_ASSET_TYPE, assetType);
            if (navigate(context, postcard)) return;
        }
        Intent i = intent(context, target);
        i.putExtra(RouteKeys.EXTRA_CODE, thscode == null ? "" : thscode);
        i.putExtra(RouteKeys.EXTRA_THCODE, thscode == null ? "" : thscode);
        if (title != null) i.putExtra(RouteKeys.EXTRA_TITLE, title);
        if (assetType != null) i.putExtra(RouteKeys.EXTRA_ASSET_TYPE, assetType);
        context.startActivity(i);
    }

    public static void openArticle(Context context, String encodedSeq, String url, String title) {
        Postcard postcard = postcard(PATH_ARTICLE);
        if (postcard != null) {
            if (encodedSeq != null) postcard.withString(RouteKeys.EXTRA_ID, encodedSeq);
            if (url != null) postcard.withString(RouteKeys.EXTRA_URL, url);
            if (title != null) postcard.withString(RouteKeys.EXTRA_TITLE, title);
            if (navigate(context, postcard)) return;
        }
        Intent i = intent(context, ACT_ARTICLE);
        if (encodedSeq != null) i.putExtra(RouteKeys.EXTRA_ID, encodedSeq);
        if (url != null) i.putExtra(RouteKeys.EXTRA_URL, url);
        if (title != null) i.putExtra(RouteKeys.EXTRA_TITLE, title);
        context.startActivity(i);
    }

    public static void openNotice(Context context, String seq, String title, String url) {
        Postcard postcard = postcard(PATH_NOTICE);
        if (postcard != null) {
            if (seq != null) postcard.withString(RouteKeys.EXTRA_SEQ, seq);
            if (title != null) postcard.withString(RouteKeys.EXTRA_TITLE, title);
            if (url != null) postcard.withString(RouteKeys.EXTRA_URL, url);
            if (navigate(context, postcard)) return;
        }
        Intent i = intent(context, ACT_NOTICE);
        if (seq != null) i.putExtra(RouteKeys.EXTRA_SEQ, seq);
        if (title != null) i.putExtra(RouteKeys.EXTRA_TITLE, title);
        if (url != null) i.putExtra(RouteKeys.EXTRA_URL, url);
        context.startActivity(i);
    }
}
