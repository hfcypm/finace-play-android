package com.finaceplay.android.core.runtime;

import android.os.Handler;
import android.widget.TextView;

import androidx.annotation.NonNull;
import org.jspecify.annotations.Nullable;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.function.Consumer;

/**
 * 感知生命周期的轮询和时钟调度。
 *
 * <p>所有公共方法都必须在主线程调用。生命周期持有者停止时暂停任务，销毁时取消任务。
 * 调度和时间策略由宿主负责。
 */
public final class PollingController {
    /** 延迟任务执行的抽象；宿主可以注入确定性调度器。 */
    public interface Scheduler {
        void post(Runnable runnable, long delayMs);
        void remove(Runnable runnable);
    }

    /** 提供时钟和间隔策略使用的当前墙上时钟时间。 */
    public interface TimeSource {
        long nowMillis();
    }

    /** 计算任务下一次延迟时间；结果不大于零时暂停该任务，直到后续恢复。 */
    public interface IntervalPolicy {
        /** 返回零或负数以暂停此任务。 */
        long resolveInterval(@Nullable String key, long requestedMs, long nowMs);
    }

    /** 将时间戳转换为可由宿主展示的时钟文本。 */
    public interface ClockFormatter {
        String format(long nowMs);
    }

    /** 用于显式取消任务和检查取消状态的句柄。 */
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
        final @Nullable String key;
        final boolean immediate;
        final Runnable scheduled;
        boolean pending;
        boolean cancelled;

        Task(Runnable action, long intervalMs, @Nullable String key, boolean immediate) {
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

    /** 使用基于 Handler 的调度器和默认策略创建控制器。 */
    public PollingController(LifecycleOwner owner, Handler handler) {
        this(owner, new HandlerScheduler(handler), IDENTITY_POLICY, DEFAULT_CLOCK_FORMATTER, SYSTEM_TIME);
    }

    /** 使用基于 Handler 的调度器以及宿主定义的间隔和时钟策略创建控制器。 */
    public PollingController(LifecycleOwner owner, Handler handler,
                             @Nullable IntervalPolicy intervalPolicy, @Nullable ClockFormatter clockFormatter) {
        this(owner, new HandlerScheduler(handler), intervalPolicy, clockFormatter, SYSTEM_TIME);
    }

    /** 为已提供调度器的宿主保留的兼容重载；使用宿主调度器和默认间隔、时钟策略创建控制器。 */
    public PollingController(LifecycleOwner owner, Scheduler scheduler) {
        this(owner, scheduler, IDENTITY_POLICY, DEFAULT_CLOCK_FORMATTER, SYSTEM_TIME);
    }

    /** 面向确定性测试和非 Handler 宿主调度器的公共注入入口。 */
    public PollingController(LifecycleOwner owner, Scheduler scheduler,
                             @Nullable IntervalPolicy intervalPolicy, @Nullable ClockFormatter clockFormatter,
                             @Nullable TimeSource timeSource) {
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

    /** 兼容 API。调用方需要显式取消时请使用 schedule()。 */
    public void start(@Nullable Runnable action, long intervalMs, @Nullable String key) {
        schedule(action, intervalMs, key);
    }

    /** 注册重复任务并返回可随时取消该任务的句柄。 */
    public TaskHandle schedule(@Nullable Runnable action, long intervalMs, @Nullable String key) {
        if (action == null || intervalMs <= 0 || destroyed) return CancelledHandle.INSTANCE;
        Task task = new Task(action, intervalMs, key, false);
        tasks.add(task);
        if (started) scheduleInitial(task);
        return task;
    }

    /**
     * Schedules a formatted clock tick without depending on any UI widget.
     * The callback runs on the injected Scheduler's execution context.
     */
    public TaskHandle scheduleClock(@Nullable Consumer<String> onTick) {
        return scheduleClock(onTick, 1000L);
    }

    /** Schedules a host-formatted clock callback at the requested positive interval. */
    public TaskHandle scheduleClock(@Nullable Consumer<String> onTick, long intervalMs) {
        if (onTick == null || intervalMs <= 0 || destroyed) return CancelledHandle.INSTANCE;
        Task task = new Task(
                () -> onTick.accept(clockFormatter.format(timeSource.nowMillis())),
                intervalMs, null, true);
        tasks.add(task);
        if (started) scheduleInitial(task);
        return task;
    }

    /**
     * Legacy TextView convenience adapter. New hosts should use scheduleClock
     * and decide themselves how to render the formatted value.
     */
    @Deprecated
    public void startClock(@Nullable TextView textView) {
        if (textView == null) return;
        scheduleClock(textView::setText, 1000L);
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
            // 隔离任务异常，避免单个回调中断其他已调度任务。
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

    /** 永久取消已注册任务；之后的调度请求将被忽略。 */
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
