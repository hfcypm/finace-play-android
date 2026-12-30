package com.finaceplay.android.core.data;

import com.finaceplay.android.core.common.ApiError;
import com.finaceplay.android.core.common.EventLogger;
import com.finaceplay.android.core.common.LiveState;
import com.finaceplay.android.core.kernel.state.DataState;
import com.finaceplay.android.core.store.DataStore;

import java.util.Objects;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Finance compatibility facade over the host-neutral DataStore.
 *
 * <p>This class deliberately retains the existing Finance API and semantics:
 * a 512-entry LRU, prefix invalidation, wall-clock rollback freshness,
 * non-reusable null values, first-subscriber fallback on a shared failed load,
 * Finance error mapping, and LiveState presentation states.
 *
 * <p>New hosts should depend directly on DataStore<K, T, E> and supply their
 * own cache, error, callback and diagnostics policies. This facade is retained
 * for existing Finance repositories and UI call sites.
 */
public final class LiveStore {

    /** Executes one Finance data load; API failures retain their structured type. */
    public interface Fetcher<T> {
        T fetch() throws ApiError;
    }

    /** Historical Finance cache capacity. */
    static final int MAX_ENTRIES = 512;

    private final Executor io;
    private final Executor main;
    private final EventLogger logger;
    private final DataStore<String, Object, ApiError> store;

    /** Uses the historical bounded IO executor and a no-op event logger. */
    public LiveStore(Executor mainExecutor) {
        this(mainExecutor, null, EventLogger.NOOP);
    }

    /** Uses the historical bounded IO executor and the supplied event logger. */
    public LiveStore(Executor mainExecutor, EventLogger logger) {
        this(mainExecutor, null, logger);
    }

    /**
     * Creates the compatibility facade with injectable IO and callback executors.
     * A null IO executor selects the historical bounded pool; a null callback
     * executor dispatches callbacks inline, matching the old implementation.
     */
    public LiveStore(Executor mainExecutor, Executor io, EventLogger logger) {
        this.io = io != null ? io : defaultIo();
        this.main = mainExecutor != null ? mainExecutor : Runnable::run;
        this.logger = logger != null ? logger : EventLogger.NOOP;

        DataStore.CachePolicy<Object> financeCachePolicy = new DataStore.CachePolicy<Object>() {
            @Override public boolean shouldCache(Object value) {
                return value != null;
            }

            @Override public boolean isFresh(long now, long updatedAt, long ttl) {
                // Preserve the legacy wall-clock rollback behavior.
                return now - updatedAt < ttl;
            }

            @Override public boolean exposeFailureOnFreshHit() {
                // Legacy LiveStore reports a fresh cached value as LIVE even
                // after a previous refresh failure.
                return false;
            }
        };

        this.store = new DataStore<>(
                this.io,
                this.main,
                DataStore.TimeSource.system(),
                MAX_ENTRIES,
                failure -> {
                    if (failure instanceof ApiError) return (ApiError) failure;
                    if (failure instanceof RejectedExecutionException) {
                        return new ApiError(ApiError.Kind.NETWORK, "请求队列繁忙，请稍后重试");
                    }
                    return new ApiError(ApiError.Kind.NETWORK, "行情服务暂不可用");
                },
                new DataStore.Diagnostics<String>() {
                    @Override public void onCacheHit(String key) {
                        LiveStore.this.logger.log("cache", "hit " + EventLogger.shortHash(key));
                    }

                    @Override public void onLoadSucceeded(String key, long durationMillis) {
                        LiveStore.this.logger.log(
                                "cache", "done " + EventLogger.shortHash(key) + " ms=" + durationMillis);
                    }

                    @Override public void onLoadFailed(String key, long durationMillis, Exception failure) {
                        ApiError mapped = failure instanceof ApiError
                                ? (ApiError) failure
                                : failure instanceof RejectedExecutionException
                                        ? new ApiError(ApiError.Kind.NETWORK, "请求队列繁忙，请稍后重试")
                                        : new ApiError(ApiError.Kind.NETWORK, "行情服务暂不可用");
                        LiveStore.this.logger.log(
                                "cache", "error " + EventLogger.shortHash(key)
                                        + " kind=" + mapped.kind + " ms=" + durationMillis);
                    }
                },
                financeCachePolicy,
                (firstFallback, currentFallback) -> firstFallback);
    }

    /**
     * Historical bounded IO executor: 4 core / 8 max threads and a 128-task
     * queue. AbortPolicy avoids running blocking IO on the caller thread.
     */
    static ExecutorService defaultIo() {
        return new ThreadPoolExecutor(
                4, 8, 60L, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(128),
                runnable -> {
                    Thread thread = new Thread(runnable, "finance-io");
                    thread.setDaemon(true);
                    return thread;
                },
                new ThreadPoolExecutor.AbortPolicy());
    }

    /** Returns the executor used for blocking fetch operations. */
    public Executor ioExecutor() {
        return io;
    }

    /**
     * Loads through the shared DataStore engine and maps neutral state into the
     * existing Finance LiveState contract.
     */
    @SuppressWarnings("unchecked")
    public <T> void load(String key, T fallback, long staleMs, Fetcher<T> fetcher,
                         boolean force, LiveState.Callback<T> callback) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(fetcher, "fetcher");
        Objects.requireNonNull(callback, "callback");
        store.load(
                key,
                fallback,
                staleMs,
                fetcher::fetch,
                force,
                state -> callback.onResult(toLiveState((DataState<T, ApiError>) (DataState<?, ?>) state)));
    }

    /** Performs a one-shot fetch without reading or populating the keyed cache. */
    @SuppressWarnings("unchecked")
    public <T> void fetchOnce(Fetcher<T> fetcher, LiveState.Callback<T> callback) {
        Objects.requireNonNull(fetcher, "fetcher");
        Objects.requireNonNull(callback, "callback");
        store.fetchOnce(null, fetcher::fetch,
                state -> callback.onResult(toLiveState((DataState<T, ApiError>) (DataState<?, ?>) state)));
    }

    /** Removes every cache key beginning with the supplied Finance key prefix. */
    public void invalidate(String keyPrefix) {
        Objects.requireNonNull(keyPrefix, "keyPrefix");
        store.invalidateMatching(key -> key.startsWith(keyPrefix));
        logger.log("cache", "invalidate-prefix " + EventLogger.shortHash(keyPrefix));
    }

    /** Removes all cache entries; already submitted fetch callbacks may still complete. */
    public void invalidateAll() {
        store.invalidateAll();
        logger.log("cache", "invalidate-all");
    }

    private static <T> LiveState<T> toLiveState(DataState<T, ApiError> state) {
        ApiError failure = state.failure;
        switch (state.status) {
            case IDLE:
                return LiveState.idle(state.data);
            case LOADING:
                if (state.updatedAt == null) {
                    return LiveState.loading(state.data);
                }
                LiveState.Status loadingStatus = failure != null && failure.isRetryable()
                        ? LiveState.Status.STALE : LiveState.Status.LIVE;
                return new LiveState<>(
                        state.data,
                        loadingStatus,
                        failure == null ? null : failure.getMessage(),
                        failure,
                        true,
                        state.updatedAt);
            case SUCCESS:
                return LiveState.live(state.data, state.updatedAt == null
                        ? System.currentTimeMillis() : state.updatedAt);
            case STALE:
                return LiveState.stale(state.data, failure, state.updatedAt);
            case ERROR:
            default:
                return LiveState.error(state.data, failure);
        }
    }
}
