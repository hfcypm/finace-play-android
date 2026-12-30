package com.finaceplay.android.core.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import androidx.annotation.NonNull;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

import com.finaceplay.android.core.common.CalendarDomain;
import com.finaceplay.android.core.runtime.PollingController;

import org.junit.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

public class PollingControllerTest {

    /** 假调度器：登记 (任务, 延迟)，测试手动触发到期任务。 */
    private static final class FakeScheduler implements PollingController.Scheduler {
        final Map<Runnable, Long> pending = new LinkedHashMap<>();

        @Override
        public void post(Runnable runnable, long delayMs) {
            pending.put(runnable, delayMs);
        }

        @Override
        public void remove(Runnable runnable) {
            pending.remove(runnable);
        }

        Runnable onlyPending() {
            assertEquals(1, pending.size());
            return pending.keySet().iterator().next();
        }

        long delayOf(Runnable runnable) {
            Long delay = pending.get(runnable);
            return delay == null ? -1L : delay;
        }

        void fire(Runnable runnable) {
            assertTrue(pending.remove(runnable) != null);
            runnable.run();
        }
    }

    /**
     * 手写假生命周期：避免纯 JVM 单测里真实 LifecycleRegistry 依赖 Android 主线程检查，
     * 直接按状态转换回调 DefaultLifecycleObserver（与生产端 Registry 的分发语义一致）。
     */
    private static final class FakeLifecycle extends Lifecycle {
        private final LifecycleOwner owner;
        private final List<LifecycleObserver> observers = new ArrayList<>();
        private State state = State.INITIALIZED;

        FakeLifecycle(LifecycleOwner owner) {
            this.owner = owner;
        }

        @Override
        public State getCurrentState() {
            return state;
        }

        @Override
        public void addObserver(@NonNull LifecycleObserver observer) {
            observers.add(observer);
            if (state.isAtLeast(State.STARTED)) dispatch(observer, true, false);
        }

        @Override
        public void removeObserver(@NonNull LifecycleObserver observer) {
            observers.remove(observer);
        }

        public int getObserverCount() {
            return observers.size();
        }

        void moveTo(State next) {
            State prev = state;
            state = next;
            for (LifecycleObserver observer : new ArrayList<>(observers)) {
                if (next == State.STARTED && prev != State.STARTED) {
                    dispatch(observer, true, false);
                } else if (next == State.CREATED && prev == State.STARTED) {
                    dispatch(observer, false, true);
                } else if (next == State.DESTROYED) {
                    if (prev == State.STARTED) dispatch(observer, false, true);
                    dispatch(observer, false, false);
                }
            }
        }

        private void dispatch(LifecycleObserver observer, boolean start, boolean stop) {
            if (!(observer instanceof DefaultLifecycleObserver)) return;
            DefaultLifecycleObserver callback = (DefaultLifecycleObserver) observer;
            if (start) {
                callback.onStart(owner);
            } else if (stop) {
                callback.onStop(owner);
            } else {
                callback.onDestroy(owner);
            }
        }
    }

    private static final class TestOwner implements LifecycleOwner {
        final FakeLifecycle lifecycle;

        TestOwner() {
            this.lifecycle = new FakeLifecycle(this);
        }

        @Override
        public Lifecycle getLifecycle() {
            return lifecycle;
        }

        void moveTo(Lifecycle.State state) {
            lifecycle.moveTo(state);
        }
    }

    @Test
    public void pollingRespectsLifecycleAndReschedules() {
        TestOwner owner = new TestOwner();
        owner.moveTo(Lifecycle.State.CREATED);
        FakeScheduler fake = new FakeScheduler();
        PollingController controller = new PollingController(owner, fake);
        AtomicInteger runs = new AtomicInteger();
        controller.start(runs::incrementAndGet, 15_000L, "/api/news/flash/list");

        // CREATED（未 STARTED）：不调度
        assertTrue(fake.pending.isEmpty());

        // STARTED：按 refreshInterval 调度（非 A 股路径直通 15s）
        owner.moveTo(Lifecycle.State.STARTED);
        Runnable scheduled = fake.onlyPending();
        assertEquals(15_000L, fake.delayOf(scheduled));

        // 触发：任务跑一次并自动续期
        fake.fire(scheduled);
        assertEquals(1, runs.get());
        assertEquals(1, fake.pending.size());

        // STOP：暂停，待调度被取消
        owner.moveTo(Lifecycle.State.CREATED);
        assertTrue(fake.pending.isEmpty());
        assertEquals(1, runs.get());

        // 回到 STARTED：恢复调度但不立即执行
        owner.moveTo(Lifecycle.State.STARTED);
        assertEquals(1, fake.pending.size());
        assertEquals(1, runs.get());

        // DESTROY：清理且此后新任务被忽略
        owner.moveTo(Lifecycle.State.DESTROYED);
        assertTrue(fake.pending.isEmpty());
        controller.start(runs::incrementAndGet, 15_000L, "/api/news/flash/list");
        assertTrue(fake.pending.isEmpty());
        assertEquals(1, runs.get());
    }

    @Test
    public void userTaskExceptionDoesNotStopScheduling() {
        TestOwner owner = new TestOwner();
        owner.moveTo(Lifecycle.State.STARTED);
        FakeScheduler fake = new FakeScheduler();
        PollingController controller = new PollingController(owner, fake);
        controller.start(() -> {
            throw new RuntimeException("boom");
        }, 15_000L, "/api/news/flash/list");
        fake.fire(fake.onlyPending());
        assertEquals(1, fake.pending.size());
    }

    @Test
    public void invalidArgumentsIgnored() {
        TestOwner owner = new TestOwner();
        owner.moveTo(Lifecycle.State.STARTED);
        FakeScheduler fake = new FakeScheduler();
        PollingController controller = new PollingController(owner, fake);
        controller.start(null, 15_000L, "/api/news/flash/list");
        controller.start(() -> { }, 0L, "/api/news/flash/list");
        controller.startClock(null);
        assertTrue(fake.pending.isEmpty());
    }

    @Test
    public void clockTextFormatKeepsLegacyShape() {
        // 2026-12-27 为周日；04:00 北京时间属非交易时段
        long sunday4am = CalendarDomain.dateToShanghaiMs("2026-12-27") + 4L * 3600_000L;
        String text = FinanceActivity.formatClockText(sunday4am);
        assertTrue(text, text.contains(" 北京时间 · 周日 · "));
        assertFalse(text.contains("null"));
    }
}
