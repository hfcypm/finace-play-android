package com.finaceplay.android.core.network.core;

/**
 * 后端无关网络 API 与具体 HTTP 技术栈之间的适配边界。
 *
 * <p>宿主可以提供自己的实现（例如基于现有客户端实现），也可以使用可选适配器将此契约接入特定传输层。
 * 身份验证、端点允许列表、序列化和重试执行仍由宿主策略决定。
 */
public interface NetworkTransport {
    NetworkCall enqueue(NetworkRequest request, NetworkCallback callback);
}
