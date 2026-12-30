package com.finaceplay.android.core.common;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * Defines product-specific cache freshness rules for Finance API resources.
 *
 * <p>Repository and data-client code consults this policy when deciding whether cached values
 * may be reused. It is not a generic cache implementation; generic storage mechanics live in
 * the store layer.
 */
public final class CachePolicy {
    private CachePolicy() {
    }

    /**
     * 缓存时长：登记端点查 {@link EndpointCatalog} 的类型化档位；
     * 未登记/动态拼接路径回退旧版路径分类规则（{@link EndpointCatalog#classify}），行为与旧实现等价。
     */
    public static long cacheMs(String path) {
        EndpointCatalog.CacheTier tier = EndpointCatalog.tierOf(path);
        if (tier != null) return tier.ttlMs;
        return EndpointCatalog.classify(path).ttlMs;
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
