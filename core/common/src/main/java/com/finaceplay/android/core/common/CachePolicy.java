package com.finaceplay.android.core.common;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * 查询缓存与轮询策略（1:1 移植自 fiance-play src/core/query/policy.ts）。
 */
public final class CachePolicy {
    private CachePolicy() {
    }

    public static long cacheMs(String path) {
        if (path.matches("(?s).*/calendar/.*") || path.contains("/tickers/list")) return 12L * 3600_000L;
        if (path.matches("(?s).*/financials/.*") || path.matches("(?s).*/portfolio/.*")
            || path.matches("(?s).*/profile/.*") || path.matches("(?s).*/managers/.*")) return 3600_000L;
        if (path.contains("historical") || path.endsWith("/daily") || path.endsWith("/performance/nav")) return 300_000L;
        return 15_000L;
    }

    public static boolean allowAutoRefresh(ApiError error) {
        return error == null || error.isRetryable();
    }

    /** 滚动时间窗口只在真正发请求时计算，不进入查询键。 */
    public static long[] resolveRange(int days) {
        return resolveRange(days, System.currentTimeMillis());
    }

    public static long[] resolveRange(int days, long end) {
        return new long[]{end - days * 86400_000L, end};
    }

    /**
     * 只节流 A 股轮询：北京时间工作日 09:15–11:35 / 13:00–15:05 之外降频到
     * 距下一时段或 15 分钟上限；期货与 7x24 快讯保持调用方节奏。
     * 返回 -1 表示不自动刷新。
     */
    public static long refreshInterval(String path, long requested) {
        return refreshInterval(path, requested, System.currentTimeMillis());
    }

    public static long refreshInterval(String path, long requested, long now) {
        if (requested <= 0) return -1;
        if (path == null || !(path.startsWith("/api/a-share/") || path.startsWith("/api/a-share-index/")
            || path.startsWith("a-share:") || path.startsWith("idx-const-quotes:"))) {
            return requested;
        }
        Calendar local = Calendar.getInstance(TimeZone.getTimeZone("GMT+8"));
        local.setTimeInMillis(now);
        int minutes = local.get(Calendar.HOUR_OF_DAY) * 60 + local.get(Calendar.MINUTE);
        int dow = local.get(Calendar.DAY_OF_WEEK);
        boolean weekday = dow >= Calendar.MONDAY && dow <= Calendar.FRIDAY;
        boolean active = (minutes >= 555 && minutes <= 695) || (minutes >= 780 && minutes <= 905);
        if (weekday && active) return requested;
        int untilNext = 1440 + 555 - minutes;
        for (int s : new int[]{555, 780}) {
            if (s > minutes) { untilNext = s - minutes; break; }
        }
        return Math.max(requested, Math.min(15 * 60_000L, untilNext * 60_000L));
    }
}
