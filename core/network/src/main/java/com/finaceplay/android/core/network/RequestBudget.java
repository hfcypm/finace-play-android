package com.finaceplay.android.core.network;

import com.finaceplay.android.core.common.ApiError;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 每进程、每凭据摘要 60 秒窗口预算（对应 upstream.ts takeBudget）。
 * 自 FinanceApiClient 的内部类提为顶层类，逻辑与原实现逐字一致。
 */
public final class RequestBudget {
    private static final class Window {
        long expires;
        int count;
    }

    private final Map<String, Window> windows = new ConcurrentHashMap<>();
    private int limit;

    public RequestBudget(int limit) {
        this.limit = limit > 0 ? limit : 300;
    }

    /** 设置页修改 RPM 后热生效（进程内立即重设窗口上限，窗口计数保留）。 */
    public synchronized void setLimit(int newLimit) {
        if (newLimit > 0) limit = newLimit;
    }

    public synchronized int limit() {
        return limit;
    }

    public static RequestBudget fromEnvironment() {
        int limit = 300;
        String v = System.getProperty("finance.requestsPerMinute");
        if (v != null) {
            try { limit = Integer.parseInt(v.trim()); } catch (Exception ignored) { }
        }
        return new RequestBudget(limit);
    }

    public synchronized void take(String scope) throws ApiError {
        long now = System.currentTimeMillis();
        Window existing = windows.get(scope);
        if (existing != null && existing.expires > now) {
            if (++existing.count > limit) {
                throw new ApiError(ApiError.Kind.RATE, "服务端请求过于频繁，请稍后重试", 4001, null);
            }
            return;
        }
        if (windows.size() >= 512) {
            windows.entrySet().removeIf(e -> e.getValue().expires <= now);
            if (windows.size() >= 512) throw ApiError.classify(4001, null, 0, null);
        }
        Window w = new Window();
        w.expires = now + 60_000;
        w.count = 1;
        windows.put(scope, w);
    }

    public synchronized void clear() {
        windows.clear();
    }
}
