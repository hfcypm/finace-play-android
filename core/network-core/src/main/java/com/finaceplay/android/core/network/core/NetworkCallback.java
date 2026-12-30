package com.finaceplay.android.core.network.core;

/**
 * Receives the terminal result of an asynchronous network operation.
 *
 * <p>Implementations should keep callback work lightweight and dispatch UI updates through the
 * host's main-thread mechanism. The transport contract does not prescribe a callback thread.
 */
public interface NetworkCallback {
    void onResponse(NetworkResponse response);
    void onFailure(Throwable failure);
}
