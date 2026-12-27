package com.finaceplay.android.core.common;

/** 跨模块 Intent / 参数常量（对应 Web 路由参数：/stock/[code]、/fund/[code] 等）。 */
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
