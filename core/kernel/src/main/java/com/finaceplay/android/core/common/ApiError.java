package com.finaceplay.android.core.common;

/**
 * Finance-specific API error compatibility model.
 *
 * <p>Envelope-code classification, API-key/permission handling, localized
 * messages and retryability are product policy. Generic Framework modules
 * must keep their own error type and must not depend on this class.
 */
public class ApiError extends Exception {
    public enum Kind { CREDENTIALS, RESTRICTED, QUOTA, RATE, TIMEOUT, NETWORK, CONTRACT, REQUEST }

    public final Kind kind;
    public final Integer code;
    public final String requestId;

    public ApiError(Kind kind, String message) {
        this(kind, message, null, null);
    }

    public ApiError(Kind kind, String message, Integer code, String requestId) {
        super(message);
        this.kind = kind;
        this.code = code;
        this.requestId = requestId;
    }

    public boolean isRetryable() {
        return kind == Kind.NETWORK || kind == Kind.TIMEOUT || kind == Kind.RATE;
    }

    public static ApiError classify(Integer code, String message, int status, String id) {
        String msg = message == null ? "" : message.trim();
        java.util.function.BiFunction<Kind, String, ApiError> err =
            (kind, detail) -> new ApiError(kind, detail, code, id);
        if (msg.matches("(?s).*daily_limited.*") || msg.contains("今日调用额度")) {
            return err.apply(Kind.QUOTA, "已达到接口今日调用额度上限，请明日再试");
        }
        if (code != null && code == 2004 || msg.matches("(?s).*AI\\s*客户端专用.*") || status == 403) {
            return err.apply(Kind.RESTRICTED, "当前 API Key 未开通该接口权限");
        }
        // 新版文档：2001=未认证（缺失/无效密钥），2003=权限不足（无权调用该 capability）。
        // 但线上实测缺密钥时返回 2003 + "Missing X-api-key"，故先按消息区分：含 api-key 字样视为凭证问题。
        if (msg.matches("(?is).*api[-_ ]?key.*")) {
            return err.apply(Kind.CREDENTIALS, "API Key 无效或缺失，请检查服务端或设置页密钥配置");
        }
        if (code != null && code == 2003) {
            return err.apply(Kind.RESTRICTED, "当前 API Key 未开通该接口权限");
        }
        if (code != null && code == 2001 || status == 401) {
            return err.apply(Kind.CREDENTIALS, "API Key 无效或缺失，请检查服务端或设置页密钥配置");
        }
        if (code != null && code == 4001 || status == 429 || msg.contains("rate_limited")) {
            return err.apply(Kind.RATE, "触发接口频率限制，请稍后重试");
        }
        if (code != null && code == 3001) {
            return err.apply(Kind.REQUEST, "标的不存在或合约已到期：" + msg);
        }
        if (code != null && code == 3002) {
            return err.apply(Kind.REQUEST, "数据未就绪，请稍后重试：" + msg);
        }
        if (code != null && code == 3004) {
            return err.apply(Kind.REQUEST, "该标的类型不支持此功能：" + msg);
        }
        if (code != null && code == 5002) {
            return err.apply(Kind.TIMEOUT, "上游服务响应超时，请稍后重试");
        }
        if (code != null && (code == 5001 || code == 5003)) {
            return err.apply(Kind.NETWORK, "数据源服务暂时不可用，请稍后重试");
        }
        if (status == 504 || msg.contains("timeout")) {
            return err.apply(Kind.TIMEOUT, "行情服务响应超时");
        }
        if (status >= 500 && (code == null || code == -1)) {
            return err.apply(Kind.NETWORK, "行情服务暂不可用，请稍后重试");
        }
        return err.apply(Kind.REQUEST, msg.isEmpty() ? "接口请求失败" : msg);
    }

    public static ApiError classify(Integer code, String message) {
        return classify(code, message, 0, null);
    }

    public static String friendly(Integer code, String message) {
        return classify(code, message).getMessage();
    }
}
