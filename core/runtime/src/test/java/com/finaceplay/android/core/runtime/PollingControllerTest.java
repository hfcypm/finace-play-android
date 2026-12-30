package com.finaceplay.android.core.runtime;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import androidx.annotation.NonNull;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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
        assertEquals(0, scheduler.size());
    }

    @Test public void clockCallbackIsWidgetNeutralAndUsesInjectedFormatterAndClock() {
        List<String> ticks = new ArrayList<>();
        PollingController.TaskHandle handle = controller.scheduleClock(ticks::add);
        assertEquals(Long.valueOf(0L), scheduler.onlyDelay());
        scheduler.runNext();
        assertEquals("1234", ticks.get(0));
        assertEquals(Long.valueOf(1000L), scheduler.onlyDelay());
        handle.cancel();
        assertTrue(handle.isCancelled());
        assertEquals(0, scheduler.size());
    }

    private static final class TestOwner implements LifecycleOwner {
        private final FakeLifecycle lifecycle = new FakeLifecycle(this);
        @Override public Lifecycle getLifecycle() { return lifecycle; }
        void moveTo(Lifecycle.State state) { lifecycle.moveTo(state); }
    }

    private static final class FakeLifecycle extends Lifecycle {
        private final LifecycleOwner owner;
        private final List<LifecycleObserver> observers = new ArrayList<>();
        private State state = State.INITIALIZED;

        FakeLifecycle(LifecycleOwner owner) { this.owner = owner; }
        @Override public State getCurrentState() { return state; }

        @Override public void addObserver(@NonNull LifecycleObserver observer) {
            observers.add(observer);
            if (state.isAtLeast(State.STARTED)) dispatch(observer, 1);
        }

        @Override public void removeObserver(@NonNull LifecycleObserver observer) {
            observers.remove(observer);
        }

        void moveTo(State next) {
            State previous = state;
            state = next;
            for (LifecycleObserver observer : new ArrayList<>(observers)) {
                if (next == State.STARTED && previous != State.STARTED) {
                    dispatch(observer, 1);
                } else if (next == State.CREATED && previous == State.STARTED) {
                    dispatch(observer, 2);
                } else if (next == State.DESTROYED) {
                    if (previous == State.STARTED) dispatch(observer, 2);
                    dispatch(observer, 3);
                }
            }
        }

        private void dispatch(LifecycleObserver observer, int event) {
            if (!(observer instanceof DefaultLifecycleObserver)) return;
            DefaultLifecycleObserver callback = (DefaultLifecycleObserver) observer;
            if (event == 1) callback.onStart(owner);
            else if (event == 2) callback.onStop(owner);
            else callback.onDestroy(owner);
        }
    }

    private static final class FakeScheduler implements PollingController.Scheduler {
        private final Map<Runnable, Long> pending = new LinkedHashMap<>();
        @Override public void post(Runnable runnable, long delayMs) {
            pending.put(runnable, delayMs);
        }
        @Override public void remove(Runnable runnable) { pending.remove(runnable); }
        int size() { return pending.size(); }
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
