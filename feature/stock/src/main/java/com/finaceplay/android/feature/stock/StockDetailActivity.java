package com.finaceplay.android.feature.stock;

import com.finaceplay.android.core.common.Endpoints;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;

import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.finaceplay.android.core.common.CalendarDomain;
import com.finaceplay.android.core.common.Format;
import com.finaceplay.android.core.datastore.FinancePrefs;
import com.finaceplay.android.core.model.MarketModels;
import com.finaceplay.android.core.model.NewsModels;
import com.finaceplay.android.core.model.SpecialsModels;
import com.finaceplay.android.core.model.StockModels;
import com.finaceplay.android.core.ui.DisplayRow;
import com.finaceplay.android.core.ui.FinanceActivity;
import com.finaceplay.android.core.ui.LineChartView;
import com.finaceplay.android.core.ui.RowAdapter;
import com.finaceplay.android.core.ui.SectionView;
import com.finaceplay.android.core.ui.Ui;
import com.finaceplay.android.feature.stock.databinding.ActivityStockDetailBinding;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 个股详情（对应 Web `/stock/[code]`）：一年日 K（前/后/不复权切换）、集合竞价、除复权因子、
 * 资金流分钟/历史与分层快照（受限标注）、估值快照、财务指标（报告期切换）、三大报表与多股批量对比（≤10）、
 * 所属行业概念、公告（AI 解读或原文 PDF）、个股资讯时间线、异动原因、龙虎榜机构统计、高频分时/历史。
 * 面板按激活标签懒加载，与 Web 的 panel enabled 语义一致。
 */
public final class StockDetailActivity extends FinanceActivity {
    private ActivityStockDetailBinding binding;
    private String code = "";
    private String adjust = "forward";
    private String statementKind = "income-statements";
    private final Set<String> loadedTabs = new HashSet<>();
    private SectionView secHeader, secKline, secAuction, secAdjust, secFlow, secFlowSnap, secFlowHist;
    private SectionView secValuation, secFinInd, secStmt, secStmtBatch, secSectors, secNotices, secTimeline;
    private SectionView secHfIntraday, secHfHist, secAnomaly, secInstitution;
    private RowAdapter adAuction, adAdjust, adValuation, adFinInd, adStmt, adStmtBatch, adSectors, adNotices, adTimeline, adHfHist, adAnomaly, adInstitution;
    private final List<CalendarDomain.ReportOption> reportOptions = CalendarDomain.reportOptions(8);
    private String displayName = "";

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityStockDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        code = extraCode();
        displayName = extraTitle();
        setupToolbar(displayName.isEmpty() ? "个股详情" : displayName);

        secHeader = SectionView.of(binding.cardStockHeader);
        secKline = SectionView.of(binding.cardKline);
        secAuction = SectionView.of(binding.cardAuction);
        secAdjust = SectionView.of(binding.cardAdjust);
        secFlow = SectionView.of(binding.cardFlowIntraday);
        secFlowSnap = SectionView.of(binding.cardFlowSnapshot);
        secFlowHist = SectionView.of(binding.cardFlowHist);
        secValuation = SectionView.of(binding.cardValuation);
        secFinInd = SectionView.of(binding.cardFinIndicators);
        secStmt = SectionView.of(binding.cardStatements);
        secStmtBatch = SectionView.of(binding.cardStatementsBatch);
        secSectors = SectionView.of(binding.cardSectors);
        secNotices = SectionView.of(binding.cardNotices);
        secTimeline = SectionView.of(binding.cardTimeline);
        secHfIntraday = SectionView.of(binding.cardHfIntraday);
        secHfHist = SectionView.of(binding.cardHfHist);
        secAnomaly = SectionView.of(binding.cardAnomaly);
        secInstitution = SectionView.of(binding.cardInstitution);

        adAuction = new RowAdapter();
        adAdjust = new RowAdapter();
        adValuation = new RowAdapter();
        adFinInd = new RowAdapter();
        adStmt = new RowAdapter();
        adStmtBatch = new RowAdapter();
        adSectors = new RowAdapter((row, pos) -> {
            if (!row.code.isEmpty()) navigator.openTicker(this, row.code, "", row.title);
            else if (row.tag instanceof StockModels.SectorItem s) navigator.openTicker(this, s.thscode, "", s.name);
        });
        adNotices = new RowAdapter((row, pos) -> {
            if (row.tag instanceof NewsModels.NoticeRow n) navigator.openNotice(this, n.seq, n.title, n.url);
        });
        adTimeline = new RowAdapter((row, pos) -> {
            if (row.tag instanceof NewsModels.NewsItem n) navigator.openArticle(this, n.id, n.url, n.title);
        });
        adHfHist = new RowAdapter();
        adAnomaly = new RowAdapter((row, pos) -> {
            if (row.tag instanceof SpecialsModels.AbnormalRow) {
                // 异动行为点击进入个股高频面板之外的说明行保持当前页，不跳转
            }
        });
        adInstitution = new RowAdapter();

        setupList(binding.listAuction, adAuction);
        setupList(binding.listAdjust, adAdjust);
        setupList(binding.listValuation, adValuation);
        setupList(binding.listFinIndicators, adFinInd);
        setupList(binding.listStatements, adStmt);
        setupList(binding.listStatementsBatch, adStmtBatch);
        setupList(binding.listSectors, adSectors);
        setupList(binding.listNotices, adNotices);
        setupList(binding.listTimeline, adTimeline);
        setupList(binding.listHfHist, adHfHist);
        setupList(binding.listAnomaly, adAnomaly);
        setupList(binding.listInstitution, adInstitution);

        // 报告期下拉
        List<String> labels = new ArrayList<>();
        for (CalendarDomain.ReportOption o : reportOptions) labels.add(o.label + "（" + o.value + "）");
        ArrayAdapter<String> spinAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, labels);
        spinAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        binding.spinnerReport.setAdapter(spinAdapter);
        binding.spinnerReport.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                loadFinIndicators(reportOptions.get(position).value, false);
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) { }
        });

        binding.chipStockTabs.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (!checkedIds.isEmpty()) switchTab(checkedIds.get(0));
        });
        binding.chipAdjust.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            String next = id == binding.chipAdjBack.getId() ? "backward"
                : id == binding.chipAdjNone.getId() ? "none" : "forward";
            if (!next.equals(adjust)) {
                adjust = next;
                loadKline(false);
            }
        });
        binding.chipStatementKind.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            statementKind = id == binding.chipStmtBalance.getId() ? "balance-sheets"
                : id == binding.chipStmtCashflow.getId() ? "cash-flow-statements" : "income-statements";
            loadStatements(false);
        });

        binding.chartKline.setOnCandleSelected((candle, index) -> binding.tvKlineInfo.setText("K线 " + candleInfo(candle)));
        binding.btnStockWatchlist.setOnClickListener(v -> {
            boolean added = FinancePrefs.toggleWatchlist(this, code);
            Ui.toast(this, added ? "已加入自选" : "已移出自选");
            updateWatchlistButton();
        });
        binding.btnCompareLoad.setOnClickListener(v -> loadStatementsBatch());

        binding.refreshLayout.setOnRefreshListener(() -> {
            loadedTabs.clear();
            loadQuote(true);
            loadActiveTab(true);
            binding.refreshLayout.setRefreshing(false);
        });

        binding.tvStockName.setText(displayName.isEmpty() ? code : displayName);
        binding.tvStockCode.setText(code);
        updateWatchlistButton();
        loadQuote(false);
        loadActiveTab(false);
        startPolling(() -> {
            loadQuote(true);
            if (loadedTabs.contains("quote")) loadKline(true);
        }, 15_000, Endpoints.API_A_SHARE_PRICES_SNAPSHOT);
    }

    private void setupList(androidx.recyclerview.widget.RecyclerView rv, RowAdapter adapter) {
        rv.setLayoutManager(new LinearLayoutManager(this));
        rv.setNestedScrollingEnabled(false);
        rv.setAdapter(adapter);
    }

    private void updateWatchlistButton() {
        boolean has = FinancePrefs.hasWatchlist(this, code);
        binding.btnStockWatchlist.setText(has ? "★ 已自选（点击移除）" : "☆ 加入自选");
    }

    private void switchTab(int chipId) {
        boolean quote = chipId == binding.tabStockQuote.getId();
        boolean capital = chipId == binding.tabStockCapital.getId();
        boolean valuation = chipId == binding.tabStockValuation.getId();
        boolean financial = chipId == binding.tabStockFinancial.getId();
        boolean news = chipId == binding.tabStockNews.getId();
        boolean hf = chipId == binding.tabStockHf.getId();
        boolean anomaly = chipId == binding.tabStockAnomaly.getId();
        binding.secStockQuote.setVisibility(quote ? View.VISIBLE : View.GONE);
        binding.secStockCapital.setVisibility(capital ? View.VISIBLE : View.GONE);
        binding.secStockValuation.setVisibility(valuation ? View.VISIBLE : View.GONE);
        binding.secStockFinancial.setVisibility(financial ? View.VISIBLE : View.GONE);
        binding.secStockNews.setVisibility(news ? View.VISIBLE : View.GONE);
        binding.secStockHf.setVisibility(hf ? View.VISIBLE : View.GONE);
        binding.secStockAnomaly.setVisibility(anomaly ? View.VISIBLE : View.GONE);
        loadActiveTab(false);
    }

    private void loadActiveTab(boolean force) {
        if (binding.secStockQuote.getVisibility() == View.VISIBLE) {
            if (force || loadedTabs.add("quote")) {
                loadKline(force);
                loadAuction(force);
                loadAdjust(force);
            }
        } else if (binding.secStockCapital.getVisibility() == View.VISIBLE) {
            if (force || loadedTabs.add("capital")) {
                loadFlowIntraday(force);
                loadFlowSnapshot(force);
                loadFlowHist(force);
            }
        } else if (binding.secStockValuation.getVisibility() == View.VISIBLE) {
            if (force || loadedTabs.add("valuation")) loadValuation(force);
        } else if (binding.secStockFinancial.getVisibility() == View.VISIBLE) {
            if (force || loadedTabs.add("financial")) {
                int pos = Math.max(0, binding.spinnerReport.getSelectedItemPosition());
                loadFinIndicators(reportOptions.get(pos).value, force);
                loadStatements(force);
                loadSectors(force);
            }
        } else if (binding.secStockNews.getVisibility() == View.VISIBLE) {
            if (force || loadedTabs.add("news")) {
                loadNotices(force);
                loadTimeline(force);
            }
        } else if (binding.secStockHf.getVisibility() == View.VISIBLE) {
            if (force || loadedTabs.add("hf")) {
                loadHfIntraday(force);
                loadHfHist(force);
            }
        } else if (binding.secStockAnomaly.getVisibility() == View.VISIBLE) {
            if (force || loadedTabs.add("anomaly")) {
                loadAnomaly(force);
                loadInstitution(force);
            }
        }
    }

    private void loadQuote(boolean force) {
        if (code.isEmpty()) return;
        services().stock().quote(code, state -> {
            MarketModels.Quote q = state.data;
            boolean has = q != null && q.last != null;
            if (q != null) {
                if (!q.name.isEmpty()) {
                    displayName = q.name;
                    binding.tvStockName.setText(q.name);
                    if (getSupportActionBar() != null) getSupportActionBar().setTitle(q.name);
                }
                binding.tvStockPrice.setText(Format.fmtPrice(q.last));
                binding.tvStockPrice.setTextColor(q.changePct != null && q.changePct < 0
                    ? Ui.downColor(this) : (q.changePct != null && q.changePct > 0 ? Ui.upColor(this) : Ui.textPrimary(this)));
                String changeText = "--";
                if (q.change != null || q.changePct != null) {
                    changeText = (q.change != null ? Format.fmtPrice(q.change) : "--")
                        + "  " + (q.changePct != null ? Format.fmtPct(q.changePct) : "--");
                }
                binding.tvStockChange.setText(changeText);
                binding.tvStockChange.setTextColor(q.changePct == null || q.changePct == 0
                    ? Ui.textSecondary(this)
                    : (q.changePct > 0 ? Ui.upColor(this) : Ui.downColor(this)));
                binding.tvStatOpen.setText(Format.fmtPrice(q.open));
                binding.tvStatHigh.setText(Format.fmtPrice(q.high));
                binding.tvStatLow.setText(Format.fmtPrice(q.low));
                binding.tvStatPrev.setText(Format.fmtPrice(q.prevClose));
                binding.tvStatVolume.setText(Format.fmtVolume(q.volume));
                binding.tvStatAmount.setText(Format.fmtMoney(q.amount));
                binding.tvStatTurnover.setText(Format.fmtPct(q.turnover));
                binding.tvStatAmplitude.setText(Format.fmtPct(q.amplitude));
                binding.tvStatPe.setText(Format.fmtPrice(q.pe));
                binding.tvStatPb.setText(Format.fmtPrice(q.pb));
                binding.tvStatMarketcap.setText(Format.fmtMoney(q.marketCap));
                binding.tvStatCirculcap.setText(Format.fmtMoney(q.circCap));
                binding.chartKline.setPrevClose(q.prevClose);
            }
            if (!has && (displayName == null || displayName.isEmpty())) {
                services().stock().nameLookup(code, nameState -> {
                    if (nameState.data != null && !nameState.data.isEmpty()) {
                        displayName = nameState.data;
                        binding.tvStockName.setText(nameState.data);
                    }
                });
            }
            secHeader.update(state, has);
        }, force);
    }

    private void loadKline(boolean force) {
        services().stock().kline(code, adjust, state -> {
            List<MarketModels.Candle> candles = state.data == null ? List.of() : state.data;
            binding.chartKline.setCandles(candles);
            if (!candles.isEmpty()) {
                binding.tvKlineInfo.setText(candleInfo(candles.get(candles.size() - 1)));
            }
            secKline.update(state, !candles.isEmpty(), binding.chartKline);
        }, force);
    }

    private void loadAuction(boolean force) {
        services().stock().auction(code, state -> {
            List<MarketModels.Quote> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (MarketModels.Quote q : list) rows.add(DisplayRow.quote(q));
            adAuction.setRows(rows);
            secAuction.update(state, !rows.isEmpty(), binding.listAuction);
        }, force);
    }

    private void loadAdjust(boolean force) {
        services().stock().adjustFactors(code, state -> {
            List<StockModels.AdjustRow> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (StockModels.AdjustRow a : list) {
                DisplayRow r = new DisplayRow(a.date, a.type, Format.fmtNum(a.factor, 4), DisplayRow.Tone.NEUTRAL);
                r.tag = a;
                rows.add(r);
            }
            adAdjust.setRows(rows);
            secAdjust.update(state, !rows.isEmpty(), binding.listAdjust);
        }, force);
    }

    private void loadFlowIntraday(boolean force) {
        services().stock().flowIntraday(code, state -> {
            List<MarketModels.FlowPoint> pts = state.data == null ? List.of() : state.data;
            List<MarketModels.SeriesPoint> series = new ArrayList<>();
            for (MarketModels.FlowPoint p : pts) series.add(new MarketModels.SeriesPoint(p.time, p.main));
            binding.chartFlow.setSeries(List.of(new LineChartView.Series(series, Ui.accentColor(this), "主力净流入")));
            secFlow.update(state, !series.isEmpty(), binding.chartFlow);
        }, force);
    }

    private void loadFlowSnapshot(boolean force) {
        services().stock().capitalFlowSnapshot(code, state -> {
            StockModels.CapitalFlowSnapshot snap = state.data;
            boolean has = snap != null;
            if (has) {
                binding.tvFlowSnapshot.setText(
                    "超大单 净流入 " + Format.fmtMoney(snap.superLarge.net) + "（流入 " + Format.fmtMoney(snap.superLarge.inflow)
                        + " / 流出 " + Format.fmtMoney(snap.superLarge.outflow) + "）\n"
                        + "大单 净流入 " + Format.fmtMoney(snap.large.net) + "（流入 " + Format.fmtMoney(snap.large.inflow)
                        + " / 流出 " + Format.fmtMoney(snap.large.outflow) + "）\n"
                        + "中单 净流入 " + Format.fmtMoney(snap.medium.net) + " · 小单 净流入 " + Format.fmtMoney(snap.small.net)
                        + (snap.time != null ? "\n快照时间 " + Format.fmtDateTime(snap.time) : ""));
            }
            secFlowSnap.update(state, has, binding.tvFlowSnapshot);
        }, force);
    }

    private void loadFlowHist(boolean force) {
        services().stock().capitalFlowHistorical(code, state -> {
            List<MarketModels.FlowPoint> pts = state.data == null ? List.of() : state.data;
            List<MarketModels.SeriesPoint> series = new ArrayList<>();
            for (MarketModels.FlowPoint p : pts) series.add(new MarketModels.SeriesPoint(p.time, p.main));
            binding.chartFlowHist.setSeries(List.of(new LineChartView.Series(series, Ui.accent2Color(this), "主力净流入")));
            secFlowHist.update(state, !series.isEmpty(), binding.chartFlowHist);
        }, force);
    }

    private void loadValuation(boolean force) {
        services().stock().valuation(code, state -> {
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
            adValuation.setRows(rows);
            secValuation.update(state, !rows.isEmpty(), binding.listValuation);
        }, force);
    }

    private void loadFinIndicators(String report, boolean force) {
        services().stock().finIndicators(code, report, state -> {
            List<StockModels.FinIndicator> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (StockModels.FinIndicator f : list) {
                String right = f.value != null ? Format.fmtNum(f.value) + (f.unit == null ? "" : f.unit) : "--";
                DisplayRow r = new DisplayRow(f.name, f.report + (f.yoy != null ? " · 同比 " + Format.fmtPct(f.yoy) : ""),
                    right, f.yoy == null ? DisplayRow.Tone.NEUTRAL : DisplayRow.toneOf(f.yoy));
                r.tag = f;
                rows.add(r);
            }
            adFinInd.setRows(rows);
            secFinInd.update(state, !rows.isEmpty(), binding.listFinIndicators);
        }, force);
    }

    private void loadStatements(boolean force) {
        services().stock().statements(code, statementKind, state -> {
            List<StockModels.StatementRow> list = state.data == null ? List.of() : state.data;
            adStmt.setRows(statementRows(list));
            secStmt.update(state, !list.isEmpty(), binding.listStatements);
        }, force);
    }

    private void loadStatementsBatch() {
        String text = binding.etCompareCodes.getText() == null ? "" : binding.etCompareCodes.getText().toString().trim();
        if (text.isEmpty()) {
            Ui.toast(this, "请输入代码");
            return;
        }
        List<String> codes = new ArrayList<>();
        for (String part : text.split("[,，\\s]+")) {
            String c = part.trim().toUpperCase();
            if (!c.isEmpty() && !codes.contains(c)) codes.add(c);
        }
        if (codes.size() > 10) {
            Ui.toast(this, "最多对比 10 只股票");
            codes = codes.subList(0, 10);
        }
        services().stock().statementsBatch(codes, statementKind, "quarterly", 4, state -> {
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
            adStmtBatch.setRows(rows);
            secStmtBatch.update(state, !rows.isEmpty(), binding.listStatementsBatch);
        }, false);
    }

    private List<DisplayRow> statementRows(List<StockModels.StatementRow> rowsData) {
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

    private void loadSectors(boolean force) {
        services().stock().sectorMembership(code, state -> {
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
            adSectors.setRows(rows);
            secSectors.update(state, !rows.isEmpty(), binding.listSectors);
        }, force);
    }

    private void loadNotices(boolean force) {
        services().stock().notices(code, state -> {
            List<NewsModels.NoticeRow> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (NewsModels.NoticeRow n : list) {
                DisplayRow r = new DisplayRow(n.title, n.date + " · " + n.type, n.date, DisplayRow.Tone.NEUTRAL);
                r.tag = n;
                r.footer = "序号 " + n.seq;
                rows.add(r);
            }
            adNotices.setRows(rows);
            secNotices.update(state, !rows.isEmpty(), binding.listNotices);
        }, force);
    }

    private void loadTimeline(boolean force) {
        services().stock().timeline(code, state -> {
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
            adTimeline.setRows(rows);
            secTimeline.update(state, !rows.isEmpty(), binding.listTimeline);
        }, force);
    }

    private void loadHfIntraday(boolean force) {
        String date = CalendarDomain.isoDate(0);
        services().stock().highFrequencyIntraday(code, date, state -> {
            List<MarketModels.TickPoint> pts = state.data == null ? List.of() : state.data;
            List<MarketModels.SeriesPoint> price = new ArrayList<>();
            List<MarketModels.SeriesPoint> avg = new ArrayList<>();
            for (MarketModels.TickPoint p : pts) {
                price.add(new MarketModels.SeriesPoint(p.time, p.price));
                if (p.avgPrice != 0) avg.add(new MarketModels.SeriesPoint(p.time, p.avgPrice));
            }
            List<LineChartView.Series> series = new ArrayList<>();
            series.add(new LineChartView.Series(price, Ui.accentColor(this), "价格"));
            if (!avg.isEmpty()) series.add(new LineChartView.Series(avg, Ui.goldColor(this), "均价"));
            binding.chartHfIntraday.setSeries(series);
            secHfIntraday.update(state, !pts.isEmpty(), binding.chartHfIntraday);
        }, force);
    }

    private void loadHfHist(boolean force) {
        services().stock().highFrequencyHistorical(code, state -> {
            List<MarketModels.Candle> list = state.data == null ? List.of() : state.data;
            adHfHist.setRows(candleRows(list));
            secHfHist.update(state, !list.isEmpty(), binding.listHfHist);
        }, force);
    }

    private void loadAnomaly(boolean force) {
        services().stock().abnormal(code, state -> {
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
            adAnomaly.setRows(rows);
            secAnomaly.update(state, !rows.isEmpty(), binding.listAnomaly);
        }, force);
    }

    private void loadInstitution(boolean force) {
        services().stock().institution(code, state -> {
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
            adInstitution.setRows(rows);
            secInstitution.update(state, !rows.isEmpty(), binding.listInstitution);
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

    static String candleInfo(MarketModels.Candle c) {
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

    /** 供公告页复用的 PDF 落盘打开（Web 端由 PDF.js 渲染内嵌，此处用系统阅读器打开缓存文件）。 */
    public static void openPdfBytes(android.content.Context context, byte[] bytes, String seq) {
        try {
            File dir = new File(context.getCacheDir(), "notice-pdf");
            if (!dir.exists()) dir.mkdirs();
            File out = new File(dir, "notice-" + (seq == null || seq.isEmpty() ? "doc" : seq.replaceAll("[^A-Za-z0-9_-]", "_")) + ".pdf");
            try (FileOutputStream fos = new FileOutputStream(out)) {
                fos.write(bytes);
            }
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(androidx.core.content.FileProvider.getUriForFile(context, context.getPackageName() + ".fileprovider", out), "application/pdf");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            context.startActivity(intent);
        } catch (Exception e) {
            Ui.toast(context, "无法打开 PDF，请在浏览器打开公告页");
        }
    }
}
