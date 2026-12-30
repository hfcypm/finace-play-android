package com.finaceplay.android.core.network.core;

/**
 * 接收异步网络操作的最终结果。
 *
 * <p>实现类应避免在回调中执行繁重工作，并通过宿主的主线程机制分发 UI 更新。
 * 传输契约不规定回调所在的线程。
 */
public interface NetworkCallback {
    void onResponse(NetworkResponse response);
    void onFailure(Throwable failure);
}
