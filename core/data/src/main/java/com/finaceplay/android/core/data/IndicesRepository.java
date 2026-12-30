package com.finaceplay.android.core.data;

import com.finaceplay.android.core.common.Endpoints;

import com.finaceplay.android.core.common.Fields;
import com.finaceplay.android.core.common.LiveState;
import com.finaceplay.android.core.model.DomainQuotes;
import com.finaceplay.android.core.model.IndicesMappers;
import com.finaceplay.android.core.model.MarketMappers;
import com.finaceplay.android.core.model.MarketModels;
import com.finaceplay.android.core.model.MetaModels;
import com.finaceplay.android.core.network.FinanceApiClient;
import com.google.gson.JsonElement;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** indices 域仓库（对应 modules/indices/queries.ts）。 
 *
 * Finance 产品数据层：负责本域查询参数、Finance endpoint、响应映射与 LiveState/LiveStore 的协调。该类型可依赖 Finance 产品模型和缓存策略，但不是可脱离 Finance API 的通用 Framework API；跨项目复用时应由宿主实现自己的业务 Repository。
 */
public final class IndicesRepository extends BaseRepository {
    public IndicesRepository(FinanceApiClient client, LiveStore store, StockBoardClient board) {
        super(client, store, board);
    }

    public void catalog(String tag, LiveState.Callback<List<MetaModels.IndexInfo>> cb, boolean force) {
        query(Endpoints.API_A_SHARE_INDEX_CATALOG_THS_INDEX_LIST, params("tag", tag), List.of(),
            IndicesMappers::normalizeIndexCatalog, cb, force);
    }

    /** 板块目录合并指数快照涨跌幅（ths-index-list 只返回代码与名称，需另查 snapshot） */
    public void catalogWithQuotes(String tag, LiveState.Callback<List<MetaModels.IndexInfo>> cb, boolean force) {
        combined("idx-catalog-quotes:" + tag, List.of(), 15_000, () -> {
            JsonElement rawCat = client.getCheckedResult(Endpoints.API_A_SHARE_INDEX_CATALOG_THS_INDEX_LIST,
                params("tag", tag)).raw;
            List<MetaModels.IndexInfo> cat = IndicesMappers.normalizeIndexCatalog(rawCat);
            if (cat.isEmpty()) return cat;
            String codes = cat.stream().map(c -> c.thscode).collect(Collectors.joining(","));
            JsonElement rawSnap = client.getCheckedResult(Endpoints.API_A_SHARE_INDEX_PRICES_SNAPSHOT,
                params("thscodes", codes)).raw;
            return IndicesMappers.mergeIndexQuotes(cat, DomainQuotes.normalizeSnapshot(rawSnap));
        }, force, cb);
    }

    public void quote(String code, LiveState.Callback<MarketModels.Quote> cb, boolean force) {
        MarketModels.Quote empty = new MarketModels.Quote();
        empty.thscode = code;
        query(Endpoints.API_A_SHARE_INDEX_PRICES_SNAPSHOT, params("thscodes", code), empty, raw -> {
            List<MarketModels.Quote> list = DomainQuotes.normalizeSnapshot(raw);
            if (list.isEmpty()) return empty;
            MarketModels.Quote q = list.get(0).copy();
            q.name = "";
            return q;
        }, cb, force);
    }

    public void kline(String code, LiveState.Callback<List<MarketModels.Candle>> cb, boolean force) {
        query(Endpoints.API_A_SHARE_INDEX_PRICES_HISTORICAL,
            params("thscode", code, "interval", "1d", "adjust", "none"), List.of(),
            MarketMappers::normalizeKline, cb, force, 365);
    }

    public void constituentsRaw(String code, LiveState.Callback<List<MetaModels.Ticker>> cb, boolean force) {
        query(Endpoints.API_A_SHARE_INDEX_CONSTITUENTS_THS_STOCK_LIST, params("thscode", code), List.of(), raw -> {
            List<MetaModels.Ticker> out = new ArrayList<>();
            JsonElement item = Fields.get(Fields.data(raw), "item");
            for (JsonElement o : Fields.rows(item)) {
                MetaModels.Ticker t = new MetaModels.Ticker();
                t.thscode = Fields.asStr(Fields.get(o, "thscode"));
                t.ticker = Fields.asStr(Fields.get(o, "ticker"));
                t.name = Fields.asStr(Fields.get(o, "name"));
                out.add(t);
            }
            return out;
        }, cb, force);
    }

    public void flow(String code, LiveState.Callback<List<MarketModels.FlowPoint>> cb, boolean force) {
        query(Endpoints.API_A_SHARE_INDEX_CAPITAL_FLOW_INTRADAY,
            params("thscode", code, "interval", "1m"), List.of(),
            MarketMappers::normalizeFlow, cb, force, 1);
    }

    public void constituentQuotes(List<String> codes, Map<String, String> nameMap,
                                  LiveState.Callback<List<MarketModels.Quote>> cb, boolean force) {
        String key = "idx-const-quotes:" + String.join(",", codes);
        combined(key, List.of(), 15_000, () -> {
            List<MarketModels.Quote> out = new ArrayList<>();
            for (int i = 0; i < codes.size(); i += 150) {
                List<String> chunk = codes.subList(i, Math.min(i + 150, codes.size()));
                JsonElement raw = client.getCheckedResult(Endpoints.API_A_SHARE_PRICES_SNAPSHOT,
                    params("thscodes", String.join(",", chunk))).raw;
                out.addAll(DomainQuotes.normalizeSnapshot(raw));
            }
            List<MarketModels.Quote> mapped = new ArrayList<>(out.size());
            for (MarketModels.Quote q : out) {
                String n = nameMap == null ? null : nameMap.get(q.thscode);
                if (n != null && !n.isEmpty()) {
                    MarketModels.Quote c = q.copy();
                    c.name = n;
                    mapped.add(c);
                } else mapped.add(q);
            }
            return mapped;
        }, force, cb);
    }

    public void newConcepts(LiveState.Callback<List<MetaModels.IndexInfo>> cb, boolean force) {
        query(Endpoints.API_A_SHARE_INDEX_BASEINFO_NEW_CONCEPTS, params(), List.of(),
            IndicesMappers::normalizeIndexCatalog, cb, force);
    }
}
