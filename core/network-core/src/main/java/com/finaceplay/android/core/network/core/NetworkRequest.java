package com.finaceplay.android.core.network.core;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Immutable, backend-neutral description of one HTTP request.
 *
 * <p>The value object carries only transport-level data. Authentication, base-URL resolution,
 * serialization, retry execution and endpoint policy belong to the host or transport adapter.
 * Header collections are copied on construction and the body is defensively copied both in
 * and out, preventing callers from mutating a request after it has been built.
 */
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

    /** Starts construction with the required HTTP method and absolute or adapter-resolved URL. */
    public static Builder builder(String method, String url) {
        return new Builder(method, url);
    }

    /** Returns the normalized uppercase HTTP method. */
    public String method() { return method; }
    /** Returns the request URL exactly as normalized by the builder. */
    public String url() { return url; }
    /** Returns an immutable snapshot of request headers. */
    public Map<String, String> headers() { return headers; }
    /** Returns a defensive copy of the body, or null when the request has no body. */
    public byte[] body() { return body == null ? null : body.clone(); }
    /** Returns the per-request timeout in milliseconds. */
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

        /** Adds or replaces one header value. Header-name validation is intentionally minimal. */
        public Builder header(String name, String value) {
            if (name == null || name.trim().isEmpty()) throw new IllegalArgumentException("Header name is required");
            headers.put(name, Objects.requireNonNull(value, "header value"));
            return this;
        }

        /** Adds all supplied headers using the same validation as {@link #header(String, String)}. */
        public Builder headers(Map<String, String> values) {
            if (values != null) values.forEach(this::header);
            return this;
        }

        /** Sets a defensive copy of the optional request body. */
        public Builder body(byte[] value) {
            body = value == null ? null : value.clone();
            return this;
        }

        /** Sets a positive timeout in milliseconds. */
        public Builder timeoutMillis(long value) {
            if (value <= 0) throw new IllegalArgumentException("timeoutMillis must be positive");
            timeoutMillis = value;
            return this;
        }

        /** Builds an immutable request snapshot from the current builder values. */
        public NetworkRequest build() { return new NetworkRequest(this); }
    }
}
