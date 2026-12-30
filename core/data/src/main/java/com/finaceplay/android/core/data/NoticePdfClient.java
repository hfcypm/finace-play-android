package com.finaceplay.android.core.data;

import com.finaceplay.android.core.common.ApiError;
import com.finaceplay.android.core.network.FinanceApiClient;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 公告原文 PDF 解析（1:1 移植 server api/notice-pdf）：
 * 仅允许白名单域名、最多 4 次手动重定向逐跳校验、GBK 外壳提取 otherSource/pdfsource、
 * %PDF- 魔数校验、≤25MB。产物为内存字节（Web 端由 PDF.js 渲染，Android 端写入缓存文件后由 PdfViewer 打开）。
 
 *
 * Finance 产品数据层：负责本域查询参数、Finance endpoint、响应映射与 LiveState/LiveStore 的协调。该类型可依赖 Finance 产品模型和缓存策略，但不是可脱离 Finance API 的通用 Framework API；跨项目复用时应由宿主实现自己的业务 Repository。
 */
public final class NoticePdfClient {
    private static final Set<String> ALLOWED_HOSTS = Set.of(
        "news.10jqka.com.cn", "notice.10jqka.com.cn", "static.cninfo.com.cn");
    private static final String UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
    private static final int MAX_PDF_BYTES = 25 * 1024 * 1024;

    private final FinanceApiClient client;

    public NoticePdfClient(FinanceApiClient client) {
        this.client = client;
    }

    public static boolean permitted(String raw) {
        try {
            URI u = URI.create(raw);
            String scheme = u.getScheme();
            return ("http".equals(scheme) || "https".equals(scheme))
                && u.getHost() != null && ALLOWED_HOSTS.contains(u.getHost());
        } catch (Exception e) {
            return false;
        }
    }

    private FinanceApiClient.BytesResult fetchChecked(String raw) throws IOException, ApiError {
        String current = raw;
        for (int i = 0; i < 4; i++) {
            if (!permitted(current)) throw new ApiError(ApiError.Kind.REQUEST, "公告原文域名不在允许范围");
            Map<String, String> headers = new LinkedHashMap<>();
            headers.put("user-agent", UA);
            headers.put("accept", "*/*");
            FinanceApiClient.BytesResult res = client.fetchBytes(current, headers, false);
            if (res.status >= 300 && res.status < 400) {
                String location = res.header("location");
                if (location == null || location.isEmpty()) {
                    throw new ApiError(ApiError.Kind.CONTRACT, "公告原文跳转地址缺失");
                }
                current = URI.create(current).resolve(location).toString();
                continue;
            }
            if (res.status < 200 || res.status >= 300) {
                throw new ApiError(ApiError.Kind.NETWORK, "公告原文请求失败（" + res.status + "）");
            }
            return res;
        }
        throw new ApiError(ApiError.Kind.CONTRACT, "公告原文跳转次数过多");
    }

    private static String pickVar(String html, String name) {
        Matcher m = Pattern.compile("var\\s+" + Pattern.quote(name) + "\\s*=\\s*\"([^\"]+)\"").matcher(html);
        return m.find() ? m.group(1) : "";
    }

    public byte[] fetchPdf(String rawUrl) throws ApiError {
        if (rawUrl == null || rawUrl.isEmpty() || !permitted(rawUrl)) {
            throw new ApiError(ApiError.Kind.REQUEST, "公告原文地址不在允许范围", 400, null);
        }
        try {
            FinanceApiClient.BytesResult first = fetchChecked(rawUrl);
            String type = first.header("content-type");
            if (type == null) type = "";
            List<byte[]> candidatesBytes = new ArrayList<>();
            if (type.contains("application/pdf")) {
                candidatesBytes.add(first.body);
            } else {
                byte[] buf = first.body;
                String html = new String(buf, StandardCharsets.UTF_8);
                String head = type + html.substring(0, Math.min(512, html.length()));
                if (head.matches("(?is).*charset\\s*=\\s*[\"']?(gbk|gb2312|gb18030).*")) {
                    try {
                        html = new String(buf, Charset.forName("GBK"));
                    } catch (Exception ignored) {
                        // 保留 UTF-8 解码结果
                    }
                }
                List<String> candidates = new ArrayList<>();
                String other = pickVar(html, "otherSource");
                String pdf = pickVar(html, "pdfsource");
                if (!other.isEmpty()) candidates.add(other);
                if (!pdf.isEmpty()) candidates.add(pdf);
                if (candidates.isEmpty()) {
                    throw new ApiError(ApiError.Kind.CONTRACT, "未在公告页面中找到 PDF 原文");
                }
                for (String c : candidates) {
                    try {
                        candidatesBytes.add(fetchChecked(c).body);
                    } catch (Exception ignored) {
                        // 逐个尝试候选 PDF 源
                    }
                }
            }
            ApiError last = new ApiError(ApiError.Kind.CONTRACT, "未获取到可用的公告 PDF 原文");
            for (byte[] bytes : candidatesBytes) {
                try {
                    if (bytes.length < 5 || !" %PDF-".trim().equals(new String(bytes, 0, 5, StandardCharsets.ISO_8859_1))) {
                        throw new ApiError(ApiError.Kind.CONTRACT, "返回内容不是 PDF 文件");
                    }
                    if (bytes.length > MAX_PDF_BYTES) {
                        throw new ApiError(ApiError.Kind.CONTRACT, "公告 PDF 超过大小限制");
                    }
                    return bytes;
                } catch (ApiError e) {
                    last = e;
                }
            }
            throw last;
        } catch (IOException e) {
            throw new ApiError(ApiError.Kind.NETWORK, "公告原文加载失败");
        }
    }

    /** 供 UI 以 LiveStore.once 方式调用的结果包装。 */
    public Map<String, Object> fetchPdfResult(String rawUrl) throws ApiError {
        Map<String, Object> out = new HashMap<>();
        out.put("bytes", fetchPdf(rawUrl));
        return out;
    }
}
