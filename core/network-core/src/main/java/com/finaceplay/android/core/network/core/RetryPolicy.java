package com.finaceplay.android.core.network.core;

/**
 * Host-owned description of whether and how a failed request may be retried.
 *
 * <p>This contract does not itself execute retries. The host or a higher-level client must
 * evaluate idempotency, retryable failure categories, attempt limits and backoff before
 * resubmitting a request.
 */
public interface RetryPolicy {
    boolean shouldRetry(int completedAttempts, NetworkResponse response, Throwable failure);
    long delayMillis(int completedAttempts, NetworkResponse response, Throwable failure);
}
