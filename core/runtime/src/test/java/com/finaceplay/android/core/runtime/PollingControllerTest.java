package com.finaceplay.android.core.runtime;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.LifecycleRegistry;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.LinkedHashMap;
import java.util.Map;

@RunWith(RobolectricTestRunner.class)
@Config(manifest = Config.NONE)
public final class PollingControllerTest {
    private TestOwner owner;
    private FakeScheduler scheduler;
    private long now;
    private PollingController controller;

    @Before public void setUp() {
        owner = new TestOwner();
        scheduler = new FakeScheduler();
        now = 1234L;
        controller = new PollingController(owner, scheduler,
                (key, requested, current) -> requested,
                current -> Long.toString(current),
                () -> now);
        owner.moveTo(Lifecycle.State.CREATED);
        owner.moveTo(Lifecycle.State.STARTED);
    }

    @Test public void taskRunsAndReschedulesUsingInjectedClock() {
        int[] calls = {0};
        controller.schedule(() -> calls[0]++, 500L, "feed");

        assertEquals(Long.valueOf(500L), scheduler.onlyDelay());
        now = 2000L;
        scheduler.runNext();

        assertEquals(1, calls[0]);
        assertEquals(Long.valueOf(500L), scheduler.onlyDelay());
    }

    @Test public void stopCancelsPendingWorkAndStartResumesIt() {
        int[] calls = {0};
        controller.schedule(() -> calls[0]++, 100L, "feed");

        owner.moveTo(Lifecycle.State.CREATED);
        assertEquals(0, scheduler.size());

        owner.moveTo(Lifecycle.State.STARTED);
        assertEquals(1, scheduler.size());
        scheduler.runNext();
        assertEquals(1, calls[0]);
    }

    @Test public void taskHandleCancelsAndIsIdempotent() {
        int[] calls = {0};
        PollingController.TaskHandle handle =
                controller.schedule(() -> calls[0]++, 100L, "feed");

        handle.cancel();
        handle.cancel();
        assertTrue(handle.isCancelled());
        assertEquals(0, scheduler.size());
        assertEquals(0, calls[0]);
    }

    @Test public void destroyCancelsAllWorkAndPreventsNewTasks() {
        controller.schedule(() -> { }, 100L, "feed");
        owner.moveTo(Lifecycle.State.DESTROYED);

        assertEquals(0, scheduler.size());
        PollingController.TaskHandle rejected = controller.schedule(() -> { }, 100L, "late");
        assertTrue(rejected.isCancelled());
    }

    @Test public void policyCanPauseTaskWithoutScheduling() {
        PollingController paused = new PollingController(owner, scheduler,
                (key, requested, current) -> 0L, current -> "", () -> now);
        paused.schedule(() -> { }, 100L, "paused");
        assertFalse(scheduler.hasTasks());
    }

    private static final class TestOwner implements LifecycleOwner {
        private final LifecycleRegistry lifecycle = new LifecycleRegistry(this);
        @Override public Lifecycle getLifecycle() { return lifecycle; }
        void moveTo(Lifecycle.State state) {
            lifecycle.setCurrentState(state);
        }
    }

    private static final class FakeScheduler implements PollingController.Scheduler {
        private final Map<Runnable, Long> pending = new LinkedHashMap<>();
        @Override public void post(Runnable runnable, long delayMs) {
            pending.put(runnable, delayMs);
        }
        @Override public void remove(Runnable runnable) {
            pending.remove(runnable);
        }
        int size() { return pending.size(); }
        boolean hasTasks() { return !pending.isEmpty(); }
        Long onlyDelay() {
            assertEquals(1, pending.size());
            return pending.values().iterator().next();
        }
        void runNext() {
            Runnable next = pending.keySet().iterator().next();
            pending.remove(next);
            next.run();
        }
    }
}
