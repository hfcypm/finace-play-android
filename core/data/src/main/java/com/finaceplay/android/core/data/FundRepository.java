package com.finaceplay.android.core.data;

import com.finaceplay.android.core.common.Endpoints;

import com.finaceplay.android.core.common.Fields;
import com.finaceplay.android.core.common.LiveState;
import com.finaceplay.android.core.model.DomainQuotes;
import com.finaceplay.android.core.model.FundMappers;
import com.finaceplay.android.core.model.FundModels;
import com.finaceplay.android.core.model.MarketMappers;
import com.finaceplay.android.core.model.MarketModels;
import com.finaceplay.android.core.model.MetaModels;
import com.finaceplay.android.core.model.NewsMappers;
import com.finaceplay.android.core.model.NewsModels;
import com.finaceplay.android.core.network.FinanceApiClient;
import com.google.gson.JsonElement;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** fund 域仓库（对应 modules/fund/queries.ts）。 
 *
 * Finance 产品数据层：负责本域查询参数、Finance endpoint、响应映射与 LiveState/LiveStore 的协调。该类型可依赖 Finance 产品模型和缓存策略，但不是可脱离 Finance API 的通用 Framework API；跨项目复用时应由宿主实现自己的业务 Repository。
 */
public class FundRepository extends BaseRepository {

    // 长寿命批量池（替代每次 profilesBatch 新建并 shutdownNow 的临时池）。
    private final ExecutorService batchPool = Executors.newFixedThreadPool(4, r -> {
        Thread t = new Thread(r, "fund-batch");
        t.setDaemon(true);
        return t;
    });

    public FundRepository(FinanceApiClient client, LiveStore store, StockBoardClient board) {
        super(client, store, board);
    }

    public static class ManagerExperience {
        public List<String> awards = new ArrayList<>();
        public List<String> heavyLines = new ArrayList<>();
        public List<String> historyLines = new ArrayList<>();
    }

    public static class ManagerStyle {
        public String repFund = "";
        public String repFundCode = "";
        public String idea = "";
        public double scale;
        public List<String> industryLines = new ArrayList<>();
    }

    public static class QuotaResult {
        public List<FundModels.QuotaFund> funds = new ArrayList<>();
        public List<String> groups = new ArrayList<>();
    }

    public void profile(String code, LiveState.Callback<FundModels.FundProfile> cb, boolean force) {
        FundModels.FundProfile empty = new FundModels.FundProfile();
        query(Endpoints.API_FUND_PROFILE_DETAIL, params("thscode", code), empty,
            FundMappers::normalizeFundProfile, cb, force);
    }

    /** 批量拉取多只基金资料（基金卡片列表用，4 路并发） */
    public void profilesBatch(List<String> codes,
                              LiveState.Callback<Map<String, FundModels.FundProfile>> cb, boolean force) {
        if (codes == null || codes.isEmpty()) { cb.onResult(LiveState.idle(Map.of())); return; }
        String key = "fund-profiles:" + String.join(",", codes);
        combined(key, Map.of(), 3600_000, () -> {
            Map<String, FundModels.FundProfile> out = new LinkedHashMap<>();
            ExecutorService pool = batchPool;
            try {
                List<CompletableFuture<Void>> tasks = new ArrayList<>();
                for (String c : codes) {
                    tasks.add(CompletableFuture.runAsync(() -> {
                        try {
                            JsonElement raw = client.getCheckedResult(Endpoints.API_FUND_PROFILE_DETAIL, params("thscode", c)).raw;
                            FundModels.FundProfile p = FundMappers.normalizeFundProfile(raw);
                            synchronized (out) { out.put(c, p); }
                        } catch (Exception e) {
                            throw new RuntimeException(e);
                        }
                    }, pool));
                }
                for (CompletableFuture<Void> t : tasks) t.join();
            } catch (Exception e) {
                Throwable cause = e;
                while (cause.getCause() != null && cause.getCause() != cause) cause = cause.getCause();
                if (cause instanceof com.finaceplay.android.core.common.ApiError ae) {
                    throw ae;
                }
                throw new com.finaceplay.android.core.common.ApiError(
                    com.finaceplay.android.core.common.ApiError.Kind.NETWORK, "行情服务暂不可用");
            } finally {
                // batchPool 为实例长寿命池，不随单次调用关闭。
            }
            return out;
        }, force, cb);
    }

    public void nav(String code, String range, LiveState.Callback<List<FundModels.NavPoint>> cb, boolean force) {
        query(Endpoints.API_FUND_PERFORMANCE_NAV,
            params("thscode", code, "range", range, "nav_type", "unit,adj"), List.of(),
            FundMappers::normalizeFundNav, cb, force);
    }

    public void navSnapshot(List<String> codes, LiveState.Callback<List<FundModels.NavPoint>> cb, boolean force) {
        if (codes == null || codes.isEmpty()) { cb.onResult(LiveState.idle(List.of())); return; }
        query(Endpoints.API_FUND_PERFORMANCE_NAV_SNAPSHOT, params("thscodes", String.join(",", codes)), List.of(),
            FundMappers::normalizeNavSnapshot, cb, force);
    }

    public void returns(String code, LiveState.Callback<List<FundModels.ReturnRow>> cb, boolean force) {
        query(Endpoints.API_FUND_PERFORMANCE_RETURNS, params("thscode", code), List.of(),
            FundMappers::normalizeFundReturns, cb, force);
    }

    public void drawdowns(String code, LiveState.Callback<List<FundModels.ReturnRow>> cb, boolean force) {
        query(Endpoints.API_FUND_PERFORMANCE_DRAWDOWNS, params("thscode", code), List.of(),
            FundMappers::normalizeDrawdowns, cb, force);
    }

    public void navVolatility(List<String> codes, LiveState.Callback<List<FundModels.FundVolatilityRow>> cb, boolean force) {
        if (codes == null || codes.isEmpty()) { cb.onResult(LiveState.idle(List.of())); return; }
        query(Endpoints.API_FUND_PERFORMANCE_NAV_VOLATILITY, params("thscodes", String.join(",", codes)), List.of(),
            FundMappers::normalizeNavVolatility, cb, force);
    }

    /** 历史指标原始行（indicators-historical 的 data.item 透传，供详情页 RSI 等派生使用） */
    public void indicatorsHistorical(String code, LiveState.Callback<List<JsonElement>> cb, boolean force) {
        query(Endpoints.API_FUND_PERFORMANCE_INDICATORS_HISTORICAL, params("thscode", code), List.of(),
            raw -> {
                JsonElement item = Fields.get(Fields.data(raw), "item");
                return new ArrayList<>(Fields.rows(item != null ? item : Fields.data(raw)));
            }, cb, force, 365);
    }

    public void holdings(String code, LiveState.Callback<List<FundModels.HoldingRow>> cb, boolean force) {
        query(Endpoints.API_FUND_PORTFOLIO_HOLDINGS, params("thscode", code), List.of(),
            FundMappers::normalizeHoldings, cb, force);
    }

    public void stockReportDates(String code,
                                 LiveState.Callback<List<FundModels.FundReportDateOption>> cb, boolean force) {
        query(Endpoints.API_FUND_PORTFOLIO_STOCK_REPORT_DATES,
            params("thscode", code, "report_type", "quarter"), List.of(),
            FundMappers::normalizeReportDates, cb, false);
    }

    /** 债券持仓报告日期与股票持仓报告期独立，不能混用 */
    public void bondReportDates(String code,
                                LiveState.Callback<List<FundModels.FundReportDateOption>> cb, boolean force) {
        query(Endpoints.API_FUND_PORTFOLIO_BOND_REPORT_DATES,
            params("thscode", code, "report_type", "quarter"), List.of(),
            FundMappers::normalizeReportDates, cb, false);
    }

    public void stockHistory(String code, String endDate,
                             LiveState.Callback<List<FundModels.HoldingRow>> cb, boolean force) {
        query(Endpoints.API_FUND_PORTFOLIO_STOCK_HISTORY,
            params("thscode", code, "report_type", "quarter", "end_date", endDate), List.of(),
            FundMappers::normalizeStockHistory, cb, false);
    }

    public void bondHistory(String code, String endDate,
                            LiveState.Callback<List<FundModels.HoldingRow>> cb, boolean force) {
        query(Endpoints.API_FUND_PORTFOLIO_BOND_HISTORY,
            params("thscode", code, "report_type", "quarter", "end_date", endDate), List.of(),
            FundMappers::normalizeStockHistory, cb, false);
    }

    public void alloc(String code, LiveState.Callback<List<FundModels.AllocItem>> cb, boolean force) {
        query(Endpoints.API_FUND_PORTFOLIO_ASSET_ALLOCATION, params("thscode", code), List.of(),
            FundMappers::normalizeAlloc, cb, force);
    }

    public void allocHistory(String code, LiveState.Callback<List<FundModels.AllocHistoryPoint>> cb, boolean force) {
        query(Endpoints.API_FUND_PORTFOLIO_ASSET_ALLOCATION, params("thscode", code), List.of(),
            FundMappers::normalizeAllocHistory, cb, false);
    }

    public void industry(String code, LiveState.Callback<List<FundModels.AllocItem>> cb, boolean force) {
        query(Endpoints.API_FUND_PORTFOLIO_INDUSTRY_ALLOCATION, params("thscode", code), List.of(),
            FundMappers::normalizeAlloc, cb, force);
    }

    public void managerDetail(String managerId, LiveState.Callback<List<FundModels.ManagerInfo>> cb, boolean force) {
        query(Endpoints.API_FUND_MANAGERS_DETAIL, params("manager_id", managerId), List.of(),
            FundMappers::normalizeManagers, cb, force);
    }

    public void managerExperience(String managerId, LiveState.Callback<ManagerExperience> cb, boolean force) {
        query(Endpoints.API_FUND_MANAGERS_EXPERIENCE, params("manager_id", managerId), new ManagerExperience(), raw -> {
            ManagerExperience out = new ManagerExperience();
            List<JsonElement> arr = Fields.rows(Fields.get(Fields.data(raw), "item"));
            JsonElement o = arr.isEmpty() ? new com.google.gson.JsonObject() : arr.get(0);
            if (o == null || !o.isJsonObject()) return out;
            JsonElement awards = Fields.get(o, "awards");
            if (awards != null && awards.isJsonArray()) {
                for (JsonElement x : awards.getAsJsonArray()) {
                    out.awards.add(x.isJsonPrimitive() && x.getAsJsonPrimitive().isString() ? x.getAsString() : x.toString());
                }
            }
            JsonElement ha = Fields.get(o, "heavy_assets");
            Map<String, String> kindMap = Map.of("stock", "股票", "bond", "债券", "fund", "基金", "noble_metal", "贵金属");
            if (ha != null && ha.isJsonObject()) {
                for (Map.Entry<String, JsonElement> e : ha.getAsJsonObject().entrySet()) {
                    if (!e.getValue().isJsonArray()) continue;
                    int n = 0;
                    for (JsonElement it : e.getValue().getAsJsonArray()) {
                        if (n++ >= 5) break;
                        String nm = Fields.pickStr(it, new String[]{"trade_name", "name", "trade_code"});
                        double scale = Fields.numOf(Fields.pick(it, new String[]{"scale", "rate"}));
                        out.heavyLines.add(kindMap.getOrDefault(e.getKey(), e.getKey()) + " · " + nm
                            + (scale != 0 ? " · " + scale + "%" : ""));
                    }
                }
            } else if (ha != null && ha.isJsonArray()) {
                for (JsonElement it : ha.getAsJsonArray()) {
                    out.heavyLines.add(it.isJsonPrimitive() && it.getAsJsonPrimitive().isString()
                        ? it.getAsString()
                        : "资产 · " + Fields.pickStr(it, new String[]{"trade_name", "name"}));
                }
            }
            JsonElement ih = Fields.get(o, "investment_history");
            List<String> hist = new ArrayList<>();
            if (ih != null && ih.isJsonObject()) {
                for (Map.Entry<String, JsonElement> e : ih.getAsJsonObject().entrySet()) {
                    JsonElement it = e.getValue();
                    JsonElement syInfo = Fields.get(it, "sy_info");
                    JsonElement sy = syInfo != null ? Fields.get(syInfo, "sy") : null;
                    String profit = sy != null && !sy.isJsonNull() ? Fields.asStr(sy) + "%"
                        : (Fields.get(it, "sh_rate") != null && !Fields.get(it, "sh_rate").isJsonNull()
                            ? Fields.asStr(Fields.get(it, "sh_rate")) + "%" : "--");
                    hist.add(Fields.asStr(Fields.get(it, "name")) + "（" + Fields.asStr(Fields.get(it, "code")) + "） "
                        + Fields.asStr(Fields.get(it, "start")) + " ~ " + Fields.asStr(Fields.get(it, "end")) + " · " + profit);
                }
            } else if (ih != null && ih.isJsonArray()) {
                for (JsonElement it : ih.getAsJsonArray()) {
                    String nm = Fields.pickStr(it, new String[]{"name", "fund_name"});
                    hist.add(nm + " · " + Fields.asStr(Fields.get(it, "start")) + " ~ " + Fields.asStr(Fields.get(it, "end")));
                }
            }
            out.historyLines = hist.size() > 30 ? hist.subList(0, 30) : hist;
            return out;
        }, cb, force);
    }

    public void managerStyle(String managerId, LiveState.Callback<ManagerStyle> cb, boolean force) {
        query(Endpoints.API_FUND_MANAGERS_INVESTMENT_STYLE, params("manager_id", managerId), new ManagerStyle(), raw -> {
            ManagerStyle out = new ManagerStyle();
            List<JsonElement> arr = Fields.rows(Fields.get(Fields.data(raw), "item"));
            JsonElement o = arr.isEmpty() ? new com.google.gson.JsonObject() : arr.get(0);
            if (o == null || !o.isJsonObject()) return out;
            out.repFund = Fields.asStr(Fields.get(o, "representative_fund_name"));
            out.repFundCode = Fields.asStr(Fields.get(o, "representative_fund_thscode"));
            out.idea = Fields.asStr(Fields.get(o, "investment_idea"));
            out.scale = Fields.numOf(Fields.get(o, "total_fund_scale"));
            for (JsonElement x : Fields.rows(Fields.get(o, "industry_preferences"))) {
                String tag = Fields.asStr(Fields.get(x, "report_tag"));
                JsonElement scale = Fields.get(x, "total_fund_scale");
                out.industryLines.add(tag + " 年行业配置规模"
                    + (scale != null && !scale.isJsonNull() ? " · " + Fields.asStr(scale) : ""));
            }
            return out;
        }, cb, force);
    }

    public void managerPerformance(String managerId,
                                   LiveState.Callback<List<MarketModels.SeriesPoint>> cb, boolean force) {
        query(Endpoints.API_FUND_MANAGERS_PERFORMANCE, params("manager_id", managerId, "range", "year"), List.of(), raw -> {
            List<MarketModels.SeriesPoint> out = new ArrayList<>();
            JsonElement item = Fields.get(Fields.data(raw), "item");
            for (JsonElement o : Fields.rows(item)) {
                long t = (long) Fields.numOf(Fields.get(o, "date_ms"));
                double v = Fields.r2(Fields.get(o, "manager_return_pct"));
                if (t > 0) out.add(new MarketModels.SeriesPoint(t, v));
            }
            out.sort(java.util.Comparator.comparingLong(p -> p.time));
            return out;
        }, cb, force);
    }

    public void holders(String code, LiveState.Callback<List<FundModels.HolderRow>> cb, boolean force) {
        query(Endpoints.API_FUND_HOLDERS_TOP, params("thscode", code, "limit", 10), List.of(),
            FundMappers::normalizeHolders, cb, force);
    }

    public void holderStructure(String code, LiveState.Callback<List<FundModels.HolderStructure>> cb, boolean force) {
        query(Endpoints.API_FUND_HOLDERS_DETAIL, params("thscode", code, "merge_scope", "all"), List.of(),
            FundMappers::normalizeHolderStructure, cb, force);
    }

    public void dividends(String code, LiveState.Callback<List<FundModels.DivRow>> cb, boolean force) {
        query(Endpoints.API_FUND_CORPORATE_ACTIONS_DIVIDENDS, params("thscode", code), List.of(),
            FundMappers::normalizeDividends, cb, force);
    }

    public void marketQuote(String code, LiveState.Callback<List<MarketModels.Quote>> cb, boolean force) {
        query(Endpoints.API_FUND_MARKET_SNAPSHOT, params("thscode", code), List.of(), raw -> {
            List<MarketModels.Quote> list = DomainQuotes.normalizeSnapshot(raw);
            List<MarketModels.Quote> out = new ArrayList<>(list.size());
            for (MarketModels.Quote q : list) {
                MarketModels.Quote c = q.copy();
                c.name = code;
                out.add(c);
            }
            return out;
        }, cb, force);
    }

    public void marketBatch(List<String> codes, LiveState.Callback<List<MarketModels.Quote>> cb, boolean force) {
        if (codes == null || codes.isEmpty()) { cb.onResult(LiveState.idle(List.of())); return; }
        query(Endpoints.API_FUND_MARKET_SNAPSHOT, params("thscodes", String.join(",", codes)), List.of(),
            DomainQuotes::normalizeSnapshot, cb, false);
    }

    /** 场内基金（ETF）日 K：接口要求必传 start/end，窗口最长 5 年，价格前复权 */
    public void kline(String code, LiveState.Callback<List<MarketModels.Candle>> cb, boolean force) {
        query(Endpoints.API_FUND_MARKET_HISTORICAL, params("thscode", code, "interval", "1d"), List.of(),
            MarketMappers::normalizeKline, cb, force, 365);
    }

    /** 多只场内 ETF 归一化走势对比（起点 100），单次最多 10 只 */
    public void klineBatch(List<String> codes, int rangeDays,
                           LiveState.Callback<Map<String, List<MarketModels.SeriesPoint>>> cb, boolean force) {
        if (codes == null || codes.isEmpty()) { cb.onResult(LiveState.idle(Map.of())); return; }
        List<String> sorted = new ArrayList<>(codes);
        java.util.Collections.sort(sorted);
        combined("fund-kline-batch:" + String.join(",", sorted) + ":" + rangeDays, Map.of(), 300_000, () -> {
            Map<String, Object> p = withRange(params("thscodes", String.join(",", codes), "interval", "1d"), rangeDays);
            JsonElement data = client.getData(Endpoints.API_FUND_MARKET_HISTORICAL_BATCH, p);
            com.google.gson.JsonObject env = new com.google.gson.JsonObject();
            env.add("data", data);
            Map<String, List<MarketModels.SeriesPoint>> out = new LinkedHashMap<>();
            for (FundModels.FundKlineGroup g : FundMappers.normalizeFundKlineGroups(env)) {
                if (g.candles.isEmpty()) continue;
                double base = g.candles.get(0).close;
                if (base == 0) continue;
                List<MarketModels.SeriesPoint> pts = new ArrayList<>();
                for (MarketModels.Candle c : g.candles) {
                    pts.add(new MarketModels.SeriesPoint(c.time, Math.round(c.close / base * 10000.0) / 100.0));
                }
                out.put(g.thscode, pts);
            }
            return out;
        }, force, cb);
    }

    public void finTables(String code, String kind, LiveState.Callback<List<FundModels.FinTablePeriod>> cb, boolean force) {
        String path = "indicators".equals(kind) ? Endpoints.API_FUND_FINANCIALS_INDICATORS
            : "income".equals(kind) ? Endpoints.API_FUND_FINANCIALS_INCOME_STATEMENTS
            : Endpoints.API_FUND_FINANCIALS_BALANCE_SHEETS;
        query(path, params("thscode", code), List.of(),
            raw -> FundMappers.normalizeFundFinTables(raw, kind), cb, force);
    }

    public void diagnostics(String code, LiveState.Callback<List<FundModels.DiagYearScore>> cb, boolean force) {
        query(Endpoints.API_FUND_DIAGNOSTICS_DETAIL, params("thscode", code), List.of(),
            FundMappers::normalizeFundDiagnostics, cb, force);
    }

    public void news(String code, LiveState.Callback<List<NewsModels.NewsItem>> cb, boolean force) {
        query(Endpoints.API_FUND_NEWS_ARTICLE_LIST, params("thscode", code, "limit", 10), List.of(),
            NewsMappers::normalizeNewsFlash, cb, force);
    }

    public void offerings(String status, LiveState.Callback<List<MetaModels.OfferingRow>> cb, boolean force) {
        query(Endpoints.API_FUND_OFFERINGS_LIST, params("subscribe", status), List.of(),
            FundMappers::normalizeOfferings, cb, force);
    }

    public void company(String companyId, LiveState.Callback<FundModels.CompanyInfo> cb, boolean force) {
        query(Endpoints.API_FUND_COMPANIES_DETAIL, params("company_id", companyId), new FundModels.CompanyInfo(),
            FundMappers::normalizeCompany, cb, force);
    }

    public void quota(String tab, Boolean buy, LiveState.Callback<QuotaResult> cb, boolean force) {
        Map<String, Object> p = params("tab", tab);
        if (buy != null) p.put("buy", buy);
        query(Endpoints.API_FUND_QUOTA_LIST, p, new QuotaResult(), raw -> {
            QuotaResult out = new QuotaResult();
            JsonElement arr = Fields.data(raw);
            if (arr != null && arr.isJsonArray()) {
                for (JsonElement g : arr.getAsJsonArray()) {
                    for (JsonElement sub : Fields.rows(Fields.get(g, "sub_tab"))) {
                        String gname = Fields.asStr(Fields.get(g, "name")) + "/" + Fields.asStr(Fields.get(sub, "name"));
                        out.groups.add(gname);
                        for (JsonElement f : Fields.rows(Fields.get(sub, "fund_list"))) {
                            FundModels.QuotaFund qf = new FundModels.QuotaFund();
                            qf.thscode = Fields.asStr(Fields.get(f, "thscode"));
                            qf.fundName = Fields.asStr(Fields.get(f, "fund_name"));
                            qf.quota = Fields.asStr(Fields.get(f, "quota"));
                            qf.year = Fields.asStr(Fields.get(f, "year"));
                            qf.group = gname;
                            out.funds.add(qf);
                        }
                    }
                }
            }
            return out;
        }, cb, force);
    }

    public void quotaSummary(String tab, LiveState.Callback<List<FundModels.QuotaSummaryRow>> cb, boolean force) {
        query(Endpoints.API_FUND_QUOTA_SUMMARY, params("tab", tab), List.of(), raw -> {
            List<FundModels.QuotaSummaryRow> out = new ArrayList<>();
            JsonElement arr = Fields.data(raw);
            if (arr != null && arr.isJsonArray()) {
                for (JsonElement o : arr.getAsJsonArray()) {
                    FundModels.QuotaSummaryRow r = new FundModels.QuotaSummaryRow();
                    r.name = Fields.asStr(Fields.get(o, "name"));
                    r.unlimited = Fields.asStr(Fields.get(o, "unlimited"));
                    r.totalLimit = Fields.asStr(Fields.get(o, "total_limit"));
                    r.total = Fields.asStr(Fields.get(o, "total"));
                    r.buy = Fields.asStr(Fields.get(o, "buy"));
                    out.add(r);
                }
            }
            return out;
        }, cb, force);
    }

    public void etfFlow(LiveState.Callback<List<MarketModels.FlowPoint>> cb, boolean force) {
        query(Endpoints.API_FUND_ETF_FLOW_NET_INFLOW_HISTORICAL, params(), List.of(),
            MarketMappers::normalizeFlow, cb, force);
    }

    public void backtestIndicators(LiveState.Callback<List<String[]>> cb, boolean force) {
        query(Endpoints.API_FUND_BACKTEST_INDICATORS, params(), List.of(), raw -> {
            List<String[]> out = new ArrayList<>();
            JsonElement arr = Fields.data(raw);
            List<JsonElement> items;
            if (arr != null && arr.isJsonArray()) items = Fields.rows(arr);
            else items = Fields.rows(Fields.get(arr, "item"));
            for (JsonElement o : items) {
                String code = Fields.asStr(Fields.get(o, "indicator_code"));
                String name = Fields.pickStr(o, new String[]{"indicator_name", "indicator_code"});
                String ops = Fields.asStr(Fields.get(o, "support_operation"));
                if (ops.isEmpty()) ops = ">,<";
                ops = ops.replaceAll("[,\\s]+", "/");
                if (!code.isEmpty()) out.add(new String[]{code, name, ops});
            }
            return out;
        }, cb, force);
    }

    public void backtest(Map<String, Object> params, LiveState.Callback<FundModels.BacktestData> cb, boolean force) {
        FundModels.BacktestData empty = new FundModels.BacktestData();
        if (params == null || params.isEmpty()) { cb.onResult(LiveState.idle(empty)); return; }
        query(Endpoints.API_FUND_BACKTEST_RESULT, params, empty, FundMappers::normalizeBacktest, cb, force);
    }
}
