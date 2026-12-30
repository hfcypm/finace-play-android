package io.finaceplay.sample.minimalhost;

import com.finaceplay.android.core.network.core.NetworkCall;
import com.finaceplay.android.core.network.core.NetworkCallback;
import com.finaceplay.android.core.network.core.NetworkRequest;
import com.finaceplay.android.core.network.core.NetworkResponse;
import com.finaceplay.android.core.network.core.NetworkTransport;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Example host-owned adapter. It intentionally uses the JDK/Android platform
 * HTTP stack and does not depend on the optional core-network-okhttp artifact.
 *
 * <p>Production hosts should add their own TLS, proxy, observability, credential,
 * redirect and endpoint policies before adopting an adapter like this.
 */
final class UrlConnectionTransport implements NetworkTransport {
    private final ExecutorService executor = Executors.newCachedThreadPool();

    @Override
    public NetworkCall enqueue(NetworkRequest request, NetworkCallback callback) {
        AtomicBoolean cancelled = new AtomicBoolean(false);
        final HttpURLConnection[] connection = new HttpURLConnection[1];

        Future<?> future = executor.submit(() -> {
            try {
                connection[0] = (HttpURLConnection) new URL(request.url()).openConnection();
                HttpURLConnection active = connection[0];
                active.setRequestMethod(request.method());
                active.setConnectTimeout((int) Math.min(Integer.MAX_VALUE, request.timeoutMillis()));
                active.setReadTimeout((int) Math.min(Integer.MAX_VALUE, request.timeoutMillis()));
                for (Map.Entry<String, String> header : request.headers().entrySet()) {
                    active.setRequestProperty(header.getKey(), header.getValue());
                }

                byte[] body = request.body();
                if (body != null && body.length > 0) {
                    active.setDoOutput(true);
                    try (OutputStream output = active.getOutputStream()) {
                        output.write(body);
                    }
                }

                int status = active.getResponseCode();
                InputStream stream = status >= 400 ? active.getErrorStream() : active.getInputStream();
                byte[] responseBody = stream == null ? new byte[0] : readFully(stream);
                Map<String, String> headers = new LinkedHashMap<>();
                active.getHeaderFields().forEach((name, values) -> {
                    if (name != null && values != null && !values.isEmpty()) {
                        headers.put(name, String.join(",", values));
                    }
                });
                if (!cancelled.get()) {
                    callback.onResponse(new NetworkResponse(status, headers, responseBody));
                }
            } catch (Throwable failure) {
                if (!cancelled.get()) callback.onFailure(failure);
            } finally {
                if (connection[0] != null) connection[0].disconnect();
            }
        });

        return new NetworkCall() {
            @Override public void cancel() {
                cancelled.set(true);
                future.cancel(true);
                if (connection[0] != null) connection[0].disconnect();
            }

            @Override public boolean isCancelled() {
                return cancelled.get();
            }
        };
    }

    private static byte[] readFully(InputStream input) throws java.io.IOException {
        try (InputStream stream = input; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = stream.read(buffer)) != -1) output.write(buffer, 0, count);
            return output.toByteArray();
        }
    }
}
