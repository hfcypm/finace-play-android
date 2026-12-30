package com.finaceplay.android.core.common;

/**
 * Finance 页面传递导航参数时共用的参数键常量。
 *
 * <p>集中管理参数键可确保调用方与目标页面保持一致；这些键属于产品导航契约，与可选的 NavCore 框架 API 不同。
 */
public final class RouteKeys {
    public static final String EXTRA_CODE = "code";
    public static final String EXTRA_THCODE = "thscode";
    public static final String EXTRA_TITLE = "title";
    public static final String EXTRA_URL = "url";
    public static final String EXTRA_SEQ = "seq";
    public static final String EXTRA_ID = "id";
    public static final String EXTRA_TAB = "tab";
    public static final String EXTRA_QUERY = "query";
    public static final String EXTRA_ASSET_TYPE = "asset_type";

    /** 本地存储键名（与 Web localStorage 键 1:1 同名） */
    public static final String KEY_THEME = "terminal_theme";
    public static final String KEY_FONT_SIZE = "terminal_font_size";
    public static final String KEY_WATCHLIST = "terminal_watchlist";

    private RouteKeys() {
    }
}
