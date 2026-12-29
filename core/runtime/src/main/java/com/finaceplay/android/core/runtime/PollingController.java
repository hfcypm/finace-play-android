package com.finaceplay.android.core.runtime;

import android.os.Handler;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Lifecycle-aware polling and clock scheduling.
 *
 * <p>Scheduling policy and clock presentation are supplied by the host application,
 * so this module contains no product, backend, endpoint, or market-session rules.
 * Work pauses while the owner is stopped and is cancelled when it is destroyed.
 */
public final class PollingController {

    public interface Scheduler {
        void post(Runnable runnable, long delayMs);
        void remove(Runnable runnable);
    }

    static final class HandlerScheduler implements Scheduler {
        private final Handler handler;

        HandlerScheduler(Handler handler) {
            this.handler = handler;
        }

        @Override
        public void post(Runnable runnable, long delayMs) {
            handler.postDelayed(runnable, Math.max(0L, delayMs));
        }

        @Override
        public void remove(Runnable runnable) {
            handler.removeCallbacks(runnable);
        }
    }

    /** Resolves the effective interval; return zero or a negative value to pause a task. */
    public interface IntervalPolicy {
        long resolveInterval(String key, long requestedMs, long nowMs);
    }

    /** Formats the current time for an optional clock view. */
    public interface ClockFormatter {
        String format(long nowMs);
    }

    private static final IntervalPolicy IDENTITY_POLICY = (key, requestedMs, nowMs) -> requestedMs;

    private static final ClockFormatter DEFAULT_CLOCK_FORMATTER = nowMs -> {
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());
        format.setTimeZone(TimeZone.getDefault());
        return format.format(new Date(nowMs));
    };

    private final class Task {
        final Runnable action;
        final long requestedIntervalMs;
        final String key;
        final boolean immediate;
        final Runnable scheduled;
        boolean pending;

        Task(Runnable action, long intervalMs, String key, boolean immediate) {
            this.action = action;
            this.requestedIntervalMs = intervalMs;
            this.key = key;
            this.immediate = immediate;
            this.scheduled = () -> runOnce(this);
        }
    }

    private final Scheduler scheduler;
    private final IntervalPolicy intervalPolicy;
    private final ClockFormatter clockFormatter;
    private final List<Task> tasks = new ArrayList<>();
    private boolean started;
    private boolean destroyed;

    public PollingController(LifecycleOwner owner, Handler handler) {
        this(owner, new HandlerScheduler(handler), IDENTITY_POLICY, DEFAULT_CLOCK_FORMATTER);
    }

    public PollingController(LifecycleOwner owner, Handler handler,
                             IntervalPolicy intervalPolicy, ClockFormatter clockFormatter) {
        this(owner, new HandlerScheduler(handler), intervalPolicy, clockFormatter);
    }

    public PollingController(LifecycleOwner owner, Scheduler scheduler) {
        this(owner, scheduler, IDENTITY_POLICY, DEFAULT_CLOCK_FORMATTER);
    }

    PollingController(LifecycleOwner owner, Scheduler scheduler,
                      IntervalPolicy intervalPolicy, ClockFormatter clockFormatter) {
        if (owner == null) throw new IllegalArgumentException("LifecycleOwner is required");
        if (scheduler == null) throw new IllegalArgumentException("Scheduler is required");
        this.scheduler = scheduler;
        this.intervalPolicy = intervalPolicy != null ? intervalPolicy : IDENTITY_POLICY;
        this.clockFormatter = clockFormatter != null ? clockFormatter : DEFAULT_CLOCK_FORMATTER;
        owner.getLifecycle().addObserver(new DefaultLifecycleObserver() {
            @Override
            public void onStart(@NonNull LifecycleOwner lifecycleOwner) {
                started = true;
                resumeAll();
            }

            @Override
            public void onStop(@NonNull LifecycleOwner lifecycleOwner) {
                started = false;
                pauseAll();
            }

            @Override
            public void onDestroy(@NonNull LifecycleOwner lifecycleOwner) {
                destroy();
            }
        });
        if (owner.getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.STARTED)) {
            started = true;
            resumeAll();
        }
    }

    public void start(Runnable action, long intervalMs, String key) {
        if (action == null || intervalMs <= 0) return;
        addTask(new Task(action, intervalMs, key, false));
    }

    public void startClock(TextView textView) {
        if (textView == null) return;
        addTask(new Task(
                () -> textView.setText(clockFormatter.format(System.currentTimeMillis())),
                1000L, null, true));
    }

    private void addTask(Task task) {
        if (destroyed) return;
        tasks.add(task);
        if (started) scheduleInitial(task);
    }

    private void scheduleInitial(Task task) {
        if (task.pending || destroyed) return;
        if (task.immediate) {
            task.pending = true;
            scheduler.post(task.scheduled, 0L);
            return;
        }
        long delay = intervalPolicy.resolveInterval(
                task.key, task.requestedIntervalMs, System.currentTimeMillis());
        if (delay > 0) {
            task.pending = true;
            scheduler.post(task.scheduled, delay);
        }
    }

    private void scheduleNext(Task task) {
        if (task.pending || destroyed || !started) return;
        long delay = task.immediate
                ? task.requestedIntervalMs
                : intervalPolicy.resolveInterval(
                        task.key, task.requestedIntervalMs, System.currentTimeMillis());
        if (delay > 0) {
            task.pending = true;
            scheduler.post(task.scheduled, delay);
        }
    }

    private void runOnce(Task task) {
        task.pending = false;
        if (destroyed || !started) return;
        try {
            task.action.run();
        } catch (RuntimeException ignored) {
            // One task must not prevent other lifecycle-bound tasks from being scheduled.
        }
        scheduleNext(task);
    }

    private void resumeAll() {
        for (Task task : tasks) scheduleInitial(task);
    }

    private void pauseAll() {
        for (Task task : tasks) {
            scheduler.remove(task.scheduled);
            task.pending = false;
        }
    }

    public void destroy() {
        if (destroyed) return;
        destroyed = true;
        pauseAll();
        tasks.clear();
    }
}
