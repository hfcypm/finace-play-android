package com.finaceplay.android.core.network.core;

/**
 * Handle for an asynchronous transport operation.
 *
 * <p>Implementations expose cancellation of work already submitted to a transport. Cancellation
 * is best-effort: callers must still tolerate a callback racing with cancellation unless the
 * concrete transport explicitly guarantees otherwise.
 */
public interface NetworkCall {
    void cancel();
    boolean isCancelled();
}
