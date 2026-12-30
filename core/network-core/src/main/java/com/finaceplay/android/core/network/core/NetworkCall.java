package com.finaceplay.android.core.network.core;

/**
 * 异步传输操作的句柄。
 *
 * <p>实现类提供取消已提交至传输层任务的能力。取消操作尽力而为：除非具体传输实现明确保证，
 * 否则调用方仍须允许回调与取消操作发生竞态。
 */
public interface NetworkCall {
    void cancel();
    boolean isCancelled();
}
