package com.finaceplay.android.core.network.core;

import org.jspecify.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** 不可变的 HTTP 响应；响应体字节会进行防御性复制。 */
public final class NetworkResponse {
    private final int statusCode;
    private final Map<String, String> headers;
    private final byte[] body;

    public NetworkResponse(int statusCode, @Nullable Map<String, String> headers, @Nullable byte[] body) {
        if (statusCode < 0) throw new IllegalArgumentException("statusCode cannot be negative");
        this.statusCode = statusCode;
        this.headers = Collections.unmodifiableMap(
                headers == null ? new LinkedHashMap<>() : new LinkedHashMap<>(headers));
        this.body = body == null ? new byte[0] : body.clone();
    }

    public int statusCode() { return statusCode; }
    public Map<String, String> headers() { return headers; }
    public byte[] body() { return body.clone(); }
    public boolean isSuccessful() { return statusCode >= 200 && statusCode < 300; }
}
