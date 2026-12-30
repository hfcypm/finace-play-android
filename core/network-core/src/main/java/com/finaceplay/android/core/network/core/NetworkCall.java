package com.finaceplay.android.core.network.core;

/** Handle for an in-flight request. Cancellation is best-effort and idempotent. */
public interface NetworkCall {
    void cancel();
    boolean isCancelled();
}
