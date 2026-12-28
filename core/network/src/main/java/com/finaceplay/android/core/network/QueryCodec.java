package com.finaceplay.android.core.network;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 查询串编解码（自 FinanceApiClient 拆出，行为与原实现逐字一致）：
 * 跳过 null/空值、键排序后拼接；对外仍由 FinanceApiClient 的静态委托暴露。
 */
final class QueryCodec {
    private QueryCodec() {
    }

    /** Web buildQuery 的等价实现：跳过 null/空串，键排序后拼接。 */
    static String buildQuery(Map<String, Object> params) {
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

    static Map<String, String> stringParams(Map<String, Object> params) {
        Map<String, String> out = new LinkedHashMap<>();
        if (params != null) {
            for (Map.Entry<String, Object> e : params.entrySet()) {
                if (e.getValue() != null) out.put(e.getKey(), String.valueOf(e.getValue()));
            }
        }
        return out;
    }

    private static String encode(String s) {
        // 注意：只能用 encode(String, String) 重载（Android API 1 即有）。
        // Java 10+ 的 encode(String, Charset) 在 Android 运行时不存在，
        // 调用即触发 NoSuchMethodError 崩溃（桌面 JDK 单测无法发现）。
        try {
            return URLEncoder.encode(s, "UTF-8").replace("+", "%20");
        } catch (UnsupportedEncodingException e) {
            // UTF-8 在 Android 上必然可用；理论例外按未编码返回，绝不崩溃。
            return s;
        }
    }

    /** 供上层把任意参数 Map 规范成有序的 String 参数（测试与 API 浏览器复用）。 */
    static List<String> sortedKeys(Map<String, Object> params) {
        List<String> keys = new ArrayList<>(params.keySet());
        Collections.sort(keys);
        return keys;
    }
}
