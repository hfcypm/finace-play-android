package com.finaceplay.android.core.network.core;

/** Asynchronous transport contract; deliberately independent of OkHttp and Android. */
public interface NetworkTransport {
    NetworkCall enqueue(NetworkRequest request, NetworkCallback callback);
}
