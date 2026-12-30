package com.finaceplay.android.core.data;

import com.finaceplay.android.core.common.ApiError;
import com.finaceplay.android.core.common.EventLogger;
import com.finaceplay.android.core.common.LiveState;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * 查询缓存与状态分发（对应 Web useLive/useAsyncData 的 TanStack Query 语义）：
 * - 缓存键由业务参数决定（路径 + 排序查询串 + rangeDays），时间窗口只在发请求时计算；
 * - 同键并发请求去重（pending 合并）；成功数据在 staleMs 内复用；
 * - 刷新失败时保留旧数据并置 stale（错误可重试性沿用 ApiError 分类）；
 * - restricted 与其它错误严格区分，UI 通过 LiveGate 展示明确原因，绝不用演示数据冒充真实行情。
 * 回调一律经 mainExecutor 投递（Android 端为主线程执行器，JVM 测试端为直通执行器）。
 */
public final class LiveStore {

    /** 执行一次数据加载；受检 API 错误通过 {@link ApiError} 表示。 */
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

    /**
     * 缓存条目上限（LRU）：按代码/日期组合的键长期运行不得无界增长。
     */
    static final int MAX_ENTRIES = 512;

    // 访问序 LinkedHashMap 承载 LRU，所有结构性访问由 entries 监视器保护；
    // Entry 字段仍在 synchronized(entry) 下读写，锁顺序固定为 entries -> entry。
    private final Map<String, Entry<?>> entries = new LinkedHashMap<>(64, 0.75f, true);
    private final Executor io;
    private final Executor main;
    private final EventLogger logger;

    /** 使用默认有界 IO 执行器和空操作事件记录器创建存储。 */
    public LiveStore(Executor mainExecutor) {
        this(mainExecutor, null, EventLogger.NOOP);
    }

    /** 使用默认有界 IO 执行器和给定的事件记录器创建存储。 */
    public LiveStore(Executor mainExecutor, EventLogger logger) {
        this(mainExecutor, null, logger);
    }

    /**
     * 创建回调执行器和 IO 执行器可分别注入的存储。
     * IO 执行器为 null 时使用默认有界执行器；主线程执行器为 null 时直接执行任务。
     */
    public LiveStore(Executor mainExecutor, Executor io, EventLogger logger) {
        this.io = io != null ? io : defaultIo();
        this.main = mainExecutor != null ? mainExecutor : Runnable::run;
        this.logger = logger != null ? logger : EventLogger.NOOP;
    }

    /**
     * 有界 IO 执行器：核心线程数为 4，最大线程数为 8，任务队列最多容纳 128 个任务。
     * 有意使用 AbortPolicy：由于 load() 通常由 UI 回调调用，CallerRunsPolicy 可能会在主线程执行网络 IO。
     */
    static ExecutorService defaultIo() {
        return new ThreadPoolExecutor(
                4, 8, 60L, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(128),
                r -> {
                    Thread t = new Thread(r, "finance-io");
                    t.setDaemon(true);
                    return t;
                },
                new ThreadPoolExecutor.AbortPolicy()
        );
    }

    /** 返回用于阻塞式数据获取操作的执行器。 */
    public Executor ioExecutor() {
        return io;
    }

    /**
     * 使用有界 LRU 缓存加载数据，并合并同一键的并发请求。
     * 除非 {@code force} 为 true，否则会发送仍然有效的缓存值；刷新失败时仍可使用旧数据。
     * 所有回调均通过已配置的主线程执行器分发。
     *
     * @param key 稳定的缓存标识，包含所有会改变结果的参数
     * @param fallback 没有可用缓存结果时发送的值
     * @param staleMs 缓存有效时间窗口，单位为毫秒
     * @param fetcher 在 IO 执行器上执行的操作
     * @param force 是否跳过有效缓存并请求刷新
     * @param callback 接收初始状态和最终状态的回调
     */
    public <T> void load(String key, T fallback, long staleMs, Fetcher<T> fetcher,
                         boolean force, LiveState.Callback<T> callback) {
        Entry<T> entry = entry(key, fallback);
        long now = System.currentTimeMillis();
        synchronized (entry) {
            if (!force && entry.data != null && entry.updatedAt != null && now - entry.updatedAt < staleMs) {
                T data = entry.data;
                long updatedAt = entry.updatedAt;
                logger.log("cache", "hit " + EventLogger.shortHash(key));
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
        Runnable fetchTask = () -> {
            long fetchStarted = System.currentTimeMillis();
            T result = null;
            ApiError failure = null;
            try {
                result = fetcher.fetch();
            } catch (ApiError e) {
                failure = e;
            } catch (Exception e) {
                failure = new ApiError(ApiError.Kind.NETWORK, "行情服务暂不可用");
            }
            long fetchMs = System.currentTimeMillis() - fetchStarted;
            if (failure == null) {
                logger.log("cache", "done " + EventLogger.shortHash(key) + " ms=" + fetchMs);
            } else {
                logger.log("cache", "error " + EventLogger.shortHash(key) + " kind=" + failure.kind + " ms=" + fetchMs);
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
        };
        try {
            io.execute(fetchTask);
        } catch (RejectedExecutionException rejected) {
            ApiError failure = new ApiError(ApiError.Kind.NETWORK, "请求队列繁忙，请稍后重试");
            List<LiveState.Callback<T>> cbs;
            LiveState<T> state;
            synchronized (entry) {
                entry.pending = false;
                cbs = new ArrayList<>(entry.callbacks);
                entry.callbacks.clear();
                entry.error = failure;
                state = entry.data != null
                        ? LiveState.stale(entry.data, failure, entry.updatedAt)
                        : LiveState.error(fallback, failure);
            }
            LiveState<T> emit = state;
            for (LiveState.Callback<T> cb : cbs) {
                main.execute(() -> cb.onResult(emit));
            }
        }
    }

    /**
     * 一次性取数（快讯增量刷新/翻页等不走缓存的请求），仍经 IO 执行并回主线程。
     * 执行一次性取数，不读取或写入键控缓存。
     */
    public <T> void fetchOnce(Fetcher<T> fetcher, LiveState.Callback<T> callback) {
        try {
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
        } catch (RejectedExecutionException rejected) {
            ApiError err = new ApiError(ApiError.Kind.NETWORK, "请求队列繁忙，请稍后重试");
            main.execute(() -> callback.onResult(LiveState.error(null, err)));
        }
    }

    /** 移除所有键以给定前缀开头的缓存条目。 */
    public void invalidate(String keyPrefix) {
        synchronized (entries) {
            entries.keySet().removeIf(k -> k.startsWith(keyPrefix));
        }
        logger.log("cache", "invalidate-prefix " + EventLogger.shortHash(keyPrefix));
    }

    /** 移除所有缓存条目；正在执行的数据获取回调仍可能完成。 */
    public void invalidateAll() {
        synchronized (entries) {
            entries.clear();
        }
        logger.log("cache", "invalidate-all");
    }

    @SuppressWarnings("unchecked")
    private <T> Entry<T> entry(String key, T fallback) {
        synchronized (entries) {
            Entry<T> e = (Entry<T>) entries.get(key);
            if (e == null) {
                e = new Entry<>();
                e.fallback = fallback;
                entries.put(key, e);
                while (entries.size() > MAX_ENTRIES) {
                    String eldest = entries.keySet().iterator().next();
                    entries.remove(eldest);
                }
            }
            return e;
        }
    }
}
