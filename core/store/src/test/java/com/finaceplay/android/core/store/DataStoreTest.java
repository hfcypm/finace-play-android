package com.finaceplay.android.core.store;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.finaceplay.android.core.kernel.state.DataState;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public class DataStoreTest {

    private static final class ManualExecutor implements Executor {
        private final List<Runnable> tasks = new ArrayList<>();

        @Override
        public void execute(Runnable command) {
            tasks.add(command);
        }

        void runAll() {
            while (!tasks.isEmpty()) {
                tasks.remove(0).run();
            }
        }

        int size() {
            return tasks.size();
        }
    }

    private static final class MutableClock implements DataStore.TimeSource {
        long now;

        MutableClock(long now) {
            this.now = now;
        }

        @Override
        public long nowMillis() {
            return now;
        }
    }

    private DataStore<String, String, String> directStore(MutableClock clock, int capacity) {
        return new DataStore<>(
                Runnable::run,
                Runnable::run,
                clock,
                capacity,
                Throwable::getMessage,
                DataStore.Diagnostics.noop());
    }

    @Test
    public void freshValueIsReusedUntilInjectedClockPassesTtl() {
        MutableClock clock = new MutableClock(1_000L);
        DataStore<String, String, String> store = directStore(clock, 8);
        AtomicInteger fetches = new AtomicInteger();
        List<DataState<String, String>> states = new ArrayList<>();

        store.load("quote:A", "fallback", 100L, () -> {
            fetches.incrementAndGet();
            return "value-" + fetches.get();
        }, false, states::add);

        clock.now = 1_099L;
        store.load("quote:A", "fallback", 100L, () -> {
            fetches.incrementAndGet();
            return "value-" + fetches.get();
        }, false, states::add);

        assertEquals(1, fetches.get());
        assertEquals(DataState.Status.SUCCESS, states.get(states.size() - 1).status);
        assertEquals("value-1", states.get(states.size() - 1).data);

        clock.now = 1_100L;
        store.load("quote:A", "fallback", 100L, () -> {
            fetches.incrementAndGet();
            return "value-" + fetches.get();
        }, false, states::add);

        assertEquals(2, fetches.get());
        assertEquals("value-2", states.get(states.size() - 1).data);
    }

    @Test
    public void concurrentSameKeyLoadsShareOneFetchAndKeepSubscriberFallbacks() {
        ManualExecutor io = new ManualExecutor();
        DataStore<String, String, String> store = new DataStore<>(
                io, Runnable::run, () -> 5_000L, 8,
                Throwable::getMessage, DataStore.Diagnostics.noop());
        List<DataState<String, String>> first = new ArrayList<>();
        List<DataState<String, String>> second = new ArrayList<>();
        AtomicInteger fetches = new AtomicInteger();

        store.load("same", "first-fallback", 60_000L, () -> {
            fetches.incrementAndGet();
            throw new IllegalStateException("host failure");
        }, false, first::add);
        store.load("same", "second-fallback", 60_000L, () -> {
            fetches.incrementAndGet();
            return "unexpected";
        }, false, second::add);

        assertEquals(1, io.size());
        assertEquals(0, fetches.get());
        io.runAll();

        assertEquals(1, fetches.get());
        assertEquals(DataState.Status.ERROR, first.get(first.size() - 1).status);
        assertEquals(DataState.Status.ERROR, second.get(second.size() - 1).status);
        assertEquals("first-fallback", first.get(first.size() - 1).data);
        assertEquals("second-fallback", second.get(second.size() - 1).data);
        assertEquals("host failure", first.get(first.size() - 1).failure);
        assertEquals("host failure", second.get(second.size() - 1).failure);
    }

    @Test
    public void failedRefreshRetainsLastSuccessfulValueAsStale() {
        MutableClock clock = new MutableClock(100L);
        DataStore<String, String, String> store = directStore(clock, 8);
        List<DataState<String, String>> states = new ArrayList<>();

        store.load("item", "fallback", 60_000L, () -> "cached-value", false, states::add);
        store.load("item", "fallback", 60_000L, () -> {
            throw new IllegalArgumentException("refresh failed");
        }, true, states::add);

        DataState<String, String> last = states.get(states.size() - 1);
        assertEquals(DataState.Status.STALE, last.status);
        assertEquals("cached-value", last.data);
        assertEquals("refresh failed", last.failure);
        assertEquals(Long.valueOf(100L), last.updatedAt);
    }

    @Test
    public void lruEvictsLeastRecentlyUsedEntryAtConfiguredCapacity() {
        MutableClock clock = new MutableClock(10L);
        DataStore<String, String, String> store = directStore(clock, 2);
        AtomicInteger aFetches = new AtomicInteger();
        AtomicInteger bFetches = new AtomicInteger();

        store.load("A", "", 60_000L, () -> {
            aFetches.incrementAndGet();
            return "A";
        }, false, state -> { });
        store.load("B", "", 60_000L, () -> {
            bFetches.incrementAndGet();
            return "B";
        }, false, state -> { });

        // A becomes most recently used, so inserting C must evict B.
        store.load("A", "", 60_000L, () -> "unexpected-A-refetch", false, state -> { });
        store.load("C", "", 60_000L, () -> "C", false, state -> { });
        store.load("A", "", 60_000L, () -> "unexpected-A-refetch", false, state -> { });
        store.load("B", "", 60_000L, () -> {
            bFetches.incrementAndGet();
            return "B-reloaded";
        }, false, state -> { });

        assertEquals(1, aFetches.get());
        assertEquals(2, bFetches.get());
    }

    @Test
    public void invalidationDetachesInFlightEntryWithoutCancellingSubmittedFetch() {
        ManualExecutor io = new ManualExecutor();
        DataStore<String, String, String> store = new DataStore<>(
                io, Runnable::run, () -> 100L, 8,
                Throwable::getMessage, DataStore.Diagnostics.noop());
        List<DataState<String, String>> oldStates = new ArrayList<>();
        List<DataState<String, String>> newStates = new ArrayList<>();

        store.load("key", "fallback", 60_000L, () -> "old-value", false, oldStates::add);
        store.invalidate("key");
        store.load("key", "fallback", 60_000L, () -> "new-value", false, newStates::add);

        assertEquals(2, io.size());
        io.runAll();

        assertEquals("old-value", oldStates.get(oldStates.size() - 1).data);
        assertEquals("new-value", newStates.get(newStates.size() - 1).data);
    }

    @Test
    public void rejectedIoWorkIsMappedToHostFailure() {
        DataStore<String, String, String> store = new DataStore<>(
                command -> { throw new RejectedExecutionException("queue full"); },
                Runnable::run,
                () -> 1L,
                8,
                Throwable::getMessage,
                DataStore.Diagnostics.noop());
        List<DataState<String, String>> states = new ArrayList<>();

        store.load("busy", "fallback", 10L, () -> "never", false, states::add);

        DataState<String, String> last = states.get(states.size() - 1);
        assertEquals(DataState.Status.ERROR, last.status);
        assertEquals("fallback", last.data);
        assertEquals("queue full", last.failure);
    }

    @Test
    public void oneShotFetchDoesNotReadOrPopulateKeyedCache() {
        MutableClock clock = new MutableClock(1L);
        DataStore<String, String, String> store = directStore(clock, 8);
        List<DataState<String, String>> states = new ArrayList<>();
        AtomicInteger fetches = new AtomicInteger();

        store.fetchOnce("one-shot-fallback", () -> "one-shot", states::add);
        assertEquals("one-shot", states.get(states.size() - 1).data);

        store.load("same-key", "fallback", 60_000L, () -> {
            fetches.incrementAndGet();
            return "cached";
        }, false, states::add);

        assertEquals(1, fetches.get());
        assertTrue(states.get(states.size() - 1).fresh);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsNonPositiveCapacity() {
        new DataStore<>(
                Runnable::run, Runnable::run, DataStore.TimeSource.system(),
                0, Throwable::getMessage, DataStore.Diagnostics.noop());
    }

    @Test
    public void matchingInvalidationRemovesOnlyKeysSelectedByHostPredicate() {
        MutableClock clock = new MutableClock(10L);
        DataStore<String, String, String> store = directStore(clock, 4);
        AtomicInteger retainedFetches = new AtomicInteger();
        AtomicInteger removedFetches = new AtomicInteger();

        store.load("quote:A", "", 60_000L, () -> "A", false, state -> { });
        store.load("quote:B", "", 60_000L, () -> "B", false, state -> { });
        store.load("profile:user", "", 60_000L, () -> "profile", false, state -> { });

        assertEquals(2, store.invalidateMatching(key -> key.startsWith("quote:")));

        store.load("profile:user", "", 60_000L, () -> {
            retainedFetches.incrementAndGet();
            return "unexpected-profile-refetch";
        }, false, state -> { });
        store.load("quote:A", "", 60_000L, () -> {
            removedFetches.incrementAndGet();
            return "A-reloaded";
        }, false, state -> { });

        assertEquals(0, retainedFetches.get());
        assertEquals(1, removedFetches.get());
    }

    @Test
    public void predicateExceptionDoesNotPartiallyInvalidateCache() {
        MutableClock clock = new MutableClock(10L);
        DataStore<String, String, String> store = directStore(clock, 4);
        AtomicInteger fetches = new AtomicInteger();
        AtomicInteger predicateFailures = new AtomicInteger();

        store.load("keep", "", 60_000L, () -> "cached", false, state -> { });
        try {
            store.invalidateMatching(key -> {
                throw new IllegalStateException("predicate failed");
            });
        } catch (IllegalStateException expected) {
            predicateFailures.incrementAndGet();
            assertEquals("predicate failed", expected.getMessage());
        }

        store.load("keep", "", 60_000L, () -> {
            fetches.incrementAndGet();
            return "unexpected-refetch";
        }, false, state -> { });

        assertEquals(1, predicateFailures.get());
        assertEquals(0, fetches.get());
    }

    @Test
    public void matchingInvalidationDoesNotRemoveConcurrentReplacement() throws Exception {
        MutableClock clock = new MutableClock(10L);
        DataStore<String, String, String> store = directStore(clock, 4);
        CountDownLatch predicateEntered = new CountDownLatch(1);
        CountDownLatch continuePredicate = new CountDownLatch(1);
        AtomicInteger removed = new AtomicInteger(-1);
        AtomicReference<Throwable> invalidationFailure = new AtomicReference<>();
        List<DataState<String, String>> states = new ArrayList<>();

        store.load("key", "", 60_000L, () -> "old-value", false, state -> { });
        Thread invalidator = new Thread(() -> {
            try {
                removed.set(store.invalidateMatching(key -> {
                    predicateEntered.countDown();
                    try {
                        if (!continuePredicate.await(5, TimeUnit.SECONDS)) {
                            throw new IllegalStateException("timed out waiting to continue predicate");
                        }
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        throw new IllegalStateException("predicate interrupted", interrupted);
                    }
                    return true;
                }));
            } catch (Throwable failure) {
                invalidationFailure.set(failure);
            }
        });
        invalidator.start();

        assertTrue(predicateEntered.await(5, TimeUnit.SECONDS));
        // Replace the snapshotted entry while the predicate is running outside the map lock.
        store.invalidate("key");
        store.load("key", "", 60_000L, () -> "new-value", false, states::add);
        continuePredicate.countDown();
        invalidator.join(5_000L);

        assertTrue(!invalidator.isAlive());
        assertEquals(null, invalidationFailure.get());
        assertEquals(0, removed.get());

        store.load("key", "", 60_000L, () -> "unexpected-refetch", false, states::add);
        assertEquals("new-value", states.get(states.size() - 1).data);
    }

    @Test
    public void nonMatchingInvalidationDoesNotChangeLruRecency() {
        MutableClock clock = new MutableClock(10L);
        DataStore<String, String, String> store = directStore(clock, 2);
        AtomicInteger aFetches = new AtomicInteger();
        AtomicInteger bFetches = new AtomicInteger();

        store.load("A", "", 60_000L, () -> {
            aFetches.incrementAndGet();
            return "A";
        }, false, state -> { });
        store.load("B", "", 60_000L, () -> {
            bFetches.incrementAndGet();
            return "B";
        }, false, state -> { });

        assertEquals(0, store.invalidateMatching(key -> false));
        store.load("C", "", 60_000L, () -> "C", false, state -> { });
        store.load("B", "", 60_000L, () -> {
            bFetches.incrementAndGet();
            return "B-reloaded";
        }, false, state -> { });
        store.load("A", "", 60_000L, () -> {
            aFetches.incrementAndGet();
            return "A-reloaded";
        }, false, state -> { });

        assertEquals(1, bFetches.get());
        assertEquals(2, aFetches.get());
    }


    @Test
    public void nullSuccessIsCachedByDefaultPolicy() {
        MutableClock clock = new MutableClock(10L);
        DataStore<String, String, String> store = directStore(clock, 4);
        AtomicInteger fetches = new AtomicInteger();
        List<DataState<String, String>> states = new ArrayList<>();

        store.load("nullable", "fallback", 60_000L, () -> {
            fetches.incrementAndGet();
            return null;
        }, false, states::add);
        store.load("nullable", "fallback", 60_000L, () -> {
            fetches.incrementAndGet();
            return "second";
        }, false, states::add);

        assertEquals(1, fetches.get());
        assertEquals(DataState.Status.SUCCESS, states.get(states.size() - 1).status);
        assertEquals(null, states.get(states.size() - 1).data);
    }

    @Test
    public void hostCanExplicitlyCacheNullValues() {
        MutableClock clock = new MutableClock(10L);
        DataStore.CachePolicy<String> cacheNulls = new DataStore.CachePolicy<String>() {
            @Override public boolean shouldCache(String value) { return true; }
            @Override public boolean isFresh(long now, long updatedAt, long ttl) {
                return now >= updatedAt && now - updatedAt < ttl;
            }
        };
        DataStore<String, String, String> store = new DataStore<>(
                Runnable::run, Runnable::run, clock, 4, Throwable::getMessage,
                DataStore.Diagnostics.noop(), cacheNulls);
        AtomicInteger fetches = new AtomicInteger();
        List<DataState<String, String>> states = new ArrayList<>();

        store.load("nullable", "fallback", 60_000L, () -> {
            fetches.incrementAndGet();
            return null;
        }, false, states::add);
        store.load("nullable", "fallback", 60_000L, () -> {
            fetches.incrementAndGet();
            return "unexpected";
        }, false, states::add);

        assertEquals(1, fetches.get());
        assertEquals(DataState.Status.SUCCESS, states.get(states.size() - 1).status);
        assertEquals(null, states.get(states.size() - 1).data);
    }


    @Test
    public void hostCanDisableNullCachingWithoutChangingDefaultPolicy() {
        MutableClock clock = new MutableClock(10L);
        DataStore.CachePolicy<String> nonNullOnly = new DataStore.CachePolicy<String>() {
            @Override public boolean shouldCache(String value) { return value != null; }
            @Override public boolean isFresh(long now, long updatedAt, long ttl) {
                return now >= updatedAt && now - updatedAt < ttl;
            }
        };
        DataStore<String, String, String> store = new DataStore<>(
                Runnable::run, Runnable::run, clock, 4, Throwable::getMessage,
                DataStore.Diagnostics.noop(), nonNullOnly);
        AtomicInteger fetches = new AtomicInteger();

        store.load("nullable", "", 60_000L, () -> {
            fetches.incrementAndGet();
            return null;
        }, false, state -> { });
        store.load("nullable", "", 60_000L, () -> {
            fetches.incrementAndGet();
            return "value";
        }, false, state -> { });

        assertEquals(2, fetches.get());
    }

    @Test
    public void hostCanPreserveLegacyClockRollbackFreshness() {
        MutableClock clock = new MutableClock(100L);
        DataStore.CachePolicy<String> legacyTime = new DataStore.CachePolicy<String>() {
            @Override public boolean shouldCache(String value) { return value != null; }
            @Override public boolean isFresh(long now, long updatedAt, long ttl) {
                return now - updatedAt < ttl;
            }
        };
        DataStore<String, String, String> store = new DataStore<>(
                Runnable::run, Runnable::run, clock, 4, Throwable::getMessage,
                DataStore.Diagnostics.noop(), legacyTime);
        AtomicInteger fetches = new AtomicInteger();

        store.load("clock", "", 60_000L, () -> {
            fetches.incrementAndGet();
            return "cached";
        }, false, state -> { });
        clock.now = 50L;
        store.load("clock", "", 60_000L, () -> {
            fetches.incrementAndGet();
            return "unexpected";
        }, false, state -> { });

        assertEquals(1, fetches.get());
    }


    @Test
    public void defaultPolicySurfacesPriorFailureOnFreshCacheHit() {
        MutableClock clock = new MutableClock(10L);
        DataStore<String, String, String> store = directStore(clock, 4);
        List<DataState<String, String>> states = new ArrayList<>();

        store.load("stale", "", 60_000L, () -> "cached", false, states::add);
        store.load("stale", "", 60_000L, () -> {
            throw new IllegalStateException("refresh failed");
        }, true, states::add);
        store.load("stale", "", 60_000L, () -> "unexpected", false, states::add);

        assertEquals(DataState.Status.STALE, states.get(states.size() - 1).status);
        assertEquals("refresh failed", states.get(states.size() - 1).failure);
    }

}
