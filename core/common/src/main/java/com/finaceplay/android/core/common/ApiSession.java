package com.finaceplay.android.core.common;

/**
 * 客户端会话凭据（对应 Web 设置页 sessionStorage 的 finance_api_key）：
 * 仅保存在内存，进程结束即失效，绝不写入任何持久化存储；旧版 localStorage 键不再读取。
 * 上游地址为非敏感配置，由 core:datastore 持久化（对应服务端 FINANCE_API_BASE_URL）。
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
        if (url != null && !url.trim().isEmpty()) {
            String v = url.trim().replaceAll("/+$", "");
            baseUrl = v.contains(PLACEHOLDER_HOST) ? DEFAULT_BASE_URL : v;
        }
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
