package com.finaceplay.android.core.network.core;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** Immutable, backend-neutral HTTP request description. */
public final class NetworkRequest {
    private final String method;
    private final String url;
    private final Map<String, String> headers;
    private final byte[] body;
    private final long timeoutMillis;

    private NetworkRequest(Builder builder) {
        method = builder.method;
        url = builder.url;
        headers = Collections.unmodifiableMap(new LinkedHashMap<>(builder.headers));
        body = builder.body == null ? null : builder.body.clone();
        timeoutMillis = builder.timeoutMillis;
    }

    public static Builder builder(String method, String url) {
        return new Builder(method, url);
    }

    public String method() { return method; }
    public String url() { return url; }
    public Map<String, String> headers() { return headers; }
    public byte[] body() { return body == null ? null : body.clone(); }
    public long timeoutMillis() { return timeoutMillis; }

    public static final class Builder {
        private final String method;
        private final String url;
        private final Map<String, String> headers = new LinkedHashMap<>();
        private byte[] body;
        private long timeoutMillis = 30_000L;

        private Builder(String method, String url) {
            if (method == null || method.trim().isEmpty()) throw new IllegalArgumentException("HTTP method is required");
            if (url == null || url.trim().isEmpty()) throw new IllegalArgumentException("URL is required");
            this.method = method.trim().toUpperCase(java.util.Locale.ROOT);
            this.url = url.trim();
        }

        public Builder header(String name, String value) {
            if (name == null || name.trim().isEmpty()) throw new IllegalArgumentException("Header name is required");
            headers.put(name, Objects.requireNonNull(value, "header value"));
            return this;
        }

        public Builder headers(Map<String, String> values) {
            if (values != null) values.forEach(this::header);
            return this;
        }

        public Builder body(byte[] value) {
            body = value == null ? null : value.clone();
            return this;
        }

        public Builder timeoutMillis(long value) {
            if (value <= 0) throw new IllegalArgumentException("timeoutMillis must be positive");
            timeoutMillis = value;
            return this;
        }

        public NetworkRequest build() { return new NetworkRequest(this); }
    }
}
