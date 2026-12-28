package com.finaceplay.android.core.network;

import com.finaceplay.android.core.common.ApiError;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * 响应信封解析（自 FinanceApiClient 拆出，行为与原实现逐字一致）：
 * {code, message, request_id, data} 校验与错误分类衔接。
 */
final class EnvelopeCodec {
    private EnvelopeCodec() {
    }

    static FinanceApiClient.ProxyResult parseEnvelope(String text, int status, String requestIdHeader) {
        FinanceApiClient.ProxyResult r = new FinanceApiClient.ProxyResult();
        r.status = status;
        r.rawText = text == null ? "" : text;
        JsonElement raw = null;
        JsonObject body = null;
        try {
            raw = text == null || text.isEmpty() ? null : JsonParser.parseString(text);
            if (raw != null && raw.isJsonObject()) body = raw.getAsJsonObject();
        } catch (Exception ignored) {
            raw = null;
        }
        Integer code = null;
        if (body != null && body.has("code") && body.get("code").isJsonPrimitive()
            && body.get("code").getAsJsonPrimitive().isNumber()) {
            code = body.get("code").getAsInt();
        }
        boolean hasData = body != null && body.has("data");
        boolean valid = body != null && code != null && (code != 0 || hasData);
        r.raw = raw;
        r.code = code;
        r.message = valid
            ? (body.has("message") && !body.get("message").isJsonNull() ? body.get("message").getAsString() : null)
            : (status >= 200 && status < 300 ? "接口响应结构异常" : "HTTP " + status);
        String rid = body != null && body.has("request_id") && !body.get("request_id").isJsonNull()
            ? body.get("request_id").getAsString() : requestIdHeader;
        r.requestId = rid;
        r.data = body != null && body.has("data") ? body.get("data") : null;
        r.ok = valid && status >= 200 && status < 300 && code == 0;
        return r;
    }

    static JsonElement checked(FinanceApiClient.ProxyResult res) throws ApiError {
        if (!res.ok) throw ApiError.classify(res.code, res.message, res.status, res.requestId);
        return res.data;
    }
}
