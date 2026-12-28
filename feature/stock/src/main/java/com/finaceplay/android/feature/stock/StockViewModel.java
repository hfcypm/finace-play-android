package com.finaceplay.android.feature.stock;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import com.finaceplay.android.core.common.CalendarDomain;
import com.finaceplay.android.core.common.Format;
import com.finaceplay.android.core.common.LiveState;
import com.finaceplay.android.core.data.StockRepository;
import com.finaceplay.android.core.model.MarketModels;
import com.finaceplay.android.core.model.NewsModels;
import com.finaceplay.android.core.model.SpecialsModels;
import com.finaceplay.android.core.model.StockModels;
import com.finaceplay.android.core.ui.DisplayRow;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 个股详情页的 ViewModel（自 StockDetailActivity 拆出，与基金两页同一模式）：
 * 持有标签懒加载、复权/报表类型、报告期与全部区块状态，对外发布不可变 {@link UiState}；
 * 加载编排与行/文案/序列构建与原 Activity 实现逐字一致，仅把视图操作换成状态发布。
 * Activity 只负责渲染、控件事件与图表取色。
 */
public final class StockViewModel extends ViewModel {

    /** 页面快照：各区块状态与行/序列/文案，未加载区块状态为 null、行表为空。 */
    public static final class UiState {
        public final LiveState<MarketModels.Quote> headerState;
        public final MarketModels.Quote quote;
        public final String displayName;
        public final LiveState<List<MarketModels.Candle>> klineState;
        public final List<MarketModels.Candle> candles;
        public final LiveState<List<MarketModels.Quote>> auctionState;
        public final List<DisplayRow> auctionRows;
        public final LiveState<List<StockModels.AdjustRow>> adjustState;
        public final List<DisplayRow> adjustRows;
        public final LiveState<List<MarketModels.FlowPoint>> flowState;
        public final List<MarketModels.SeriesPoint> flowSeries;
        public final LiveState<StockModels.CapitalFlowSnapshot> flowSnapState;
        public final String flowSnapText;
        public final LiveState<List<MarketModels.FlowPoint>> flowHistState;
        public final List<MarketModels.SeriesPoint> flowHistSeries;
        public final LiveState<List<StockModels.Valuation>> valuationState;
        public final List<DisplayRow> valuationRows;
        public final LiveState<List<StockModels.FinIndicator>> finIndState;
        public final List<DisplayRow> finIndRows;
        public final LiveState<List<StockModels.StatementRow>> stmtState;
        public final List<DisplayRow> stmtRows;
        public final LiveState<List<StockModels.StatementGroup>> stmtBatchState;
        public final List<DisplayRow> stmtBatchRows;
        public final LiveState<List<StockModels.StockSectorMembership>> sectorsState;
        public final List<DisplayRow> sectorsRows;
        public final LiveState<List<NewsModels.NoticeRow>> noticesState;
        public final List<DisplayRow> noticesRows;
        public final LiveState<List<NewsModels.NewsItem>> timelineState;
        public final List<DisplayRow> timelineRows;
        public final LiveState<List<MarketModels.TickPoint>> hfIntradayState;
        public final List<MarketModels.SeriesPoint> hfPriceSeries;
        public final List<MarketModels.SeriesPoint> hfAvgSeries;
        public final LiveState<List<MarketModels.Candle>> hfHistState;
        public final List<DisplayRow> hfHistRows;
        public final LiveState<List<SpecialsModels.AbnormalRow>> anomalyState;
        public final List<DisplayRow> anomalyRows;
        public final LiveState<List<StockModels.StockInstitutionRow>> institutionState;
        public final List<DisplayRow> institutionRows;

        UiState(LiveState<MarketModels.Quote> headerState, MarketModels.Quote quote, String displayName,
                LiveState<List<MarketModels.Candle>> klineState, List<MarketModels.Candle> candles,
                LiveState<List<MarketModels.Quote>> auctionState, List<DisplayRow> auctionRows,
                LiveState<List<StockModels.AdjustRow>> adjustState, List<DisplayRow> adjustRows,
                LiveState<List<MarketModels.FlowPoint>> flowState, List<MarketModels.SeriesPoint> flowSeries,
                LiveState<StockModels.CapitalFlowSnapshot> flowSnapState, String flowSnapText,
                LiveState<List<MarketModels.FlowPoint>> flowHistState, List<MarketModels.SeriesPoint> flowHistSeries,
                LiveState<List<StockModels.Valuation>> valuationState, List<DisplayRow> valuationRows,
                LiveState<List<StockModels.FinIndicator>> finIndState, List<DisplayRow> finIndRows,
                LiveState<List<StockModels.StatementRow>> stmtState, List<DisplayRow> stmtRows,
                LiveState<List<StockModels.StatementGroup>> stmtBatchState, List<DisplayRow> stmtBatchRows,
                LiveState<List<StockModels.StockSectorMembership>> sectorsState, List<DisplayRow> sectorsRows,
                LiveState<List<NewsModels.NoticeRow>> noticesState, List<DisplayRow> noticesRows,
                LiveState<List<NewsModels.NewsItem>> timelineState, List<DisplayRow> timelineRows,
                LiveState<List<MarketModels.TickPoint>> hfIntradayState,
                List<MarketModels.SeriesPoint> hfPriceSeries, List<MarketModels.SeriesPoint> hfAvgSeries,
                LiveState<List<MarketModels.Candle>> hfHistState, List<DisplayRow> hfHistRows,
                LiveState<List<SpecialsModels.AbnormalRow>> anomalyState, List<DisplayRow> anomalyRows,
                LiveState<List<StockModels.StockInstitutionRow>> institutionState,
                List<DisplayRow> institutionRows) {
            this.headerState = headerState;
            this.quote = quote;
            this.displayName = displayName;
            this.klineState = klineState;
            this.candles = candles;
            this.auctionState = auctionState;
            this.auctionRows = auctionRows;
            this.adjustState = adjustState;
            this.adjustRows = adjustRows;
            this.flowState = flowState;
            this.flowSeries = flowSeries;
            this.flowSnapState = flowSnapState;
            this.flowSnapText = flowSnapText;
            this.flowHistState = flowHistState;
            this.flowHistSeries = flowHistSeries;
            this.valuationState = valuationState;
            this.valuationRows = valuationRows;
            this.finIndState = finIndState;
            this.finIndRows = finIndRows;
            this.stmtState = stmtState;
            this.stmtRows = stmtRows;
            this.stmtBatchState = stmtBatchState;
            this.stmtBatchRows = stmtBatchRows;
            this.sectorsState = sectorsState;
            this.sectorsRows = sectorsRows;
            this.noticesState = noticesState;
            this.noticesRows = noticesRows;
            this.timelineState = timelineState;
            this.timelineRows = timelineRows;
            this.hfIntradayState = hfIntradayState;
            this.hfPriceSeries = hfPriceSeries;
            this.hfAvgSeries = hfAvgSeries;
            this.hfHistState = hfHistState;
            this.hfHistRows = hfHistRows;
            this.anomalyState = anomalyState;
            this.anomalyRows = anomalyRows;
            this.institutionState = institutionState;
            this.institutionRows = institutionRows;
        }
    }

    /** 批量对比输入解析结果：codes 已去重并截断至 10 只，error 非空时不发起请求。 */
    public static final class BatchParse {
        public final List<String> codes;
        public final String error;
        public final boolean truncated;

        BatchParse(List<String> codes, String error, boolean truncated) {
            this.codes = codes;
            this.error = error;
            this.truncated = truncated;
        }
    }

    public static BatchParse parseBatchCodes(String text) {
        if (text == null || text.trim().isEmpty()) return new BatchParse(null, "请输入代码", false);
        List<String> codes = new ArrayList<>();
        for (String part : text.split("[,，\\s]+")) {
            String c = part.trim().toUpperCase();
            if (!c.isEmpty() && !codes.contains(c)) codes.add(c);
        }
        if (codes.isEmpty()) return new BatchParse(null, "请输入代码", false);
        boolean truncated = codes.size() > 10;
        if (truncated) codes = new ArrayList<>(codes.subList(0, 10));
        return new BatchParse(codes, null, truncated);
    }

    private final StockRepository stockRepo;
    private final String code;
    private final MutableLiveData<UiState> state = new MutableLiveData<>();

    public final List<CalendarDomain.ReportOption> reportOptions = CalendarDomain.reportOptions(8);

    private String displayName;
    private String adjust = "forward";
    private String statementKind = "income-statements";
    private String currentReport;
    private String currentTab = "quote";
    private final Set<String> loadedTabs = new HashSet<>();

    private LiveState<MarketModels.Quote> headerState;
    private MarketModels.Quote quote;
    private LiveState<List<MarketModels.Candle>> klineState;
    private List<MarketModels.Candle> candles = List.of();
    private LiveState<List<MarketModels.Quote>> auctionState;
    private List<DisplayRow> auctionRows = List.of();
    private LiveState<List<StockModels.AdjustRow>> adjustState;
    private List<DisplayRow> adjustRows = List.of();
    private LiveState<List<MarketModels.FlowPoint>> flowState;
    private List<MarketModels.SeriesPoint> flowSeries = List.of();
    private LiveState<StockModels.CapitalFlowSnapshot> flowSnapState;
    private String flowSnapText = "";
    private LiveState<List<MarketModels.FlowPoint>> flowHistState;
    private List<MarketModels.SeriesPoint> flowHistSeries = List.of();
    private LiveState<List<StockModels.Valuation>> valuationState;
    private List<DisplayRow> valuationRows = List.of();
    private LiveState<List<StockModels.FinIndicator>> finIndState;
    private List<DisplayRow> finIndRows = List.of();
    private LiveState<List<StockModels.StatementRow>> stmtState;
    private List<DisplayRow> stmtRows = List.of();
    private LiveState<List<StockModels.StatementGroup>> stmtBatchState;
    private List<DisplayRow> stmtBatchRows = List.of();
    private LiveState<List<StockModels.StockSectorMembership>> sectorsState;
    private List<DisplayRow> sectorsRows = List.of();
    private LiveState<List<NewsModels.NoticeRow>> noticesState;
    private List<DisplayRow> noticesRows = List.of();
    private LiveState<List<NewsModels.NewsItem>> timelineState;
    private List<DisplayRow> timelineRows = List.of();
    private LiveState<List<MarketModels.TickPoint>> hfIntradayState;
    private List<MarketModels.SeriesPoint> hfPriceSeries = List.of();
    private List<MarketModels.SeriesPoint> hfAvgSeries = List.of();
    private LiveState<List<MarketModels.Candle>> hfHistState;
    private List<DisplayRow> hfHistRows = List.of();
    private LiveState<List<SpecialsModels.AbnormalRow>> anomalyState;
    private List<DisplayRow> anomalyRows = List.of();
    private LiveState<List<StockModels.StockInstitutionRow>> institutionState;
    private List<DisplayRow> institutionRows = List.of();

    public StockViewModel(StockRepository stockRepo, String code, String displayName) {
        this.stockRepo = stockRepo;
        this.code = code == null ? "" : code;
        this.displayName = displayName == null ? "" : displayName;
        this.currentReport = reportOptions.isEmpty() ? "" : reportOptions.get(0).value;
        publish();
    }

    public LiveData<UiState> getState() {
        return state;
    }

    /** 首次进入：报价 + 默认行情页签（与原 onCreate 的 loadQuote + loadActiveTab 一致）。 */
    public void start() {
        loadQuote(false);
        onTabSelected("quote");
    }

    /** 下拉刷新：清懒加载记录，强制重拉报价与当前页签。 */
    public void refresh() {
        loadedTabs.clear();
        loadQuote(true);
        loadTab(currentTab, true);
    }

    /** 轮询节奏（原 Activity lambda）：报价必刷，行情页签已加载时连 K 线一起刷。 */
    public void onPollTick() {
        loadQuote(true);
        if (loadedTabs.contains("quote")) loadKline(true);
    }

    public void onTabSelected(String tab) {
        currentTab = tab == null ? "quote" : tab;
        loadTab(currentTab, false);
    }

    private void loadTab(String tab, boolean force) {
        switch (tab) {
            case "capital":
                if (force || loadedTabs.add("capital")) {
                    loadFlowIntraday(force);
                    loadFlowSnapshot(force);
                    loadFlowHist(force);
                }
                break;
            case "valuation":
                if (force || loadedTabs.add("valuation")) loadValuation(force);
                break;
            case "financial":
                if (force || loadedTabs.add("financial")) {
                    loadFinIndicators(currentReport, force);
                    loadStatements(force);
                    loadSectors(force);
                }
                break;
            case "news":
                if (force || loadedTabs.add("news")) {
                    loadNotices(force);
                    loadTimeline(force);
                }
                break;
            case "hf":
                if (force || loadedTabs.add("hf")) {
                    loadHfIntraday(force);
                    loadHfHist(force);
                }
                break;
            case "anomaly":
                if (force || loadedTabs.add("anomaly")) {
                    loadAnomaly(force);
                    loadInstitution(force);
                }
                break;
            case "quote":
            default:
                if (force || loadedTabs.add("quote")) {
                    loadKline(force);
                    loadAuction(force);
                    loadAdjust(force);
                }
                break;
        }
    }

    public void setAdjust(String next) {
        if (next != null && !next.equals(adjust)) {
            adjust = next;
            loadKline(false);
        }
    }

    public void setStatementKind(String kind) {
        statementKind = kind == null ? "income-statements" : kind;
        loadStatements(false);
    }

    public void loadQuote(boolean force) {
        if (code.isEmpty()) return;
        stockRepo.quote(code, state -> {
            headerState = state;
            MarketModels.Quote q = state.data;
            quote = q;
            boolean has = q != null && q.last != null;
            if (q != null && !q.name.isEmpty()) {
                displayName = q.name;
            }
            if (!has && (displayName == null || displayName.isEmpty())) {
                stockRepo.nameLookup(code, nameState -> {
                    if (nameState.data != null && !nameState.data.isEmpty()) {
                        displayName = nameState.data;
                        publish();
                    }
                });
            }
            publish();
        }, force);
    }

    public void loadKline(boolean force) {
        stockRepo.kline(code, adjust, state -> {
            klineState = state;
            candles = state.data == null ? List.of() : state.data;
            publish();
        }, force);
    }

    public void loadAuction(boolean force) {
        stockRepo.auction(code, state -> {
            auctionState = state;
            List<MarketModels.Quote> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (MarketModels.Quote q : list) rows.add(DisplayRow.quote(q));
            auctionRows = rows;
            publish();
        }, force);
    }

    public void loadAdjust(boolean force) {
        stockRepo.adjustFactors(code, state -> {
            adjustState = state;
            List<StockModels.AdjustRow> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (StockModels.AdjustRow a : list) {
                DisplayRow r = new DisplayRow(a.date, a.type, Format.fmtNum(a.factor, 4), DisplayRow.Tone.NEUTRAL);
                r.tag = a;
                rows.add(r);
            }
            adjustRows = rows;
            publish();
        }, force);
    }

    public void loadFlowIntraday(boolean force) {
        stockRepo.flowIntraday(code, state -> {
            flowState = state;
            List<MarketModels.FlowPoint> pts = state.data == null ? List.of() : state.data;
            List<MarketModels.SeriesPoint> series = new ArrayList<>();
            for (MarketModels.FlowPoint p : pts) series.add(new MarketModels.SeriesPoint(p.time, p.main));
            flowSeries = series;
            publish();
        }, force);
    }

    public void loadFlowSnapshot(boolean force) {
        stockRepo.capitalFlowSnapshot(code, state -> {
            flowSnapState = state;
            StockModels.CapitalFlowSnapshot snap = state.data;
            if (snap != null) {
                flowSnapText =
                    "超大单 净流入 " + Format.fmtMoney(snap.superLarge.net) + "（流入 " + Format.fmtMoney(snap.superLarge.inflow)
                        + " / 流出 " + Format.fmtMoney(snap.superLarge.outflow) + "）\n"
                        + "大单 净流入 " + Format.fmtMoney(snap.large.net) + "（流入 " + Format.fmtMoney(snap.large.inflow)
                        + " / 流出 " + Format.fmtMoney(snap.large.outflow) + "）\n"
                        + "中单 净流入 " + Format.fmtMoney(snap.medium.net) + " · 小单 净流入 " + Format.fmtMoney(snap.small.net)
                        + (snap.time != null ? "\n快照时间 " + Format.fmtDateTime(snap.time) : "");
            }
            publish();
        }, force);
    }

    public void loadFlowHist(boolean force) {
        stockRepo.capitalFlowHistorical(code, state -> {
            flowHistState = state;
            List<MarketModels.FlowPoint> pts = state.data == null ? List.of() : state.data;
            List<MarketModels.SeriesPoint> series = new ArrayList<>();
            for (MarketModels.FlowPoint p : pts) series.add(new MarketModels.SeriesPoint(p.time, p.main));
            flowHistSeries = series;
            publish();
        }, force);
    }

    public void loadValuation(boolean force) {
        stockRepo.valuation(code, state -> {
            valuationState = state;
            List<StockModels.Valuation> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (StockModels.Valuation v : list) {
                DisplayRow r = new DisplayRow(v.name.isEmpty() ? v.thscode : v.name, v.thscode,
                    "PE " + Format.fmtPrice(v.peTtm != null ? v.peTtm : v.pe), DisplayRow.Tone.NEUTRAL);
                r.tag = v;
                r.footer = "PB " + Format.fmtPrice(v.pb) + " · PS " + Format.fmtPrice(v.ps)
                    + " · 股息率 " + Format.fmtPct(v.dividendYield)
                    + " · 总市值 " + Format.fmtMoney(v.marketCap) + " · 流通市值 " + Format.fmtMoney(v.circCap);
                rows.add(r);
            }
            valuationRows = rows;
            publish();
        }, force);
    }

    public void loadFinIndicators(String report, boolean force) {
        currentReport = report == null ? "" : report;
        stockRepo.finIndicators(code, report, state -> {
            finIndState = state;
            List<StockModels.FinIndicator> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (StockModels.FinIndicator f : list) {
                String right = f.value != null ? Format.fmtNum(f.value) + (f.unit == null ? "" : f.unit) : "--";
                DisplayRow r = new DisplayRow(f.name, f.report + (f.yoy != null ? " · 同比 " + Format.fmtPct(f.yoy) : ""),
                    right, f.yoy == null ? DisplayRow.Tone.NEUTRAL : DisplayRow.toneOf(f.yoy));
                r.tag = f;
                rows.add(r);
            }
            finIndRows = rows;
            publish();
        }, force);
    }

    public void loadStatements(boolean force) {
        stockRepo.statements(code, statementKind, state -> {
            stmtState = state;
            List<StockModels.StatementRow> list = state.data == null ? List.of() : state.data;
            stmtRows = statementRows(list);
            publish();
        }, force);
    }

    public void loadStatementsBatch(List<String> codes) {
        stockRepo.statementsBatch(codes, statementKind, "quarterly", 4, state -> {
            stmtBatchState = state;
            List<StockModels.StatementGroup> groups = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (StockModels.StatementGroup g : groups) {
                DisplayRow r = new DisplayRow(g.thscode, groups.size() + " 只标的 · 共 " + g.rows.size() + " 期",
                    g.rows.isEmpty() ? "--" : g.rows.get(0).report, DisplayRow.Tone.NEUTRAL);
                StringBuilder foot = new StringBuilder();
                for (StockModels.StatementRow row : g.rows) {
                    if (foot.length() > 0) foot.append("；");
                    foot.append(row.report).append(": ");
                    int shown = 0;
                    for (StockModels.Item item : row.items) {
                        if (shown++ >= 4) break;
                        foot.append(item.name).append("=").append(item.value == null ? "--" : Format.fmtNum(item.value));
                        foot.append(" ");
                    }
                }
                r.footer = foot.toString();
                r.tag = g;
                rows.add(r);
            }
            stmtBatchRows = rows;
            publish();
        }, false);
    }

    static List<DisplayRow> statementRows(List<StockModels.StatementRow> rowsData) {
        List<DisplayRow> rows = new ArrayList<>();
        for (StockModels.StatementRow row : rowsData) {
            String title = (row.fiscalPeriod == null || row.fiscalPeriod.isEmpty() ? "" : row.fiscalPeriod + " ")
                + (row.fiscalYear != 0 ? Format.fmtNum(row.fiscalYear, 0) : "");
            if (title.trim().isEmpty()) title = row.report;
            DisplayRow r = new DisplayRow(title.trim(), row.report,
                row.items.isEmpty() ? "--" : String.valueOf(row.items.size()) + " 项", DisplayRow.Tone.NEUTRAL);
            StringBuilder foot = new StringBuilder();
            for (StockModels.Item item : row.items) {
                if (foot.length() > 0) foot.append(" · ");
                foot.append(item.name).append(" ").append(item.value == null ? "--" : Format.fmtNum(item.value));
            }
            r.footer = foot.toString();
            r.tag = row;
            rows.add(r);
        }
        return rows;
    }

    public void loadSectors(boolean force) {
        stockRepo.sectorMembership(code, state -> {
            sectorsState = state;
            List<StockModels.StockSectorMembership> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (StockModels.StockSectorMembership m : list) {
                for (StockModels.SectorItem s : m.list) {
                    DisplayRow r = new DisplayRow(s.name.isEmpty() ? s.thscode : s.name,
                        s.thscode + (s.type == null || s.type.isEmpty() ? "" : " · " + s.type),
                        "", DisplayRow.Tone.ACCENT);
                    r.tag = s;
                    r.code = s.thscode;
                    rows.add(r);
                }
            }
            sectorsRows = rows;
            publish();
        }, force);
    }

    public void loadNotices(boolean force) {
        stockRepo.notices(code, state -> {
            noticesState = state;
            List<NewsModels.NoticeRow> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (NewsModels.NoticeRow n : list) {
                DisplayRow r = new DisplayRow(n.title, n.date + " · " + n.type, n.date, DisplayRow.Tone.NEUTRAL);
                r.tag = n;
                r.footer = "序号 " + n.seq;
                rows.add(r);
            }
            noticesRows = rows;
            publish();
        }, force);
    }

    public void loadTimeline(boolean force) {
        stockRepo.timeline(code, state -> {
            timelineState = state;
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
            timelineRows = rows;
            publish();
        }, force);
    }

    public void loadHfIntraday(boolean force) {
        String date = CalendarDomain.isoDate(0);
        stockRepo.highFrequencyIntraday(code, date, state -> {
            hfIntradayState = state;
            List<MarketModels.TickPoint> pts = state.data == null ? List.of() : state.data;
            List<MarketModels.SeriesPoint> price = new ArrayList<>();
            List<MarketModels.SeriesPoint> avg = new ArrayList<>();
            for (MarketModels.TickPoint p : pts) {
                price.add(new MarketModels.SeriesPoint(p.time, p.price));
                if (p.avgPrice != 0) avg.add(new MarketModels.SeriesPoint(p.time, p.avgPrice));
            }
            hfPriceSeries = price;
            hfAvgSeries = avg;
            publish();
        }, force);
    }

    public void loadHfHist(boolean force) {
        stockRepo.highFrequencyHistorical(code, state -> {
            hfHistState = state;
            List<MarketModels.Candle> list = state.data == null ? List.of() : state.data;
            hfHistRows = candleRows(list);
            publish();
        }, force);
    }

    public void loadAnomaly(boolean force) {
        stockRepo.abnormal(code, state -> {
            anomalyState = state;
            List<SpecialsModels.AbnormalRow> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (SpecialsModels.AbnormalRow a : list) {
                DisplayRow r = new DisplayRow(a.name.isEmpty() ? a.thscode : a.name,
                    (a.startTime == null ? "" : a.startTime) + " · " + a.monitorLabel,
                    Format.fmtPct(a.changePct), DisplayRow.toneOf(a.changePct));
                r.tag = a;
                r.footer = a.reason;
                rows.add(r);
            }
            anomalyRows = rows;
            publish();
        }, force);
    }

    public void loadInstitution(boolean force) {
        stockRepo.institution(code, state -> {
            institutionState = state;
            List<StockModels.StockInstitutionRow> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (StockModels.StockInstitutionRow r0 : list) {
                DisplayRow r = new DisplayRow(r0.startDate + " ~ " + r0.endDate,
                    "区间 " + Format.fmtNum(r0.rangeDays, 0) + " 天",
                    Format.fmtMoney(r0.orgNet), r0.orgNet > 0 ? DisplayRow.Tone.UP : (r0.orgNet < 0 ? DisplayRow.Tone.DOWN : DisplayRow.Tone.FLAT));
                r.tag = r0;
                StringBuilder foot = new StringBuilder();
                foot.append("机构买入 ").append(Format.fmtMoney(r0.orgBuy)).append(" · 卖出 ").append(Format.fmtMoney(r0.orgSell));
                if (!r0.buyDepts.isEmpty()) foot.append(" · 买席: ").append(deptNames(r0.buyDepts));
                if (!r0.sellDepts.isEmpty()) foot.append(" · 卖席: ").append(deptNames(r0.sellDepts));
                r.footer = foot.toString();
                rows.add(r);
            }
            institutionRows = rows;
            publish();
        }, force);
    }

    private static String deptNames(List<StockModels.Dept> depts) {
        StringBuilder sb = new StringBuilder();
        for (StockModels.Dept d : depts) {
            if (sb.length() > 0) sb.append("、");
            sb.append(d.name);
        }
        return sb.toString();
    }

    public static String candleInfo(MarketModels.Candle c) {
        return Format.fmtDate(c.time) + " 开" + Format.fmtPrice(c.open) + " 高" + Format.fmtPrice(c.high)
            + " 低" + Format.fmtPrice(c.low) + " 收" + Format.fmtPrice(c.close)
            + " 量" + Format.fmtVolume(c.volume);
    }

    static List<DisplayRow> candleRows(List<MarketModels.Candle> candles) {
        List<DisplayRow> rows = new ArrayList<>();
        for (MarketModels.Candle c : candles) {
            DisplayRow r = new DisplayRow(Format.fmtDate(c.time),
                "开" + Format.fmtPrice(c.open) + " 高" + Format.fmtPrice(c.high) + " 低" + Format.fmtPrice(c.low),
                Format.fmtPrice(c.close), c.close >= c.open ? DisplayRow.Tone.UP : DisplayRow.Tone.DOWN);
            r.footer = "成交量 " + Format.fmtVolume(c.volume) + " · 成交额 " + Format.fmtMoney(c.amount);
            rows.add(r);
        }
        return rows;
    }

    private void publish() {
        state.setValue(new UiState(
            headerState, quote, displayName, klineState, candles,
            auctionState, auctionRows, adjustState, adjustRows,
            flowState, flowSeries, flowSnapState, flowSnapText, flowHistState, flowHistSeries,
            valuationState, valuationRows, finIndState, finIndRows, stmtState, stmtRows,
            stmtBatchState, stmtBatchRows, sectorsState, sectorsRows,
            noticesState, noticesRows, timelineState, timelineRows,
            hfIntradayState, hfPriceSeries, hfAvgSeries, hfHistState, hfHistRows,
            anomalyState, anomalyRows, institutionState, institutionRows));
    }

    public static final class Factory implements ViewModelProvider.Factory {
        private final StockRepository stockRepo;
        private final String code;
        private final String displayName;

        public Factory(StockRepository stockRepo, String code, String displayName) {
            this.stockRepo = stockRepo;
            this.code = code;
            this.displayName = displayName;
        }

        @NonNull
        @Override
        @SuppressWarnings("unchecked")
        public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
            if (modelClass == StockViewModel.class) {
                return (T) new StockViewModel(stockRepo, code, displayName);
            }
            throw new IllegalArgumentException("Unknown ViewModel class: " + modelClass.getName());
        }
    }
}
