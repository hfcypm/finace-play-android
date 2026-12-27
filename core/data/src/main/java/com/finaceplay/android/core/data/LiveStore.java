package com.finaceplay.android.core.data;

import com.finaceplay.android.core.common.ApiError;
import com.finaceplay.android.core.common.LiveState;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * 查询缓存与状态分发（对应 Web useLive/useAsyncData 的 TanStack Query 语义）：
 * - 缓存键由业务参数决定（路径 + 排序查询串 + rangeDays），时间窗口只在发请求时计算；
 * - 同键并发请求去重（pending 合并）；成功数据在 staleMs 内复用；
 * - 刷新失败时保留旧数据并置 stale（错误可重试性沿用 ApiError 分类）；
 * - restricted 与其它错误严格区分，UI 通过 LiveGate 展示明确原因，绝不用演示数据冒充真实行情。
 * 回调一律经 mainExecutor 投递（Android 端为主线程执行器，JVM 测试端为直通执行器）。
 */
public final class LiveStore {

    public interface Fetcher<T> {
        T fetch() throws ApiError;
    }

    private static final class Entry<T> {
        T data;
        Long updatedAt;
        ApiError error;
        boolean pending;
        List<LiveState.Callback<T>> callbacks = new ArrayList<>();
        T fallback;
    }

    private final Map<String, Entry<?>> entries = new ConcurrentHashMap<>();
    private final Executor io;
    private final Executor main;

    public LiveStore(Executor mainExecutor) {
        this.io = Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "finance-io");
            t.setDaemon(true);
            return t;
        });
        this.main = mainExecutor != null ? mainExecutor : Runnable::run;
    }

    public Executor ioExecutor() {
        return io;
    }

    public <T> void load(String key, T fallback, long staleMs, Fetcher<T> fetcher,
                         boolean force, LiveState.Callback<T> callback) {
        Entry<T> entry = entry(key, fallback);
        long now = System.currentTimeMillis();
        synchronized (entry) {
            if (!force && entry.data != null && entry.updatedAt != null && now - entry.updatedAt < staleMs) {
                T data = entry.data;
                long updatedAt = entry.updatedAt;
                main.execute(() -> callback.onResult(LiveState.live(data, updatedAt)));
                return;
            }
            // 先发当前状态（加载中/旧数据），再登记回调等待结果
            LiveState<T> initial;
            if (entry.data != null && entry.updatedAt != null) {
                initial = new LiveState<>(entry.data,
                    entry.error != null && entry.error.isRetryable() ? LiveState.Status.STALE : LiveState.Status.LIVE,
                    entry.error == null ? null : entry.error.getMessage(), true, entry.updatedAt);
            } else if (entry.data != null) {
                initial = new LiveState<>(entry.data, LiveState.Status.LOADING, null, true, null);
            } else {
                initial = LiveState.loading(fallback);
            }
            main.execute(() -> callback.onResult(initial));
            if (entry.pending) {
                entry.callbacks.add(callback);
                return;
            }
            entry.pending = true;
            entry.callbacks.add(callback);
        }
        io.execute(() -> {
            T result = null;
            ApiError failure = null;
            try {
                result = fetcher.fetch();
            } catch (ApiError e) {
                failure = e;
            } catch (Exception e) {
                failure = new ApiError(ApiError.Kind.NETWORK, "行情服务暂不可用");
            }
            List<LiveState.Callback<T>> cbs;
            LiveState<T> state;
            synchronized (entry) {
                entry.pending = false;
                cbs = new ArrayList<>(entry.callbacks);
                entry.callbacks.clear();
                if (failure == null) {
                    entry.data = result;
                    entry.updatedAt = System.currentTimeMillis();
                    entry.error = null;
                    state = LiveState.live(result, entry.updatedAt);
                } else {
                    entry.error = failure;
                    if (entry.data != null) {
                        state = LiveState.stale(entry.data, failure, entry.updatedAt);
                    } else {
                        state = LiveState.error(fallback, failure);
                    }
                }
            }
            LiveState<T> emit = state;
            for (LiveState.Callback<T> cb : cbs) {
                main.execute(() -> cb.onResult(emit));
            }
        });
    }

    /** 一次性取数（快讯增量刷新/翻页等不走缓存的请求），仍经 IO 执行并回主线程。 */
    public <T> void fetchOnce(Fetcher<T> fetcher, LiveState.Callback<T> callback) {
        io.execute(() -> {
            try {
                T result = fetcher.fetch();
                long now = System.currentTimeMillis();
                main.execute(() -> callback.onResult(LiveState.live(result, now)));
            } catch (ApiError e) {
                main.execute(() -> callback.onResult(LiveState.error(null, e)));
            } catch (Exception e) {
                ApiError err = new ApiError(ApiError.Kind.NETWORK, "行情服务暂不可用");
                main.execute(() -> callback.onResult(LiveState.error(null, err)));
            }
        });
    }

    public void invalidate(String keyPrefix) {
        entries.keySet().removeIf(k -> k.startsWith(keyPrefix));
    }

    public void invalidateAll() {
        entries.clear();
    }

    @SuppressWarnings("unchecked")
    private <T> Entry<T> entry(String key, T fallback) {
        return (Entry<T>) entries.computeIfAbsent(key, k -> {
            Entry<T> e = new Entry<>();
            e.fallback = fallback;
            return e;
        });
    }
}
