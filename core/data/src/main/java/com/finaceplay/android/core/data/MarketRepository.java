package com.finaceplay.android.core.data;

import com.finaceplay.android.core.common.Endpoints;

import com.finaceplay.android.core.common.ApiError;
import com.finaceplay.android.core.common.LiveState;
import com.finaceplay.android.core.model.DomainQuotes;
import com.finaceplay.android.core.model.MarketMappers;
import com.finaceplay.android.core.model.MarketModels;
import com.finaceplay.android.core.model.StockMappers;
import com.finaceplay.android.core.model.StockModels;
import com.finaceplay.android.core.network.FinanceApiClient;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** market 域仓库（对应 modules/market/queries.ts）。 
 *
 * Finance 产品数据层：负责本域查询参数、Finance endpoint、响应映射与 LiveState/LiveStore 的协调。该类型可依赖 Finance 产品模型和缓存策略，但不是可脱离 Finance API 的通用 Framework API；跨项目复用时应由宿主实现自己的业务 Repository。
 */
public final class MarketRepository extends BaseRepository {
    public static final String[] AX_CODES = {
        "600519.SH", "300750.SZ", "000858.SZ", "601318.SH", "000001.SZ",
        "600036.SH", "002594.SZ", "688981.SH", "600030.SH", "000333.SZ"
    };

    private static final Map<String, String> INDEX_NAMES = Map.of(
        "000001.SH", "上证指数", "399001.SZ", "深证成指", "399006.SZ", "创业板指", "000300.SH", "沪深300",
        "000688.SH", "科创50", "000905.SZ", "中证500", "000016.SH", "上证50", "899050.BJ", "北证50");

    public MarketRepository(FinanceApiClient client, LiveStore store, StockBoardClient board) {
        super(client, store, board);
    }

    public void indexQuotes(LiveState.Callback<List<MarketModels.Quote>> cb, boolean force) {
        String codes = "000001.SH,399001.SZ,399006.SZ,000300.SH,000688.SH,000905.SZ,000016.SH,899050.BJ";
        query(Endpoints.API_A_SHARE_INDEX_PRICES_SNAPSHOT, params("thscodes", codes), List.of(), raw -> {
            List<MarketModels.Quote> quotes = DomainQuotes.normalizeSnapshot(raw);
            List<MarketModels.Quote> out = new ArrayList<>(quotes.size());
            for (MarketModels.Quote q : quotes) {
                String n = INDEX_NAMES.get(q.thscode);
                if (n != null) {
                    MarketModels.Quote c = q.copy();
                    c.name = n;
                    out.add(c);
                } else out.add(q);
            }
            return out;
        }, cb, force);
    }

    public void stockQuotes(List<String> codes, LiveState.Callback<List<MarketModels.Quote>> cb, boolean force) {
        if (codes == null || codes.isEmpty()) {
            cb.onResult(LiveState.idle(List.of()));
            return;
        }
        String key = keyOf(Endpoints.API_A_SHARE_PRICES_SNAPSHOT, params("thscodes", String.join(",", codes)));
        combined(key, List.of(), CachePolicyStale.snapshot(), () -> {
            JsonElement raw = client.getCheckedResult(Endpoints.API_A_SHARE_PRICES_SNAPSHOT,
                params("thscodes", String.join(",", codes))).raw;
            List<MarketModels.Quote> quotes = DomainQuotes.normalizeSnapshot(raw);
            boolean needNames = false;
            for (MarketModels.Quote q : quotes) if (q.name == null || q.name.isEmpty()) { needNames = true; break; }
            if (needNames) {
                try {
                    quotes = MarketMappers.attachNames(quotes, board.namesMap());
                } catch (ApiError ignored) {
                    // 名称目录不可用时保留代码名兜底（与 Web attachNames 空映射行为一致）
                }
            }
            return quotes;
        }, force, cb);
    }

    /** 指定标的批量历史 K 线（用于多股走势对比，起点归一化 100）。 */
    public void batchKline(List<String> codes, String kind,
                           LiveState.Callback<Map<String, List<MarketModels.SeriesPoint>>> cb, boolean force) {
        if (codes == null || codes.isEmpty()) {
            cb.onResult(LiveState.idle(Map.of()));
            return;
        }
        List<String> sorted = new ArrayList<>(codes);
        java.util.Collections.sort(sorted);
        String key = "batch-kline:" + kind + ":" + String.join(",", sorted);
        String path = "index".equals(kind)
            ? Endpoints.API_A_SHARE_INDEX_PRICES_HISTORICAL_BATCH : Endpoints.API_A_SHARE_PRICES_HISTORICAL_BATCH;
        combined(key, Map.of(), 15_000, () -> {
            Map<String, Object> p = withRange(params("thscodes", String.join(",", codes), "interval", "1d", "adjust", "forward"), 180);
            JsonElement data = client.getData(path, p);
            Map<String, List<MarketModels.SeriesPoint>> out = new LinkedHashMap<>();
            JsonElement item = data != null && data.isJsonObject() ? com.finaceplay.android.core.common.Fields.get(data, "item") : null;
            if (item != null && item.isJsonArray()) {
                for (JsonElement it : item.getAsJsonArray()) {
                    String code = com.finaceplay.android.core.common.Fields.asStr(com.finaceplay.android.core.common.Fields.get(it, "thscode"));
                    JsonObject wrap = new JsonObject();
                    JsonObject inner = new JsonObject();
                    JsonElement sub = com.finaceplay.android.core.common.Fields.get(it, "item");
                    inner.add("item", sub == null ? new com.google.gson.JsonArray() : sub);
                    wrap.add("data", inner);
                    List<MarketModels.Candle> series = MarketMappers.normalizeKline(wrap);
                    if (!series.isEmpty()) {
                        double base = series.get(0).close;
                        if (base == 0) continue;
                        List<MarketModels.SeriesPoint> pts = new ArrayList<>();
                        for (MarketModels.Candle c : series) {
                            pts.add(new MarketModels.SeriesPoint(c.time, Math.round(c.close / base * 10000.0) / 100.0));
                        }
                        out.put(code, pts);
                    }
                }
            }
            return out;
        }, force, cb);
    }

    public void watchlistQuotes(List<String> codes, LiveState.Callback<List<MarketModels.Quote>> cb, boolean force) {
        stockQuotes(codes, cb, force);
    }

    /** 自选列表：行情快照 + 估值快照，补齐市盈率；换手率和总市值上游未提供。 */
    public void watchlistQuotesWithValuation(List<String> codes,
                                             LiveState.Callback<List<MarketModels.Quote>> cb, boolean force) {
        if (codes == null || codes.isEmpty()) {
            cb.onResult(LiveState.idle(List.of()));
            return;
        }
        String key = "watchlist-quotes:" + String.join(",", codes);
        combined(key, List.of(), 15_000, () -> {
            String joined = String.join(",", codes);
            JsonElement rawQ = client.getCheckedResult(Endpoints.API_A_SHARE_PRICES_SNAPSHOT, params("thscodes", joined)).raw;
            List<MarketModels.Quote> quotes = DomainQuotes.normalizeSnapshot(rawQ);
            boolean needNames = false;
            for (MarketModels.Quote q : quotes) if (q.name == null || q.name.isEmpty()) { needNames = true; break; }
            if (needNames) {
                try { quotes = MarketMappers.attachNames(quotes, board.namesMap()); } catch (ApiError ignored) { }
            }
            List<StockModels.Valuation> valuations;
            try {
                JsonElement rawV = client.getCheckedResult(Endpoints.API_A_SHARE_VALUATIONS_SNAPSHOT, params("thscodes", joined)).raw;
                valuations = StockMappers.normalizeValuations(rawV);
            } catch (ApiError e) {
                valuations = List.of();
            }
            return DomainQuotes.attachValuation(quotes, valuations);
        }, force, cb);
    }

    public void fullMarket(LiveState.Callback<List<MarketModels.Quote>> cb, boolean force) {
        combined("a-share:board", List.of(), 15_000, () -> {
            JsonObject data = board.fullData();
            JsonObject env = new JsonObject();
            env.add("data", data);
            return DomainQuotes.normalizeSnapshot(env);
        }, force, cb);
    }

    public void marketBreadth(LiveState.Callback<DomainQuotes.Breadth> cb, boolean force) {
        DomainQuotes.Breadth empty = new DomainQuotes.Breadth();
        combined("a-share:breadth", empty, 15_000, board::breadth, force, cb);
    }

    public void asshareNames(LiveState.Callback<Map<String, String>> cb, boolean force) {
        combined("a-share:names", Map.of(), 12L * 3600_000, board::namesMap, force, cb);
    }

    private static final class CachePolicyStale {
        static long snapshot() { return 15_000L; }
    }
}
