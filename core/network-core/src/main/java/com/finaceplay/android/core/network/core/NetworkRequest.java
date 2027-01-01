package com.finaceplay.android.core.network.core;

import org.jspecify.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * 不可变且与后端无关的 HTTP 请求描述。
 *
 * <p>此值对象仅承载传输层数据。身份验证、基址解析、序列化、重试执行和端点策略由宿主或传输适配器负责。
 * 构造时会复制请求头集合，读取和写入请求体时都会防御性复制，防止请求构建后被调用方修改。
 */
public final class NetworkRequest {
    private final String method;
    private final String url;
    private final Map<String, String> headers;
    private final byte @Nullable [] body;
    private final long timeoutMillis;

    private NetworkRequest(Builder builder) {
        method = builder.method;
        url = builder.url;
        headers = Collections.unmodifiableMap(new LinkedHashMap<>(builder.headers));
        body = builder.body == null ? null : builder.body.clone();
        timeoutMillis = builder.timeoutMillis;
    }

    /** 使用必需的 HTTP 方法以及绝对 URL 或由适配器解析的 URL 开始构建请求。 */
    public static Builder builder(String method, String url) {
        return new Builder(method, url);
    }

    /** 返回规范化为大写的 HTTP 方法。 */
    public String method() { return method; }
    /** 按构建器规范化后的形式返回请求 URL。 */
    public String url() { return url; }
    /** 返回不可变的请求头快照。 */
    public Map<String, String> headers() { return headers; }
    /** 返回请求体的防御性副本；请求没有请求体时返回 null。 */
    public byte @Nullable [] body() { return body == null ? null : body.clone(); }
    /** 返回此请求的超时时间，单位为毫秒。 */
    public long timeoutMillis() { return timeoutMillis; }

    public static final class Builder {
        private final String method;
        private final String url;
        private final Map<String, String> headers = new LinkedHashMap<>();
        private byte @Nullable [] body;
        private long timeoutMillis = 30_000L;

        private Builder(String method, String url) {
            if (method == null || method.trim().isEmpty()) throw new IllegalArgumentException("HTTP method is required");
            if (url == null || url.trim().isEmpty()) throw new IllegalArgumentException("URL is required");
            this.method = method.trim().toUpperCase(java.util.Locale.ROOT);
            this.url = url.trim();
        }

        /** 添加或替换一个请求头值。请求头名称校验有意保持最小化。 */
        public Builder header(String name, String value) {
            if (name == null || name.trim().isEmpty()) throw new IllegalArgumentException("Header name is required");
            headers.put(name, Objects.requireNonNull(value, "header value"));
            return this;
        }

        /** 使用与 {@link #header(String, String)} 相同的校验规则添加所有给定请求头。 */
        public Builder headers(@Nullable Map<String, String> values) {
            if (values != null) values.forEach(this::header);
            return this;
        }

        /** 设置可选请求体的防御性副本。 */
        public Builder body(byte @Nullable [] value) {
            body = value == null ? null : value.clone();
            return this;
        }

        /** 设置大于零的超时时间，单位为毫秒。 */
        public Builder timeoutMillis(long value) {
            if (value <= 0) throw new IllegalArgumentException("timeoutMillis must be positive");
            timeoutMillis = value;
            return this;
        }

        /** 根据当前构建器的值生成不可变请求快照。 */
        public NetworkRequest build() { return new NetworkRequest(this); }
    }
}
