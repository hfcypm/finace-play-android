package com.finaceplay.android.core.model;

import com.finaceplay.android.core.common.Fields;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** fund 域 mapper（1:1 移植自 fiance-play src/modules/fund/mapper.ts）。 
 *
 * Finance 产品领域模型层：Models 定义页面与业务层消费的数据结构，Mappers 负责把服务端 JSON 的字段差异、缺失值和兼容格式集中转换为稳定的应用内表示。调用方应优先使用归一化后的模型，不应在 Activity/View 中重复解析原始 JSON；这些类型是当前 Finance 产品契约，不自动构成通用 SDK API。
 */
public final class FundMappers {
    private FundMappers() {
    }

    public static FundModels.FundProfile normalizeFundProfile(JsonElement raw) {
        JsonElement d = Fields.firstObj(raw);
        FundModels.FundProfile p = new FundModels.FundProfile();
        List<String> mgrNames = new ArrayList<>();
        for (JsonElement m : Fields.rows(Fields.get(d, "manager_info"))) {
            FundModels.ManagerBrief b = new FundModels.ManagerBrief();
            b.managerId = Fields.asStr(Fields.get(m, "manager_id"));
            b.name = Fields.asStr(Fields.get(m, "manager_name"));
            b.tenureReturnPct = Fields.nullableNum(Fields.get(m, "tenure_return_pct"));
            b.tenureDays = Fields.nullableNum(Fields.get(m, "tenure_days"));
            p.managerList.add(b);
            if (!b.name.isEmpty()) mgrNames.add(b.name);
        }
        String mgmtRate = null;
        String custodyRate = null;
        for (JsonElement r : Fields.rows(Fields.get(d, "rate_info"))) {
            FundModels.RateItem ri = new FundModels.RateItem();
            ri.type = Fields.asStr(Fields.get(r, "rate_type"));
            String cond = Fields.pickStr(r, new String[]{"condition", "charge_mode"});
            ri.condition = cond;
            String std = Fields.asStr(Fields.get(r, "standard_rate"));
            ri.standard = std.isEmpty() ? "--" : std;
            JsonElement disc = Fields.get(r, "discounted_rate");
            ri.discounted = disc != null && !disc.isJsonNull() && !Fields.asStr(disc).isEmpty()
                ? Fields.asStr(disc) : "";
            p.rates.add(ri);
            if ("management".equals(ri.type)) mgmtRate = ri.standard;
            if ("custody".equals(ri.type)) custodyRate = ri.standard;
        }
        p.thscode = Fields.asStr(Fields.get(d, "thscode"));
        p.ticker = Fields.asStr(Fields.get(d, "ticker"));
        p.name = Fields.pickStr(d, new String[]{"fund_name", "name"});
        String ft = Fields.pickStr(d, new String[]{"fund_type", "fund_type_name"});
        p.fundType = !ft.isEmpty() ? ft : (p.thscode.endsWith(".OF") ? "开放式基金" : "场内基金");
        p.establishDate = Fields.fmtDateSafe(Fields.get(d, "estab_date"));
        String cust = Fields.pickStr(d, new String[]{"custodian", "trustee"});
        p.custodian = cust.isEmpty() ? "--" : cust;
        String mgr = Fields.pickStr(d, new String[]{"manager_name"});
        p.manager = !mgr.isEmpty() ? mgr : (!mgrNames.isEmpty() ? String.join("、", mgrNames) : "--");
        p.companyId = Fields.asStr(Fields.get(d, "company_id"));
        p.companyName = Fields.asStr(Fields.get(d, "mgmt_name"));
        p.benchmark = Fields.asStr(Fields.get(d, "main_index_name"));
        String risk = Fields.asStr(Fields.get(d, "risk_level"));
        p.riskLevel = risk.isEmpty() ? "--" : risk;
        p.dividend = "--";
        p.purchase = (mgmtRate != null || custodyRate != null)
            ? "管理费 " + (mgmtRate == null ? "--" : mgmtRate) + " · 托管费 " + (custodyRate == null ? "--" : custodyRate)
            : "--";
        p.fundScale = Fields.nullableNum(Fields.get(d, "fund_scale"));
        p.unitNav = Fields.nullableNum(Fields.get(d, "unit_nav"));
        for (JsonElement r : Fields.rows(Fields.get(d, "trade_rule"))) {
            p.tradeRules.add(new FundModels.TradeRule(
                Fields.asStr(Fields.get(r, "title")), Fields.asStr(Fields.get(r, "display_time"))));
        }
        p.raw = d;
        return p;
    }

    public static List<FundModels.NavPoint> normalizeFundNav(JsonElement raw) {
        List<FundModels.NavPoint> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            FundModels.NavPoint n = new FundModels.NavPoint();
            n.time = Fields.toMs(Fields.pick(o, new String[]{"nav_date", "date_ms", "date"}));
            JsonElement unit = Fields.pick(o, new String[]{"unit_nav", "nav"});
            n.unitNav = Fields.numOf(unit);
            JsonElement adj = Fields.pick(o, new String[]{"adj_nav", "adjusted_nav"});
            n.adjNav = adj == null ? n.unitNav : Fields.numOf(adj);
            n.changePct = Fields.r2(Fields.pick(o, new String[]{"chg_pct", "change_pct"}));
            if (n.time > 0) out.add(n);
        }
        out.sort(Comparator.comparingLong(n -> n.time));
        return out;
    }

    public static List<FundModels.NavPoint> normalizeNavSnapshot(JsonElement raw) {
        List<FundModels.NavPoint> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            FundModels.NavPoint n = new FundModels.NavPoint();
            n.thscode = Fields.asStr(Fields.get(o, "thscode"));
            n.time = Fields.toMs(Fields.get(o, "nav_date"));
            n.unitNav = Fields.numOf(Fields.get(o, "unit_nav"));
            JsonElement adj = Fields.get(o, "adj_nav");
            n.adjNav = adj == null ? n.unitNav : Fields.numOf(adj);
            n.changePct = Fields.r2(Fields.get(o, "chg_pct"));
            out.add(n);
        }
        return out;
    }

    private static final String[][] RANGE_DEFS = {
        {"week", "近1周"}, {"month", "近1月"}, {"tmonth", "近3月"}, {"hyear", "近6月"},
        {"year", "近1年"}, {"twoyear", "近2年"}, {"tyear", "近3年"}, {"fyear", "近5年"},
    };

    public static List<FundModels.ReturnRow> normalizeFundReturns(JsonElement raw) {
        JsonElement o = Fields.firstObj(raw);
        List<FundModels.ReturnRow> out = new ArrayList<>();
        for (String[] def : RANGE_DEFS) {
            FundModels.ReturnRow r = new FundModels.ReturnRow();
            r.range = def[0];
            r.label = def[1];
            r.value = Fields.r2(Fields.get(o, "return_" + def[0]));
            r.rank = Fields.nullableNum(Fields.get(o, "rank_" + def[0]));
            r.total = Fields.nullableNum(Fields.get(o, "rank_total_" + def[0]));
            out.add(r);
        }
        return out;
    }

    /** 最大回撤：drawdowns 返回正数幅度，视图统一转为负值百分比 */
    public static List<FundModels.ReturnRow> normalizeDrawdowns(JsonElement raw) {
        JsonElement o = Fields.firstObj(raw);
        List<FundModels.ReturnRow> out = new ArrayList<>();
        for (String[] def : RANGE_DEFS) {
            FundModels.ReturnRow r = new FundModels.ReturnRow();
            r.range = def[0];
            r.label = def[1];
            r.value = -Math.abs(Fields.r2(Fields.get(o, def[0])));
            out.add(r);
        }
        return out;
    }

    /** 资产配置：最新一期股/债/存款/其他；行业配置：industry_name + ratio_pct */
    public static List<FundModels.AllocItem> normalizeAlloc(JsonElement raw) {
        List<JsonElement> items = Fields.rows(Fields.data(raw));
        List<FundModels.AllocItem> out = new ArrayList<>();
        if (items.isEmpty()) return out;
        JsonElement first = items.get(0);
        if (first != null && first.isJsonObject() && first.getAsJsonObject().has("industry_name")) {
            Set<String> periods = new TreeSet<>();
            for (JsonElement x : items) periods.add(Fields.asStr(Fields.get(x, "report_period")));
            String latest = periods.stream().sorted(Comparator.reverseOrder()).findFirst().orElse("");
            // TreeSet natural order sorting above mirrors .sort().reverse()[0]
            List<FundModels.AllocItem> filtered = new ArrayList<>();
            for (JsonElement x : items) {
                if (Fields.asStr(Fields.get(x, "report_period")).equals(latest)) {
                    filtered.add(new FundModels.AllocItem(
                        Fields.asStr(Fields.get(x, "industry_name")), Fields.r2(Fields.get(x, "ratio_pct")), null));
                }
            }
            filtered.sort(Comparator.comparingDouble((FundModels.AllocItem a) -> a.value).reversed());
            return filtered.size() > 12 ? filtered.subList(0, 12) : filtered;
        }
        List<JsonElement> sorted = new ArrayList<>(items);
        sorted.sort(Comparator.comparingDouble(a -> Fields.numOf(Fields.get(a, "report_date_ms"))));
        JsonElement o = sorted.isEmpty() ? new JsonObject() : sorted.get(sorted.size() - 1);
        FundModels.AllocItem[] all = {
            new FundModels.AllocItem("股票", Fields.r2(Fields.get(o, "stock_ratio_pct")), null),
            new FundModels.AllocItem("债券", Fields.r2(Fields.get(o, "bond_ratio_pct")), null),
            new FundModels.AllocItem("现金存款", Fields.r2(Fields.get(o, "deposit_ratio_pct")), null),
            new FundModels.AllocItem("其他", Fields.r2(Fields.get(o, "other_ratio_pct")), null),
        };
        for (FundModels.AllocItem a : all) {
            if (a.value > 0 || "股票".equals(a.name)) out.add(a);
        }
        return out;
    }

    public static List<FundModels.AllocHistoryPoint> normalizeAllocHistory(JsonElement raw) {
        List<FundModels.AllocHistoryPoint> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            FundModels.AllocHistoryPoint p = new FundModels.AllocHistoryPoint();
            p.time = (long) Fields.numOf(Fields.get(o, "report_date_ms"));
            p.stock = Fields.r2(Fields.get(o, "stock_ratio_pct"));
            p.bond = Fields.r2(Fields.get(o, "bond_ratio_pct"));
            p.deposit = Fields.r2(Fields.get(o, "deposit_ratio_pct"));
            if (p.time > 0) out.add(p);
        }
        out.sort(Comparator.comparingLong(p -> p.time));
        return out;
    }

    public static List<FundModels.HoldingRow> normalizeHoldings(JsonElement raw) {
        List<FundModels.HoldingRow> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            FundModels.HoldingRow r = new FundModels.HoldingRow();
            r.thscode = Fields.pickStr(o, new String[]{"thscode"});
            r.ticker = Fields.pickStr(o, new String[]{"ticker"});
            r.name = Fields.pickStr(o, new String[]{"stock_name", "name"});
            r.changePct = Fields.r2(Fields.pick(o, new String[]{"period_increase_rate_pct", "change_pct"}));
            r.weight = Fields.r2(Fields.pick(o, new String[]{"hold_ratio", "security_market_value_rate_pct"}));
            r.shares = Fields.numOf(Fields.pick(o, new String[]{"position_count", "shares"}));
            r.marketValue = Fields.numOf(Fields.pick(o, new String[]{"position_capital", "market_value"}));
            r.reportDate = Fields.fmtDateSafe(Fields.pick(o, new String[]{"end_date_ms", "report_date_ms"}));
            r.raw = o;
            out.add(r);
        }
        return out;
    }

    /** 历史持仓（stock-history / bond-history） */
    public static List<FundModels.HoldingRow> normalizeStockHistory(JsonElement raw) {
        List<FundModels.HoldingRow> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            FundModels.HoldingRow r = new FundModels.HoldingRow();
            r.thscode = Fields.asStr(Fields.get(o, "thscode"));
            r.ticker = Fields.asStr(Fields.get(o, "ticker"));
            String nm = Fields.pickStr(o, new String[]{"name", "stock_name"});
            r.name = nm.isEmpty() ? r.ticker : nm;
            r.changePct = Fields.r2(Fields.get(o, "period_increase_pct"));
            r.weight = Fields.r2(Fields.get(o, "hold_ratio"));
            r.shares = 0;
            r.marketValue = Fields.numOf(Fields.get(o, "market_value"));
            r.reportDate = Fields.fmtDateSafe(Fields.get(o, "end_date_ms"));
            r.raw = o;
            out.add(r);
        }
        return out;
    }

    public static List<FundModels.ManagerInfo> normalizeManagers(JsonElement raw) {
        JsonElement d = Fields.firstObj(raw);
        List<FundModels.ManagerInfo> out = new ArrayList<>();
        if (d == null || !d.isJsonObject() || d.getAsJsonObject().size() == 0) return out;
        List<JsonElement> briefList = Fields.rows(Fields.get(d, "manager_info"));
        Double tenureDaysN = Fields.nullableNum(Fields.get(d, "tenure_days"));
        double tenureDays = tenureDaysN != null ? tenureDaysN
            : (!briefList.isEmpty() ? Fields.numOf(Fields.get(briefList.get(0), "tenure_days")) : 0);
        JsonElement briefRet = briefList.isEmpty() ? null : Fields.get(briefList.get(0), "tenure_return_pct");
        double v = Fields.numOf(Fields.pick(d, new String[]{"maximum_return_pct", "best_return"},
            briefRet), 0);
        FundModels.ManagerInfo m = new FundModels.ManagerInfo();
        m.managerId = Fields.asStr(Fields.get(d, "manager_id"));
        m.name = Fields.asStr(Fields.get(d, "manager_name"));
        m.tenure = tenureDays != 0 ? (long) tenureDays + " 天" : "";
        m.tenureDays = tenureDays;
        m.bestReturn = Math.abs(v) <= 2 ? Math.round(v * 10000.0) / 100.0 : Math.round(v * 100.0) / 100.0;
        Double aum = Fields.nullableNum(Fields.pick(d, new String[]{"total_fund_scale", "total_aum"}));
        m.totalAum = aum != null ? aum : 0;
        m.fundCount = Fields.numOf(Fields.pick(d, new String[]{"fund_count", "fund_num"}));
        m.company = Fields.asStr(Fields.get(d, "company_name"));
        m.style = Fields.asStr(Fields.get(d, "degree"));
        m.degree = Fields.asStr(Fields.get(d, "degree"));
        JsonElement arp = Fields.get(d, "annual_return_pct");
        m.annualReturnPct = arp != null && !arp.isJsonNull() ? Math.round(Fields.numOf(arp) * 10000.0) / 100.0 : null;
        JsonElement mrp = Fields.get(d, "maximum_return_pct");
        m.maxReturnPct = mrp != null && !mrp.isJsonNull() ? Math.round(Fields.numOf(mrp) * 10000.0) / 100.0 : null;
        m.resume = Fields.asStr(Fields.get(d, "resume"));
        m.photoUrl = Fields.asStr(Fields.get(d, "photo_url"));
        m.raw = d;
        out.add(m);
        return out;
    }

    public static List<FundModels.HolderRow> normalizeHolders(JsonElement raw) {
        List<FundModels.HolderRow> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            FundModels.HolderRow r = new FundModels.HolderRow();
            r.holderName = Fields.pickStr(o, new String[]{"holder_name", "name"});
            r.holderType = Fields.pickStr(o, new String[]{"holder_type", "type"});
            r.shares = Fields.numOf(Fields.pick(o, new String[]{"hold_share", "hold_shares", "shares"}));
            r.weight = Fields.r2(Fields.pick(o, new String[]{"hold_rate_pct", "hold_ratio", "weight"}));
            r.reportDate = Fields.fmtDateSafe(Fields.pick(o, new String[]{"report_date_ms", "end_date_ms"}));
            r.raw = o;
            out.add(r);
        }
        return out;
    }

    public static List<FundModels.HolderStructure> normalizeHolderStructure(JsonElement raw) {
        List<FundModels.HolderStructure> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            FundModels.HolderStructure s = new FundModels.HolderStructure();
            s.date = Fields.fmtDateSafe(Fields.get(o, "report_date_ms"));
            s.instPct = Fields.r2(Fields.get(o, "ins_position"));
            s.retailPct = Fields.r2(Fields.get(o, "psnl_rate"));
            s.holderCount = Fields.numOf(Fields.get(o, "holder_amount"));
            s.avgShare = Fields.numOf(Fields.get(o, "avg_holder_share"));
            out.add(s);
        }
        out.sort(Comparator.comparing(s -> s.date));
        return out;
    }

    public static List<FundModels.DivRow> normalizeDividends(JsonElement raw) {
        List<FundModels.DivRow> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            JsonElement per10El = Fields.pick(o, new String[]{"per_ten_cash_before_tax", "per_ten_cash_after_tax"});
            double per10 = Fields.numOf(per10El);
            FundModels.DivRow r = new FundModels.DivRow();
            r.date = Fields.fmtDateSafe(Fields.pick(o, new String[]{"ex_dividend_date_ms", "registration_date_ms"}));
            String prog = Fields.asStr(Fields.get(o, "progress"));
            r.type = !prog.isEmpty() ? prog : "现金分红";
            r.value = Math.round(per10 * 1000.0) / 1000.0;
            r.registrationDate = Fields.fmtDateSafe(Fields.get(o, "registration_date_ms"));
            r.status = "每 10 份派现 " + per10 + " 元";
            r.raw = o;
            out.add(r);
        }
        out.sort(Comparator.comparing((FundModels.DivRow r) -> r.date).reversed());
        return out;
    }

    public static List<MetaModels.OfferingRow> normalizeOfferings(JsonElement raw) {
        List<MetaModels.OfferingRow> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            MetaModels.OfferingRow r = new MetaModels.OfferingRow();
            r.thscode = Fields.asStr(Fields.get(o, "thscode"));
            String tk = Fields.asStr(Fields.get(o, "ticker"));
            r.ticker = tk.isEmpty() ? r.thscode.split("\\.")[0] : tk;
            String nm = Fields.pickStr(o, new String[]{"fund_name", "name"});
            r.name = !nm.isEmpty() ? nm : r.thscode;
            r.fundType = Fields.asStr(Fields.get(o, "fundType"));
            r.startDate = Fields.fmtDateSafe(
                Fields.pick(o, new String[]{"subscription_start_ms", "subscription_start", "start_date"}));
            r.endDate = Fields.fmtDateSafe(
                Fields.pick(o, new String[]{"subscription_end_ms", "subscription_end", "end_date"}));
            r.raw = o;
            out.add(r);
        }
        return out;
    }

    /** 基金公司详情 */
    public static FundModels.CompanyInfo normalizeCompany(JsonElement raw) {
        JsonElement d = Fields.firstObj(raw);
        FundModels.CompanyInfo c = new FundModels.CompanyInfo();
        c.companyId = Fields.asStr(Fields.get(d, "company_id"));
        c.name = Fields.asStr(Fields.get(d, "company_name"));
        String sn = Fields.pickStr(d, new String[]{"short_name", "company_name"});
        c.shortName = sn;
        c.establishDate = Fields.fmtDateSafe(Fields.get(d, "established_date_ms"));
        c.totalFunds = Fields.numOf(Fields.get(d, "fund_count"));
        c.totalAum = Fields.numOf(Fields.get(d, "scale"));
        c.rank = 0;
        c.raw = d;
        return c;
    }

    public static List<FundModels.FinTablePeriod> normalizeFundFinTables(JsonElement raw, String kind) {
        Map<String, String> map = new LinkedHashMap<>();
        if ("income".equals(kind)) {
            map.put("income", "营业收入"); map.put("total_income", "总收入"); map.put("net_profit", "净利润");
            map.put("total_profit", "利润总额"); map.put("total_fee", "费用合计"); map.put("manager_reward", "管理人报酬");
            map.put("custodian_fee", "托管费"); map.put("stock_investment_income", "股票投资收入");
            map.put("bond_investment_income", "债券投资收入"); map.put("dividend_income", "股息收入");
            map.put("interest_income", "利息收入");
        } else if ("balance".equals(kind)) {
            map.put("total_assets", "资产总计"); map.put("owner_total_equity", "净资产(所有者权益)");
            map.put("total_liability", "负债总计"); map.put("stock_investment", "股票投资市值");
            map.put("bond_investment", "债券投资市值"); map.put("fund_investment", "基金投资市值");
            map.put("bank_deposit", "银行存款"); map.put("undistributed_profit", "未分配利润");
        } else {
            map.put("unit_nav", "单位净值"); map.put("share_nav", "份额净值"); map.put("asset_nav", "资产净值");
            map.put("nav_rate", "净值增长率"); map.put("sum_nav_rate", "累计净值增长率");
            map.put("current_profit", "本期利润"); map.put("distribution_profit", "可供分配利润");
            map.put("average_nav_profit_margin", "净值利润率");
        }
        List<JsonElement> list = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            if (o != null && o.isJsonObject()) list.add(o);
        }
        list.sort(Comparator.comparingDouble(a -> Fields.numOf(Fields.get(a, "end_date_ms"))));
        if (list.size() > 8) list = list.subList(list.size() - 8, list.size());
        List<FundModels.FinTablePeriod> out = new ArrayList<>();
        for (JsonElement o : list) {
            FundModels.FinTablePeriod p = new FundModels.FinTablePeriod();
            p.endDate = Fields.fmtDateSafe(Fields.get(o, "end_date_ms"));
            p.report = p.endDate;
            for (Map.Entry<String, String> e : map.entrySet()) {
                JsonElement v = Fields.get(o, e.getKey());
                if (v != null && !v.isJsonNull() && Double.isFinite(Fields.numOf(v, Double.NaN))) {
                    p.items.add(new StockModels.Item(e.getValue(), Fields.nullableNum(v)));
                }
            }
            out.add(p);
        }
        return out;
    }

    public static List<FundModels.DiagYearScore> normalizeFundDiagnostics(JsonElement raw) {
        JsonElement d = Fields.firstObj(raw);
        Map<String, String> resLabel = Map.of("hYear", "近半年", "oYear", "近一年", "tYear", "近三年");
        String[][] labels = {
            {"integrate_score", "综合评分"}, {"performance_capability_score", "业绩能力"},
            {"anti_risk_score", "抗风险能力"}, {"fundamentals_score", "基本面"},
            {"company_score", "基金公司"}, {"manager_score", "基金经理"},
        };
        List<JsonElement> res = Fields.rows(Fields.get(d, "resilience"));
        List<FundModels.DiagYearScore> out = new ArrayList<>();
        for (JsonElement y : Fields.rows(Fields.get(d, "dimensions"))) {
            FundModels.DiagYearScore s = new FundModels.DiagYearScore();
            s.year = Fields.asStr(Fields.get(y, "year")).isEmpty() ? "1" : Fields.asStr(Fields.get(y, "year"));
            for (String[] lb : labels) {
                s.scores.add(new FundModels.DiagScore(lb[1], Fields.r2(Fields.get(y, lb[0]))));
            }
            for (JsonElement r : res) {
                String tt = Fields.asStr(Fields.get(r, "time_type"));
                s.resilience.add(new FundModels.Resilience(
                    resLabel.getOrDefault(tt, tt),
                    Fields.r2(Fields.get(r, "max_down")),
                    Math.round(Fields.numOf(Fields.get(r, "sharpe")) * 100.0) / 100.0));
            }
            out.add(s);
        }
        return out;
    }

    public static FundModels.BacktestData normalizeBacktest(JsonElement raw) {
        JsonElement d = Fields.data(raw);
        FundModels.BacktestData b = new FundModels.BacktestData();
        if (d == null || !d.isJsonObject()) return b;
        JsonObject obj = d.getAsJsonObject();
        JsonElement mEl = Fields.get(d, "metrics");
        JsonObject m = mEl != null && mEl.isJsonObject() ? mEl.getAsJsonObject() : new JsonObject();
        b.startDate = Fields.asStr(Fields.get(d, "start_date"));
        b.endDate = Fields.asStr(Fields.get(d, "end_date"));
        JsonElement sr = Fields.get(m, "strategy_return");
        b.strategyReturn = sr != null && !sr.isJsonNull() ? Fields.r2(Fields.numOf(sr) * 100) : null;
        JsonElement fr = Fields.get(m, "fund_return");
        b.fundReturn = fr != null && !fr.isJsonNull() ? Fields.r2(Fields.numOf(fr) * 100) : null;
        JsonElement er = Fields.get(m, "excess_return");
        b.excessReturn = er != null && !er.isJsonNull() ? Fields.r2(Fields.numOf(er) * 100) : null;
        JsonElement wr = Fields.get(m, "win_rate");
        b.winRate = wr != null && !wr.isJsonNull()
            ? Fields.r2(Fields.numOf(wr) * (Fields.numOf(wr) <= 1 ? 100 : 1)) : null;
        JsonElement md = Fields.get(m, "max_drawdown");
        b.maxDrawdown = md != null && !md.isJsonNull() ? Fields.r2(Fields.numOf(md) * 100) : null;
        b.tradeCount = Fields.numOf(Fields.get(d, "trade_count"));
        List<MarketModels.SeriesPoint> curve = new ArrayList<>();
        for (JsonElement pt : Fields.rows(Fields.get(d, "curve_points"))) {
            if (pt == null || !pt.isJsonObject()) continue;
            Map.Entry<String, JsonElement> first = pt.getAsJsonObject().entrySet().stream().findFirst().orElse(null);
            if (first == null) continue;
            long t = Fields.toMs(parseGsonString(first.getKey()));
            if (t != 0) curve.add(new MarketModels.SeriesPoint(t, Math.round(Fields.numOf(first.getValue()) * 100.0) / 100.0));
        }
        curve.sort(Comparator.comparingLong(p -> p.time));
        b.curve = curve;
        List<JsonElement> trades = Fields.rows(Fields.get(d, "trades"));
        for (int i = 0; i < Math.min(50, trades.size()); i++) {
            JsonElement t = trades.get(i);
            FundModels.BacktestTrade bt = new FundModels.BacktestTrade();
            bt.date = Fields.asStr(Fields.get(t, "trade_date"));
            bt.type = Fields.asStr(Fields.get(t, "type"));
            bt.price = Fields.numOf(Fields.get(t, "price"));
            bt.amount = Fields.numOf(Fields.get(t, "amount"));
            bt.shares = Fields.numOf(Fields.get(t, "shares"));
            bt.profit = Fields.nullableNum(Fields.get(t, "profit"));
            b.trades.add(bt);
        }
        return b;
    }

    private static com.google.gson.JsonPrimitive parseGsonString(String s) {
        return new com.google.gson.JsonPrimitive(s);
    }

    /** 基金净值波动：仅保留上游给出 rsi 的基金，原值 0~1 不做换算 */
    public static List<FundModels.FundVolatilityRow> normalizeNavVolatility(JsonElement raw) {
        List<FundModels.FundVolatilityRow> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            FundModels.FundVolatilityRow r = new FundModels.FundVolatilityRow();
            r.thscode = Fields.asStr(Fields.get(o, "thscode"));
            r.rsi = Fields.nullableNum(Fields.get(o, "rsi"));
            if (!r.thscode.isEmpty() && r.rsi != null) out.add(r);
        }
        return out;
    }

    /** 股票/债券持仓报告日期：按报告期结束日倒序，缺失结束日期的记录不展示 */
    public static List<FundModels.FundReportDateOption> normalizeReportDates(JsonElement raw) {
        List<FundModels.FundReportDateOption> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            double endMs = Fields.numOf(Fields.get(o, "end_date_ms"));
            String endDate = endMs != 0 ? Fields.fmtDateSafe((long) endMs) : "--";
            FundModels.FundReportDateOption opt = new FundModels.FundReportDateOption();
            opt.label = endDate + " 报告期";
            opt.startMs = Fields.numOf(Fields.get(o, "start_date_ms"));
            opt.endMs = endMs;
            opt.endDate = "--".equals(endDate) ? "" : endDate;
            if (!opt.endDate.isEmpty()) out.add(opt);
        }
        out.sort(Comparator.comparingDouble((FundModels.FundReportDateOption o) -> o.endMs).reversed());
        return out;
    }

    /** 场内基金批量历史日线：按代码分组并复用 K 线校验，空组不展示 */
    public static List<FundModels.FundKlineGroup> normalizeFundKlineGroups(JsonElement raw) {
        List<FundModels.FundKlineGroup> out = new ArrayList<>();
        for (JsonElement g : Fields.rows(Fields.data(raw))) {
            FundModels.FundKlineGroup grp = new FundModels.FundKlineGroup();
            grp.thscode = g != null ? Fields.asStr(Fields.get(g, "thscode")) : "";
            JsonObject wrap = new JsonObject();
            JsonObject inner = new JsonObject();
            JsonElement item = g != null ? Fields.get(g, "item") : null;
            inner.add("item", item == null ? new com.google.gson.JsonArray() : item);
            wrap.add("data", inner);
            grp.candles = MarketMappers.normalizeKline(wrap);
            if (!grp.thscode.isEmpty() && !grp.candles.isEmpty()) out.add(grp);
        }
        return out;
    }
}
