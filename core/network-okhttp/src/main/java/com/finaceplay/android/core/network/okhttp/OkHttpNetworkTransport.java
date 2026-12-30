package com.finaceplay.android.core.network.okhttp;

import com.finaceplay.android.core.network.core.NetworkCall;
import com.finaceplay.android.core.network.core.NetworkCallback;
import com.finaceplay.android.core.network.core.NetworkRequest;
import com.finaceplay.android.core.network.core.NetworkResponse;
import com.finaceplay.android.core.network.core.NetworkTransport;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.Headers;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** Optional OkHttp adapter for the backend-neutral network contracts. */
public final class OkHttpNetworkTransport implements NetworkTransport {
    private final OkHttpClient baseClient;

    public OkHttpNetworkTransport() {
        this(new OkHttpClient.Builder().build());
    }

    public OkHttpNetworkTransport(OkHttpClient client) {
        if (client == null) throw new IllegalArgumentException("OkHttpClient is required");
        this.baseClient = client;
    }

    @Override public NetworkCall enqueue(NetworkRequest request, NetworkCallback callback) {
        if (request == null) throw new IllegalArgumentException("request is required");
        if (callback == null) throw new IllegalArgumentException("callback is required");

        OkHttpClient client = baseClient.newBuilder()
                .callTimeout(request.timeoutMillis(), TimeUnit.MILLISECONDS)
                .build();
        Request.Builder builder = new Request.Builder().url(request.url());
        for (Map.Entry<String, String> header : request.headers().entrySet()) {
            builder.header(header.getKey(), header.getValue());
        }

        byte[] bytes = request.body();
        RequestBody body = bytes == null ? null
                : RequestBody.create(MediaType.parse(
                        request.headers().getOrDefault("Content-Type", "application/octet-stream")), bytes);
        builder.method(request.method(), requiresBody(request.method()) && body == null
                ? RequestBody.create(null, new byte[0]) : body);

        Call call = client.newCall(builder.build());
        call.enqueue(new Callback() {
            @Override public void onFailure(Call ignored, IOException failure) {
                callback.onFailure(failure);
            }

            @Override public void onResponse(Call ignored, Response response) {
                try (Response closeable = response) {
                    ResponseBody responseBody = closeable.body();
                    byte[] responseBytes = responseBody == null ? new byte[0] : responseBody.bytes();
                    Map<String, String> responseHeaders = new LinkedHashMap<>();
                    Headers headers = closeable.headers();
                    for (int i = 0; i < headers.size(); i++) {
                        responseHeaders.put(headers.name(i), headers.value(i));
                    }
                    callback.onResponse(new NetworkResponse(
                            closeable.code(), responseHeaders, responseBytes));
                } catch (IOException failure) {
                    callback.onFailure(failure);
                }
            }
        });
        return new NetworkCall() {
            @Override public void cancel() { call.cancel(); }
            @Override public boolean isCancelled() { return call.isCanceled(); }
        };
    }

    private static boolean requiresBody(String method) {
        return "POST".equals(method) || "PUT".equals(method) || "PATCH".equals(method);
    }
}
