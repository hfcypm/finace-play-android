package com.finaceplay.android.core.network.core;

import org.jspecify.annotations.Nullable;

/**
 * 由宿主定义失败请求是否可以重试以及如何重试。
 *
 * <p>此契约本身不会执行重试。宿主或更高层客户端必须先评估幂等性、可重试的失败类型、
 * 尝试次数上限和退避策略，再次提交请求前完成这些判断。
 */
public interface RetryPolicy {
    boolean shouldRetry(int completedAttempts, @Nullable NetworkResponse response, @Nullable Throwable failure);
    long delayMillis(int completedAttempts, @Nullable NetworkResponse response, @Nullable Throwable failure);
}
