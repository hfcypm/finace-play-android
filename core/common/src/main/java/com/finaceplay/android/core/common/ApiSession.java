package com.finaceplay.android.core.common;

/**
 * Holds the Finance API session-level settings used by the product data layer.
 *
 * <p>This is product configuration rather than a reusable transport primitive; the host app
 * controls its lifetime and must not expose credentials through diagnostics.
 */
public final class ApiSession {
    public static final String CLIENT_KEY_STORAGE = "finance_api_key";
    /** 历史占位符主机（旧版本默认值）：命中时一律回退到官方默认地址（见 getBaseUrl/setBaseUrl 迁移）。 */
    public static final String PLACEHOLDER_HOST = "your-api-host.example.com";
    /** 官方公开 API 基地址（非敏感，文档明示 Base URL）；未配置本地/设置页地址时的内置默认。 */
    public static final String DEFAULT_BASE_URL = "https://fuyao.aicubes.cn";

    private static volatile String apiKey = "";
    private static volatile String baseUrl = DEFAULT_BASE_URL;

    private ApiSession() {
    }

    public static String getApiKey() {
        return apiKey == null ? "" : apiKey;
    }

    public static void setApiKey(String key) {
        apiKey = key == null ? "" : key.trim();
    }

    public static void clearApiKey() {
        apiKey = "";
    }

    public static String getBaseUrl() {
        if (baseUrl == null || baseUrl.isEmpty() || baseUrl.contains(PLACEHOLDER_HOST)) {
            return DEFAULT_BASE_URL;
        }
        return baseUrl;
    }

    public static void setBaseUrl(String url) {
        String normalized = normalizeBaseUrl(url);
        if (normalized != null) baseUrl = normalized;
    }

    /**
     * 基址校验与归一化（P0 安全）：必须是 https 主机（回环/本机模拟器地址允许 http），
     * 不得带 userinfo/query/fragment。非法返回 null，调用方必须拒绝保存而不是静默生效。
     * 历史占位符主机命中时迁移到官方默认地址（与旧行为一致）。
     */
    public static String normalizeBaseUrl(String url) {
        if (url == null || url.trim().isEmpty()) return null;
        String v = url.trim();
        if (v.contains(PLACEHOLDER_HOST)) return DEFAULT_BASE_URL;
        try {
            java.net.URI u = new java.net.URI(v);
            String scheme = u.getScheme() == null ? "" : u.getScheme().toLowerCase(java.util.Locale.ROOT);
            String host = u.getHost();
            if (host == null || host.isEmpty()) return null;
            if (u.getUserInfo() != null || u.getQuery() != null || u.getFragment() != null) return null;
            boolean loopback = host.equalsIgnoreCase("localhost")
                || host.equals("127.0.0.1") || host.equals("10.0.2.2")
                || host.equals("[::1]") || host.equals("::1");
            if (!"https".equals(scheme) && !("http".equals(scheme) && loopback)) return null;
            StringBuilder sb = new StringBuilder();
            sb.append(scheme).append("://");
            if (host.contains(":")) sb.append('[').append(host).append(']');
            else sb.append(host);
            if (u.getPort() >= 0) sb.append(':').append(u.getPort());
            String path = u.getRawPath() == null ? "" : u.getRawPath().replaceAll("/+$", "");
            sb.append(path);
            return sb.toString();
        } catch (Exception e) {
            return null;
        }
    }

    public static boolean isValidBaseUrl(String url) {
        return normalizeBaseUrl(url) != null;
    }

    /** 凭据摘要作用域（对应服务端 SHA-256 scope）：隔离缓存与请求预算，不记录明文。 */
    public static String credentialScope() {
        String raw = getApiKey().isEmpty() ? ("anon:" + getBaseUrl()) : getApiKey();
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(raw.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return "scope-" + raw.hashCode();
        }
    }
}
