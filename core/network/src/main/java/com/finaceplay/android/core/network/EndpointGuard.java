package com.finaceplay.android.core.network;

import com.finaceplay.android.core.common.Endpoints;

import com.finaceplay.android.core.common.EndpointCatalog;

import java.util.Map;

/**
 * 接口准入校验（自 FinanceApiClient 拆出，行为与原实现逐字一致）：
 * 只允许 endpoints 登记路径；参数总数/长度/名称/敏感名/limit 与 offset/page 取值校验。
 
 *
 * Finance 产品网络适配层：本模块实现产品 API 客户端及其 HTTP 传输/协议适配，负责把业务调用转换为请求、处理响应信封并执行产品级边界校验。通用请求/响应/取消契约属于 core:network-core；OkHttp 是可选传输实现。宿主不应因使用通用 Framework 而被迫依赖 FinanceApiClient 或 Finance endpoint。
 */
final class EndpointGuard {
    private EndpointGuard() {
    }

    /**
     * 接口准入（1:1 移植 upstream.ts permitted）：只允许 endpoints.ts 登记路径；
     * 参数总数 ≤ 40、查询串 ≤ 16384；参数名 [a-zA-Z][\w-]{0,63}；禁止 api_key/token/authorization；
     * limit/size/page_size 为 1–1000 整数；offset/page 为最多 9 位数字
     * （特例 /api/news/stock/timeline-list 的 offset=first）。
     */
    static boolean permitted(String path, Map<String, String> params) {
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
                boolean firstOk = path.equals(Endpoints.API_NEWS_STOCK_TIMELINE_LIST)
                    && name.equals("offset") && value.equals("first");
                if (!firstOk && !value.matches("\\d{1,9}")) return false;
            }
        }
        return qsLen <= 16_384;
    }
}
