package com.finaceplay.android.core.model;

import com.finaceplay.android.core.common.ApiError;
import com.finaceplay.android.core.common.Fields;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 行情纯规则（1:1 移植自 fiance-play src/domain/quotes.ts）：
 * 严格校验快照行结构；缺失价格为 null 不推算；volume 由“股”转“手”（÷100）；涨跌额/幅缺失时由
 * last 与 prevClose 派生。真实 0 保留（如涨跌幅恰为 0 记平盘）。
 
 *
 * Finance 产品领域模型层：Models 定义页面与业务层消费的数据结构，Mappers 负责把服务端 JSON 的字段差异、缺失值和兼容格式集中转换为稳定的应用内表示。调用方应优先使用归一化后的模型，不应在 Activity/View 中重复解析原始 JSON；这些类型是当前 Finance 产品契约，不自动构成通用 SDK API。
 */
public final class DomainQuotes {
    private DomainQuotes() {
    }

    private static Double read(JsonElement row, String... keys) {
        for (String key : keys) {
            JsonElement v = Fields.get(row, key);
            if (v == null || v.isJsonNull()) continue;
            if (v.isJsonPrimitive() && v.getAsJsonPrimitive().isString() && v.getAsString().isEmpty()) continue;
            double n = Fields.numOf(v, Double.NaN);
            if (v.isJsonPrimitive() && v.getAsJsonPrimitive().isString()) {
                String s = v.getAsString().trim();
                if (!s.matches("[+-]?(?:\\d+(?:\\.\\d*)?|\\.\\d+)(?:e[+-]?\\d+)?")) continue;
            }
            return Double.isFinite(n) ? n : null;
        }
        return null;
    }

    private static Double price(Double v) {
        return v != null && v > 0 ? v : null;
    }

    private static double round(double v) {
        return Math.round(v * 10000.0) / 10000.0;
    }

    public static MarketModels.Quote mapQuote(JsonElement o) {
        MarketModels.Quote q = new MarketModels.Quote();
        Double last = price(read(o, "last_price", "last", "price", "close_price"));
        Double prevClose = price(read(o, "prev_price", "prev_close", "pre_close_price", "pre_close"));
        Double high = price(read(o, "high_price", "high"));
        Double low = price(read(o, "low_price", "low"));
        Double volume = read(o, "volume");
        Double delta = last != null && prevClose != null ? last - prevClose : null;
        String thscode = Fields.pickStr(o, new String[]{"thscode"});
        q.thscode = thscode;
        String ticker = Fields.pickStr(o, new String[]{"ticker"});
        q.ticker = ticker.isEmpty() ? thscode.split("\\.")[0] : ticker;
        String name = Fields.pickStr(o, new String[]{"name", "stock_name", "short_name", "fund_name"});
        q.name = name;
        q.last = last;
        q.prevClose = prevClose;
        q.open = price(read(o, "open_price", "open"));
        q.high = high;
        q.low = low;
        Double change = read(o, "price_change", "change");
        q.change = change != null ? change : (delta == null ? null : round(delta));
        Double pct = read(o, "price_change_ratio_pct", "change_pct", "change_ratio_pct");
        q.changePct = pct != null ? pct
            : (delta != null && prevClose != null ? round(delta * 100 / prevClose) : null);
        q.volume = volume == null ? null : (double) Math.round(volume / 100.0);
        q.amount = read(o, "turnover", "amount");
        q.turnover = read(o, "turnover_ratio_pct", "turnover_ratio", "turnover_rate");
        Double amplitude = read(o, "price_amplitude_ratio_pct", "amplitude");
        q.amplitude = amplitude != null ? amplitude
            : (prevClose != null && high != null && low != null && high >= low && prevClose != 0
                ? round((high - low) * 100 / prevClose) : null);
        q.pe = read(o, "pe_ttm", "pe", "pe_mrq");
        q.pb = read(o, "pb_mrq", "pb");
        q.marketCap = read(o, "total_market_cap", "market_cap", "total_value");
        q.circCap = read(o, "float_market_cap", "circ_cap", "circulating_market_cap");
        q.limitUp = read(o, "limit_up_price", "limit_up");
        q.limitDown = read(o, "limit_down_price", "limit_down");
        q.high52w = read(o, "high_52w", "high52w");
        q.low52w = read(o, "low_52w", "low52w");
        q.sourceTime = price(read(o, "quote_time_ms", "timestamp_ms", "time_ms", "update_time_ms"));
        q.raw = o;
        return q;
    }

    /** 快照结构异常抛 contract 错误（对应 Web 的 quoteRows 严格校验）。 */
    public static List<MarketModels.Quote> normalizeSnapshot(JsonElement raw) throws ApiError {
        JsonElement d = raw;
        if (d != null && d.isJsonObject() && d.getAsJsonObject().has("data")) {
            JsonElement dd = d.getAsJsonObject().get("data");
            d = dd != null && !dd.isJsonNull() ? dd : d;
        }
        JsonElement values = d;
        if (d != null && d.isJsonObject()) {
            if (d.getAsJsonObject().has("item")) values = d.getAsJsonObject().get("item");
            else if (d.getAsJsonObject().has("items")) values = d.getAsJsonObject().get("items");
        }
        List<MarketModels.Quote> out = new ArrayList<>();
        if (values == null || !values.isJsonArray()) {
            throw new ApiError(ApiError.Kind.CONTRACT, "行情快照格式异常");
        }
        for (JsonElement e : (JsonArray) values) {
            if (!e.isJsonObject()) throw new ApiError(ApiError.Kind.CONTRACT, "行情快照格式异常");
            out.add(mapQuote(e));
        }
        return out;
    }

    public static final class Breadth {
        public int up;
        public int down;
        public int flat;
        public int unavailable;
        public int total;
    }

    public static Breadth marketBreadth(List<MarketModels.Quote> quotes) {
        Breadth b = new Breadth();
        b.total = quotes.size();
        for (MarketModels.Quote q : quotes) {
            if (q.last == null || q.changePct == null || !Double.isFinite(q.changePct)) b.unavailable++;
            else if (q.changePct > 0) b.up++;
            else if (q.changePct < 0) b.down++;
            else b.flat++;
        }
        return b;
    }

    /** 用估值快照补齐行情中的市盈率；上游行情快照本身不返回估值字段。 */
    public static List<MarketModels.Quote> attachValuation(
        List<MarketModels.Quote> quotes, List<StockModels.Valuation> valuations) {
        if (valuations == null || valuations.isEmpty()) return quotes;
        Map<String, StockModels.Valuation> map = new HashMap<>();
        for (StockModels.Valuation v : valuations) map.put(v.thscode, v);
        List<MarketModels.Quote> out = new ArrayList<>(quotes.size());
        for (MarketModels.Quote q : quotes) {
            StockModels.Valuation v = map.get(q.thscode);
            Double pe = q.pe;
            if (pe == null && v != null) pe = v.peTtm != null ? v.peTtm : v.pe;
            if (pe != null && pe.equals(q.pe)) {
                out.add(q);
            } else if (pe != null) {
                MarketModels.Quote c = q.copy();
                c.pe = pe;
                out.add(c);
            } else {
                out.add(q);
            }
        }
        return out;
    }
}
