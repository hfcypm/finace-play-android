package com.finaceplay.android.core.model;

import com.finaceplay.android.core.common.Fields;
import com.finaceplay.android.core.common.Format;
import com.google.gson.JsonElement;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** specials 域 mapper（1:1 移植自 fiance-play src/modules/specials/mapper.ts）。 
 *
 * Finance 产品领域模型层：Models 定义页面与业务层消费的数据结构，Mappers 负责把服务端 JSON 的字段差异、缺失值和兼容格式集中转换为稳定的应用内表示。调用方应优先使用归一化后的模型，不应在 Activity/View 中重复解析原始 JSON；这些类型是当前 Finance 产品契约，不自动构成通用 SDK API。
 */
public final class SpecialsMappers {
    private SpecialsMappers() {
    }

    private static final Map<String, String> LEVEL_LABEL = Map.of(
        "one", "首板", "two", "二板", "three", "三板", "four", "四板",
        "five", "五板", "five_plus", "五板及以上", "six", "六板", "high", "高位板");

    public static SpecialsModels.LimitStats normalizeLimitStats(JsonElement raw) {
        JsonElement d = Fields.data(raw);
        SpecialsModels.LimitStats s = new SpecialsModels.LimitStats();
        if (d == null || !d.isJsonObject()) return s;
        for (JsonElement o : Fields.rows(Fields.get(d, "page_boards"))) {
            String key = Fields.pickStr(o, new String[]{"board_level"});
            s.levels.add(new SpecialsModels.LevelCount(
                LEVEL_LABEL.getOrDefault(key, key), Fields.numOf(Fields.get(o, "stock_count"))));
        }
        List<SpecialsModels.ExactBoard> exact = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.get(d, "exact_boards"))) {
            exact.add(new SpecialsModels.ExactBoard(
                Fields.numOf(Fields.get(o, "board_num")), Fields.numOf(Fields.get(o, "stock_count"))));
        }
        exact.sort(Comparator.comparingDouble((SpecialsModels.ExactBoard e) -> e.boards).reversed());
        s.exactBoards = exact;
        double seal = Fields.numOf(Fields.get(d, "seal_rate"));
        s.date = Fields.pickStr(d, new String[]{"trade_date", "date"});
        s.limitUpCount = Fields.numOf(Fields.get(d, "limit_up_stock_count"));
        s.openCount = Fields.numOf(Fields.get(d, "open_stock_count"));
        s.touchedCount = Fields.numOf(Fields.get(d, "touched_limit_up_stock_count"));
        s.sealRate = Fields.r2(seal <= 1 ? seal * 100 : seal);
        return s;
    }

    public static List<SpecialsModels.PoolRow> normalizePool(JsonElement raw, String kind) {
        List<SpecialsModels.PoolRow> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            SpecialsModels.PoolRow r = new SpecialsModels.PoolRow();
            r.thscode = Fields.pickStr(o, new String[]{"thscode"});
            r.ticker = Fields.pickStr(o, new String[]{"ticker"});
            r.name = Fields.pickStr(o, new String[]{"name", "stock_name"});
            r.last = Fields.numOf(Fields.pick(o, new String[]{"last_price", "last", "close_price"}));
            r.changePct = Fields.r2(Fields.pick(o, new String[]{"price_change_ratio_pct", "change_pct"}));
            String lt = Fields.pickStr(o, new String[]{"limit_up_time", "last_limit_time", "first_limit_time", "limit_time"});
            r.limitTime = lt.isEmpty() ? "--" : lt;
            r.continueDays = Fields.numOf(Fields.pick(o, new String[]{"continue_day_cnt", "continue_days"}), 1) == 0
                && Fields.pick(o, new String[]{"continue_day_cnt", "continue_days"}) == null
                ? 1 : Fields.numOf(Fields.pick(o, new String[]{"continue_day_cnt", "continue_days"}), 1);
            String ct = Fields.pickStr(o, new String[]{"continue_day_text", "continue_text"});
            r.continueText = !ct.isEmpty() ? ct : ("up".equals(kind) ? "涨停" : "down".equals(kind) ? "跌停" : "炸板");
            r.sealMoney = Fields.numOf(Fields.pick(o, new String[]{"seal_money", "max_seal_money"}));
            r.openTimes = Fields.numOf(Fields.pick(o, new String[]{"open_times", "open_time_count"}));
            r.turnover = Fields.r2(Fields.pick(o, new String[]{"turnover_ratio_pct", "turnover_rate"}));
            r.amount = Fields.numOf(Fields.pick(o, new String[]{"amount", "turnover"}));
            r.industry = Fields.pickStr(o, new String[]{"limit_up_reason", "industry", "concept_name"});
            r.raw = o;
            out.add(r);
        }
        return out;
    }

    /** 连板天梯：data.item = [{ date, boards: { two_board: [...], ... } }] 展平 */
    public static List<SpecialsModels.PoolRow> normalizeLadder(JsonElement raw) {
        List<SpecialsModels.PoolRow> out = new ArrayList<>();
        for (JsonElement day : Fields.rows(Fields.data(raw))) {
            if (day == null || !day.isJsonObject()) continue;
            String date = Fields.asStr(Fields.get(day, "date"));
            JsonElement boards = Fields.get(day, "boards");
            if (boards == null || !boards.isJsonObject()) continue;
            for (Map.Entry<String, JsonElement> e : boards.getAsJsonObject().entrySet()) {
                if (!e.getValue().isJsonArray()) continue;
                for (JsonElement o : e.getValue().getAsJsonArray()) {
                    double bnum = Fields.numOf(Fields.get(o, "board_num"), 1);
                    SpecialsModels.PoolRow r = new SpecialsModels.PoolRow();
                    r.thscode = Fields.asStr(Fields.get(o, "thscode"));
                    r.ticker = Fields.asStr(Fields.get(o, "ticker"));
                    r.name = Fields.asStr(Fields.get(o, "name"));
                    r.limitTime = date;
                    r.continueDays = bnum;
                    r.continueText = bnum >= 2 ? (int) bnum + "连板" : "首板";
                    r.tradeDate = date;
                    r.industry = e.getKey();
                    out.add(r);
                }
            }
        }
        out.sort(Comparator.comparingDouble((SpecialsModels.PoolRow r) -> r.continueDays).reversed());
        return out;
    }

    public static List<SpecialsModels.DragonTigerRow> normalizeDragonTiger(JsonElement raw) {
        JsonElement d = Fields.data(raw);
        List<SpecialsModels.DragonTigerRow> out = new ArrayList<>();
        if (d == null) return out;
        JsonElement src = d;
        if (d.isJsonObject() && d.getAsJsonObject().has("stock_items")) {
            src = d.getAsJsonObject().get("stock_items");
        }
        for (JsonElement o : Fields.rows(src)) {
            SpecialsModels.DragonTigerRow r = new SpecialsModels.DragonTigerRow();
            double chg = Fields.numOf(Fields.pick(o, new String[]{"change", "change_ratio"}));
            r.thscode = Fields.pickStr(o, new String[]{"thscode"});
            r.ticker = Fields.pickStr(o, new String[]{"ticker"});
            r.name = Fields.pickStr(o, new String[]{"name", "stock_name"});
            String td = Fields.pickStr(o, new String[]{"trade_date", "date"});
            r.tradeDate = !td.isEmpty() ? td : (d.isJsonObject() ? Fields.asStr(Fields.get(d, "trade_date")) : "");
            r.changePct = Fields.r2(chg <= 1 && chg >= -1 ? chg * 100 : chg);
            r.netBuy = Fields.numOf(Fields.pick(o, new String[]{"net_value", "net_buy_amount"}));
            r.buy = Fields.numOf(Fields.pick(o, new String[]{"buy_value", "buy"}));
            r.sell = Fields.numOf(Fields.pick(o, new String[]{"sell_value", "sell"}));
            r.amount = Fields.numOf(Fields.pick(o, new String[]{"amount", "turnover"}));
            r.turnover = Fields.r2(Fields.get(o, "turnover_ratio_pct"));
            List<String> concepts = new ArrayList<>();
            for (JsonElement c : Fields.rows(Fields.get(o, "concept_list"))) {
                String s = c.isJsonPrimitive() && c.getAsJsonPrimitive().isString()
                    ? c.getAsString() : Fields.pickStr(c, new String[]{"name"});
                if (!s.isEmpty()) concepts.add(s);
            }
            r.conceptList = concepts;
            String joined = concepts.size() > 3
                ? String.join("、", concepts.subList(0, 3)) : String.join("、", concepts);
            String reason = Fields.pickStr(o, new String[]{"limit_reason", "reason"});
            r.limitReason = !joined.isEmpty() ? joined : reason;
            r.rangeDays = Fields.numOf(Fields.get(o, "range_days"), 1);
            r.orgBuyNum = Fields.numOf(Fields.get(o, "org_buy_num"));
            r.orgSellNum = Fields.numOf(Fields.get(o, "org_sell_num"));
            r.hotRank = Fields.numOf(Fields.get(o, "hot_rank"));
            String bt = d.isJsonObject() ? Fields.pickStr(d, new String[]{"board_type"}) : "";
            r.boardType = bt.isEmpty() ? "all" : bt;
            r.orgNet = Fields.nullableNum(Fields.get(o, "org_net_value"));
            r.hotMoneyNet = Fields.nullableNum(Fields.get(o, "hot_money_net_value"));
            out.add(r);
        }
        return out;
    }

    /** 营业部历史上榜记录专用映射 */
    public static List<SpecialsModels.DragonTigerRow> normalizeDeptHistory(JsonElement raw) {
        List<SpecialsModels.DragonTigerRow> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            SpecialsModels.DragonTigerRow r = new SpecialsModels.DragonTigerRow();
            r.thscode = Fields.asStr(Fields.get(o, "thscode"));
            r.ticker = r.thscode.split("\\.")[0];
            r.name = Fields.asStr(Fields.get(o, "name"));
            r.tradeDate = Fields.asStr(Fields.get(o, "trade_date"));
            r.changePct = Fields.r2(Fields.numOf(Fields.get(o, "change_ratio")) * 100);
            r.netBuy = Fields.numOf(Fields.get(o, "net_buy_amount"));
            r.rangeDays = 1;
            r.boardType = "department";
            r.rankType = Fields.asStr(Fields.get(o, "rank_type"));
            out.add(r);
        }
        return out;
    }

    public static SpecialsModels.DeptClassicInfo normalizeDeptClassic(JsonElement raw) {
        JsonElement d = Fields.data(raw);
        SpecialsModels.DeptClassicInfo info = new SpecialsModels.DeptClassicInfo();
        if (d == null || !d.isJsonObject()) return info;
        JsonElement cr = Fields.get(d, "classic_record");
        info.departmentId = Fields.asStr(Fields.get(d, "department_id"));
        info.departmentName = Fields.asStr(Fields.get(d, "department_name"));
        if (cr != null && cr.isJsonObject()) {
            info.thscode = Fields.asStr(Fields.get(cr, "thscode"));
            info.stockName = Fields.asStr(Fields.get(cr, "name"));
            info.boardPattern = Fields.asStr(Fields.get(cr, "board_pattern"));
        }
        return info;
    }

    public static List<StockModels.StockInstitutionRow> normalizeStockInstitution(JsonElement raw) {
        List<StockModels.StockInstitutionRow> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            StockModels.StockInstitutionRow r = new StockModels.StockInstitutionRow();
            r.startDate = Fields.asStr(Fields.get(o, "start_date"));
            r.endDate = Fields.asStr(Fields.get(o, "end_date"));
            r.rangeDays = Fields.numOf(Fields.get(o, "range_days"), 1);
            r.orgBuy = Fields.numOf(Fields.get(o, "org_buy_value"));
            r.orgSell = Fields.numOf(Fields.get(o, "org_sell_value"));
            r.orgNet = Fields.numOf(Fields.get(o, "org_net_value"));
            r.orgBuyNum = Fields.numOf(Fields.get(o, "org_buy_num"));
            r.orgSellNum = Fields.numOf(Fields.get(o, "org_sell_num"));
            double rate = Fields.numOf(Fields.get(o, "org_net_rate"));
            r.orgNetRate = Fields.r2(rate * (Math.abs(rate) <= 1 ? 100 : 1));
            for (JsonElement x : Fields.rows(Fields.get(o, "buy_departments"))) {
                r.buyDepts.add(new StockModels.Dept(
                    Fields.asStr(Fields.get(x, "name")), Fields.asStr(Fields.get(x, "department_id"))));
            }
            for (JsonElement x : Fields.rows(Fields.get(o, "sell_departments"))) {
                r.sellDepts.add(new StockModels.Dept(
                    Fields.asStr(Fields.get(x, "name")), Fields.asStr(Fields.get(x, "department_id"))));
            }
            out.add(r);
        }
        return out;
    }

    public static List<SpecialsModels.HotRow> normalizeHot(JsonElement raw) {
        List<SpecialsModels.HotRow> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            Double rc = Fields.nullableNum(Fields.get(o, "rank_change"));
            String trend = "flat";
            String rt = Fields.asStr(Fields.get(o, "rank_trend")).toLowerCase();
            if ("up".equals(rt) || "down".equals(rt) || "flat".equals(rt)) trend = rt;
            else if (rc != null) trend = rc > 0 ? "up" : rc < 0 ? "down" : "flat";
            else trend = "unknown";
            SpecialsModels.HotRow r = new SpecialsModels.HotRow();
            r.thscode = Fields.pickStr(o, new String[]{"thscode"});
            r.ticker = Fields.pickStr(o, new String[]{"ticker"});
            r.name = Fields.pickStr(o, new String[]{"name", "stock_name"});
            r.rank = Fields.numOf(Fields.get(o, "rank"));
            String heat = Fields.asStr(Fields.get(o, "heat"));
            r.heat = heat.isEmpty() ? "0" : heat;
            r.rankTrend = trend;
            r.rankChange = rc;
            r.changePct = Fields.nullableNum(Fields.pick(o, new String[]{"price_change_ratio_pct", "change_pct"}));
            r.last = Fields.nullableNum(Fields.pick(o, new String[]{"last_price", "last"}));
            out.add(r);
        }
        return out;
    }

    /** 热榜/飙升榜只有排名与热度，用行情快照补充最新价与涨跌幅 */
    public static List<SpecialsModels.HotRow> mergeHotQuotes(
        List<SpecialsModels.HotRow> hot, List<MarketModels.Quote> quotes) {
        Map<String, MarketModels.Quote> m = new HashMap<>();
        for (MarketModels.Quote q : quotes) m.put(q.thscode, q);
        List<SpecialsModels.HotRow> out = new ArrayList<>(hot.size());
        for (SpecialsModels.HotRow h : hot) {
            MarketModels.Quote q = m.get(h.thscode);
            if (q == null) {
                out.add(h);
            } else {
                SpecialsModels.HotRow c = h.copy();
                c.last = q.last;
                c.changePct = q.changePct;
                if (c.name == null || c.name.isEmpty()) c.name = q.name;
                out.add(c);
            }
        }
        return out;
    }

    public static List<SpecialsModels.HotRow> normalizeAuctionBenchmark(JsonElement raw) {
        List<SpecialsModels.HotRow> out = new ArrayList<>();
        List<JsonElement> items = Fields.rows(Fields.data(raw));
        for (int i = 0; i < items.size(); i++) {
            JsonElement o = items.get(i);
            List<String> tags = new ArrayList<>();
            JsonElement tagsArr = Fields.get(o, "tags");
            if (tagsArr != null && tagsArr.isJsonArray()) {
                for (JsonElement t : tagsArr.getAsJsonArray()) {
                    String s = t.isJsonPrimitive() && t.getAsJsonPrimitive().isString()
                        ? t.getAsString() : Fields.pickStr(t, new String[]{"name"});
                    if (!s.isEmpty()) tags.add(s);
                }
            }
            SpecialsModels.HotRow r = new SpecialsModels.HotRow();
            r.thscode = Fields.asStr(Fields.get(o, "thscode"));
            r.ticker = Fields.asStr(Fields.get(o, "ticker"));
            r.name = Fields.asStr(Fields.get(o, "name"));
            r.rank = i + 1;
            String joined = String.join(" / ", tags);
            r.heat = joined.isEmpty() ? "风向标" : joined;
            r.rankTrend = "flat";
            r.changePct = Fields.nullableNum(Fields.get(o, "auction_pct"));
            r.last = 0.0;
            out.add(r);
        }
        return out;
    }

    public static List<SpecialsModels.AuctionOppRow> normalizeAuctionOpportunities(JsonElement raw) {
        List<SpecialsModels.AuctionOppRow> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            SpecialsModels.AuctionOppRow r = new SpecialsModels.AuctionOppRow();
            r.thscode = Fields.asStr(Fields.get(o, "thscode"));
            r.ticker = Fields.asStr(Fields.get(o, "ticker"));
            r.name = Fields.asStr(Fields.get(o, "name"));
            r.warnType = Fields.asStr(Fields.get(o, "warn_type"));
            String wn = Fields.asStr(Fields.get(o, "warn_name"));
            r.warnName = wn.isEmpty() ? "竞价机会" : wn;
            r.warnTime = Fields.numOf(Fields.get(o, "warn_timestamp"));
            r.bidPrice = Fields.numOf(Fields.get(o, "bid_price"));
            double ratio = Fields.numOf(Fields.get(o, "bid_change_ratio"));
            r.bidChangeRatio = Fields.r2(ratio * (Math.abs(ratio) <= 1 && ratio != 0 && Math.abs(ratio) < 0.5 ? 100 : 1));
            r.bidAmount = Fields.numOf(Fields.get(o, "bid_amount"));
            JsonElement ex = Fields.get(o, "explain");
            r.explain = ex != null && ex.isJsonPrimitive() && ex.getAsJsonPrimitive().isString()
                ? ex.getAsString() : Fields.asStr(ex);
            JsonElement grade = Fields.get(o, "grade");
            r.grade = grade != null && !grade.isJsonNull() ? Fields.asStr(grade) : "";
            JsonElement block = Fields.get(o, "related_block");
            if (block != null && !block.isJsonNull()) {
                r.relatedBlock = block.isJsonPrimitive() && block.getAsJsonPrimitive().isString()
                    ? block.getAsString() : Fields.asStr(Fields.get(block, "name"));
            }
            out.add(r);
        }
        return out;
    }

    public static List<String> normalizeAuctionDates(JsonElement raw) {
        JsonElement d = Fields.data(raw);
        List<String> dates = new ArrayList<>();
        if (d != null && d.isJsonObject() && d.getAsJsonObject().has("dates")
            && d.getAsJsonObject().get("dates").isJsonArray()) {
            for (JsonElement e : d.getAsJsonObject().getAsJsonArray("dates")) dates.add(Fields.asStr(e));
        }
        dates.sort(Comparator.reverseOrder());
        return dates;
    }

    /** 个股异动原因分析（special-data/anomaly-analysis-*） */
    public static List<SpecialsModels.AbnormalRow> normalizeStockAnomaly(JsonElement raw) {
        JsonElement dataTs = Fields.data(raw) != null && Fields.data(raw).isJsonObject()
            ? Fields.get(Fields.data(raw), "timestamp") : null;
        List<SpecialsModels.AbnormalRow> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            SpecialsModels.AbnormalRow r = new SpecialsModels.AbnormalRow();
            r.thscode = Fields.pickStr(o, new String[]{"thscode"});
            r.ticker = r.thscode.split("\\.")[0];
            String nm = Fields.pickStr(o, new String[]{"stock_name", "name"});
            r.name = nm;
            JsonElement st = Fields.pick(o, new String[]{"start_time", "date_ms", "timestamp"});
            if (st == null) st = dataTs;
            r.startTime = Fields.fmtDateTimeSafe(st);
            r.monitorType = 0;
            String label = Fields.pickStr(o, new String[]{"tag_name", "monitor_label", "label"});
            r.monitorLabel = label.isEmpty() ? "异动" : label;
            r.reason = Fields.pickStr(o, new String[]{"analysis_content", "reason", "analysis"});
            r.changePct = Fields.r2(Fields.pick(o, new String[]{"price_change_ratio_pct", "change_pct"}));
            r.last = Fields.numOf(Fields.pick(o, new String[]{"last_price", "last"}));
            JsonElement kw = Fields.get(o, "keyword_list");
            if (kw != null && kw.isJsonArray()) {
                for (JsonElement e : kw.getAsJsonArray()) r.keywords.add(Fields.asStr(e));
            }
            out.add(r);
        }
        return out;
    }

    public static List<SpecialsModels.AbnormalRow> normalizeAbnormal(JsonElement raw) {
        List<SpecialsModels.AbnormalRow> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            SpecialsModels.AbnormalRow r = new SpecialsModels.AbnormalRow();
            r.thscode = Fields.pickStr(o, new String[]{"thscode"});
            String tk = Fields.pickStr(o, new String[]{"ticker"});
            r.ticker = tk.isEmpty() ? r.thscode.split("\\.")[0] : tk;
            r.name = Fields.pickStr(o, new String[]{"name", "stock_name"});
            JsonElement startMs = Fields.get(o, "start_date_ms");
            r.startTime = startMs != null && !startMs.isJsonNull() && Fields.numOf(startMs) != 0
                ? Format.fmtDate(startMs)
                : Fields.fmtDateTimeSafe(Fields.pick(o, new String[]{"start_time", "timestamp"}));
            JsonElement endMs = Fields.get(o, "end_date_ms");
            r.endTime = endMs != null && !endMs.isJsonNull() && Fields.numOf(endMs) != 0
                ? Format.fmtDate(endMs) : "";
            r.monitorType = Fields.numOf(Fields.get(o, "monitor_type"));
            String label = Fields.pickStr(o, new String[]{"monitor_label", "tag_name", "label"});
            r.monitorLabel = label.isEmpty() ? "监控" : label;
            r.reason = Fields.pickStr(o, new String[]{"reason", "analysis_content", "desc"});
            r.changePct = Fields.r2(Fields.pick(o, new String[]{"price_change_ratio_pct", "change_pct"}));
            r.last = Fields.numOf(Fields.pick(o, new String[]{"last_price", "last"}));
            out.add(r);
        }
        return out;
    }

    public static List<SpecialsModels.TurnoverPredictionPoint> normalizeTurnoverPrediction(JsonElement raw) {
        List<SpecialsModels.TurnoverPredictionPoint> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            SpecialsModels.TurnoverPredictionPoint p = new SpecialsModels.TurnoverPredictionPoint();
            p.time = Fields.toMs(Fields.pick(o, new String[]{"timestamp", "date_ms", "time"}));
            p.actual = Fields.numOf(Fields.pick(o, new String[]{"actual", "actual_amount"}));
            p.predicted = Fields.numOf(Fields.pick(o, new String[]{"predicted", "predict_amount"}));
            p.upper = Fields.numOf(Fields.pick(o, new String[]{"upper", "upper_bound"}));
            p.lower = Fields.numOf(Fields.pick(o, new String[]{"lower", "lower_bound"}));
            out.add(p);
        }
        return out;
    }

    public static List<SpecialsModels.HotRankPoint> normalizeHotRankTrend(JsonElement raw) {
        List<SpecialsModels.HotRankPoint> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            SpecialsModels.HotRankPoint p = new SpecialsModels.HotRankPoint();
            JsonElement dm = Fields.pick(o, new String[]{"date_ms", "date"});
            p.time = Fields.toMs(dm);
            String date = Fields.asStr(Fields.get(o, "date"));
            p.date = !date.isEmpty() ? date : Fields.fmtDateSafe(Fields.get(o, "date_ms"));
            p.rank = Fields.numOf(Fields.get(o, "rank"));
            if (p.time > 0) out.add(p);
        }
        out.sort(Comparator.comparingLong(p -> p.time));
        return out;
    }
}
