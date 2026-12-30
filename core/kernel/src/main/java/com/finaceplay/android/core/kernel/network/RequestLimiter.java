package com.finaceplay.android.core.kernel.network;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Host-neutral fixed-window request limiter.
 *
 * <p>The limiter knows only scopes, counts, time windows and capacity. It does
 * not know HTTP, credentials, product error classes, messages or configuration
 * sources. The host supplies the clock and failure factory.
 *
 * @param <E> host-owned exception thrown when a limit is exceeded
 */
public final class RequestLimiter<E extends Exception> {

    /** Supplies the time base used to evaluate window expiration. */
    public interface TimeSource {
        long nowMillis();
    }

    /** Creates host-owned failures for per-scope and global scope-capacity limits. */
    public interface FailureFactory<E extends Exception> {
        E rateLimited(String scope, int limit, long windowMillis);
        E capacityExceeded(int maxScopes);
    }

    private static final class Window {
        long expiresAt;
        int count;
    }

    private final Map<String, Window> windows = new LinkedHashMap<>();
    private final long windowMillis;
    private final int maxScopes;
    private final TimeSource timeSource;
    private final FailureFactory<E> failureFactory;
    private int limit;

    public RequestLimiter(int limit, long windowMillis, int maxScopes,
                          TimeSource timeSource, FailureFactory<E> failureFactory) {
        if (limit <= 0) throw new IllegalArgumentException("limit must be positive");
        if (windowMillis <= 0) throw new IllegalArgumentException("windowMillis must be positive");
        if (maxScopes <= 0) throw new IllegalArgumentException("maxScopes must be positive");
        this.limit = limit;
        this.windowMillis = windowMillis;
        this.maxScopes = maxScopes;
        this.timeSource = Objects.requireNonNull(timeSource, "timeSource");
        this.failureFactory = Objects.requireNonNull(failureFactory, "failureFactory");
    }

    /** Changes the per-scope limit immediately without resetting active counts. */
    public synchronized void setLimit(int newLimit) {
        if (newLimit > 0) limit = newLimit;
    }

    public synchronized int limit() {
        return limit;
    }

    /** Records one request in the named scope or throws a host-created failure. */
    public synchronized void take(String scope) throws E {
        Objects.requireNonNull(scope, "scope");
        long now = timeSource.nowMillis();
        Window existing = windows.get(scope);
        if (existing != null && existing.expiresAt > now) {
            if (++existing.count > limit) {
                throw failureFactory.rateLimited(scope, limit, windowMillis);
            }
            return;
        }

        if (windows.size() >= maxScopes) {
            windows.entrySet().removeIf(entry -> entry.getValue().expiresAt <= now);
            if (windows.size() >= maxScopes) {
                throw failureFactory.capacityExceeded(maxScopes);
            }
        }

        Window window = new Window();
        window.expiresAt = now + windowMillis;
        window.count = 1;
        windows.put(scope, window);
    }

    public synchronized void clear() {
        windows.clear();
    }

    /** Returns the number of tracked scopes, primarily for diagnostics and tests. */
    public synchronized int trackedScopes() {
        return windows.size();
    }
}
