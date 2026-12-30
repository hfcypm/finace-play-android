package com.finaceplay.android.core.model;

import com.finaceplay.android.core.common.Fields;
import com.finaceplay.android.core.common.Format;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** market 域 mapper（1:1 移植自 fiance-play src/modules/market/mapper.ts）。 
 *
 * Finance 产品领域模型层：Models 定义页面与业务层消费的数据结构，Mappers 负责把服务端 JSON 的字段差异、缺失值和兼容格式集中转换为稳定的应用内表示。调用方应优先使用归一化后的模型，不应在 Activity/View 中重复解析原始 JSON；这些类型是当前 Finance 产品契约，不自动构成通用 SDK API。
 */
public final class MarketMappers {
    private MarketMappers() {
    }

    /** 为不含名称的快照结果回填名称映射 */
    public static List<MarketModels.Quote> attachNames(List<MarketModels.Quote> list, Map<String, String> names) {
        if (names == null) return list;
        List<MarketModels.Quote> out = new ArrayList<>(list.size());
        for (MarketModels.Quote q : list) {
            if (q.name == null || q.name.isEmpty()) {
                String n = names.get(q.thscode);
                if (n != null && !n.isEmpty()) {
                    MarketModels.Quote c = q.copy();
                    c.name = n;
                    out.add(c);
                    continue;
                }
            }
            out.add(q);
        }
        return out;
    }

    public static List<MarketModels.Candle> normalizeKline(JsonElement raw) {
        List<MarketModels.Candle> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            MarketModels.Candle c = new MarketModels.Candle();
            c.time = Fields.toMs(Fields.pick(o, new String[]{"date_ms", "timestamp", "time", "end_date_ms"}));
            c.open = Format.num(Fields.pick(o, new String[]{"open_price", "open"}), Double.NaN);
            c.high = Format.num(Fields.pick(o, new String[]{"high_price", "high"}), Double.NaN);
            c.low = Format.num(Fields.pick(o, new String[]{"low_price", "low"}), Double.NaN);
            c.close = Format.num(Fields.pick(o, new String[]{"close_price", "close", "last_price"}), Double.NaN);
            c.volume = Fields.numOf(Fields.pick(o, new String[]{"volume"}));
            c.amount = Fields.numOf(Fields.pick(o, new String[]{"turnover", "amount"}));
            if (c.time > 0 && Double.isFinite(c.open) && Double.isFinite(c.high)
                && Double.isFinite(c.low) && Double.isFinite(c.close)) {
                out.add(c);
            }
        }
        out.sort(Comparator.comparingLong(c -> c.time));
        return out;
    }

    public static List<MarketModels.TickPoint> normalizeIntraday(JsonElement raw) {
        List<MarketModels.TickPoint> out = new ArrayList<>();
        JsonElement def = null;
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            JsonElement price = Fields.pick(o, new String[]{"price", "last_price"});
            if (price == null) continue;
            double p = Fields.numOf(price);
            if (p <= 0) continue;
            MarketModels.TickPoint t = new MarketModels.TickPoint();
            t.time = Fields.toMs(Fields.pick(o, new String[]{"timestamp", "time", "date_ms"}));
            t.price = p;
            JsonElement avg = Fields.pick(o, new String[]{"avg_price", "average_price", "vwap"});
            t.avgPrice = avg == null ? p : Fields.numOf(avg);
            t.volume = Fields.numOf(Fields.pick(o, new String[]{"volume"}));
            t.openInterest = Fields.numOf(Fields.pick(o, new String[]{"open_interest", "position", "hold"}));
            if (t.time > 0) out.add(t);
        }
        out.sort(Comparator.comparingLong(t -> t.time));
        return out;
    }

    public static List<MarketModels.FlowPoint> normalizeFlow(JsonElement raw) {
        List<MarketModels.FlowPoint> out = new ArrayList<>();
        List<JsonElement> items = Fields.rows(Fields.data(raw));
        for (int i = 0; i < items.size(); i++) {
            JsonElement o = items.get(i);
            MarketModels.FlowPoint f = new MarketModels.FlowPoint();
            JsonElement tv = Fields.pick(o, new String[]{"date_ms", "timestamp", "time"});
            f.time = tv == null ? i : Fields.toMs(tv);
            f.price = Fields.numOf(Fields.pick(o, new String[]{"last_price", "price"}));
            f.main = Fields.numOf(Fields.pick(o, new String[]{"net_amount", "main", "net"}));
            f.mainPct = Fields.r2(Fields.pick(o, new String[]{"net_rate", "main_pct"}));
            f.superLarge = Fields.numOf(Fields.pick(o, new String[]{"super_large", "superLarge"}));
            f.large = Fields.numOf(Fields.pick(o, new String[]{"large"}));
            f.medium = Fields.numOf(Fields.pick(o, new String[]{"medium"}));
            f.small = Fields.numOf(Fields.pick(o, new String[]{"small"}));
            out.add(f);
        }
        return out;
    }

    public static List<MarketModels.Quote> normalizeAuction(JsonElement raw) {
        List<MarketModels.Quote> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            JsonObject m = new JsonObject();
            putIfPresent(m, "thscode", Fields.get(o, "thscode"));
            putIfPresent(m, "ticker", Fields.get(o, "ticker"));
            putIfPresent(m, "name", Fields.get(o, "name"));
            JsonElement last = Fields.pick(o, new String[]{"auction_price", "open_price", "last_price"});
            putIfPresent(m, "last_price", last);
            putIfPresent(m, "prev_price", Fields.pick(o, new String[]{"pre_close_price", "prev_price"}));
            putIfPresent(m, "price_change_ratio_pct", Fields.get(o, "auction_pct"));
            putIfPresent(m, "volume", Fields.get(o, "auction_volume"));
            putIfPresent(m, "turnover", Fields.get(o, "auction_amount"));
            putIfPresent(m, "turnover_ratio_pct", Fields.get(o, "auction_turnover_pct"));
            out.add(DomainQuotes.mapQuote(m));
        }
        return out;
    }

    private static void putIfPresent(JsonObject m, String k, JsonElement v) {
        if (v != null && !v.isJsonNull()) m.add(k, v);
    }
}
