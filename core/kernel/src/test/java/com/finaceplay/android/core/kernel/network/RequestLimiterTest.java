package com.finaceplay.android.core.kernel.network;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import org.junit.Test;

import java.util.concurrent.atomic.AtomicLong;

public class RequestLimiterTest {

    private static final class LimitFailure extends Exception {
        final String reason;
        LimitFailure(String reason) { this.reason = reason; }
    }

    private RequestLimiter<LimitFailure> limiter(
            AtomicLong clock, int limit, int maxScopes) {
        return new RequestLimiter<>(
                limit,
                60_000L,
                maxScopes,
                clock::get,
                new RequestLimiter.FailureFactory<LimitFailure>() {
                    @Override public LimitFailure rateLimited(String scope, int currentLimit, long window) {
                        return new LimitFailure("rate:" + scope + ":" + currentLimit);
                    }
                    @Override public LimitFailure capacityExceeded(int capacity) {
                        return new LimitFailure("capacity:" + capacity);
                    }
                });
    }

    @Test
    public void enforcesIndependentPerScopeWindows() throws Exception {
        RequestLimiter<LimitFailure> limiter = limiter(new AtomicLong(1_000L), 2, 8);
        limiter.take("account-A");
        limiter.take("account-A");
        limiter.take("account-B");
        LimitFailure failure = assertThrows(LimitFailure.class, () -> limiter.take("account-A"));
        assertEquals("rate:account-A:2", failure.reason);
    }

    @Test
    public void expiredScopesAreReusedWithoutGrowingTheScopeTable() throws Exception {
        AtomicLong clock = new AtomicLong(1_000L);
        RequestLimiter<LimitFailure> limiter = limiter(clock, 1, 1);
        limiter.take("old-scope");
        clock.set(61_000L);
        limiter.take("new-scope");
        assertEquals(1, limiter.trackedScopes());
    }

    @Test
    public void rejectsNewScopeWhenCapacityIsFullOfActiveWindows() throws Exception {
        RequestLimiter<LimitFailure> limiter = limiter(new AtomicLong(1_000L), 10, 1);
        limiter.take("scope-A");
        LimitFailure failure = assertThrows(LimitFailure.class, () -> limiter.take("scope-B"));
        assertEquals("capacity:1", failure.reason);
    }

    @Test
    public void hotLimitUpdatePreservesCurrentWindowCount() throws Exception {
        RequestLimiter<LimitFailure> limiter = limiter(new AtomicLong(1_000L), 3, 8);
        limiter.take("scope");
        limiter.take("scope");
        limiter.setLimit(1);
        LimitFailure failure = assertThrows(LimitFailure.class, () -> limiter.take("scope"));
        assertEquals("rate:scope:1", failure.reason);
        assertEquals(1, limiter.limit());
    }
}
