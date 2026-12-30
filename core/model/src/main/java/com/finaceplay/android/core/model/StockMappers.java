package com.finaceplay.android.core.model;

import com.finaceplay.android.core.common.Fields;
import com.finaceplay.android.core.common.Format;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** stock 域 mapper（1:1 移植自 fiance-play src/modules/stock/mapper.ts）。 
 *
 * Finance 产品领域模型层：Models 定义页面与业务层消费的数据结构，Mappers 负责把服务端 JSON 的字段差异、缺失值和兼容格式集中转换为稳定的应用内表示。调用方应优先使用归一化后的模型，不应在 Activity/View 中重复解析原始 JSON；这些类型是当前 Finance 产品契约，不自动构成通用 SDK API。
 */
public final class StockMappers {
    private StockMappers() {
    }

    public static List<StockModels.Valuation> normalizeValuations(JsonElement raw) {
        List<StockModels.Valuation> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            StockModels.Valuation v = new StockModels.Valuation();
            v.thscode = Fields.pickStr(o, new String[]{"thscode"});
            v.ticker = Fields.pickStr(o, new String[]{"ticker"});
            v.name = Fields.pickStr(o, new String[]{"name", "stock_name"});
            v.pe = Fields.nullableNum(Fields.pick(o, new String[]{"pe_mrq"}));
            v.peTtm = Fields.nullableNum(Fields.pick(o, new String[]{"pe_ttm"}));
            v.pb = Fields.nullableNum(Fields.pick(o, new String[]{"pb_mrq"}));
            v.ps = Fields.nullableNum(Fields.pick(o, new String[]{"ps_ttm"}));
            v.pcf = Fields.nullableNum(Fields.pick(o, new String[]{"pcf_ttm"}));
            v.dividendYield = Fields.nullableNum(Fields.pick(o, new String[]{"dividend_yield", "dyr"}));
            v.marketCap = Fields.nullableNum(Fields.pick(o, new String[]{"total_market_cap", "market_cap"}));
            v.circCap = Fields.nullableNum(Fields.pick(o, new String[]{"float_market_cap", "circ_cap"}));
            v.totalShare = Fields.nullableNum(Fields.pick(o, new String[]{"total_share"}));
            v.raw = o;
            out.add(v);
        }
        return out;
    }

    public static List<StockModels.StockSectorMembership> normalizeStockSectors(JsonElement raw) {
        List<StockModels.StockSectorMembership> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            StockModels.StockSectorMembership m = new StockModels.StockSectorMembership();
            m.thscode = Fields.pickStr(o, new String[]{"thscode"});
            for (JsonElement x : Fields.rows(Fields.get(o, "index_list"))) {
                StockModels.SectorItem it = new StockModels.SectorItem();
                it.thscode = Fields.pickStr(x, new String[]{"thscode"});
                it.name = Fields.pickStr(x, new String[]{"name"});
                it.type = Fields.pickStr(x, new String[]{"type"});
                m.list.add(it);
            }
            out.add(m);
        }
        return out;
    }

    private static final Map<String, String> FIN_NAME_MAP = new LinkedHashMap<>();
    private static final Set<String> NON_PCT_IDS = Set.of(
        "current_ratio", "quick_ratio", "earned_interest_multiple", "long_term_debt_equity_ratio",
        "total_assets_turnover_ratio", "inventory_turnover_ratio", "current_assets_turnover_ratio",
        "receive_account_turnover_ratio", "cash_operating_index", "cash_meet_invest_ratio");

    static {
        FIN_NAME_MAP.put("operating_income_yoy_growth_ratio", "营业收入同比增长率");
        FIN_NAME_MAP.put("operating_profit_yoy_growth_ratio", "营业利润同比增长率");
        FIN_NAME_MAP.put("total_assets_growth_ratio", "总资产增长率");
        FIN_NAME_MAP.put("parent_holder_net_profit_yoy_growth_ratio", "归母净利润增长率");
        FIN_NAME_MAP.put("net_profit_yoy_growth_ratio", "净利润同比增长率");
        FIN_NAME_MAP.put("sale_gross_margin", "销售毛利率");
        FIN_NAME_MAP.put("sale_net_interest_ratio", "销售净利率");
        FIN_NAME_MAP.put("total_assets_net_ratio", "总资产净利率(ROA)");
        FIN_NAME_MAP.put("index_deduct_weighted_avg_roe", "扣非加权ROE");
        FIN_NAME_MAP.put("index_weighted_avg_roe", "净资产收益率ROE");
        FIN_NAME_MAP.put("current_ratio", "流动比率");
        FIN_NAME_MAP.put("quick_ratio", "速动比率");
        FIN_NAME_MAP.put("assets_debt_ratio", "资产负债率");
        FIN_NAME_MAP.put("cash_ratio", "现金比率");
        FIN_NAME_MAP.put("earned_interest_multiple", "已获利息倍数");
        FIN_NAME_MAP.put("long_term_debt_equity_ratio", "长期负债权益比");
        FIN_NAME_MAP.put("total_assets_turnover_ratio", "总资产周转率");
        FIN_NAME_MAP.put("inventory_turnover_ratio", "存货周转率");
        FIN_NAME_MAP.put("current_assets_turnover_ratio", "流动资产周转率");
        FIN_NAME_MAP.put("receive_account_turnover_ratio", "应收账款周转率");
        FIN_NAME_MAP.put("cash_operating_index", "现金营运指数");
        FIN_NAME_MAP.put("operating_cash_flow_net_divide_income", "销售现金比率");
        FIN_NAME_MAP.put("net_profit_cash_content", "净利润现金含量");
        FIN_NAME_MAP.put("operating_cash_net_yoy_growth_ratio", "现金流量净额增长率");
        FIN_NAME_MAP.put("cash_meet_invest_ratio", "现金满足投资比率");
    }

    public static List<StockModels.FinIndicator> normalizeFinIndicators(JsonElement raw) {
        JsonElement d = Fields.data(raw);
        List<StockModels.FinIndicator> out = new ArrayList<>();
        if (d == null) return out;
        String report = Fields.pickStr(d, new String[]{"report"});
        for (JsonElement ability : Fields.rows(Fields.get(d, "abilities"))) {
            for (JsonElement ind : Fields.rows(Fields.get(ability, "indicators"))) {
                String rawId = Fields.pickStr(ind, new String[]{"index_id"});
                String id = rawId.startsWith("calculate_") ? rawId.substring("calculate_".length()) : rawId;
                double n = Fields.numOf(Fields.get(ind, "value"), Double.NaN);
                StockModels.FinIndicator f = new StockModels.FinIndicator();
                f.report = report;
                f.name = FIN_NAME_MAP.getOrDefault(id, FIN_NAME_MAP.getOrDefault(rawId, id));
                f.value = Double.isFinite(n) ? Math.round(n * 10000.0) / 10000.0 : null;
                f.unit = NON_PCT_IDS.contains(id) ? "倍/次" : "%";
                f.yoy = null;
                out.add(f);
            }
        }
        return out;
    }

    private static final Map<String, String> STMT_FIELD_LABELS = new LinkedHashMap<>();
    private static final Set<String> META_KEYS = Set.of(
        "thscode", "ticker", "period", "fiscal_year", "fiscal_period", "report_date_ms", "period_end_ms", "currency");

    static {
        STMT_FIELD_LABELS.put("operating_income", "营业收入");
        STMT_FIELD_LABELS.put("operating_costs", "营业成本");
        STMT_FIELD_LABELS.put("operating_expenses", "营业总成本/费用");
        STMT_FIELD_LABELS.put("sales_fee", "销售费用");
        STMT_FIELD_LABELS.put("manage_fee", "管理费用");
        STMT_FIELD_LABELS.put("research_and_development_expenses", "研发费用");
        STMT_FIELD_LABELS.put("operating_profit", "营业利润");
        STMT_FIELD_LABELS.put("interest_expenses", "利息费用");
        STMT_FIELD_LABELS.put("profit_total", "利润总额");
        STMT_FIELD_LABELS.put("income_tax_expense", "所得税费用");
        STMT_FIELD_LABELS.put("net_profit", "净利润");
        STMT_FIELD_LABELS.put("parent_holder_net_profit", "归母净利润");
        STMT_FIELD_LABELS.put("basic_eps", "基本每股收益(元)");
        STMT_FIELD_LABELS.put("assets_total", "资产总计");
        STMT_FIELD_LABELS.put("total_current_assets", "流动资产合计");
        STMT_FIELD_LABELS.put("non_current_nets_total", "非流动资产合计");
        STMT_FIELD_LABELS.put("cash", "货币资金");
        STMT_FIELD_LABELS.put("accounts_receivable", "应收账款");
        STMT_FIELD_LABELS.put("total_debt", "负债总计");
        STMT_FIELD_LABELS.put("holder_equity_total", "所有者权益合计");
        STMT_FIELD_LABELS.put("short_term_loan", "短期借款");
        STMT_FIELD_LABELS.put("long_term_loan", "长期借款");
        STMT_FIELD_LABELS.put("inventory", "存货");
        STMT_FIELD_LABELS.put("fixed_assets", "固定资产");
        STMT_FIELD_LABELS.put("monetary_funds", "货币资金");
        STMT_FIELD_LABELS.put("total_liabilities", "负债合计");
        STMT_FIELD_LABELS.put("act_cash_flow_net", "经营活动现金流净额");
        STMT_FIELD_LABELS.put("invest_cash_flow_net", "投资活动现金流净额");
        STMT_FIELD_LABELS.put("financing_cash_flow_net", "筹资活动现金流净额");
        STMT_FIELD_LABELS.put("pay_fixed_assets_etc_cash", "购建固定资产等支付现金");
        STMT_FIELD_LABELS.put("pay_dividends_profits_interest_cash", "分配股利利息支付现金");
        STMT_FIELD_LABELS.put("cash_equivalents_net_addition", "现金及现金等价物净增加额");
    }

    public static List<StockModels.StatementRow> normalizeStatements(JsonElement raw) {
        List<JsonElement> list = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            if (o.isJsonObject()) list.add(o);
        }
        list.sort(Comparator.comparingDouble(a -> Format.num(
            Fields.pick(a, new String[]{"period_end_ms", "report_date_ms"}), 0)));
        List<StockModels.StatementRow> out = new ArrayList<>();
        for (JsonElement o : list) {
            JsonObject obj = o.getAsJsonObject();
            List<StockModels.Item> ordered = new ArrayList<>();
            for (String k : STMT_FIELD_LABELS.keySet()) {
                if (obj.has(k)) ordered.add(new StockModels.Item(STMT_FIELD_LABELS.get(k), Fields.nullableNum(obj.get(k))));
            }
            if (ordered.isEmpty()) {
                for (Map.Entry<String, JsonElement> e : obj.entrySet()) {
                    String k = e.getKey();
                    if (META_KEYS.contains(k)) continue;
                    if (e.getValue() == null || e.getValue().isJsonNull()) continue;
                    double n = Fields.numOf(e.getValue(), Double.NaN);
                    if (!Double.isFinite(n)) continue;
                    ordered.add(new StockModels.Item(STMT_FIELD_LABELS.getOrDefault(k, k), Fields.nullableNum(e.getValue())));
                }
            }
            StockModels.StatementRow r = new StockModels.StatementRow();
            String fy = Fields.pickStr(o, new String[]{"fiscal_year"});
            String fp = Fields.pickStr(o, new String[]{"fiscal_period", "period"});
            r.report = fy + fp;
            r.fiscalYear = Fields.numOf(Fields.get(o, "fiscal_year"));
            r.fiscalPeriod = fp;
            r.items = ordered;
            out.add(r);
        }
        return out;
    }

    public static List<StockModels.AdjustRow> normalizeAdjust(JsonElement raw) {
        List<StockModels.AdjustRow> out = new ArrayList<>();
        String thscode = "";
        JsonElement d = Fields.data(raw);
        if (d != null && d.isJsonObject()) thscode = Fields.pickStr(d, new String[]{"thscode"});
        for (JsonElement o : Fields.rows(d)) {
            Double cash = Fields.nullableNum(Fields.get(o, "dividend_per_share"));
            Double bonus = Fields.nullableNum(Fields.get(o, "per_share_bonus"));
            List<String> parts = new ArrayList<>();
            if (cash != null && cash != 0) parts.add("每股派现 " + String.format("%.3f", cash) + " 元");
            if (bonus != null && bonus != 0) parts.add("每股送转 " + Format.fmtNum(bonus, 2).replaceAll("\\.00$", "").replaceAll("(\\.\\d)0$", "$1"));
            StockModels.AdjustRow r = new StockModels.AdjustRow();
            r.thscode = thscode;
            r.date = Fields.fmtDateSafe(Fields.pick(o, new String[]{"ex_date_ms", "date", "event_date"}));
            r.type = parts.isEmpty() ? "权益分派" : String.join(" · ", parts);
            r.factor = 1;
            r.raw = o;
            out.add(r);
        }
        out.sort((a, b) -> b.date.compareTo(a.date));
        return out;
    }

    /** 批量财务报表：按标的组返回，空组保留但 rows 为空数组 */
    public static List<StockModels.StatementGroup> normalizeStatementGroups(JsonElement raw) {
        List<StockModels.StatementGroup> out = new ArrayList<>();
        for (JsonElement g : Fields.rows(Fields.data(raw))) {
            String code = g != null ? Fields.pickStr(g, new String[]{"thscode"}) : "";
            if (code.isEmpty()) continue;
            StockModels.StatementGroup grp = new StockModels.StatementGroup();
            grp.thscode = code;
            com.google.gson.JsonObject wrap = new com.google.gson.JsonObject();
            com.google.gson.JsonObject inner = new com.google.gson.JsonObject();
            JsonElement item = Fields.get(g, "item");
            inner.add("item", item == null ? new com.google.gson.JsonArray() : item);
            wrap.add("data", inner);
            grp.rows = normalizeStatements(wrap);
            out.add(grp);
        }
        return out;
    }

    private static StockModels.CapitalFlowLevel flowLevel(JsonElement o) {
        StockModels.CapitalFlowLevel l = new StockModels.CapitalFlowLevel();
        l.inflow = Fields.nullableNum(Fields.get(o, "inflow_amount"));
        l.outflow = Fields.nullableNum(Fields.get(o, "outflow_amount"));
        l.net = Fields.nullableNum(Fields.get(o, "net_amount"));
        return l;
    }

    /** 单只 A 股资金流向实时快照；上游没有返回任何档位字段时视为无数据（返回 null）。 */
    public static StockModels.CapitalFlowSnapshot normalizeCapitalFlowSnapshot(JsonElement raw) {
        JsonElement d = Fields.data(raw);
        if (d == null || !d.isJsonObject()) return null;
        boolean any = false;
        for (String k : new String[]{"super_large", "large", "medium", "small"}) {
            JsonElement v = Fields.get(d, k);
            if (v != null && v.isJsonObject()) { any = true; break; }
        }
        if (!any) return null;
        long t = Fields.toMs(Fields.get(d, "timestamp"));
        StockModels.CapitalFlowSnapshot s = new StockModels.CapitalFlowSnapshot();
        s.time = t != 0 ? t : null;
        s.superLarge = flowLevel(Fields.get(d, "super_large"));
        s.large = flowLevel(Fields.get(d, "large"));
        s.medium = flowLevel(Fields.get(d, "medium"));
        s.small = flowLevel(Fields.get(d, "small"));
        return s;
    }
}
