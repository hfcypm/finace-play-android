package com.finaceplay.android.core.network;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/** OkHttp 传输实现：50 秒总时限（对应 Web 客户端 deadline）、手动重定向可选。 
 *
 * Finance 产品网络适配层：本模块实现产品 API 客户端及其 HTTP 传输/协议适配，负责把业务调用转换为请求、处理响应信封并执行产品级边界校验。通用请求/响应/取消契约属于 core:network-core；OkHttp 是可选传输实现。宿主不应因使用通用 Framework 而被迫依赖 FinanceApiClient 或 Finance endpoint。
 */
public final class OkHttpTransport implements FinanceApiClient.Transport {
    private final OkHttpClient followClient;
    private final OkHttpClient manualClient;

    public OkHttpTransport() {
        OkHttpClient.Builder base = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(50, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .callTimeout(50, TimeUnit.SECONDS);
        this.followClient = base.followRedirects(true).build();
        this.manualClient = base.followRedirects(false).build();
    }

    @Override
    public FinanceApiClient.BytesResult execute(String url, Map<String, String> headers, boolean followRedirects)
        throws IOException {
        Request.Builder rb = new Request.Builder().url(url).get();
        if (headers != null) {
            for (Map.Entry<String, String> e : headers.entrySet()) rb.header(e.getKey(), e.getValue());
        }
        OkHttpClient client = followRedirects ? followClient : manualClient;
        try (Response resp = client.newCall(rb.build()).execute()) {
            ResponseBody body = resp.body();
            FinanceApiClient.BytesResult out = new FinanceApiClient.BytesResult();
            out.status = resp.code();
            out.body = body != null ? body.bytes() : new byte[0];
            out.headers = new LinkedHashMap<>();
            for (String name : resp.headers().names()) {
                String v = resp.header(name);
                if (v != null) out.headers.put(name, v);
            }
            return out;
        }
    }
}
