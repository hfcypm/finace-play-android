package com.finaceplay.android.core.network.core;

/**
 * Adapter boundary between the backend-neutral network API and a concrete HTTP stack.
 *
 * <p>Hosts may provide their own implementation (for example, based on an existing client),
 * while optional adapters can bridge this contract to a specific transport. Authentication,
 * endpoint allowlists, serialization and retry execution remain host policies.
 */
public interface NetworkTransport {
    NetworkCall enqueue(NetworkRequest request, NetworkCallback callback);
}
