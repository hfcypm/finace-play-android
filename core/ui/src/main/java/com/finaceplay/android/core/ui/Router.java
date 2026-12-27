package com.finaceplay.android.core.ui;

import android.content.Context;
import android.content.Intent;

import com.finaceplay.android.core.common.RouteKeys;

/**
 * 跨模块路由（字符串类名 Intent，避免 feature 间编译依赖）：
 * Activity 均在 :app 清单中显式注册（与 android-play-java 模式一致）。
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

    private Router() {
    }

    public static Intent intent(Context context, String activityClass) {
        Intent i = new Intent();
        i.setClassName(context.getPackageName(), activityClass);
        return i;
    }

    public static void start(Context context, String activityClass) {
        context.startActivity(intent(context, activityClass));
    }

    public static void start(Context context, String activityClass, String code, String title) {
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

    public static void openTicker(Context context, String thscode, String assetType, String title) {
        String target = classify(thscode, assetType);
        Intent i = intent(context, target);
        i.putExtra(RouteKeys.EXTRA_CODE, thscode == null ? "" : thscode);
        i.putExtra(RouteKeys.EXTRA_THCODE, thscode == null ? "" : thscode);
        if (title != null) i.putExtra(RouteKeys.EXTRA_TITLE, title);
        if (assetType != null) i.putExtra(RouteKeys.EXTRA_ASSET_TYPE, assetType);
        context.startActivity(i);
    }

    public static void openArticle(Context context, String encodedSeq, String url, String title) {
        Intent i = intent(context, ACT_ARTICLE);
        if (encodedSeq != null) i.putExtra(RouteKeys.EXTRA_ID, encodedSeq);
        if (url != null) i.putExtra(RouteKeys.EXTRA_URL, url);
        if (title != null) i.putExtra(RouteKeys.EXTRA_TITLE, title);
        context.startActivity(i);
    }

    public static void openNotice(Context context, String seq, String title, String url) {
        Intent i = intent(context, ACT_NOTICE);
        if (seq != null) i.putExtra(RouteKeys.EXTRA_SEQ, seq);
        if (title != null) i.putExtra(RouteKeys.EXTRA_TITLE, title);
        if (url != null) i.putExtra(RouteKeys.EXTRA_URL, url);
        context.startActivity(i);
    }
}
