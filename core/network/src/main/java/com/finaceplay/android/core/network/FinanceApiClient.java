package com.finaceplay.android.core.network;

import com.finaceplay.android.core.common.ApiError;
import com.finaceplay.android.core.common.ApiSession;
import com.finaceplay.android.core.common.EndpointCatalog;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 金融数据客户端（对应 Web lib/client.ts + server/upstream.ts 的合并层）：
 * Web 端浏览器经 /proxy 与 /api/stock-board 服务端代理访问上游；Android 直连上游地址，
 * 但保留同一套契约——响应信封校验、x-api-key 头、50s 超时、凭据/参数准入、300 次/分钟预算、
 * 可重试错误退避重试 1 次、错误分类（classifyError）。聚合分页（board.ts）在 core:data。
 */
public class FinanceApiClient {

    public static final class ProxyResult {
        public boolean ok;
        public int status;
        public Integer code;
        public String message;
        public String requestId;
        public JsonElement data;
        public JsonElement raw;
        public String rawText = "";
    }

    public static final class BytesResult {
        public int status;
        public byte[] body = new byte[0];
        public Map<String, String> headers = new LinkedHashMap<>();

        public String header(String name) {
            for (Map.Entry<String, String> e : headers.entrySet()) {
                if (e.getKey().equalsIgnoreCase(name)) return e.getValue();
            }
            return null;
        }
    }

    public interface Transport {
        BytesResult execute(String url, Map<String, String> headers, boolean followRedirects) throws IOException;
    }

    /** 每进程、每凭据摘要 60 秒窗口预算（对应 upstream.ts takeBudget）。 */
    public static final class RequestBudget {
        private static final class Window {
            long expires;
            int count;
        }

        private final Map<String, Window> windows = new ConcurrentHashMap<>();
        private final int limit;

        public RequestBudget(int limit) {
            this.limit = limit > 0 ? limit : 300;
        }

        public static RequestBudget fromEnvironment() {
            int limit = 300;
            String v = System.getProperty("finance.requestsPerMinute");
            if (v != null) {
                try { limit = Integer.parseInt(v.trim()); } catch (Exception ignored) { }
            }
            return new RequestBudget(limit);
        }

        public synchronized void take(String scope) throws ApiError {
            long now = System.currentTimeMillis();
            Window existing = windows.get(scope);
            if (existing != null && existing.expires > now) {
                if (++existing.count > limit) {
                    throw new ApiError(ApiError.Kind.RATE, "服务端请求过于频繁，请稍后重试", 4001, null);
                }
                return;
            }
            if (windows.size() >= 512) {
                windows.entrySet().removeIf(e -> e.getValue().expires <= now);
                if (windows.size() >= 512) throw ApiError.classify(4001, null, 0, null);
            }
            Window w = new Window();
            w.expires = now + 60_000;
            w.count = 1;
            windows.put(scope, w);
        }

        public synchronized void clear() {
            windows.clear();
        }
    }

    private final Transport transport;
    private final RequestBudget budget;

    public FinanceApiClient() {
        this(new OkHttpTransport(), RequestBudget.fromEnvironment());
    }

    public FinanceApiClient(Transport transport, RequestBudget budget) {
        this.transport = transport;
        this.budget = budget;
        // 准入目录与 Web 端一致：未登记路径一律拒绝（在 permitted() 中校验）。
        if (EndpointCatalog.ENDPOINTS.isEmpty()) throw new IllegalStateException("endpoint catalog empty");
    }

    /** Web buildQuery 的等价实现：跳过 null/空串，键排序后拼接。 */
    public static String buildQuery(Map<String, Object> params) {
        if (params == null || params.isEmpty()) return "";
        TreeMap<String, Object> sorted = new TreeMap<>();
        for (Map.Entry<String, Object> e : params.entrySet()) {
            Object v = e.getValue();
            if (v != null && !String.valueOf(v).isEmpty()) sorted.put(e.getKey(), v);
        }
        if (sorted.isEmpty()) return "";
        StringBuilder sb = new StringBuilder("?");
        boolean first = true;
        for (Map.Entry<String, Object> e : sorted.entrySet()) {
            if (!first) sb.append('&');
            first = false;
            sb.append(encode(e.getKey())).append('=').append(encode(String.valueOf(e.getValue())));
        }
        return sb.toString();
    }

    public static Map<String, String> stringParams(Map<String, Object> params) {
        Map<String, String> out = new LinkedHashMap<>();
        if (params != null) {
            for (Map.Entry<String, Object> e : params.entrySet()) {
                if (e.getValue() != null) out.put(e.getKey(), String.valueOf(e.getValue()));
            }
        }
        return out;
    }

    private static String encode(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
    }

    /**
     * 接口准入（1:1 移植 upstream.ts permitted）：只允许 endpoints.ts 登记路径；
     * 参数总数 ≤ 40、查询串 ≤ 16384；参数名 [a-zA-Z][\w-]{0,63}；禁止 api_key/token/authorization；
     * limit/size/page_size 为 1–1000 整数；offset/page 为最多 9 位数字
     * （特例 /api/news/stock/timeline-list 的 offset=first）。
     */
    public static boolean permitted(String path, Map<String, String> params) {
        if (!EndpointCatalog.BY_PATH.containsKey(path)) return false;
        if (params.size() > 40) return false;
        int qsLen = 0;
        for (Map.Entry<String, String> e : params.entrySet()) {
            qsLen += e.getKey().length() + 1 + (e.getValue() == null ? 0 : e.getValue().length()) + 1;
            String name = e.getKey();
            String value = e.getValue() == null ? "" : e.getValue();
            if (!name.matches("[a-zA-Z][\\w-]{0,63}")) return false;
            if (name.matches("(?i)api[_-]?key|token|authorization")) return false;
            if (name.matches("limit|size|page_size")) {
                if (!value.matches("\\d+")) return false;
                int n = Integer.parseInt(value);
                if (n < 1 || n > 1000) return false;
            }
            if (name.equals("offset") || name.equals("page")) {
                boolean firstOk = path.equals("/api/news/stock/timeline-list")
                    && name.equals("offset") && value.equals("first");
                if (!firstOk && !value.matches("\\d{1,9}")) return false;
            }
        }
        return qsLen <= 16_384;
    }

    public static ProxyResult parseEnvelope(String text, int status, String requestIdHeader) {
        ProxyResult r = new ProxyResult();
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

    public static JsonElement checked(ProxyResult res) throws ApiError {
        if (!res.ok) throw ApiError.classify(res.code, res.message, res.status, res.requestId);
        return res.data;
    }

    public String buildUrl(String path, Map<String, Object> params) {
        String base = ApiSession.getBaseUrl().replaceAll("/+$", "");
        String clean = path.startsWith("/") ? path : "/" + path;
        return base + clean + buildQuery(params);
    }

    /** 真实调用并校验信封（对应 Web checked(proxyGet(...))），可重试错误退避重试 1 次。 */
    public ProxyResult getCheckedResult(String path, Map<String, Object> params) throws ApiError {
        ProxyResult res = callRaw(path, params);
        checked(res);
        return res;
    }

    public JsonElement getData(String path, Map<String, Object> params) throws ApiError {
        return getCheckedResult(path, params).data;
    }

    /** 原始调用（API 浏览器用）：执行准入、预算与单次重试，返回信封结果不抛业务错误（网络层错误仍抛 ApiError）。 */
    public ProxyResult callRaw(String path, Map<String, Object> params) throws ApiError {
        Map<String, String> sp = stringParams(params);
        // 准入校验在每次尝试前做一次即可；参数非法直接拒绝不消耗预算。
        if (!permitted(path, sp)) {
            throw new ApiError(ApiError.Kind.REQUEST, "接口未登记或查询参数不合法", 400, null);
        }
        String base = ApiSession.getBaseUrl();
        if (base == null || base.isEmpty() || base.contains("your-api-host.example.com")) {
            throw new ApiError(ApiError.Kind.REQUEST, "未配置行情服务地址", 2002, null);
        }
        String url = buildUrl(path, params);
        Map<String, String> headers = new LinkedHashMap<>();
        String key = ApiSession.getApiKey();
        if (!key.isEmpty()) headers.put("x-api-key", key);
        headers.put("accept", "application/json");

        for (int attempt = 0; ; attempt++) {
            budget.take(ApiSession.credentialScope());
            try {
                BytesResult resp = transport.execute(url, headers, true);
                String text = new String(resp.body, StandardCharsets.UTF_8);
                ProxyResult res = parseEnvelope(text, resp.status, resp.header("x-request-id"));
                if (!res.ok) {
                    ApiError err = ApiError.classify(res.code, res.message, res.status, res.requestId);
                    if (err.isRetryable() && attempt == 0) {
                        sleep(err.kind == ApiError.Kind.RATE ? 1250 : 350);
                        continue;
                    }
                    // 非重试业务错误按原始响应返回，由 checked() 统一分类（与 Web upstream 行为一致）。
                    return res;
                }
                return res;
            } catch (ApiError e) {
                if (e.isRetryable() && attempt == 0) {
                    sleep(e.kind == ApiError.Kind.RATE ? 1250 : 350);
                    continue;
                }
                throw e;
            } catch (IOException e) {
                ApiError err = e instanceof SocketTimeoutException
                    ? new ApiError(ApiError.Kind.TIMEOUT, "接口请求超时")
                    : new ApiError(ApiError.Kind.NETWORK, "网络请求失败，请检查连接");
                if (attempt == 0 && err.isRetryable()) {
                    sleep(350);
                    continue;
                }
                throw err;
            }
        }
    }

    /** 任意 URL 的 GET 字节抓取（公告 PDF 透传用；重定向由调用方手动处理以便逐跳校验白名单）。 */
    public BytesResult fetchBytes(String url, Map<String, String> headers, boolean followRedirects) throws IOException {
        return transport.execute(url, headers, followRedirects);
    }

    private static void sleep(long ms) throws ApiError {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ApiError(ApiError.Kind.NETWORK, "行情服务暂不可用");
        }
    }

    /** 供上层把任意参数 Map 规范成有序的 String 参数（测试与 API 浏览器复用）。 */
    public static List<String> sortedKeys(Map<String, Object> params) {
        List<String> keys = new ArrayList<>(params.keySet());
        Collections.sort(keys);
        return keys;
    }
}
