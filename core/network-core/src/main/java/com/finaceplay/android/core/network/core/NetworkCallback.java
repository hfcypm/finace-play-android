package com.finaceplay.android.core.network.core;

/** Terminal callback. An implementation must invoke exactly one terminal method per call. */
public interface NetworkCallback {
    void onResponse(NetworkResponse response);
    void onFailure(Throwable failure);
}
