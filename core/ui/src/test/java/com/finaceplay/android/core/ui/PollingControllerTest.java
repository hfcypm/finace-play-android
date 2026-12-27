package com.finaceplay.android.core.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.LifecycleRegistry;

import com.finaceplay.android.core.common.CalendarDomain;

import org.junit.Test;

import java.util.LinkedHashMap;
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

    private static final class TestOwner implements LifecycleOwner {
        final LifecycleRegistry registry = new LifecycleRegistry(this);

        @Override
        public Lifecycle getLifecycle() {
            return registry;
        }
    }

    @Test
    public void pollingRespectsLifecycleAndReschedules() {
        TestOwner owner = new TestOwner();
        owner.registry.setCurrentState(Lifecycle.State.CREATED);
        FakeScheduler fake = new FakeScheduler();
        PollingController controller = new PollingController(owner, fake);
        AtomicInteger runs = new AtomicInteger();
        controller.start(runs::incrementAndGet, 15_000L, "/api/news/flash/list");

        // CREATED（未 STARTED）：不调度
        assertTrue(fake.pending.isEmpty());

        // STARTED：按 refreshInterval 调度（非 A 股路径直通 15s）
        owner.registry.setCurrentState(Lifecycle.State.STARTED);
        Runnable scheduled = fake.onlyPending();
        assertEquals(15_000L, fake.delayOf(scheduled));

        // 触发：任务跑一次并自动续期
        fake.fire(scheduled);
        assertEquals(1, runs.get());
        assertEquals(1, fake.pending.size());

        // STOP：暂停，待调度被取消
        owner.registry.setCurrentState(Lifecycle.State.CREATED);
        assertTrue(fake.pending.isEmpty());
        assertEquals(1, runs.get());

        // 回到 STARTED：恢复调度但不立即执行
        owner.registry.setCurrentState(Lifecycle.State.STARTED);
        assertEquals(1, fake.pending.size());
        assertEquals(1, runs.get());

        // DESTROY：清理且此后新任务被忽略
        owner.registry.setCurrentState(Lifecycle.State.DESTROYED);
        assertTrue(fake.pending.isEmpty());
        controller.start(runs::incrementAndGet, 15_000L, "/api/news/flash/list");
        assertTrue(fake.pending.isEmpty());
        assertEquals(1, runs.get());
    }

    @Test
    public void userTaskExceptionDoesNotStopScheduling() {
        TestOwner owner = new TestOwner();
        owner.registry.setCurrentState(Lifecycle.State.STARTED);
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
        owner.registry.setCurrentState(Lifecycle.State.STARTED);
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
        String text = PollingController.formatClockText(sunday4am);
        assertTrue(text, text.contains(" 北京时间 · 周日 · "));
        assertFalse(text.contains("null"));
    }
}
