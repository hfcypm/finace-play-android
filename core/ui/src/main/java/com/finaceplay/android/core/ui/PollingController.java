package com.finaceplay.android.core.ui;

import android.os.Handler;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

import com.finaceplay.android.core.common.CachePolicy;
import com.finaceplay.android.core.common.CalendarDomain;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * 生命周期感知的轮询/时钟调度（自 FinanceActivity 的手写 Handler 自调度拆出）。
 *
 * <p>语义与旧实现保持一致：轮询首次延迟与每次间隔都走
 * {@link CachePolicy#refreshInterval} 节流（含 A 股时段外降频到 15 分钟上限），
 * 时钟立即刷新并每秒跳动，用户任务抛异常不中断调度。但新增生命周期纪律：
 * 页面 STOP 后暂停全部调度（不再后台耗电/耗流量），START 恢复，DESTROY 清理。
 * 调度器可注入（{@link Scheduler}），便于单测用假调度器驱动。
 */
public final class PollingController {

    /** 调度抽象：生产用 Handler 实现，测试用假实现手动触发。 */
    interface Scheduler {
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

    private final class Task {
        final Runnable userTask;
        final long intervalMs;
        final String path;
        final boolean immediate;
        final Runnable scheduled;
        boolean pending;

        Task(Runnable userTask, long intervalMs, String path, boolean immediate) {
            this.userTask = userTask;
            this.intervalMs = intervalMs;
            this.path = path;
            this.immediate = immediate;
            this.scheduled = () -> runOnce(this);
        }
    }

    private final Scheduler scheduler;
    private final List<Task> tasks = new ArrayList<>();
    private boolean started;
    private boolean destroyed;

    public PollingController(LifecycleOwner owner, Handler handler) {
        this(owner, new HandlerScheduler(handler));
    }

    PollingController(LifecycleOwner owner, Scheduler scheduler) {
        this.scheduler = scheduler;
        owner.getLifecycle().addObserver(new DefaultLifecycleObserver() {
            @Override
            public void onStart(@NonNull LifecycleOwner owner) {
                started = true;
                resumeAll();
            }

            @Override
            public void onStop(@NonNull LifecycleOwner owner) {
                started = false;
                pauseAll();
            }

            @Override
            public void onDestroy(@NonNull LifecycleOwner owner) {
                destroy();
            }
        });
        // 页面可能已在 STARTED 之后才懒创建控制器：补齐初始状态标记（回调先到时为空转，安全）。
        if (owner.getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
            started = true;
            resumeAll();
        }
    }

    /** 按 CachePolicy 节流规则周期刷新；页面不在前台时自动暂停。 */
    public void start(Runnable task, long intervalMs, String path) {
        if (task == null || intervalMs <= 0) return;
        addTask(new Task(task, intervalMs, path, false));
    }

    /** 北京时间时钟：立即刷新，此后每秒跳动；页面不可见时暂停。 */
    public void startClock(TextView textView) {
        if (textView == null) return;
        addTask(new Task(
                () -> textView.setText(formatClockText(System.currentTimeMillis())),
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
        long delay = CachePolicy.refreshInterval(task.path, task.intervalMs);
        if (delay > 0) {
            task.pending = true;
            scheduler.post(task.scheduled, delay);
        }
    }

    private void scheduleNext(Task task) {
        if (task.pending || destroyed || !started) return;
        long delay = task.immediate
                ? task.intervalMs
                : CachePolicy.refreshInterval(task.path, task.intervalMs);
        if (delay > 0) {
            task.pending = true;
            scheduler.post(task.scheduled, delay);
        }
    }

    private void runOnce(Task task) {
        task.pending = false;
        if (destroyed || !started) return;
        try {
            task.userTask.run();
        } catch (Exception ignored) {
            // 面板级错误由各查询的 LiveState 呈现（与旧实现一致）
        }
        scheduleNext(task);
    }

    private void resumeAll() {
        for (Task task : tasks) {
            scheduleInitial(task);
        }
    }

    private void pauseAll() {
        for (Task task : tasks) {
            scheduler.remove(task.scheduled);
            task.pending = false;
        }
    }

    /** 幂等清理：取消全部待调度并丢弃任务（生命周期 DESTROYED 时自动调用）。 */
    public void destroy() {
        if (destroyed) return;
        destroyed = true;
        pauseAll();
        tasks.clear();
    }

    /** “MM-dd HH:mm:ss 北京时间 · 周X · 时段”文案（逻辑自 FinanceActivity 原样搬移）。 */
    static String formatClockText(long nowMs) {
        SimpleDateFormat f = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.CHINA);
        f.setTimeZone(TimeZone.getTimeZone("GMT+8"));
        String phase = CalendarDomain.marketPhase(nowMs, null).label;
        String wd = CalendarDomain.weekday(CalendarDomain.shanghaiDate(nowMs));
        return f.format(new Date(nowMs)) + " 北京时间 · 周" + wd + " · " + phase;
    }
}
