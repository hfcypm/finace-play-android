package com.finaceplay.android.core.model;

import com.finaceplay.android.core.common.Fields;
import com.finaceplay.android.core.common.Format;
import com.google.gson.JsonElement;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** derivatives 域 mapper（1:1 移植自 fiance-play src/modules/derivatives/mapper.ts）。 
 *
 * Finance 产品领域模型层：Models 定义页面与业务层消费的数据结构，Mappers 负责把服务端 JSON 的字段差异、缺失值和兼容格式集中转换为稳定的应用内表示。调用方应优先使用归一化后的模型，不应在 Activity/View 中重复解析原始 JSON；这些类型是当前 Finance 产品契约，不自动构成通用 SDK API。
 */
public final class DerivativesMappers {
    private DerivativesMappers() {
    }

    public static List<DerivativesModels.VarietyInfo> normalizeVarieties(JsonElement raw) {
        List<DerivativesModels.VarietyInfo> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            DerivativesModels.VarietyInfo v = new DerivativesModels.VarietyInfo();
            String main = Fields.pickStr(o, new String[]{"main_contract_thscode", "thscode"});
            String vc = Fields.pickStr(o, new String[]{"variety_code"});
            v.thscode = !main.isEmpty() ? main : vc;
            v.code = Fields.pickStr(o, new String[]{"variety_code", "code"});
            v.name = Fields.pickStr(o, new String[]{"name", "variety_name"});
            v.exchange = Fields.pickStr(o, new String[]{"exchange_name", "exchange_code"});
            v.plate = Fields.pickStr(o, new String[]{"exchange_name", "plate_name"});
            v.last = Fields.numOf(Fields.pick(o, new String[]{"last_price", "last"}));
            v.changePct = Fields.r2(Fields.pick(o, new String[]{"main_change_ratio", "price_change_ratio_pct", "change_pct"}));
            v.raw = o;
            out.add(v);
        }
        return out;
    }

    public static List<DerivativesModels.ContractInfo> normalizeContracts(JsonElement raw) {
        Map<String, String> exchBySuffix = Map.of(
            ".SH", "SSE", ".SZ", "SZSE", ".SHF", "SHFE", ".CFE", "CFFEX",
            ".CZC", "CZCE", ".DCE", "DCE", ".INE", "INE", ".GFEX", "GFEX");
        List<DerivativesModels.ContractInfo> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            DerivativesModels.ContractInfo c = new DerivativesModels.ContractInfo();
            String code = Fields.pickStr(o, new String[]{"thscode"});
            String suffix = "";
            for (String s : exchBySuffix.keySet()) if (code.endsWith(s)) { suffix = s; break; }
            String optT = Fields.asStr(Fields.get(o, "option_type")).toLowerCase();
            c.thscode = code;
            String tk = Fields.pickStr(o, new String[]{"ticker", "contract_code"});
            c.ticker = tk.isEmpty() ? code.split("\\.")[0] : tk;
            String nm = Fields.pickStr(o, new String[]{"name", "contract_name"});
            c.name = !nm.isEmpty() ? nm : code;
            c.variety = Fields.pickStr(o, new String[]{"variety_code", "variety"});
            String ex = Fields.pickStr(o, new String[]{"exchange_code", "exchange"});
            c.exchange = !ex.isEmpty() ? ex : (suffix.isEmpty() ? "" : exchBySuffix.get(suffix));
            c.last = Fields.numOf(Fields.pick(o, new String[]{"last_price", "last"}));
            c.changePct = Fields.r2(Fields.pick(o, new String[]{"price_change_ratio_pct", "change_pct"}));
            c.volume = Fields.numOf(Fields.get(o, "volume"));
            c.openInterest = Fields.numOf(Fields.get(o, "open_interest"));
            String endDate = Fields.asStr(Fields.get(o, "end_date"));
            c.expireDate = !endDate.isEmpty() ? endDate.substring(0, Math.min(10, endDate.length()))
                : Fields.fmtDateSafe(Fields.get(o, "end_date_ms"));
            c.varietyName = Fields.asStr(Fields.get(o, "variety_name"));
            String ld = Fields.asStr(Fields.get(o, "list_date"));
            c.listDate = ld.length() >= 10 ? ld.substring(0, 10) : ld;
            String ltd = Fields.asStr(Fields.get(o, "last_trade_date"));
            c.lastTradeDate = ltd.length() >= 10 ? ltd.substring(0, 10) : ltd;
            String ldd = Fields.asStr(Fields.get(o, "last_delivery_date"));
            c.lastDeliveryDate = ldd.length() >= 10 ? ldd.substring(0, 10) : ldd;
            c.strikePrice = Fields.nullableNum(
                Fields.pick(o, new String[]{"strike_price", "exercise_price", "exercise_price_value"}));
            c.underlyingCode = Fields.asStr(Fields.get(o, "underlying_code"));
            c.optionType = "call".equals(optT) ? "认购" : "put".equals(optT) ? "认沽"
                : (Fields.asStr(Fields.get(o, "name")).contains("购") || Fields.asStr(Fields.get(o, "ticker")).matches(".*[A-Za-z]-?C-.*"))
                    ? "认购"
                    : (Fields.asStr(Fields.get(o, "name")).contains("沽") || Fields.asStr(Fields.get(o, "ticker")).matches(".*[A-Za-z]-?P-.*"))
                        ? "认沽" : "";
            c.contractMultiplier = Fields.nullableNum(Fields.pick(o, new String[]{"contract_multiplier", "trade_amount"}));
            c.marginRate = Fields.nullableNum(Fields.get(o, "margin_rate"));
            c.transactionFee = Fields.nullableNum(Fields.get(o, "transaction_fee"));
            c.raw = o;
            out.add(c);
        }
        return out;
    }

    public static List<DerivativesModels.PositionRow> normalizePositions(JsonElement raw) {
        List<JsonElement> outer = Fields.rows(Fields.data(raw));
        List<JsonElement> flat = new ArrayList<>();
        for (JsonElement o : outer) {
            JsonElement pi = Fields.get(o, "position_item");
            if (pi != null && pi.isJsonArray()) {
                for (JsonElement e : pi.getAsJsonArray()) flat.add(e);
            } else {
                flat.add(o);
            }
        }
        List<DerivativesModels.PositionRow> out = new ArrayList<>();
        for (int i = 0; i < flat.size(); i++) {
            JsonElement o = flat.get(i);
            DerivativesModels.PositionRow r = new DerivativesModels.PositionRow();
            r.date = Fields.asStr(Fields.get(o, "date"));
            r.thscode = Fields.asStr(Fields.get(o, "thscode"));
            r.name = Fields.pickStr(o, new String[]{"variety_name", "company_name", "name"});
            r.rank = i + 1;
            String member = Fields.pickStr(o, new String[]{"company_name", "member"});
            String vc = Fields.asStr(Fields.get(o, "variety_code"));
            r.member = !member.isEmpty() ? member : (!vc.isEmpty() ? "品种 " + vc : "");
            r.buy = Fields.numOf(Fields.pick(o, new String[]{"long_position", "buy"}));
            r.buyChange = Fields.numOf(Fields.pick(o, new String[]{"long_position_change", "buy_change"}));
            r.sell = Fields.numOf(Fields.pick(o, new String[]{"short_position", "sell"}));
            r.sellChange = Fields.numOf(Fields.pick(o, new String[]{"short_position_change", "sell_change"}));
            r.net = Fields.numOf(Fields.pick(o, new String[]{"net_position", "net"}));
            r.raw = o;
            out.add(r);
        }
        return out;
    }

    public static List<DerivativesModels.BasisPoint> normalizeBasis(JsonElement raw) {
        List<DerivativesModels.BasisPoint> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            double closeP = Fields.numOf(Fields.pick(o, new String[]{"close_price", "futures_price"}));
            JsonElement spotEl = Fields.pick(o, new String[]{"converted_spot_price", "spot_price"});
            double spotP = spotEl == null ? closeP : Fields.numOf(spotEl, Double.NaN);
            if (!Double.isFinite(spotP)) spotP = closeP;
            Double bClose = Fields.nullableNum(Fields.get(o, "close_basis"));
            double basis = bClose != null ? bClose : Fields.r2(closeP - spotP);
            Double br = Fields.nullableNum(Fields.get(o, "close_basis_rate"));
            DerivativesModels.BasisPoint b = new DerivativesModels.BasisPoint();
            b.time = Fields.toMs(Fields.pick(o, new String[]{"date_ms", "date", "timestamp"}));
            b.basis = Fields.r2(basis);
            b.basisPct = br != null ? Fields.r2(br) : (spotP != 0 ? Fields.r2(basis / spotP * 100) : 0);
            b.futuresPrice = Fields.r2(closeP);
            b.spotPrice = Fields.r2(spotP);
            b.raw = o;
            if (b.time > 0) out.add(b);
        }
        out.sort(Comparator.comparingLong(b -> b.time));
        return out;
    }

    public static List<DerivativesModels.BasisLatest> normalizeBasisLatest(JsonElement raw) {
        List<DerivativesModels.BasisLatest> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            DerivativesModels.BasisLatest b = new DerivativesModels.BasisLatest();
            b.thscode = Fields.asStr(Fields.get(o, "thscode"));
            String nm = Fields.pickStr(o, new String[]{"name", "thscode"});
            b.name = nm;
            b.basis = Fields.r2(Fields.get(o, "close_basis"));
            b.basisPct = Fields.r2(Fields.get(o, "close_basis_rate"));
            b.spot = Fields.r2(Fields.pick(o, new String[]{"spot_price", "converted_spot_price"}));
            b.close = Fields.r2(Fields.get(o, "close_price"));
            b.variety = Fields.asStr(Fields.get(o, "variety_name"));
            out.add(b);
        }
        return out;
    }

    public static List<DerivativesModels.WRRow> normalizeWarehouse(JsonElement raw) {
        JsonElement d = Fields.data(raw);
        String thscode = d != null && d.isJsonObject() ? Fields.asStr(Fields.get(d, "thscode")) : "";
        List<DerivativesModels.WRRow> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(d)) {
            DerivativesModels.WRRow r = new DerivativesModels.WRRow();
            r.date = Fields.fmtDateSafe(Fields.pick(o, new String[]{"date", "date_ms"}));
            r.thscode = thscode;
            r.name = Fields.pickStr(o, new String[]{"name", "variety_name"});
            r.receipt = Fields.numOf(Fields.pick(o, new String[]{"amount", "receipt", "warehouse_receipt"}));
            r.change = Fields.numOf(Fields.pick(o, new String[]{"amount_change", "change", "receipt_change"}));
            r.raw = o;
            out.add(r);
        }
        out.sort(Comparator.comparing((DerivativesModels.WRRow r) -> r.date).reversed());
        return out;
    }

    public static DerivativesModels.SessionTimeline normalizeSessionTimeline(JsonElement raw) {
        JsonElement d = Fields.data(raw);
        DerivativesModels.SessionTimeline tl = new DerivativesModels.SessionTimeline();
        if (d == null || !d.isJsonObject()) return tl;
        tl.thscode = Fields.asStr(Fields.get(d, "thscode"));
        tl.name = Fields.asStr(Fields.get(d, "name"));
        JsonElement stages = Fields.get(d, "trade_stages");
        if (stages == null || !stages.isJsonArray()) return tl;
        Map<String, String> periodLabel = Map.of(
            "pre_market", "盘前集合竞价", "intraday", "连续交易", "post_market", "盘后",
            "night", "夜盘", "day", "日盘");
        for (JsonElement st : stages.getAsJsonArray()) {
            String period = Fields.asStr(Fields.get(st, "trade_period"));
            String label = periodLabel.getOrDefault(period, period.isEmpty() ? "交易时段" : period);
            for (JsonElement r : Fields.rows(Fields.get(st, "trade_ranges"))) {
                long b = Fields.toMs(Fields.get(r, "begin_time"));
                long e = Fields.toMs(Fields.get(r, "end_time"));
                String start = b != 0 ? Format.fmtTime(b) : Fields.asStr(Fields.get(r, "start_time"));
                String end = e != 0 ? Format.fmtTime(e) : Fields.asStr(Fields.get(r, "end_time"));
                tl.sessions.add(new DerivativesModels.SessionSlot(label, start, end, period));
            }
        }
        return tl;
    }

    /** 期货公司品种/合约持仓（company-variety-daily / contract-historical） */
    public static List<DerivativesModels.CompanyPositionRow> normalizeCompanyPositions(JsonElement raw) {
        List<DerivativesModels.CompanyPositionRow> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            DerivativesModels.CompanyPositionRow r = new DerivativesModels.CompanyPositionRow();
            r.date = Fields.asStr(Fields.get(o, "date"));
            r.thscode = Fields.asStr(Fields.get(o, "thscode"));
            r.varietyCode = Fields.asStr(Fields.get(o, "variety_code"));
            r.companyName = Fields.asStr(Fields.get(o, "company_name"));
            r.volume = Fields.numOf(Fields.get(o, "volume"));
            r.volumeChange = Fields.numOf(Fields.get(o, "volume_change"));
            r.longPosition = Fields.numOf(Fields.get(o, "long_position"));
            r.longPositionChange = Fields.numOf(Fields.get(o, "long_position_change"));
            r.shortPosition = Fields.numOf(Fields.get(o, "short_position"));
            r.shortPositionChange = Fields.numOf(Fields.get(o, "short_position_change"));
            r.netPosition = Fields.numOf(Fields.get(o, "net_position"));
            r.netPositionChange = Fields.numOf(Fields.get(o, "net_position_change"));
            r.dayProfit = Fields.nullableNum(Fields.get(o, "day_profit"));
            r.yearProfit = Fields.nullableNum(Fields.get(o, "year_profit"));
            r.weekWinRate = Fields.nullableNum(Fields.get(o, "week_win_rate"));
            r.maxFunds = Fields.nullableNum(Fields.get(o, "max_funds"));
            r.yearProfitDays = Fields.nullableNum(Fields.get(o, "year_profit_days"));
            r.raw = o;
            out.add(r);
        }
        return out;
    }

    /** 期货公司合约历史持仓：position_item 与 average_item 为两条独立序列，不按位置关联 */
    public static DerivativesModels.ContractHistoryData normalizeContractHistory(JsonElement raw) {
        JsonElement d = Fields.data(raw);
        DerivativesModels.ContractHistoryData h = new DerivativesModels.ContractHistoryData();
        if (d == null || !d.isJsonObject()) return h;
        h.startDate = Fields.asStr(Fields.get(d, "start_date"));
        h.endDate = Fields.asStr(Fields.get(d, "end_date"));
        com.google.gson.JsonObject posWrap = new com.google.gson.JsonObject();
        com.google.gson.JsonObject posInner = new com.google.gson.JsonObject();
        JsonElement pi = Fields.get(d, "position_item");
        posInner.add("item", pi == null ? new com.google.gson.JsonArray() : pi);
        posWrap.add("data", posInner);
        h.positions = normalizeCompanyPositions(posWrap);
        for (JsonElement o : Fields.rows(Fields.get(d, "average_item"))) {
            h.averages.add(new DerivativesModels.AvgPoint(
                Fields.asStr(Fields.get(o, "date")),
                Fields.nullableNum(Fields.get(o, "company_long_avg")),
                Fields.nullableNum(Fields.get(o, "company_short_avg"))));
        }
        return h;
    }

    /** 期货 F10 指标历史：每个指标一组观察值 */
    public static List<DerivativesModels.F10Indicator> normalizeF10Indicators(JsonElement raw) {
        List<DerivativesModels.F10Indicator> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            DerivativesModels.F10Indicator f = new DerivativesModels.F10Indicator();
            f.indicatorId = Fields.asStr(Fields.get(o, "indicator_id"));
            for (JsonElement x : Fields.rows(Fields.get(o, "observations"))) {
                f.observations.add(new DerivativesModels.F10Observation(
                    Fields.asStr(Fields.get(x, "date")), Fields.nullableNum(Fields.get(x, "value"))));
            }
            if (!f.indicatorId.isEmpty()) out.add(f);
        }
        return out;
    }

    /** 品种板块聚合（对应 useFuturesVarietyPlates 的内联映射） */
    public static class VarietyPlate {
        public String name = "";
        public int count;
        public List<String> varieties = new ArrayList<>();
    }

    public static List<VarietyPlate> normalizeVarietyPlates(JsonElement raw) {
        JsonElement d = Fields.data(raw);
        JsonElement item = d != null && d.isJsonObject() ? Fields.get(d, "item") : null;
        Map<String, List<String>> m = new LinkedHashMap<>();
        for (JsonElement o : Fields.rows(item != null ? item : d)) {
            String p = Fields.asStr(Fields.get(o, "plate_name"));
            if (p.isEmpty()) continue;
            m.computeIfAbsent(p, k -> new ArrayList<>()).add(Fields.asStr(Fields.get(o, "variety_code")));
        }
        List<VarietyPlate> out = new ArrayList<>();
        for (Map.Entry<String, List<String>> e : m.entrySet()) {
            VarietyPlate vp = new VarietyPlate();
            vp.name = e.getKey();
            List<String> uniq = new ArrayList<>(new java.util.LinkedHashSet<>(e.getValue()));
            vp.varieties = uniq;
            vp.count = uniq.size();
            out.add(vp);
        }
        return out;
    }
}
