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
 * <p>All public methods must be called on the main thread. Work pauses while the owner is
 * stopped and is cancelled when it is destroyed. Scheduling and time policies are host-owned.
 */
public final class PollingController {
    /** Abstraction over delayed task execution; the host may inject a deterministic scheduler. */
    public interface Scheduler {
        void post(Runnable runnable, long delayMs);
        void remove(Runnable runnable);
    }

    /** Supplies the current wall-clock time used by clock and interval policies. */
    public interface TimeSource {
        long nowMillis();
    }

    /** Resolves a task's next delay; non-positive results pause that task until a later resume. */
    public interface IntervalPolicy {
        /** Return zero or a negative value to pause this task. */
        long resolveInterval(String key, long requestedMs, long nowMs);
    }

    /** Converts a timestamp into host-presentable clock text. */
    public interface ClockFormatter {
        String format(long nowMs);
    }

    /** Handle returned for explicit cancellation and cancellation-state inspection. */
    public interface TaskHandle {
        void cancel();
        boolean isCancelled();
    }

    static final class HandlerScheduler implements Scheduler {
        private final Handler handler;

        HandlerScheduler(Handler handler) {
            if (handler == null) throw new IllegalArgumentException("Handler is required");
            this.handler = handler;
        }

        @Override public void post(Runnable runnable, long delayMs) {
            handler.postDelayed(runnable, Math.max(0L, delayMs));
        }

        @Override public void remove(Runnable runnable) {
            handler.removeCallbacks(runnable);
        }
    }

    private static final IntervalPolicy IDENTITY_POLICY = (key, requestedMs, nowMs) -> requestedMs;
    private static final TimeSource SYSTEM_TIME = System::currentTimeMillis;
    private static final ClockFormatter DEFAULT_CLOCK_FORMATTER = nowMs -> {
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());
        format.setTimeZone(TimeZone.getDefault());
        return format.format(new Date(nowMs));
    };

    private final class Task implements TaskHandle {
        final Runnable action;
        final long requestedIntervalMs;
        final String key;
        final boolean immediate;
        final Runnable scheduled;
        boolean pending;
        boolean cancelled;

        Task(Runnable action, long intervalMs, String key, boolean immediate) {
            this.action = action;
            this.requestedIntervalMs = intervalMs;
            this.key = key;
            this.immediate = immediate;
            this.scheduled = () -> runOnce(this);
        }

        @Override public void cancel() {
            cancelTask(this);
        }

        @Override public boolean isCancelled() {
            return cancelled;
        }
    }

    private final Scheduler scheduler;
    private final IntervalPolicy intervalPolicy;
    private final ClockFormatter clockFormatter;
    private final TimeSource timeSource;
    private final List<Task> tasks = new ArrayList<>();
    private boolean started;
    private boolean destroyed;

    /** Creates a controller using a Handler-backed scheduler and default policies. */
    public PollingController(LifecycleOwner owner, Handler handler) {
        this(owner, new HandlerScheduler(handler), IDENTITY_POLICY, DEFAULT_CLOCK_FORMATTER, SYSTEM_TIME);
    }

    /** Creates a Handler-backed controller with host-defined interval and clock policies. */
    public PollingController(LifecycleOwner owner, Handler handler,
                             IntervalPolicy intervalPolicy, ClockFormatter clockFormatter) {
        this(owner, new HandlerScheduler(handler), intervalPolicy, clockFormatter, SYSTEM_TIME);
    }

    /** Compatibility overload for hosts that already provide a scheduler. */
    /** Creates a controller with a host scheduler and default interval/clock policies. */
    public PollingController(LifecycleOwner owner, Scheduler scheduler) {
        this(owner, scheduler, IDENTITY_POLICY, DEFAULT_CLOCK_FORMATTER, SYSTEM_TIME);
    }

    /** Public injection point for deterministic tests and non-Handler host schedulers. */
    public PollingController(LifecycleOwner owner, Scheduler scheduler,
                             IntervalPolicy intervalPolicy, ClockFormatter clockFormatter,
                             TimeSource timeSource) {
        if (owner == null) throw new IllegalArgumentException("LifecycleOwner is required");
        if (scheduler == null) throw new IllegalArgumentException("Scheduler is required");
        this.scheduler = scheduler;
        this.intervalPolicy = intervalPolicy != null ? intervalPolicy : IDENTITY_POLICY;
        this.clockFormatter = clockFormatter != null ? clockFormatter : DEFAULT_CLOCK_FORMATTER;
        this.timeSource = timeSource != null ? timeSource : SYSTEM_TIME;

        owner.getLifecycle().addObserver(new DefaultLifecycleObserver() {
            @Override public void onStart(@NonNull LifecycleOwner lifecycleOwner) {
                started = true;
                resumeAll();
            }

            @Override public void onStop(@NonNull LifecycleOwner lifecycleOwner) {
                started = false;
                pauseAll();
            }

            @Override public void onDestroy(@NonNull LifecycleOwner lifecycleOwner) {
                destroy();
            }
        });

        if (owner.getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.STARTED)) {
            started = true;
            resumeAll();
        }
    }

    /** Compatibility API. Use schedule() when the caller needs explicit cancellation. */
    public void start(Runnable action, long intervalMs, String key) {
        schedule(action, intervalMs, key);
    }

    /** Registers a repeating task and returns a handle that can cancel it at any time. */
    public TaskHandle schedule(Runnable action, long intervalMs, String key) {
        if (action == null || intervalMs <= 0 || destroyed) return CancelledHandle.INSTANCE;
        Task task = new Task(action, intervalMs, key, false);
        tasks.add(task);
        if (started) scheduleInitial(task);
        return task;
    }

    /** Updates the supplied TextView once per second while the lifecycle owner is started. */
    public void startClock(TextView textView) {
        if (textView == null || destroyed) return;
        Task task = new Task(
                () -> textView.setText(clockFormatter.format(timeSource.nowMillis())),
                1000L, null, true);
        tasks.add(task);
        if (started) scheduleInitial(task);
    }

    private void scheduleInitial(Task task) {
        if (task.pending || task.cancelled || destroyed) return;
        if (task.immediate) {
            task.pending = true;
            scheduler.post(task.scheduled, 0L);
            return;
        }
        long delay = intervalPolicy.resolveInterval(
                task.key, task.requestedIntervalMs, timeSource.nowMillis());
        if (delay > 0) {
            task.pending = true;
            scheduler.post(task.scheduled, delay);
        }
    }

    private void scheduleNext(Task task) {
        if (task.pending || task.cancelled || destroyed || !started) return;
        long delay = task.immediate
                ? task.requestedIntervalMs
                : intervalPolicy.resolveInterval(
                        task.key, task.requestedIntervalMs, timeSource.nowMillis());
        if (delay > 0) {
            task.pending = true;
            scheduler.post(task.scheduled, delay);
        }
    }

    private void runOnce(Task task) {
        task.pending = false;
        if (task.cancelled || destroyed || !started) return;
        try {
            task.action.run();
        } catch (RuntimeException ignored) {
            // Isolate task failures so one callback cannot break other scheduled work.
        }
        scheduleNext(task);
    }

    private void cancelTask(Task task) {
        if (task.cancelled) return;
        task.cancelled = true;
        if (task.pending) scheduler.remove(task.scheduled);
        task.pending = false;
        tasks.remove(task);
    }

    private void resumeAll() {
        for (Task task : tasks) scheduleInitial(task);
    }

    private void pauseAll() {
        for (Task task : tasks) {
            if (task.pending) scheduler.remove(task.scheduled);
            task.pending = false;
        }
    }

    /** Permanently cancels registered work; subsequent scheduling requests are ignored. */
    public void destroy() {
        if (destroyed) return;
        destroyed = true;
        pauseAll();
        for (Task task : tasks) task.cancelled = true;
        tasks.clear();
    }

    private enum CancelledHandle implements TaskHandle {
        INSTANCE;
        @Override public void cancel() { }
        @Override public boolean isCancelled() { return true; }
    }
}
