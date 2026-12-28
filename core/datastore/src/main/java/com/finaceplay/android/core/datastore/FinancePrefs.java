package com.finaceplay.android.core.datastore;

import android.content.Context;
import android.content.SharedPreferences;

import com.finaceplay.android.core.common.ApiSession;
import com.finaceplay.android.core.common.RouteKeys;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;

/**
 * 本地偏好（对应 Web localStorage 语义，键名 1:1）：
 * - terminal_theme: "dark"（默认）/ "light"
 * - terminal_font_size: sm/md（默认）/lg/xl，因子 0.9/1/1.1/1.2
 * - terminal_watchlist: JSON 字符串数组（去重）
 * - finance_base_url: 上游服务地址（非敏感配置，对应服务端 FINANCE_API_BASE_URL）
 * 客户端 API Key 仅存内存会话（ApiSession，sessionStorage 语义），绝不写入本存储。
 */
public final class FinancePrefs {
    public static final String PREFS_NAME = "finace_play_preferences";
    private static final String KEY_BASE_URL = "finance_base_url";
    private static final String KEY_REQUESTS_PER_MINUTE = "finance_requests_per_minute";
    private static final Type STRING_LIST = new TypeToken<List<String>>() { }.getType();
    private static final Gson GSON = new Gson();

    private FinancePrefs() {
    }

    public static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static String getTheme(Context context) {
        String v = prefs(context).getString(RouteKeys.KEY_THEME, "dark");
        return "light".equals(v) ? "light" : "dark";
    }

    public static void setTheme(Context context, String theme) {
        prefs(context).edit().putString(RouteKeys.KEY_THEME, theme).apply();
    }

    public static String getFontSize(Context context) {
        String v = prefs(context).getString(RouteKeys.KEY_FONT_SIZE, "md");
        return fontFactor(v) > 0 ? v : "md";
    }

    public static void setFontSize(Context context, String size) {
        prefs(context).edit().putString(RouteKeys.KEY_FONT_SIZE, size).apply();
    }

    public static float fontFactor(String size) {
        if ("sm".equals(size)) return 0.9f;
        if ("lg".equals(size)) return 1.1f;
        if ("xl".equals(size)) return 1.2f;
        if ("md".equals(size)) return 1.0f;
        return -1;
    }

    public static List<String> getWatchlist(Context context) {
        String raw = prefs(context).getString(RouteKeys.KEY_WATCHLIST, "[]");
        try {
            List<String> parsed = GSON.fromJson(raw, STRING_LIST);
            if (parsed == null) return new ArrayList<>();
            List<String> out = new ArrayList<>();
            for (String s : parsed) {
                if (s != null && !s.isEmpty() && !out.contains(s)) out.add(s);
            }
            return out;
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private static void setWatchlist(Context context, List<String> codes) {
        prefs(context).edit().putString(RouteKeys.KEY_WATCHLIST, GSON.toJson(codes)).apply();
    }

    public static boolean hasWatchlist(Context context, String code) {
        return getWatchlist(context).contains(code);
    }

    public static void addWatchlist(Context context, String code) {
        if (code == null || code.isEmpty()) return;
        List<String> current = getWatchlist(context);
        if (!current.contains(code)) {
            current.add(code);
            setWatchlist(context, current);
        }
    }

    public static void removeWatchlist(Context context, String code) {
        List<String> current = getWatchlist(context);
        if (current.remove(code)) setWatchlist(context, current);
    }

    public static boolean toggleWatchlist(Context context, String code) {
        if (hasWatchlist(context, code)) {
            removeWatchlist(context, code);
            return false;
        }
        addWatchlist(context, code);
        return true;
    }

    public static void clearWatchlist(Context context) {
        setWatchlist(context, new ArrayList<>());
    }

    public static String getBaseUrl(Context context) {
        String v = prefs(context).getString(KEY_BASE_URL, ApiSession.DEFAULT_BASE_URL);
        if (v == null || v.trim().isEmpty() || v.contains(ApiSession.PLACEHOLDER_HOST)) {
            return ApiSession.DEFAULT_BASE_URL;
        }
        return v.trim();
    }

    /** 保存基址并返回是否合法（P0：非法地址拒绝落盘/生效，设置页据此提示用户）。 */
    public static boolean setBaseUrl(Context context, String url) {
        String normalized = ApiSession.normalizeBaseUrl(url);
        if (normalized == null) return false;
        prefs(context).edit().putString(KEY_BASE_URL, normalized).apply();
        ApiSession.setBaseUrl(normalized);
        return true;
    }

    public static int getRequestsPerMinute(Context context) {
        int v = prefs(context).getInt(KEY_REQUESTS_PER_MINUTE, 300);
        return v > 0 ? v : 300;
    }

    public static void setRequestsPerMinute(Context context, int value) {
        if (value > 0) prefs(context).edit().putInt(KEY_REQUESTS_PER_MINUTE, value).apply();
    }

    /** 应用启动时把持久化配置灌入内存会话（主题由 Application 调用前完成）。 */
    public static void applyToSession(Context context) {
        ApiSession.setBaseUrl(getBaseUrl(context));
    }
}
