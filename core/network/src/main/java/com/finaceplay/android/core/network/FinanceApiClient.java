package com.finaceplay.android.core.network;

import com.finaceplay.android.core.common.ApiError;
import com.finaceplay.android.core.common.ApiSession;
import com.finaceplay.android.core.common.EndpointCatalog;
import com.finaceplay.android.core.common.EventLogger;
import com.google.gson.JsonElement;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 金融数据客户端（对应 Web lib/client.ts + server/upstream.ts 的合并层）：
 * Web 端浏览器经 /proxy 与 /api/stock-board 服务端代理访问上游；Android 直连上游地址，
 * 但保留同一套契约——响应信封校验、x-api-key 头、50s 超时、凭据/参数准入、300 次/分钟预算、
 * 可重试错误退避重试 1 次、错误分类（classifyError）。聚合分页（board.ts）在 core:data。
 *
 * <p>职责拆分（行为与拆分前逐字一致）：查询编解码 {@link QueryCodec}、信封解析
 * {@link EnvelopeCodec}、准入校验 {@link EndpointGuard}、限流预算 {@link RequestBudget}；
 * 本类只负责编排（准入→预算→传输→重试）。原静态入口保留为委托，现有调用方无需改动。
 
 *
 * Finance 产品网络适配层：本模块实现产品 API 客户端及其 HTTP 传输/协议适配，负责把业务调用转换为请求、处理响应信封并执行产品级边界校验。通用请求/响应/取消契约属于 core:network-core；OkHttp 是可选传输实现。宿主不应因使用通用 Framework 而被迫依赖 FinanceApiClient 或 Finance endpoint。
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

    private final Transport transport;
    private volatile RequestBudget budget;
    private final EventLogger eventLogger;

    public FinanceApiClient() {
        this(new OkHttpTransport(), RequestBudget.fromEnvironment(), new EventLogger());
    }

    public FinanceApiClient(Transport transport, RequestBudget budget) {
        this(transport, budget, new EventLogger());
    }

    public FinanceApiClient(Transport transport, RequestBudget budget, EventLogger eventLogger) {
        this.transport = transport;
        this.budget = budget;
        this.eventLogger = eventLogger == null ? EventLogger.NOOP : eventLogger;
        // 准入目录与 Web 端一致：未登记路径一律拒绝（在 permitted() 中校验）。
        if (EndpointCatalog.ENDPOINTS.isEmpty()) throw new IllegalStateException("endpoint catalog empty");
    }

    public EventLogger eventLogger() {
        return eventLogger;
    }

    /** 设置页 RPM 热生效：替换预算对象（在途请求取本地引用，不受影响）。 */
    public void setRequestsPerMinute(int limit) {
        if (limit > 0) budget = new RequestBudget(limit);
    }

    public int requestsPerMinute() {
        return budget.limit();
    }

    private void logHttp(String path, int attempt, long startedAt, String result) {
        long ms = System.currentTimeMillis() - startedAt;
        eventLogger.log("http", path + " attempt=" + (attempt + 1) + " ms=" + ms + " " + result);
    }

    /** Web buildQuery 的等价实现：跳过 null/空串，键排序后拼接（委托 {@link QueryCodec}）。 */
    public static String buildQuery(Map<String, Object> params) {
        return QueryCodec.buildQuery(params);
    }

    public static Map<String, String> stringParams(Map<String, Object> params) {
        return QueryCodec.stringParams(params);
    }

    /**
     * 接口准入（1:1 移植 upstream.ts permitted）：只允许 endpoints.ts 登记路径；
     * 参数总数 ≤ 40、查询串 ≤ 16384；参数名 [a-zA-Z][\w-]{0,63}；禁止 api_key/token/authorization；
     * limit/size/page_size 为 1–1000 整数；offset/page 为最多 9 位数字
     * （特例 /api/news/stock/timeline-list 的 offset=first）。（委托 {@link EndpointGuard}）
     */
    public static boolean permitted(String path, Map<String, String> params) {
        return EndpointGuard.permitted(path, params);
    }

    /** 信封解析（委托 {@link EnvelopeCodec}）。 */
    public static ProxyResult parseEnvelope(String text, int status, String requestIdHeader) {
        return EnvelopeCodec.parseEnvelope(text, status, requestIdHeader);
    }

    public static JsonElement checked(ProxyResult res) throws ApiError {
        return EnvelopeCodec.checked(res);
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
        if (base == null || base.isEmpty() || base.contains(ApiSession.PLACEHOLDER_HOST)) {
            throw new ApiError(ApiError.Kind.REQUEST, "未配置行情服务地址", 2002, null);
        }
        String url = buildUrl(path, params);
        Map<String, String> headers = new LinkedHashMap<>();
        String key = ApiSession.getApiKey();
        if (!key.isEmpty()) headers.put("x-api-key", key);
        headers.put("accept", "application/json");

        RequestBudget activeBudget = budget;
        for (int attempt = 0; ; attempt++) {
            long startedAt = System.currentTimeMillis();
            try {
                activeBudget.take(ApiSession.credentialScope());
            } catch (ApiError e) {
                logHttp(path, attempt, startedAt, "budget-" + e.kind);
                throw e;
            }
            try {
                BytesResult resp = transport.execute(url, headers, true);
                String text = new String(resp.body, StandardCharsets.UTF_8);
                ProxyResult res = parseEnvelope(text, resp.status, resp.header("x-request-id"));
                if (!res.ok) {
                    ApiError err = ApiError.classify(res.code, res.message, res.status, res.requestId);
                    if (err.isRetryable() && attempt == 0) {
                        logHttp(path, attempt, startedAt, "retry-" + err.kind + " status=" + res.status + " code=" + res.code);
                        sleep(err.kind == ApiError.Kind.RATE ? 1250 : 350);
                        continue;
                    }
                    // 非重试业务错误按原始响应返回，由 checked() 统一分类（与 Web upstream 行为一致）。
                    logHttp(path, attempt, startedAt, "error-" + err.kind + " status=" + res.status + " code=" + res.code + " rid=" + res.requestId);
                    return res;
                }
                logHttp(path, attempt, startedAt, "ok status=" + res.status + " code=" + res.code);
                return res;
            } catch (ApiError e) {
                logHttp(path, attempt, startedAt, "error-" + e.kind);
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
                    logHttp(path, attempt, startedAt, "retry-" + err.kind);
                    sleep(350);
                    continue;
                }
                logHttp(path, attempt, startedAt, "error-" + err.kind);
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

    /** 供上层把任意参数 Map 规范成有序的 String 参数（测试与 API 浏览器复用，委托 {@link QueryCodec}）。 */
    public static List<String> sortedKeys(Map<String, Object> params) {
        return QueryCodec.sortedKeys(params);
    }
}
