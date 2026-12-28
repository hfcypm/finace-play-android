package com.finaceplay.android.feature.fund;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import com.finaceplay.android.core.common.Format;
import com.finaceplay.android.core.common.LiveState;
import com.finaceplay.android.core.data.FundRepository;
import com.finaceplay.android.core.model.FundModels;
import com.finaceplay.android.core.model.MarketModels;
import com.finaceplay.android.core.model.MetaModels;
import com.finaceplay.android.core.model.NewsModels;
import com.finaceplay.android.core.ui.DisplayRow;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 基金详情页的 ViewModel（自 FundDetailActivity 拆出，与 FundViewModel 同一模式）：
 * 接管全部仓库调用与行/文案构建（逻辑与原 Activity 逐字一致），
 * 按区块发布不可变 {@link UiState}；Activity 只保留控件事件、标签页可见性
 * 与图表颜色组装（渲染）。回测表单的输入解析/校验仍在 Activity（读取控件值），
 * 参数组装与请求、结果行构建在此。
 */
public final class FundDetailViewModel extends ViewModel {

    /** 分区块页面快照：各区块的 LiveState 与已构建的行/序列/文案；null 表示该区块尚未加载。 */
    public static final class UiState {
        public FundModels.FundProfile profile;
        public LiveState<FundModels.FundProfile> profileState;
        public boolean headerHas;
        public List<DisplayRow> profileRows;
        public LiveState<FundModels.CompanyInfo> companyState;
        public FundModels.CompanyInfo companyInfo;
        public boolean companyHas;
        public List<DisplayRow> newsRows;
        public LiveState<?> newsState;
        public List<FundModels.NavPoint> navPoints;
        public List<MarketModels.SeriesPoint> navUnit;
        public List<MarketModels.SeriesPoint> navAdj;
        public String navNote;
        public LiveState<?> navState;
        public List<DisplayRow> returnsRows;
        public LiveState<?> returnsState;
        public List<DisplayRow> drawdownRows;
        public LiveState<?> drawdownState;
        public String indHistText;
        public boolean indHistHas;
        public LiveState<?> indHistState;
        public Double rsiValue;
        public LiveState<?> rsiState;
        public List<DisplayRow> etfQuoteRows;
        public LiveState<?> etfQuoteState;
        public List<MarketModels.Candle> etfCandles;
        public LiveState<?> etfKlineState;
        public List<String> etfCompareCodes;
        public Map<String, List<MarketModels.SeriesPoint>> etfCompareData;
        public LiveState<?> etfCompareState;
        public List<DisplayRow> stockHoldRows;
        public LiveState<?> stockHoldState;
        public String holdingsCodeSuffix;
        public List<FundModels.FundReportDateOption> stockDateOptions;
        public int stockDateSeq;
        public List<DisplayRow> bondHoldRows;
        public LiveState<?> bondHoldState;
        public List<FundModels.FundReportDateOption> bondDateOptions;
        public int bondDateSeq;
        public List<FundModels.AllocItem> allocItems;
        public List<DisplayRow> allocRows;
        public String allocText;
        public LiveState<?> allocState;
        public List<MarketModels.SeriesPoint> allocStockSeries;
        public List<MarketModels.SeriesPoint> allocBondSeries;
        public LiveState<?> allocHistState;
        public List<DisplayRow> industryRows;
        public LiveState<?> industryState;
        public List<DisplayRow> holdersRows;
        public LiveState<?> holdersState;
        public List<DisplayRow> holderStructRows;
        public LiveState<?> holderStructState;
        public List<DisplayRow> dividendsRows;
        public LiveState<?> dividendsState;
        public List<DisplayRow> managersRows;
        public boolean managersLoaded;
        public List<DisplayRow> managerDetailRows;
        public LiveState<?> managerDetailState;
        public String managerExpText;
        public boolean managerExpHas;
        public LiveState<?> managerExpState;
        public String managerStyleText;
        public boolean managerStyleHas;
        public LiveState<?> managerStyleState;
        public List<MarketModels.SeriesPoint> managerPerfPoints;
        public LiveState<?> managerPerfState;
        public List<DisplayRow> finRows;
        public LiveState<?> finState;
        public List<DisplayRow> diagRows;
        public LiveState<?> diagState;
        public List<String[]> btIndicators;
        public int btIndicatorSeq;
        public String btIndicatorBadge;
        public LiveState<List<String[]>> btIndicatorState;
        public LiveState<FundModels.BacktestData> btState;
        public String btMetricsText;
        public List<MarketModels.SeriesPoint> btCurve;
        public List<DisplayRow> btTradeRows;
    }

    private final FundRepository fundRepo;
    private final MutableLiveData<UiState> state = new MutableLiveData<>();

    private String code = "";
    private String navRange = "hyear";
    private String finKind = "income";
    private String currentTab = "overview";
    private boolean loadStarted;
    private final Set<String> loadedTabs = new HashSet<>();

    // —— 分区块状态（与 UiState 字段一一对应；publish 时组装快照）——
    private FundModels.FundProfile profile;
    private LiveState<FundModels.FundProfile> profileState;
    private boolean headerHas;
    private List<DisplayRow> profileRows;
    private LiveState<FundModels.CompanyInfo> companyState;
    private FundModels.CompanyInfo companyInfo;
    private boolean companyHas;
    private List<DisplayRow> newsRows;
    private LiveState<?> newsState;
    private List<FundModels.NavPoint> navPoints;
    private List<MarketModels.SeriesPoint> navUnit;
    private List<MarketModels.SeriesPoint> navAdj;
    private String navNote;
    private LiveState<?> navState;
    private List<DisplayRow> returnsRows;
    private LiveState<?> returnsState;
    private List<DisplayRow> drawdownRows;
    private LiveState<?> drawdownState;
    private String indHistText;
    private boolean indHistHas;
    private LiveState<?> indHistState;
    private Double rsiValue;
    private LiveState<?> rsiState;
    private List<DisplayRow> etfQuoteRows;
    private LiveState<?> etfQuoteState;
    private List<MarketModels.Candle> etfCandles;
    private LiveState<?> etfKlineState;
    private List<String> etfCompareCodes;
    private Map<String, List<MarketModels.SeriesPoint>> etfCompareData;
    private LiveState<?> etfCompareState;
    private List<DisplayRow> stockHoldRows;
    private LiveState<?> stockHoldState;
    private String holdingsCodeSuffix = "";
    private List<FundModels.FundReportDateOption> stockDateOptions = List.of();
    private int stockDateSeq;
    private List<DisplayRow> bondHoldRows;
    private LiveState<?> bondHoldState;
    private List<FundModels.FundReportDateOption> bondDateOptions = List.of();
    private int bondDateSeq;
    private List<FundModels.AllocItem> allocItems;
    private List<DisplayRow> allocRows;
    private String allocText;
    private LiveState<?> allocState;
    private List<MarketModels.SeriesPoint> allocStockSeries;
    private List<MarketModels.SeriesPoint> allocBondSeries;
    private LiveState<?> allocHistState;
    private List<DisplayRow> industryRows;
    private LiveState<?> industryState;
    private List<DisplayRow> holdersRows;
    private LiveState<?> holdersState;
    private List<DisplayRow> holderStructRows;
    private LiveState<?> holderStructState;
    private List<DisplayRow> dividendsRows;
    private LiveState<?> dividendsState;
    private List<DisplayRow> managersRows;
    private boolean managersLoaded;
    private List<DisplayRow> managerDetailRows;
    private LiveState<?> managerDetailState;
    private String managerExpText;
    private boolean managerExpHas;
    private LiveState<?> managerExpState;
    private String managerStyleText;
    private boolean managerStyleHas;
    private LiveState<?> managerStyleState;
    private List<MarketModels.SeriesPoint> managerPerfPoints;
    private LiveState<?> managerPerfState;
    private List<DisplayRow> finRows;
    private LiveState<?> finState;
    private List<DisplayRow> diagRows;
    private LiveState<?> diagState;
    private final List<String[]> btIndicators = new ArrayList<>();
    private int btIndicatorSeq;
    private String btIndicatorBadge;
    private LiveState<List<String[]>> btIndicatorState;
    private LiveState<FundModels.BacktestData> btState;
    private String btMetricsText;
    private List<MarketModels.SeriesPoint> btCurve;
    private List<DisplayRow> btTradeRows;

    private String companyId = "";
    private String selectedManagerId = "";

    public FundDetailViewModel(FundRepository fundRepo) {
        this.fundRepo = fundRepo;
        publish();
    }

    public LiveData<UiState> getState() {
        return state;
    }

    public void initFund(String fundCode) {
        this.code = fundCode == null ? "" : fundCode;
    }

    public void setNavRange(String range) {
        this.navRange = range == null ? "hyear" : range;
    }

    public void setFinKind(String kind) {
        this.finKind = kind == null ? "income" : kind;
    }

    /** 净值区间切换：更新范围并按新范围重拉净值走势。 */
    public void onNavRangeChanged(String range) {
        setNavRange(range);
        loadNav(false);
    }

    /** 财务报表类型切换：更新类型并按新类型重拉三表。 */
    public void onFinKindChanged(String kind) {
        setFinKind(kind);
        loadFinTables(false);
    }

    public boolean hasCompanyId() {
        return companyId != null && !companyId.isEmpty();
    }

    /** 首次进入：加载概况与当前标签页（页面重建不重复）。 */
    public void start() {
        if (loadStarted) return;
        loadStarted = true;
        loadProfile(false);
        loadActiveTabInternal(false);
    }

    /** 下拉刷新：清标签页已加载标记，强制重拉概况与当前标签页。 */
    public void refresh() {
        loadedTabs.clear();
        loadProfile(true);
        loadActiveTabInternal(true);
    }

    /** 标签页切换（可见性由 Activity 控制，这里负责懒加载调度）。 */
    public void onTabSelected(String tab) {
        currentTab = tab == null ? "overview" : tab;
        loadActiveTabInternal(false);
    }

    private void loadActiveTabInternal(boolean force) {
        switch (currentTab) {
            case "perf":
                if (force || loadedTabs.add("perf")) {
                    loadNav(force);
                    loadIndicatorsHistorical(force);
                    loadReturns(force);
                    loadDrawdowns(force);
                    loadRsi(force);
                }
                break;
            case "market":
                if (force || loadedTabs.add("market")) {
                    loadEtfQuote(force);
                    loadEtfKline(force);
                }
                break;
            case "holdings":
                if (force || loadedTabs.add("holdings")) {
                    loadHoldings(force);
                }
                break;
            case "alloc":
                if (force || loadedTabs.add("alloc")) {
                    loadAlloc(force);
                    loadIndustry(force);
                    loadAllocHistory(force);
                }
                break;
            case "holders":
                if (force || loadedTabs.add("holders")) {
                    loadHolders(force);
                }
                break;
            case "dividend":
                if (force || loadedTabs.add("dividend")) loadDividends(force);
                break;
            case "manager":
                if (force || loadedTabs.add("manager")) loadManagersTab(force);
                break;
            case "financial":
                if (force || loadedTabs.add("financial")) {
                    loadFinTables(force);
                    loadDiagnostics(force);
                }
                break;
            case "backtest":
                if (force || loadedTabs.add("backtest")) loadBacktestIndicatorsHint();
                break;
            default: // overview
                if (force || loadedTabs.add("overview")) {
                    loadNews(force);
                }
                break;
        }
    }

    private void loadProfile(boolean force) {
        fundRepo.profile(code, state -> {
            profile = state.data;
            profileState = state;
            headerHas = profile != null && (profile.name != null && !profile.name.isEmpty() || profile.thscode != null && !profile.thscode.isEmpty());
            if (profile != null) {
                profileRows = buildProfileRows(profile);
                companyId = profile.companyId == null ? "" : profile.companyId;
                if (selectedManagerId.isEmpty() && profile.managerList != null && !profile.managerList.isEmpty()) {
                    selectedManagerId = profile.managerList.get(0).managerId;
                }
            }
            publish();
        }, force);
    }

    private List<DisplayRow> buildProfileRows(FundModels.FundProfile p) {
        List<DisplayRow> rows = new ArrayList<>();
        if (p.tradeRules != null) {
            for (FundModels.TradeRule t : p.tradeRules) {
                DisplayRow r = new DisplayRow(t.title, t.time, "", DisplayRow.Tone.NEUTRAL);
                rows.add(r);
            }
        }
        if (p.rates != null) {
            for (FundModels.RateItem rate : p.rates) {
                DisplayRow r = new DisplayRow(rate.type + " · " + rate.condition,
                        rate.discounted == null || rate.discounted.isEmpty() ? "" : "优惠后 " + rate.discounted,
                        dash(rate.standard), DisplayRow.Tone.ACCENT);
                rows.add(r);
            }
        }
        if (rows.isEmpty()) {
            DisplayRow r = new DisplayRow(dash(p.name), code,
                    p.unitNav != null ? Format.fmtPrice(p.unitNav) : Format.Dash, DisplayRow.Tone.NEUTRAL);
            r.footer = "规模 " + Format.fmtMoney(p.fundScale);
            rows.add(r);
        }
        return rows;
    }

    private void loadNews(boolean force) {
        fundRepo.news(code, state -> {
            List<NewsModels.NewsItem> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (NewsModels.NewsItem n : list) {
                DisplayRow r = new DisplayRow(n.title.isEmpty() ? n.summary : n.title,
                        (n.time != null ? Format.fmtDateTime(n.time) : "--") + " · " + n.source,
                        n.tag, DisplayRow.Tone.ACCENT);
                r.tag = n;
                r.footer = n.summary;
                rows.add(r);
            }
            newsRows = rows;
            newsState = state;
            publish();
        }, force);
    }

    private void loadNav(boolean force) {
        fundRepo.nav(code, navRange, state -> {
            List<FundModels.NavPoint> pts = state.data == null ? List.of() : state.data;
            List<MarketModels.SeriesPoint> unit = new ArrayList<>();
            List<MarketModels.SeriesPoint> adj = new ArrayList<>();
            FundModels.NavPoint last = null;
            for (FundModels.NavPoint p : pts) {
                unit.add(new MarketModels.SeriesPoint(p.time, p.unitNav));
                if (p.adjNav != 0) adj.add(new MarketModels.SeriesPoint(p.time, p.adjNav));
                last = p;
            }
            navPoints = pts;
            navUnit = unit;
            navAdj = adj;
            navNote = last == null ? "" : "最新单位净值 " + Format.fmtPrice(last.unitNav)
                    + " · 复权 " + Format.fmtPrice(last.adjNav) + " · 日期 " + Format.fmtDate(last.time);
            navState = state;
            publish();
        }, force);
    }

    private void loadReturns(boolean force) {
        fundRepo.returns(code, state -> {
            List<FundModels.ReturnRow> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (FundModels.ReturnRow r0 : list) {
                DisplayRow r = new DisplayRow(r0.label, r0.range,
                        Format.fmtPct(r0.value), DisplayRow.toneOf(r0.value));
                r.footer = "排名 " + dashNum(r0.rank) + " / " + dashNum(r0.total);
                rows.add(r);
            }
            returnsRows = rows;
            returnsState = state;
            publish();
        }, force);
    }

    private void loadDrawdowns(boolean force) {
        fundRepo.drawdowns(code, state -> {
            List<FundModels.ReturnRow> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (FundModels.ReturnRow r0 : list) {
                DisplayRow r = new DisplayRow(r0.label, r0.range,
                        Format.fmtPct(r0.value), DisplayRow.Tone.DOWN);
                rows.add(r);
            }
            drawdownRows = rows;
            drawdownState = state;
            publish();
        }, force);
    }

    /** 历史行情衍生指标（最新一期数值字段），与 Web 业绩 Tab 展示一致。 */
    private void loadIndicatorsHistorical(boolean force) {
        fundRepo.indicatorsHistorical(code, state -> {
            List<JsonElement> items = state.data;
            boolean has = items != null && !items.isEmpty();
            if (has) {
                StringBuilder sb = new StringBuilder();
                JsonElement latest = items.get(0);
                if (latest != null && latest.isJsonObject()) {
                    for (Map.Entry<String, JsonElement> e : latest.getAsJsonObject().entrySet()) {
                        if ("thscode".equals(e.getKey())) continue;
                        JsonElement v = e.getValue();
                        if (v != null && v.isJsonPrimitive() && v.getAsJsonPrimitive().isNumber()) {
                            if (sb.length() > 0) sb.append("\n");
                            sb.append(e.getKey()).append("：").append(Format.fmtNum(v.getAsDouble(), 4));
                        }
                    }
                }
                indHistText = sb.length() > 0 ? sb.toString() : "最新一期无数值指标";
                has = sb.length() > 0;
            }
            indHistHas = has;
            indHistState = state;
            publish();
        }, force);
    }

    private void loadRsi(boolean force) {
        fundRepo.navVolatility(List.of(code), state -> {
            Double rsi = null;
            if (state.data != null && !state.data.isEmpty()) rsi = state.data.get(0).rsi;
            rsiValue = rsi;
            rsiState = state;
            publish();
        }, force);
    }

    private void loadEtfQuote(boolean force) {
        fundRepo.marketQuote(code, state -> {
            List<MarketModels.Quote> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (MarketModels.Quote q : list) rows.add(DisplayRow.quote(q));
            etfQuoteRows = rows;
            etfQuoteState = state;
            publish();
        }, force);
    }

    private void loadEtfKline(boolean force) {
        fundRepo.kline(code, state -> {
            etfCandles = state.data == null ? List.of() : state.data;
            etfKlineState = state;
            publish();
        }, force);
    }

    /** 场内 ETF 多代码同图对比（代码由 Activity 从输入框解析并截断至 10 只）。 */
    public void loadEtfCompare(List<String> codes) {
        List<String> etfCodes = codes.size() > 10 ? codes.subList(0, 10) : codes;
        fundRepo.klineBatch(etfCodes, 365, state -> {
            etfCompareCodes = List.copyOf(etfCodes);
            etfCompareData = state.data == null ? Map.of() : state.data;
            etfCompareState = state;
            publish();
        }, false);
    }

    private void loadHoldings(boolean force) {
        loadCurrentHoldings(force);
        loadReportDates(force);
    }

    private void loadCurrentHoldings(boolean force) {
        fundRepo.holdings(code, state -> {
            List<FundModels.HoldingRow> list = state.data == null ? List.of() : state.data;
            // 当前持仓同时作为股票持仓默认列表展示（报告期切换后由历史接口替换）
            stockHoldRows = holdingRows(list);
            stockHoldState = state;
            holdingsCodeSuffix = list.isEmpty() ? "" : " · 持仓报告期 " + list.get(0).reportDate;
            publish();
        }, force);
    }

    private void loadReportDates(boolean force) {
        fundRepo.stockReportDates(code, sstate -> {
            stockDateOptions = sstate.data == null ? List.of() : List.copyOf(sstate.data);
            stockDateSeq++;
            publish();
        }, false);
        fundRepo.bondReportDates(code, bstate -> {
            bondDateOptions = bstate.data == null ? List.of() : List.copyOf(bstate.data);
            bondDateSeq++;
            publish();
        }, false);
    }

    public void loadStockHistoryAt(int position) {
        if (position < 0 || position >= stockDateOptions.size()) return;
        String endDate = stockDateOptions.get(position).endDate;
        fundRepo.stockHistory(code, endDate, state -> {
            List<FundModels.HoldingRow> list = state.data == null ? List.of() : state.data;
            stockHoldRows = holdingRows(list);
            stockHoldState = state;
            publish();
        }, false);
    }

    public void loadBondHistoryAt(int position) {
        if (position < 0 || position >= bondDateOptions.size()) return;
        String endDate = bondDateOptions.get(position).endDate;
        fundRepo.bondHistory(code, endDate, state -> {
            List<FundModels.HoldingRow> list = state.data == null ? List.of() : state.data;
            bondHoldRows = holdingRows(list);
            bondHoldState = state;
            publish();
        }, false);
    }

    static List<DisplayRow> holdingRows(List<FundModels.HoldingRow> list) {
        List<DisplayRow> rows = new ArrayList<>();
        for (FundModels.HoldingRow h : list) {
            DisplayRow r = new DisplayRow(h.name == null || h.name.isEmpty() ? h.thscode : h.name,
                    h.thscode + " · 报告期 " + h.reportDate,
                    Format.fmtPct(h.weight), DisplayRow.Tone.ACCENT);
            r.tag = h;
            r.code = h.thscode;
            r.footer = "涨跌 " + Format.fmtPct(h.changePct) + " · 持股 " + Format.fmtNum(h.shares, 0)
                    + " · 市值 " + Format.fmtMoney(h.marketValue);
            rows.add(r);
        }
        return rows;
    }

    private void loadAlloc(boolean force) {
        fundRepo.alloc(code, state -> {
            List<FundModels.AllocItem> list = state.data == null ? List.of() : state.data;
            StringBuilder sb = new StringBuilder();
            for (FundModels.AllocItem a : list) {
                if (sb.length() > 0) sb.append(" · ");
                sb.append(a.name).append(" ").append(Format.fmtPct(a.value));
            }
            List<DisplayRow> rows = new ArrayList<>();
            for (FundModels.AllocItem a : list) {
                DisplayRow r = new DisplayRow(a.name, "", Format.fmtPct(a.value), DisplayRow.Tone.NEUTRAL);
                if (a.change != null) r.footer = "变动 " + Format.fmtPct(a.change);
                rows.add(r);
            }
            allocItems = list;
            allocRows = rows;
            allocText = sb.toString();
            allocState = state;
            publish();
        }, force);
    }

    private void loadAllocHistory(boolean force) {
        fundRepo.allocHistory(code, state -> {
            List<FundModels.AllocHistoryPoint> pts = state.data == null ? List.of() : state.data;
            List<MarketModels.SeriesPoint> stock = new ArrayList<>();
            List<MarketModels.SeriesPoint> bond = new ArrayList<>();
            for (FundModels.AllocHistoryPoint p : pts) {
                stock.add(new MarketModels.SeriesPoint(p.time, p.stock));
                bond.add(new MarketModels.SeriesPoint(p.time, p.bond));
            }
            allocStockSeries = stock;
            allocBondSeries = bond;
            allocHistState = state;
            publish();
        }, force);
    }

    private void loadIndustry(boolean force) {
        fundRepo.industry(code, state -> {
            List<FundModels.AllocItem> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (FundModels.AllocItem a : list) {
                DisplayRow r = new DisplayRow(a.name, "", Format.fmtPct(a.value), DisplayRow.Tone.ACCENT);
                if (a.change != null) r.footer = "变动 " + Format.fmtPct(a.change);
                rows.add(r);
            }
            industryRows = rows;
            industryState = state;
            publish();
        }, force);
    }

    private void loadHolders(boolean force) {
        fundRepo.holders(code, state -> {
            List<FundModels.HolderRow> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (FundModels.HolderRow h : list) {
                DisplayRow r = new DisplayRow(h.holderName, h.holderType + " · " + h.reportDate,
                        Format.fmtPct(h.weight), DisplayRow.Tone.ACCENT);
                r.footer = "持股 " + Format.fmtNum(h.shares, 0);
                rows.add(r);
            }
            holdersRows = rows;
            holdersState = state;
            publish();
        }, force);
        fundRepo.holderStructure(code, state -> {
            List<FundModels.HolderStructure> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (FundModels.HolderStructure s : list) {
                DisplayRow r = new DisplayRow(s.date, "户数 " + Format.fmtNum(s.holderCount, 0),
                        "机构 " + Format.fmtPct(s.instPct), DisplayRow.Tone.NEUTRAL);
                r.footer = "个人 " + Format.fmtPct(s.retailPct) + " · 人均持有 " + Format.fmtNum(s.avgShare, 0);
                rows.add(r);
            }
            holderStructRows = rows;
            holderStructState = state;
            publish();
        }, force);
    }

    private void loadDividends(boolean force) {
        fundRepo.dividends(code, state -> {
            List<FundModels.DivRow> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (FundModels.DivRow d : list) {
                DisplayRow r = new DisplayRow(d.date, d.type + " · " + dash(d.status),
                        Format.fmtNum(d.value, 4), DisplayRow.Tone.NEUTRAL);
                r.footer = "登记日 " + dash(d.registrationDate);
                rows.add(r);
            }
            dividendsRows = rows;
            dividendsState = state;
            publish();
        }, force);
    }

    private void loadManagersTab(boolean force) {
        List<DisplayRow> rows = new ArrayList<>();
        if (profile != null && profile.managerList != null) {
            for (FundModels.ManagerBrief b : profile.managerList) {
                DisplayRow r = new DisplayRow(b.name, "经理 ID " + b.managerId,
                        b.tenureReturnPct != null ? Format.fmtPct(b.tenureReturnPct) : Format.Dash,
                        DisplayRow.toneOf(b.tenureReturnPct));
                r.tag = b;
                r.footer = "任职天数 " + dashNum(b.tenureDays);
                rows.add(r);
            }
        }
        managersRows = rows;
        managersLoaded = true;
        publish();
        if (!selectedManagerId.isEmpty()) loadManagerDetail(selectedManagerId, force);
    }

    public void selectManager(String managerId) {
        if (managerId == null || managerId.isEmpty()) return;
        selectedManagerId = managerId;
        loadManagerDetail(managerId, false);
    }

    private void loadManagerDetail(String managerId, boolean force) {
        fundRepo.managerDetail(managerId, state -> {
            List<FundModels.ManagerInfo> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (FundModels.ManagerInfo m : list) {
                DisplayRow r = new DisplayRow(m.name, m.company + " · " + m.tenure,
                        Format.fmtPct(m.annualReturnPct), DisplayRow.toneOf(m.annualReturnPct));
                r.tag = m;
                r.footer = "任职天数 " + Format.fmtNum(m.tenureDays, 0)
                        + " · 最佳回报 " + Format.fmtPct(m.maxReturnPct)
                        + " · 管理规模 " + Format.fmtMoney(m.totalAum) + " · 基金数 " + Format.fmtNum(m.fundCount, 0)
                        + (m.resume == null || m.resume.isEmpty() ? "" : " · " + m.resume);
                rows.add(r);
            }
            managerDetailRows = rows;
            managerDetailState = state;
            publish();
        }, force);
        fundRepo.managerExperience(managerId, state -> {
            FundRepository.ManagerExperience exp = state.data;
            if (exp != null) {
                StringBuilder sb = new StringBuilder();
                if (!exp.awards.isEmpty()) sb.append("获奖：").append(String.join("；", exp.awards)).append("\n");
                if (!exp.heavyLines.isEmpty()) sb.append("重仓资产：\n").append(String.join("\n", exp.heavyLines)).append("\n");
                if (!exp.historyLines.isEmpty()) sb.append("任职历史：\n").append(String.join("\n", exp.historyLines));
                managerExpText = sb.length() == 0 ? "暂无经历数据" : sb.toString();
            }
            managerExpHas = exp != null && (!exp.awards.isEmpty() || !exp.historyLines.isEmpty());
            managerExpState = state;
            publish();
        }, force);
        fundRepo.managerStyle(managerId, state -> {
            FundRepository.ManagerStyle st = state.data;
            if (st != null) {
                StringBuilder sb = new StringBuilder();
                sb.append("代表基金：").append(dash(st.repFund)).append("（").append(dash(st.repFundCode)).append("）\n");
                sb.append("管理规模：").append(Format.fmtMoney(st.scale)).append("\n");
                if (!st.idea.isEmpty()) sb.append("投资理念：").append(st.idea).append("\n");
                if (!st.industryLines.isEmpty()) sb.append("行业偏好：\n").append(String.join("\n", st.industryLines));
                managerStyleText = sb.toString().trim();
            }
            managerStyleHas = st != null && !st.repFund.isEmpty();
            managerStyleState = state;
            publish();
        }, force);
        fundRepo.managerPerformance(managerId, state -> {
            managerPerfPoints = state.data == null ? List.of() : state.data;
            managerPerfState = state;
            publish();
        }, force);
    }

    private void loadFinTables(boolean force) {
        fundRepo.finTables(code, finKind, state -> {
            List<FundModels.FinTablePeriod> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (FundModels.FinTablePeriod p : list) {
                DisplayRow r = new DisplayRow(p.endDate, p.report,
                        p.items.isEmpty() ? "--" : String.valueOf(p.items.size()) + " 项", DisplayRow.Tone.NEUTRAL);
                StringBuilder foot = new StringBuilder();
                for (com.finaceplay.android.core.model.StockModels.Item item : p.items) {
                    if (foot.length() > 0) foot.append(" · ");
                    foot.append(item.name).append(" ").append(item.value == null ? "--" : Format.fmtNum(item.value));
                }
                r.footer = foot.toString();
                rows.add(r);
            }
            finRows = rows;
            finState = state;
            publish();
        }, force);
    }

    private void loadDiagnostics(boolean force) {
        fundRepo.diagnostics(code, state -> {
            List<FundModels.DiagYearScore> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (FundModels.DiagYearScore y : list) {
                StringBuilder foot = new StringBuilder();
                for (FundModels.DiagScore s : y.scores) {
                    if (foot.length() > 0) foot.append(" · ");
                    foot.append(s.name).append(" ").append(Format.fmtNum(s.value));
                }
                for (FundModels.Resilience r : y.resilience) {
                    if (foot.length() > 0) foot.append("；");
                    foot.append(r.label).append(" 最大跌 ").append(Format.fmtPct(r.maxDown))
                            .append(" 夏普 ").append(Format.fmtNum(r.sharpe));
                }
                DisplayRow r = new DisplayRow(y.year + " 年度诊断", "", y.scores.isEmpty() ? "--" : Format.fmtNum(y.scores.get(0).value), DisplayRow.Tone.ACCENT);
                r.footer = foot.toString();
                rows.add(r);
            }
            diagRows = rows;
            diagState = state;
            publish();
        }, force);
    }

    public void loadCompany() {
        if (companyId == null || companyId.isEmpty()) return;
        fundRepo.company(companyId, state -> {
            FundModels.CompanyInfo c = state.data;
            companyInfo = c;
            companyHas = c != null && c.name != null && !c.name.isEmpty();
            companyState = state;
            publish();
        }, false);
    }

    /** 回测指标列表填充下拉（指标 + 其支持操作符），与 Web BacktestPanel 一致：选中指标后联动买卖操作符默认值。 */
    private void loadBacktestIndicatorsHint() {
        fundRepo.backtestIndicators(state -> {
            btIndicators.clear();
            if (state.data != null) btIndicators.addAll(state.data);
            btIndicatorSeq++;
            btIndicatorBadge = state.data == null ? "待配置" : state.data.size() + " 个指标";
            btIndicatorState = state;
            publish();
        }, false);
    }

    /**
     * 策略回测（输入解析/校验在 Activity 完成，这里组装条件并请求）：
     * buy/sell 条件均为单指标 JSON 对象（与 Web BacktestPanel 契约一致）。
     */
    public void runBacktest(String indCode, String buyOp, String sellOp,
                            double buyVal, double sellVal, String freq, int maxTimes, int perAmount) {
        JsonObject buyJson = new JsonObject();
        buyJson.addProperty("indicator_code", indCode);
        buyJson.addProperty("operator", buyOp);
        buyJson.addProperty("value", buyVal);
        JsonObject sellJson = new JsonObject();
        sellJson.addProperty("indicator_code", indCode);
        sellJson.addProperty("operator", sellOp);
        sellJson.addProperty("value", sellVal);
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("thscode", code);
        params.put("buy_conditions", buyJson.toString());
        params.put("sell_conditions", sellJson.toString());
        params.put("buy_frequency_type", freq);
        params.put("max_buy_times", maxTimes);
        params.put("per_buy_amount", perAmount);
        fundRepo.backtest(params, state -> {
            FundModels.BacktestData bt = state.data;
            btState = state;
            if (bt != null) {
                btMetricsText = "区间 " + dash(bt.startDate) + " ~ " + dash(bt.endDate)
                        + " · 交易 " + Format.fmtNum(bt.tradeCount, 0) + " 笔\n"
                        + "策略收益 " + Format.fmtPct(bt.strategyReturn) + " · 基金收益 " + Format.fmtPct(bt.fundReturn)
                        + " · 超额 " + Format.fmtPct(bt.excessReturn) + "\n"
                        + "最大回撤 " + Format.fmtPct(bt.maxDrawdown) + " · 胜率 " + Format.fmtPct(bt.winRate);
                btCurve = bt.curve == null ? List.of() : bt.curve;
                List<DisplayRow> rows = new ArrayList<>();
                if (bt.trades != null) {
                    for (FundModels.BacktestTrade tr : bt.trades) {
                        DisplayRow r = new DisplayRow(tr.date, tr.type,
                                Format.fmtNum(tr.price, 4),
                                "BUY".equalsIgnoreCase(tr.type) ? DisplayRow.Tone.UP : DisplayRow.Tone.DOWN);
                        r.footer = "金额 " + Format.fmtNum(tr.amount, 0) + " · 份额 " + Format.fmtNum(tr.shares, 2)
                                + (tr.profit != null ? " · 盈亏 " + Format.fmtMoney(tr.profit) : "");
                        rows.add(r);
                    }
                }
                btTradeRows = rows;
            }
            publish();
        }, true);
    }

    private void publish() {
        UiState ui = new UiState();
        ui.profile = profile;
        ui.profileState = profileState;
        ui.headerHas = headerHas;
        ui.profileRows = profileRows == null ? null : List.copyOf(profileRows);
        ui.companyState = companyState;
        ui.companyInfo = companyInfo;
        ui.companyHas = companyHas;
        ui.newsRows = newsRows == null ? null : List.copyOf(newsRows);
        ui.newsState = newsState;
        ui.navPoints = navPoints == null ? null : List.copyOf(navPoints);
        ui.navUnit = navUnit == null ? null : List.copyOf(navUnit);
        ui.navAdj = navAdj == null ? null : List.copyOf(navAdj);
        ui.navNote = navNote;
        ui.navState = navState;
        ui.returnsRows = returnsRows == null ? null : List.copyOf(returnsRows);
        ui.returnsState = returnsState;
        ui.drawdownRows = drawdownRows == null ? null : List.copyOf(drawdownRows);
        ui.drawdownState = drawdownState;
        ui.indHistText = indHistText;
        ui.indHistHas = indHistHas;
        ui.indHistState = indHistState;
        ui.rsiValue = rsiValue;
        ui.rsiState = rsiState;
        ui.etfQuoteRows = etfQuoteRows == null ? null : List.copyOf(etfQuoteRows);
        ui.etfQuoteState = etfQuoteState;
        ui.etfCandles = etfCandles == null ? null : List.copyOf(etfCandles);
        ui.etfKlineState = etfKlineState;
        ui.etfCompareCodes = etfCompareCodes == null ? null : List.copyOf(etfCompareCodes);
        ui.etfCompareData = etfCompareData == null ? null : new HashMap<>(etfCompareData);
        ui.etfCompareState = etfCompareState;
        ui.stockHoldRows = stockHoldRows == null ? null : List.copyOf(stockHoldRows);
        ui.stockHoldState = stockHoldState;
        ui.holdingsCodeSuffix = holdingsCodeSuffix;
        ui.stockDateOptions = List.copyOf(stockDateOptions);
        ui.stockDateSeq = stockDateSeq;
        ui.bondHoldRows = bondHoldRows == null ? null : List.copyOf(bondHoldRows);
        ui.bondHoldState = bondHoldState;
        ui.bondDateOptions = List.copyOf(bondDateOptions);
        ui.bondDateSeq = bondDateSeq;
        ui.allocItems = allocItems == null ? null : List.copyOf(allocItems);
        ui.allocRows = allocRows == null ? null : List.copyOf(allocRows);
        ui.allocText = allocText;
        ui.allocState = allocState;
        ui.allocStockSeries = allocStockSeries == null ? null : List.copyOf(allocStockSeries);
        ui.allocBondSeries = allocBondSeries == null ? null : List.copyOf(allocBondSeries);
        ui.allocHistState = allocHistState;
        ui.industryRows = industryRows == null ? null : List.copyOf(industryRows);
        ui.industryState = industryState;
        ui.holdersRows = holdersRows == null ? null : List.copyOf(holdersRows);
        ui.holdersState = holdersState;
        ui.holderStructRows = holderStructRows == null ? null : List.copyOf(holderStructRows);
        ui.holderStructState = holderStructState;
        ui.dividendsRows = dividendsRows == null ? null : List.copyOf(dividendsRows);
        ui.dividendsState = dividendsState;
        ui.managersRows = managersRows == null ? null : List.copyOf(managersRows);
        ui.managersLoaded = managersLoaded;
        ui.managerDetailRows = managerDetailRows == null ? null : List.copyOf(managerDetailRows);
        ui.managerDetailState = managerDetailState;
        ui.managerExpText = managerExpText;
        ui.managerExpHas = managerExpHas;
        ui.managerExpState = managerExpState;
        ui.managerStyleText = managerStyleText;
        ui.managerStyleHas = managerStyleHas;
        ui.managerStyleState = managerStyleState;
        ui.managerPerfPoints = managerPerfPoints == null ? null : List.copyOf(managerPerfPoints);
        ui.managerPerfState = managerPerfState;
        ui.finRows = finRows == null ? null : List.copyOf(finRows);
        ui.finState = finState;
        ui.diagRows = diagRows == null ? null : List.copyOf(diagRows);
        ui.diagState = diagState;
        ui.btIndicators = List.copyOf(btIndicators);
        ui.btIndicatorSeq = btIndicatorSeq;
        ui.btIndicatorBadge = btIndicatorBadge;
        ui.btIndicatorState = btIndicatorState;
        ui.btState = btState;
        ui.btMetricsText = btMetricsText;
        ui.btCurve = btCurve == null ? null : List.copyOf(btCurve);
        ui.btTradeRows = btTradeRows == null ? null : List.copyOf(btTradeRows);
        state.setValue(ui);
    }

    private static String dash(String s) {
        return s == null || s.isEmpty() ? Format.Dash : s;
    }

    private static String dashNum(Double v) {
        return v == null ? Format.Dash : Format.fmtNum(v, 0);
    }

    /** 手动工厂：仓库由 AppServices 组合根提供（保持本仓无 DI 框架的既有风格）。 */
    public static final class Factory implements ViewModelProvider.Factory {
        private final FundRepository fundRepo;

        public Factory(FundRepository fundRepo) {
            this.fundRepo = fundRepo;
        }

        @NonNull
        @Override
        @SuppressWarnings("unchecked")
        public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
            if (modelClass == FundDetailViewModel.class) {
                return (T) new FundDetailViewModel(fundRepo);
            }
            throw new IllegalArgumentException("Unknown ViewModel class: " + modelClass.getName());
        }
    }
}
