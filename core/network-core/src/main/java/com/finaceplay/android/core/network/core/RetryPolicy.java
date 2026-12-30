package com.finaceplay.android.core.network.core;

/** Host-owned retry decision. The framework never retries unless a policy is explicitly supplied. */
public interface RetryPolicy {
    boolean shouldRetry(int completedAttempts, NetworkResponse response, Throwable failure);
    long delayMillis(int completedAttempts, NetworkResponse response, Throwable failure);
}
