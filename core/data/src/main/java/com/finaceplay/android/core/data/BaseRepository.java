package com.finaceplay.android.core.data;

import com.finaceplay.android.core.common.ApiError;
import com.finaceplay.android.core.common.ApiSession;
import com.finaceplay.android.core.common.CachePolicy;
import com.finaceplay.android.core.common.LiveState;
import com.finaceplay.android.core.network.FinanceApiClient;
import com.google.gson.JsonElement;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 仓库基类（对应 Web 各模块 queries.ts 的 useLive 封装）：
 * 缓存键 = path + 排序查询串 + rangeDays；rangeDays 时间窗口在发请求时才计算（不进键的滚动部分）；
 * staleMs 按 CachePolicy.cacheMs(path)；mapper 接收完整响应信封 raw（与 TS select: res => map(res.raw) 一致）。
 
 *
 * Finance 产品数据层：负责本域查询参数、Finance endpoint、响应映射与 LiveState/LiveStore 的协调。该类型可依赖 Finance 产品模型和缓存策略，但不是可脱离 Finance API 的通用 Framework API；跨项目复用时应由宿主实现自己的业务 Repository。
 */
public abstract class BaseRepository {
    protected final FinanceApiClient client;
    protected final LiveStore store;
    protected final StockBoardClient board;

    protected BaseRepository(FinanceApiClient client, LiveStore store, StockBoardClient board) {
        this.client = client;
        this.store = store;
        this.board = board;
    }

    public interface Mapper<T> {
        T map(JsonElement raw) throws ApiError;
    }

    public static Map<String, Object> params(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            if (kv[i] != null && kv[i + 1] != null) m.put(String.valueOf(kv[i]), kv[i + 1]);
        }
        return m;
    }

    protected static String keyOf(String path, Map<String, Object> params) {
        // 缓存键绑定凭据摘要与基址：切换 Key/服务器地址后不串旧凭据的数据（此前仅靠
        // 设置页手动 invalidateAll 兜底）；StockBoardClient 键此前已含 scope，现统一。
        return "api:" + ApiSession.credentialScope() + ":" + path + FinanceApiClient.buildQuery(params);
    }

    protected static String keyOf(String path, Map<String, Object> params, Integer rangeDays) {
        return keyOf(path, params) + "|range=" + rangeDays;
    }

    /** 带 start/end 时间窗的请求参数（Web resolveRange）：窗口在 fetcher 执行时计算。 */
    protected static Map<String, Object> withRange(Map<String, Object> base, int days) {
        Map<String, Object> m = new LinkedHashMap<>(base);
        long[] r = CachePolicy.resolveRange(days);
        m.put("start", r[0]);
        m.put("end", r[1]);
        return m;
    }

    protected <T> void query(String path, Map<String, Object> params, T fallback,
                             Mapper<T> mapper, LiveState.Callback<T> callback, boolean force) {
        query(path, params, fallback, mapper, callback, force, null);
    }

    protected <T> void query(String path, Map<String, Object> params, T fallback,
                             Mapper<T> mapper, LiveState.Callback<T> callback, boolean force, Integer rangeDays) {
        String key = keyOf(path, params, rangeDays);
        long stale = CachePolicy.cacheMs(path);
        store.load(key, fallback, stale, () -> {
            Map<String, Object> actual = rangeDays != null ? withRange(params, rangeDays) : params;
            FinanceApiClient.ProxyResult res = client.getCheckedResult(path, actual);
            return mapper.map(res.raw);
        }, force, callback);
    }

    /** 组合查询（多次取数合并为单个 LiveState，对应 useAsyncData）。 */
    protected <T> void combined(String key, T fallback, long staleMs,
                                LiveStore.Fetcher<T> fetcher, boolean force,
                                LiveState.Callback<T> callback) {
        store.load(ApiSession.credentialScope() + ":" + key, fallback, staleMs, fetcher, force, callback);
    }

    protected <T> void once(LiveStore.Fetcher<T> fetcher, LiveState.Callback<T> callback) {
        store.fetchOnce(fetcher, callback);
    }
}
