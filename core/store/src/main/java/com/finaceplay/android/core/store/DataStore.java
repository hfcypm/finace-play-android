package com.finaceplay.android.core.store;

import com.finaceplay.android.core.kernel.state.DataState;
import org.jspecify.annotations.Nullable;

import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Predicate;

/**
 * Host-neutral bounded data store with TTL reuse and same-key request coalescing.
 *
 * <p>The store owns only in-memory cache mechanics. The host supplies execution
 * and callback executors, time, failure mapping, and diagnostics. It does not
 * create threads, depend on Android, interpret errors, or choose retry policy.
 *
 * <p>Invalidation detaches an entry but does not cancel work already submitted
 * to the IO executor. A callback belonging to that detached entry may still
 * receive its result; a later load creates a new entry.
 *
 * @param <K> cache key type; keys must have stable equals/hashCode behavior
 * @param <T> cached data type
 * @param <E> host-owned failure representation
 */
public final class DataStore<K, T, E> {

    /** A blocking data operation executed on the host-provided IO executor. */
    public interface Fetcher<T> {
        @Nullable T fetch() throws Exception;
    }

    /** Converts a fetch or executor failure into the host's error representation. */
    public interface ErrorMapper<E> {
        E map(Exception failure);
    }

    /** Supplies the time base used for TTL and successful update timestamps. */
    public interface TimeSource {
        long nowMillis();

        /** Uses the system wall clock; hosts may inject a deterministic test clock instead. */
        static TimeSource system() {
            return System::currentTimeMillis;
        }
    }

    /**
     * Receives optional operational signals. Implementations should be fast,
     * non-blocking, and must not throw; diagnostic failures are host-owned.
     */
    public interface Diagnostics<K> {
        void onCacheHit(K key);

        void onLoadSucceeded(K key, long durationMillis);

        void onLoadFailed(K key, long durationMillis, Exception failure);

        /** Creates a no-op diagnostics sink. */
        static <K> Diagnostics<K> noop() {
            return new Diagnostics<K>() {
                @Override public void onCacheHit(K key) { }
                @Override public void onLoadSucceeded(K key, long durationMillis) { }
                @Override public void onLoadFailed(K key, long durationMillis, Exception failure) { }
            };
        }
    }

    /**
     * Host-controlled cache semantics for values and TTL comparisons.
     *
     * <p>The default policy retains every successful value, including null,
     * and treats a clock rollback as stale. Hosts migrating legacy stores can
     * inject a policy that preserves their established null and clock semantics.
     */
    public interface CachePolicy<T> {
        /** Whether a successful value should remain reusable in the cache. */
        boolean shouldCache(@Nullable T value);

        /** Whether a cached value is fresh at the supplied time. */
        boolean isFresh(long nowMillis, long updatedAtMillis, long ttlMillis);

        /**
         * Whether a prior refresh failure should be surfaced when a value is
         * still fresh. The default retains the failure as a stale state.
         */
        default boolean exposeFailureOnFreshHit() {
            return true;
        }

        /** Default policy: every successful value (including null) is reusable. */
        static <T> CachePolicy<T> defaults() {
            return new CachePolicy<T>() {
                @Override public boolean shouldCache(@Nullable T value) {
                    return true;
                }

                @Override public boolean isFresh(long now, long updatedAt, long ttl) {
                    return now >= updatedAt && now - updatedAt < ttl;
                }
            };
        }
    }

    /**
     * Chooses the fallback delivered when a fetch fails without retained data.
     * The default keeps each subscriber's own fallback; compatibility adapters
     * may preserve a legacy first-subscriber policy.
     */
    public interface FallbackPolicy<T> {
        @Nullable T select(@Nullable T firstSubscriberFallback, @Nullable T currentSubscriberFallback);

        static <T> FallbackPolicy<T> perSubscriber() {
            return (first, current) -> current;
        }
    }

    private static final class Subscriber<T, E> {
        final @Nullable T fallback;
        final DataState.Callback<T, E> callback;

        Subscriber(@Nullable T fallback, DataState.Callback<T, E> callback) {
            this.fallback = fallback;
            this.callback = callback;
        }
    }

    private static final class Entry<T, E> {
        @Nullable T data;
        boolean hasData;
        long updatedAt;
        @Nullable E failure;
        boolean hasFailure;
        boolean pending;
        final List<Subscriber<T, E>> subscribers = new ArrayList<>();
    }

    private final Map<K, Entry<T, E>> entries = new LinkedHashMap<>(16, 0.75f, true);
    private final Executor ioExecutor;
    private final Executor callbackExecutor;
    private final TimeSource timeSource;
    private final ErrorMapper<E> errorMapper;
    private final Diagnostics<K> diagnostics;
    private final CachePolicy<? super T> cachePolicy;
    private final FallbackPolicy<T> fallbackPolicy;
    private final int maxEntries;

    /**
     * Creates a store whose dependencies and capacity are entirely host-owned.
     *
     * <p>The store does not own or shut down either executor. The callback
     * executor must remain able to accept callbacks for the lifetime of this store.
     *
     * @param ioExecutor executor for blocking fetch operations
     * @param callbackExecutor executor used to deliver all state callbacks
     * @param timeSource host-provided clock used for TTL and update timestamps
     * @param maxEntries maximum number of retained cache entries; must be positive
     * @param errorMapper maps any fetch/executor exception into the host error type
     * @param diagnostics optional host-owned diagnostics sink; null means no-op
     */
    public DataStore(
            Executor ioExecutor,
            Executor callbackExecutor,
            TimeSource timeSource,
            int maxEntries,
            ErrorMapper<E> errorMapper,
            @Nullable Diagnostics<K> diagnostics) {
        this(ioExecutor, callbackExecutor, timeSource, maxEntries, errorMapper, diagnostics,
                CachePolicy.defaults(), FallbackPolicy.perSubscriber());
    }

    /**
     * Creates a store with explicit host-owned cache value and TTL semantics.
     *
     * <p>This overload is useful when adapting an existing cache whose null or
     * clock behavior is part of its compatibility contract.
     */
    public DataStore(
            Executor ioExecutor,
            Executor callbackExecutor,
            TimeSource timeSource,
            int maxEntries,
            ErrorMapper<E> errorMapper,
            @Nullable Diagnostics<K> diagnostics,
            CachePolicy<? super T> cachePolicy) {
        this(ioExecutor, callbackExecutor, timeSource, maxEntries, errorMapper, diagnostics,
                cachePolicy, FallbackPolicy.perSubscriber());
    }

    /**
     * Full compatibility constructor for hosts that need explicit cache and
     * subscriber-fallback semantics.
     */
    public DataStore(
            Executor ioExecutor,
            Executor callbackExecutor,
            TimeSource timeSource,
            int maxEntries,
            ErrorMapper<E> errorMapper,
            @Nullable Diagnostics<K> diagnostics,
            CachePolicy<? super T> cachePolicy,
            FallbackPolicy<T> fallbackPolicy) {
        this.ioExecutor = Objects.requireNonNull(ioExecutor, "ioExecutor");
        this.callbackExecutor = Objects.requireNonNull(callbackExecutor, "callbackExecutor");
        this.timeSource = Objects.requireNonNull(timeSource, "timeSource");
        this.errorMapper = Objects.requireNonNull(errorMapper, "errorMapper");
        if (maxEntries <= 0) {
            throw new IllegalArgumentException("maxEntries must be greater than zero");
        }
        this.maxEntries = maxEntries;
        this.diagnostics = diagnostics != null ? diagnostics : Diagnostics.noop();
        this.cachePolicy = Objects.requireNonNull(cachePolicy, "cachePolicy");
        this.fallbackPolicy = Objects.requireNonNull(fallbackPolicy, "fallbackPolicy");
    }

    /**
     * Loads a value through the bounded LRU cache.
     *
     * <p>Fresh values are reused unless force is true. Concurrent requests for
     * the same key share one fetch. A failed refresh retains the last successful
     * value as STALE. Each subscriber keeps its own fallback value.
     *
     * @param key stable key containing every input that affects the result
     * @param fallback subscriber-specific value used when no cached data exists
     * @param ttlMillis freshness window; zero means every non-forced read is stale
     * @param fetcher host operation executed on the IO executor
     * @param force bypasses a fresh cache value and requests a refresh
     * @param callback receives an initial state and then the final state
     */
    public void load(
            K key,
            @Nullable T fallback,
            long ttlMillis,
            Fetcher<T> fetcher,
            boolean force,
            DataState.Callback<T, E> callback) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(fetcher, "fetcher");
        Objects.requireNonNull(callback, "callback");
        if (ttlMillis < 0) {
            throw new IllegalArgumentException("ttlMillis must not be negative");
        }

        Entry<T, E> entry = entryFor(key);
        long now = timeSource.nowMillis();
        DataState<T, E> initial;
        boolean cacheHit = false;
        boolean submitFetch = false;

        synchronized (entry) {
            if (!force && entry.hasData && cachePolicy.isFresh(now, entry.updatedAt, ttlMillis)) {
                initial = entry.hasFailure && cachePolicy.exposeFailureOnFreshHit()
                        ? DataState.<T, E>stale(entry.data, entry.failure, entry.updatedAt)
                        : DataState.<T, E>success(entry.data, entry.updatedAt);
                cacheHit = true;
            } else {
                if (entry.hasData) {
                    initial = entry.hasFailure
                            ? DataState.<T, E>stale(entry.data, entry.failure, entry.updatedAt).withLoading(true)
                            : DataState.<T, E>success(entry.data, entry.updatedAt).withLoading(true);
                } else {
                    initial = DataState.loading(fallback);
                }
                entry.subscribers.add(new Subscriber<>(fallback, callback));
                if (!entry.pending) {
                    entry.pending = true;
                    submitFetch = true;
                }
            }
        }

        dispatch(callback, initial);
        if (cacheHit) {
            diagnostics.onCacheHit(key);
            return;
        }
        if (submitFetch) {
            submit(key, entry, fallback, fetcher);
        }
    }

    /**
     * Executes a one-shot fetch without reading or changing the keyed cache.
     */
    public void fetchOnce(@Nullable T fallback, Fetcher<T> fetcher, DataState.Callback<T, E> callback) {
        Objects.requireNonNull(fetcher, "fetcher");
        Objects.requireNonNull(callback, "callback");
        try {
            ioExecutor.execute(() -> {
                try {
                    T value = fetcher.fetch();
                    dispatch(callback, DataState.success(value, timeSource.nowMillis()));
                } catch (Exception failure) {
                    dispatch(callback, DataState.error(fallback, errorMapper.map(failure)));
                }
            });
        } catch (RejectedExecutionException rejected) {
            dispatch(callback, DataState.error(fallback, errorMapper.map(rejected)));
        }
    }

    /** Removes one cache key. Already submitted work is not cancelled. */
    public void invalidate(K key) {
        Objects.requireNonNull(key, "key");
        synchronized (entries) {
            entries.remove(key);
        }
    }

    /**
     * Removes the cache entries whose keys match the supplied host predicate.
     *
     * <p>The method snapshots key/entry pairs while holding the cache-map lock,
     * evaluates the predicate after releasing that lock, and then removes a
     * snapshot entry only if the same entry is still mapped to that key. A
     * concurrent replacement is therefore never removed by an older snapshot.
     *
     * <p>Keys inserted after the snapshot are not considered by this call.
     * Predicate exceptions are propagated and no entries are removed because
     * all matches are evaluated before the removal phase begins.
     *
     * <p>As with other invalidation methods, removing an entry detaches it but
     * does not cancel work already submitted for that entry. Its original
     * subscribers may still receive the result.
     *
     * @param predicate host-defined key matching rule; evaluated outside internal locks
     * @return number of snapshot entries actually removed
     */
    public int invalidateMatching(Predicate<? super K> predicate) {
        Objects.requireNonNull(predicate, "predicate");

        List<Map.Entry<K, Entry<T, E>>> snapshot = new ArrayList<>();
        synchronized (entries) {
            for (Map.Entry<K, Entry<T, E>> entry : entries.entrySet()) {
                snapshot.add(new AbstractMap.SimpleImmutableEntry<>(entry.getKey(), entry.getValue()));
            }
        }

        List<Map.Entry<K, Entry<T, E>>> matches = new ArrayList<>();
        for (Map.Entry<K, Entry<T, E>> entry : snapshot) {
            if (predicate.test(entry.getKey())) {
                matches.add(entry);
            }
        }

        int removed = 0;
        synchronized (entries) {
            for (Map.Entry<K, Entry<T, E>> entry : matches) {
                // entrySet().remove compares both key and value without turning
                // this invalidation scan into an LRU access through Map.get().
                if (entries.entrySet().remove(entry)) {
                    removed++;
                }
            }
        }
        return removed;
    }

    /** Removes all cache entries. Already submitted work is not cancelled. */
    public void invalidateAll() {
        synchronized (entries) {
            entries.clear();
        }
    }

    private Entry<T, E> entryFor(K key) {
        synchronized (entries) {
            Entry<T, E> entry = entries.get(key);
            if (entry == null) {
                entry = new Entry<>();
                entries.put(key, entry);
                while (entries.size() > maxEntries) {
                    K eldest = entries.keySet().iterator().next();
                    entries.remove(eldest);
                }
            }
            return entry;
        }
    }

    private void submit(K key, Entry<T, E> entry, @Nullable T fallback, Fetcher<T> fetcher) {
        try {
            ioExecutor.execute(() -> {
                long startedAt = timeSource.nowMillis();
                T value = null;
                Exception failure = null;
                try {
                    value = fetcher.fetch();
                } catch (Exception fetchFailure) {
                    failure = fetchFailure;
                }
                long duration = Math.max(0L, timeSource.nowMillis() - startedAt);
                complete(key, entry, fallback, value, failure, duration);
            });
        } catch (RejectedExecutionException rejected) {
            complete(key, entry, fallback, null, rejected, 0L);
        }
    }

    private void complete(
            K key,
            Entry<T, E> entry,
            @Nullable T fallback,
            @Nullable T value,
            @Nullable Exception failure,
            long durationMillis) {
        List<Subscriber<T, E>> subscribers;
        DataState<T, E> state;
        // Run host code before taking the entry lock; error mapping must not
        // hold the cache monitor or block other subscribers from joining.
        E mappedFailure = failure == null ? null : errorMapper.map(failure);
        boolean retainedData;
        T firstSubscriberFallback;
        synchronized (entry) {
            entry.pending = false;
            subscribers = new ArrayList<>(entry.subscribers);
            firstSubscriberFallback = subscribers.isEmpty() ? fallback : subscribers.get(0).fallback;
            entry.subscribers.clear();
            if (failure == null) {
                entry.data = value;
                entry.hasData = cachePolicy.shouldCache(value);
                entry.updatedAt = timeSource.nowMillis();
                entry.failure = null;
                entry.hasFailure = false;
                state = DataState.success(value, entry.updatedAt);
            } else {
                entry.failure = mappedFailure;
                entry.hasFailure = true;
                state = entry.hasData
                        ? DataState.stale(entry.data, mappedFailure, entry.updatedAt)
                        : DataState.error(fallback, mappedFailure);
            }
            retainedData = entry.hasData;
        }

        if (failure == null) {
            diagnostics.onLoadSucceeded(key, durationMillis);
        } else {
            diagnostics.onLoadFailed(key, durationMillis, failure);
        }
        for (Subscriber<T, E> subscriber : subscribers) {
            DataState<T, E> delivered = failure == null
                    ? state
                    : retainedData
                            ? state
                            : DataState.error(
                                    fallbackPolicy.select(firstSubscriberFallback, subscriber.fallback),
                                    mappedFailure);
            dispatch(subscriber.callback, delivered);
        }
    }

    private void dispatch(DataState.Callback<T, E> callback, DataState<T, E> state) {
        callbackExecutor.execute(() -> callback.onResult(state));
    }
}
