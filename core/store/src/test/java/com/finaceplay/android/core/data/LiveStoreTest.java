package com.finaceplay.android.core.data;

import static org.junit.Assert.assertEquals;

import com.finaceplay.android.core.common.ApiError;
import com.finaceplay.android.core.common.EventLogger;
import com.finaceplay.android.core.common.LiveState;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicInteger;

/** LiveStore 缓存治理单测：LRU 上限淘汰、TTL 内复用、失败保旧数据（直通执行器同步驱动）。 */
public class LiveStoreTest {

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
    public void rejectedIoTaskReturnsErrorInsteadOfThrowingOnCallerThread() {
        LiveStore store = new LiveStore(Runnable::run, command -> {
            throw new RejectedExecutionException("queue full");
        }, EventLogger.NOOP);
        List<LiveState<String>> seen = new ArrayList<>();

        store.load("busy", "fallback", 60_000, () -> "never", false, seen::add);

        LiveState<String> last = seen.get(seen.size() - 1);
        assertEquals(LiveState.Status.ERROR, last.status);
        assertEquals("fallback", last.data);
        assertEquals("请求队列繁忙，请稍后重试", last.message);
    }

    @Test
    public void rejectedOneShotTaskReturnsError() {
        LiveStore store = new LiveStore(Runnable::run, command -> {
            throw new RejectedExecutionException("queue full");
        }, EventLogger.NOOP);
        List<LiveState<String>> seen = new ArrayList<>();

        store.fetchOnce(() -> "never", seen::add);

        assertEquals(LiveState.Status.ERROR, seen.get(0).status);
        assertEquals("请求队列繁忙，请稍后重试", seen.get(0).message);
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
}
