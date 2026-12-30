package com.finaceplay.android.core.data;

import static org.junit.Assert.assertEquals;

import com.finaceplay.android.core.common.ApiError;
import com.finaceplay.android.core.common.EventLogger;
import com.finaceplay.android.core.common.LiveState;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicInteger;

/** LiveStore 缓存治理单测：TTL、LRU、并发合并、失效边界与队列拒绝。 */
public class LiveStoreTest {

    /** 手动推进任务的确定性执行器，避免并发测试依赖 sleep 或真实线程调度。 */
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

    private LiveStore directStore() {
        return new LiveStore(Runnable::run, Runnable::run, EventLogger.NOOP);
    }

    @Test
    public void freshDataReusedWithinStaleWindow() {
        LiveStore store = directStore();
        AtomicInteger fetches = new AtomicInteger();
        List<String> seen = new ArrayList<>();
        LiveState.Callback<String> cb = state -> seen.add(state.data);
        store.load("k1", "fallback", 60_000, () -> {
            fetches.incrementAndGet();
            return "v1";
        }, false, cb);
        store.load("k1", "fallback", 60_000, () -> {
            fetches.incrementAndGet();
            return "v2";
        }, false, cb);
        assertEquals(1, fetches.get());
        assertEquals("v1", seen.get(seen.size() - 1));
    }

    @Test
    public void entriesEvictedBeyondCap() {
        LiveStore store = directStore();
        AtomicInteger firstKeyFetches = new AtomicInteger();
        LiveState.Callback<String> noop = state -> { };
        store.load("key-0", "", 3_600_000, () -> {
            firstKeyFetches.incrementAndGet();
            return "zero";
        }, false, noop);
        for (int i = 1; i <= LiveStore.MAX_ENTRIES + 50; i++) {
            String key = "key-" + i;
            store.load(key, "", 3_600_000, () -> key, false, noop);
        }
        // key-0 已被 LRU 淘汰：再次加载必须重新取数
        store.load("key-0", "", 3_600_000, () -> {
            firstKeyFetches.incrementAndGet();
            return "zero-again";
        }, false, noop);
        assertEquals(2, firstKeyFetches.get());
    }

    @Test
    public void recentlyAccessedEntrySurvivesLruEviction() {
        LiveStore store = directStore();
        AtomicInteger key0Fetches = new AtomicInteger();
        AtomicInteger key1Fetches = new AtomicInteger();
        LiveState.Callback<String> noop = state -> { };

        for (int i = 0; i < LiveStore.MAX_ENTRIES; i++) {
            String key = "key-" + i;
            store.load(key, "", 3_600_000, () -> {
                if ("key-0".equals(key)) key0Fetches.incrementAndGet();
                if ("key-1".equals(key)) key1Fetches.incrementAndGet();
                return key;
            }, false, noop);
        }

        // 命中 key-0 会刷新 LinkedHashMap 的访问顺序，使其成为最近使用项。
        store.load("key-0", "", 3_600_000, () -> {
            key0Fetches.incrementAndGet();
            return "unexpected-refetch";
        }, false, noop);
        store.load("key-extra", "", 3_600_000, () -> "extra", false, noop);

        store.load("key-0", "", 3_600_000, () -> {
            key0Fetches.incrementAndGet();
            return "unexpected-refetch";
        }, false, noop);
        store.load("key-1", "", 3_600_000, () -> {
            key1Fetches.incrementAndGet();
            return "key-1-reloaded";
        }, false, noop);

        assertEquals(1, key0Fetches.get());
        assertEquals(2, key1Fetches.get());
    }

    @Test
    public void concurrentLoadsForSameKeyShareOneFetchAndBothReceiveResult() {
        ManualExecutor io = new ManualExecutor();
        LiveStore store = new LiveStore(Runnable::run, io, EventLogger.NOOP);
        AtomicInteger fetches = new AtomicInteger();
        List<LiveState<String>> first = new ArrayList<>();
        List<LiveState<String>> second = new ArrayList<>();

        store.load("shared", "fallback", 60_000, () -> {
            fetches.incrementAndGet();
            return "shared-value";
        }, false, first::add);
        store.load("shared", "fallback", 60_000, () -> {
            fetches.incrementAndGet();
            return "unexpected-second-fetch";
        }, false, second::add);

        assertEquals(1, io.size());
        assertEquals(0, fetches.get());
        io.runAll();

        assertEquals(1, fetches.get());
        assertEquals(LiveState.Status.LIVE, first.get(first.size() - 1).status);
        assertEquals(LiveState.Status.LIVE, second.get(second.size() - 1).status);
        assertEquals("shared-value", first.get(first.size() - 1).data);
        assertEquals("shared-value", second.get(second.size() - 1).data);
    }

    @Test
    public void invalidatingInFlightKeyDetachesOldEntryAndAllowsFreshLoad() {
        ManualExecutor io = new ManualExecutor();
        LiveStore store = new LiveStore(Runnable::run, io, EventLogger.NOOP);
        List<LiveState<String>> oldRequest = new ArrayList<>();
        List<LiveState<String>> newRequest = new ArrayList<>();

        store.load("quote:ABC", "fallback", 60_000, () -> "old-value", false, oldRequest::add);
        store.invalidate("quote:");
        store.load("quote:ABC", "fallback", 60_000, () -> "new-value", false, newRequest::add);

        // 失效不会取消已提交的任务；新 load 使用新缓存条目，不与旧请求合并。
        assertEquals(2, io.size());
        io.runAll();

        assertEquals("old-value", oldRequest.get(oldRequest.size() - 1).data);
        assertEquals("new-value", newRequest.get(newRequest.size() - 1).data);
    }

    @Test
    public void rejectedIoTaskReturnsErrorInsteadOfThrowingOnCallerThread() {
        LiveStore store = new LiveStore(Runnable::run, command -> {
            throw new RejectedExecutionException("queue full");
        }, EventLogger.NOOP);
        List<LiveState<String>> seen = new ArrayList<>();

        store.load("busy", "fallback", 60_000, () -> "never", false, seen::add);

        LiveState<String> last = seen.get(seen.size() - 1);
        assertEquals(LiveState.Status.ERROR, last.status);
        assertEquals("fallback", last.data);
        assertEquals("请求队列繁忙，请稍后重试", last.error);
    }

    @Test
    public void rejectedOneShotTaskReturnsError() {
        LiveStore store = new LiveStore(Runnable::run, command -> {
            throw new RejectedExecutionException("queue full");
        }, EventLogger.NOOP);
        List<LiveState<String>> seen = new ArrayList<>();

        store.fetchOnce(() -> "never", seen::add);

        assertEquals(LiveState.Status.ERROR, seen.get(0).status);
        assertEquals("请求队列繁忙，请稍后重试", seen.get(0).error);
    }

    @Test
    public void failedRefreshKeepsOldDataAsStale() {
        LiveStore store = directStore();
        List<LiveState<String>> seen = new ArrayList<>();
        store.load("k", "fb", 60_000, () -> "v1", false, seen::add);
        store.load("k", "fb", 60_000, () -> {
            throw new ApiError(ApiError.Kind.NETWORK, "down");
        }, true, seen::add);
        LiveState<String> last = seen.get(seen.size() - 1);
        assertEquals(LiveState.Status.STALE, last.status);
        assertEquals("v1", last.data);
        assertEquals(ApiError.Kind.NETWORK, last.apiError.kind);
    }

    @Test
    public void nullSuccessIsNotReusedByLegacyFinanceStore() {
        LiveStore store = directStore();
        AtomicInteger fetches = new AtomicInteger();
        List<LiveState<String>> seen = new ArrayList<>();

        store.load("nullable", "fallback", 60_000L, () -> {
            fetches.incrementAndGet();
            return null;
        }, false, seen::add);
        store.load("nullable", "fallback", 60_000L, () -> {
            fetches.incrementAndGet();
            return "second";
        }, false, seen::add);

        assertEquals(2, fetches.get());
        assertEquals("second", seen.get(seen.size() - 1).data);
    }

    @Test
    public void coalescedFailureKeepsLegacyFirstSubscriberFallback() {
        ManualExecutor io = new ManualExecutor();
        LiveStore store = new LiveStore(Runnable::run, io, EventLogger.NOOP);
        List<LiveState<String>> first = new ArrayList<>();
        List<LiveState<String>> second = new ArrayList<>();

        store.load("fallback", "first-fallback", 60_000L, () -> {
            throw new ApiError(ApiError.Kind.NETWORK, "offline");
        }, false, first::add);
        store.load("fallback", "second-fallback", 60_000L, () -> "unexpected", false, second::add);
        io.runAll();

        assertEquals("first-fallback", first.get(first.size() - 1).data);
        assertEquals("first-fallback", second.get(second.size() - 1).data);
    }

    @Test
    public void freshCacheHitAfterFailedRefreshRestoresLegacyLiveState() {
        LiveStore store = directStore();
        List<LiveState<String>> seen = new ArrayList<>();
        store.load("refresh", "", 60_000L, () -> "cached", false, seen::add);
        store.load("refresh", "", 60_000L, () -> {
            throw new ApiError(ApiError.Kind.NETWORK, "offline");
        }, true, seen::add);
        store.load("refresh", "", 60_000L, () -> "unexpected", false, seen::add);

        LiveState<String> last = seen.get(seen.size() - 1);
        assertEquals(LiveState.Status.LIVE, last.status);
        assertEquals(null, last.error);
        assertEquals("cached", last.data);
    }

    @Test
    public void restrictedRefreshMapsToFinanceRestrictedState() {
        LiveStore store = directStore();
        List<LiveState<String>> seen = new ArrayList<>();
        store.load("restricted", "", 60_000L, () -> "cached", false, seen::add);
        store.load("restricted", "", 60_000L, () -> {
            throw new ApiError(ApiError.Kind.RESTRICTED, "not allowed");
        }, true, seen::add);

        assertEquals(LiveState.Status.RESTRICTED, seen.get(seen.size() - 1).status);
    }

}
