package com.finaceplay.android.feature.fund;

import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;

import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.finaceplay.android.core.data.FundRepository;
import com.finaceplay.android.core.common.Format;
import com.finaceplay.android.core.datastore.FinancePrefs;
import com.finaceplay.android.core.model.FundModels;
import com.finaceplay.android.core.model.MarketModels;
import com.finaceplay.android.core.model.NewsModels;
import com.finaceplay.android.core.ui.DisplayRow;
import com.finaceplay.android.core.ui.FinanceActivity;
import com.finaceplay.android.core.ui.LineChartView;
import com.finaceplay.android.core.ui.RowAdapter;
import com.finaceplay.android.core.ui.SectionView;
import com.finaceplay.android.core.ui.Ui;
import com.finaceplay.android.feature.fund.databinding.ActivityFundDetailBinding;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 基金详情（对应 Web `/fund/[code]` 十标签）：概况（资料/费率/交易规则/资讯/公司）、
 * 收益走势（区间净值、收益排名、最大回撤、RSI）、场内行情（快照/五年日 K/多 ETF 对比）、
 * 股/债独立报告期持仓、资产与行业配置、持有人与结构、分红、基金经理（经历/风格/业绩）、
 * 财务三表与诊断评分、在线指标策略回测。
 */
public final class FundDetailActivity extends FinanceActivity {
    private ActivityFundDetailBinding binding;
    private String code = "";
    private String displayName = "";
    private String navRange = "hyear";
    private String finKind = "income";
    private final Set<String> loadedTabs = new HashSet<>();
    private SectionView secHeader, secProfile, secNews, secNav, secReturns, secDrawdowns, secRsi;
    private SectionView secEtfQuote, secEtfKline, secEtfCompare, secStockHold, secBondHold;
    private SectionView secIndHist;
    private final java.util.List<String[]> btIndicators = new ArrayList<>();
    private static final String[] BT_FREQS = {"WEEKLY", "MONTHLY"};
    private SectionView secAlloc, secAllocHist, secIndustry, secHolders, secHolderStruct, secDividends;
    private SectionView secManagers, secMgrExp, secMgrStyle, secMgrPerf, secMgrDetail, secFinTables, secDiag;
    private SectionView secBtForm, secBtChart, secBtTrades;
    private RowAdapter adProfile, adNews, adReturns, adDrawdowns, adEtfQuote, adStockHold, adBondHold;
    private RowAdapter adAlloc, adIndustry, adHolders, adHolderStruct, adDividends, adManagers, adMgrDetail, adFinTables, adDiag, adBtTrades;
    private final List<FundModels.FundReportDateOption> stockDateOptions = new ArrayList<>();
    private final List<FundModels.FundReportDateOption> bondDateOptions = new ArrayList<>();
    private String companyId = "";
    private String selectedManagerId = "";
    private FundModels.FundProfile profile;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityFundDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        code = extraCode().toUpperCase();
        displayName = extraTitle();
        setupToolbar(displayName.isEmpty() ? "基金详情" : displayName);

        secHeader = SectionView.of(binding.cardFundHeader);
        secProfile = SectionView.of(binding.cardFundProfile);
        secNews = SectionView.of(binding.cardFundNews);
        secNav = SectionView.of(binding.cardFundNav);
        secReturns = SectionView.of(binding.cardFundReturns);
        secDrawdowns = SectionView.of(binding.cardFundDrawdowns);
        secRsi = SectionView.of(binding.cardFundRsi);
        secIndHist = SectionView.of(binding.cardFundIndHist);
        secEtfQuote = SectionView.of(binding.cardEtfQuote);
        secEtfKline = SectionView.of(binding.cardEtfKline);
        secEtfCompare = SectionView.of(binding.cardEtfCompare);
        secStockHold = SectionView.of(binding.cardStockHoldings);
        secBondHold = SectionView.of(binding.cardBondHoldings);
        secAlloc = SectionView.of(binding.cardAlloc);
        secAllocHist = SectionView.of(binding.cardAllocHistory);
        secIndustry = SectionView.of(binding.cardIndustry);
        secHolders = SectionView.of(binding.cardHolders);
        secHolderStruct = SectionView.of(binding.cardHolderStructure);
        secDividends = SectionView.of(binding.cardDividends);
        secManagers = SectionView.of(binding.cardManagers);
        secMgrExp = SectionView.of(binding.cardManagerExperience);
        secMgrStyle = SectionView.of(binding.cardManagerStyle);
        secMgrPerf = SectionView.of(binding.cardManagerPerf);
        secMgrDetail = SectionView.of(binding.cardManagerDetail);
        secFinTables = SectionView.of(binding.cardFinTables);
        secDiag = SectionView.of(binding.cardDiagnostics);
        secBtForm = SectionView.of(binding.cardBacktestForm);
        secBtChart = SectionView.of(binding.cardBacktestChart);
        secBtTrades = SectionView.of(binding.cardBacktestTrades);

        adProfile = new RowAdapter();
        adNews = new RowAdapter((row, pos) -> {
            if (row.tag instanceof NewsModels.NewsItem n) navigator.openArticle(this, n.id, n.url, n.title);
        });
        adReturns = new RowAdapter();
        adDrawdowns = new RowAdapter();
        adEtfQuote = new RowAdapter();
        adStockHold = new RowAdapter((row, pos) -> {
            if (row.tag instanceof FundModels.HoldingRow h && !h.thscode.isEmpty()) navigator.openStock(this, h.thscode, h.thscode);
        });
        adBondHold = new RowAdapter();
        adAlloc = new RowAdapter();
        adIndustry = new RowAdapter();
        adHolders = new RowAdapter();
        adHolderStruct = new RowAdapter();
        adDividends = new RowAdapter();
        adManagers = new RowAdapter((row, pos) -> {
            if (row.tag instanceof FundModels.ManagerInfo m) selectManager(m.managerId);
            else if (row.tag instanceof FundModels.ManagerBrief b) selectManager(b.managerId);
        });
        adMgrDetail = new RowAdapter();
        adFinTables = new RowAdapter();
        adDiag = new RowAdapter();
        adBtTrades = new RowAdapter();

        setupList(binding.listFundProfile, adProfile);
        setupList(binding.listFundNews, adNews);
        setupList(binding.listReturns, adReturns);
        setupList(binding.listDrawdowns, adDrawdowns);
        setupList(binding.listEtfQuote, adEtfQuote);
        setupList(binding.listStockHoldings, adStockHold);
        setupList(binding.listBondHoldings, adBondHold);
        setupList(binding.listAlloc, adAlloc);
        setupList(binding.listIndustry, adIndustry);
        setupList(binding.listHolders, adHolders);
        setupList(binding.listHolderStructure, adHolderStruct);
        setupList(binding.listDividends, adDividends);
        setupList(binding.listManagers, adManagers);
        setupList(binding.listManagerDetail, adMgrDetail);
        setupList(binding.listFinTables, adFinTables);
        setupList(binding.listDiagnostics, adDiag);
        setupList(binding.listBtTrades, adBtTrades);

        binding.spinnerStockDates.setOnItemSelectedListener(simpleSpinner(pos -> loadStockHistoryAt(pos)));
        binding.spinnerBondDates.setOnItemSelectedListener(simpleSpinner(pos -> loadBondHistoryAt(pos)));

        binding.chipFundTabs.setOnCheckedStateChangeListener((group, ids) -> {
            if (!ids.isEmpty()) switchTab(ids.get(0));
        });
        binding.chipNavRange.setOnCheckedStateChangeListener((group, ids) -> {
            if (ids.isEmpty()) return;
            int id = ids.get(0);
            navRange = id == binding.chipRangeWeek.getId() ? "week"
                : id == binding.chipRangeMonth.getId() ? "month"
                : id == binding.chipRange3m.getId() ? "tmonth"
                : id == binding.chipRange1y.getId() ? "year"
                : id == binding.chipRange3y.getId() ? "tyear"
                : id == binding.chipRange5y.getId() ? "fyear"
                : id == binding.chipRangeFyear.getId() ? "fyear" : "hyear";
            loadNav(false);
        });
        binding.chipFinKind.setOnCheckedStateChangeListener((group, ids) -> {
            if (ids.isEmpty()) return;
            int id = ids.get(0);
            finKind = id == binding.chipFinBalance.getId() ? "balance"
                : id == binding.chipFinIndicators.getId() ? "indicators" : "income";
            loadFinTables(false);
        });

        binding.btnFundWatchlist.setOnClickListener(v -> {
            boolean added = FinancePrefs.toggleWatchlist(this, code);
            Ui.toast(this, added ? "已加入自选" : "已移出自选");
            updateWatchlistButton();
        });
        binding.tvFundCompanyLink.setOnClickListener(v -> loadCompany());
        binding.btnEtfCompare.setOnClickListener(v -> loadEtfCompare());
        binding.spBtBuyOp.setAdapter(new ArrayAdapter<>(this,
            com.finaceplay.android.core.designsystem.R.layout.fp_spinner_item, java.util.List.of(">")));
        binding.spBtSellOp.setAdapter(new ArrayAdapter<>(this,
            com.finaceplay.android.core.designsystem.R.layout.fp_spinner_item, java.util.List.of("<")));
        binding.spBtFreq.setAdapter(new ArrayAdapter<>(this,
            com.finaceplay.android.core.designsystem.R.layout.fp_spinner_item,
            java.util.List.of("每周 (WEEKLY)", "每月 (MONTHLY)")));
        binding.spBtIndicator.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                selectBtIndicator(position);
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) { }
        });
        binding.btnBtRun.setOnClickListener(v -> runBacktest());
        binding.chartEtfKline.setOnCandleSelected((candle, index) ->
            binding.tvEtfKlineNote.setText("K线 " + Ui.candleInfo(candle)));

        binding.refreshLayout.setOnRefreshListener(() -> {
            loadedTabs.clear();
            loadProfile(true);
            loadActiveTab(true);
            binding.refreshLayout.setRefreshing(false);
        });

        binding.tvFundName.setText(displayName.isEmpty() ? code : displayName);
        binding.tvFundCode.setText(code);
        updateWatchlistButton();
        loadProfile(false);
        loadActiveTab(false);
    }

    private android.widget.AdapterView.OnItemSelectedListener simpleSpinner(java.util.function.IntConsumer onSelect) {
        return new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                onSelect.accept(position);
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) { }
        };
    }

    private void setupList(androidx.recyclerview.widget.RecyclerView rv, RowAdapter adapter) {
        rv.setLayoutManager(new LinearLayoutManager(this));
        rv.setNestedScrollingEnabled(false);
        rv.setAdapter(adapter);
    }

    private void updateWatchlistButton() {
        binding.btnFundWatchlist.setText(FinancePrefs.hasWatchlist(this, code) ? "★ 已自选（点击移除）" : "☆ 加入自选");
    }

    private void switchTab(int chipId) {
        binding.secFundOverview.setVisibility(chipId == binding.tabFundOverview.getId() ? View.VISIBLE : View.GONE);
        binding.secFundPerf.setVisibility(chipId == binding.tabFundPerf.getId() ? View.VISIBLE : View.GONE);
        binding.secFundMarket.setVisibility(chipId == binding.tabFundMarket.getId() ? View.VISIBLE : View.GONE);
        binding.secFundHoldings.setVisibility(chipId == binding.tabFundHoldings.getId() ? View.VISIBLE : View.GONE);
        binding.secFundAlloc.setVisibility(chipId == binding.tabFundAlloc.getId() ? View.VISIBLE : View.GONE);
        binding.secFundHolders.setVisibility(chipId == binding.tabFundHolders.getId() ? View.VISIBLE : View.GONE);
        binding.secFundDividend.setVisibility(chipId == binding.tabFundDividend.getId() ? View.VISIBLE : View.GONE);
        binding.secFundManager.setVisibility(chipId == binding.tabFundManager.getId() ? View.VISIBLE : View.GONE);
        binding.secFundFinancial.setVisibility(chipId == binding.tabFundFinancial.getId() ? View.VISIBLE : View.GONE);
        binding.secFundBacktest.setVisibility(chipId == binding.tabFundBacktest.getId() ? View.VISIBLE : View.GONE);
        loadActiveTab(false);
    }

    private void loadActiveTab(boolean force) {
        if (binding.secFundOverview.getVisibility() == View.VISIBLE) {
            if (force || loadedTabs.add("overview")) {
                loadNews(force);
                renderProfileRows(profile);
            }
        } else if (binding.secFundPerf.getVisibility() == View.VISIBLE) {
            if (force || loadedTabs.add("perf")) {
                loadNav(force);
                loadIndicatorsHistorical(force);
                loadReturns(force);
                loadDrawdowns(force);
                loadRsi(force);
            }
        } else if (binding.secFundMarket.getVisibility() == View.VISIBLE) {
            if (force || loadedTabs.add("market")) {
                loadEtfQuote(force);
                loadEtfKline(force);
            }
        } else if (binding.secFundHoldings.getVisibility() == View.VISIBLE) {
            if (force || loadedTabs.add("holdings")) {
                loadHoldings(force);
            }
        } else if (binding.secFundAlloc.getVisibility() == View.VISIBLE) {
            if (force || loadedTabs.add("alloc")) {
                loadAlloc(force);
                loadIndustry(force);
                loadAllocHistory(force);
            }
        } else if (binding.secFundHolders.getVisibility() == View.VISIBLE) {
            if (force || loadedTabs.add("holders")) {
                loadHolders(force);
            }
        } else if (binding.secFundDividend.getVisibility() == View.VISIBLE) {
            if (force || loadedTabs.add("dividend")) loadDividends(force);
        } else if (binding.secFundManager.getVisibility() == View.VISIBLE) {
            if (force || loadedTabs.add("manager")) loadManagersTab(force);
        } else if (binding.secFundFinancial.getVisibility() == View.VISIBLE) {
            if (force || loadedTabs.add("financial")) {
                loadFinTables(force);
                loadDiagnostics(force);
            }
        } else if (binding.secFundBacktest.getVisibility() == View.VISIBLE) {
            if (force || loadedTabs.add("backtest")) loadBacktestIndicatorsHint();
        }
    }

    private void loadProfile(boolean force) {
        services().fund().profile(code, state -> {
            profile = state.data;
            boolean has = profile != null && (profile.name != null && !profile.name.isEmpty() || profile.thscode != null && !profile.thscode.isEmpty());
            if (profile != null) {
                if (!profile.name.isEmpty()) {
                    displayName = profile.name;
                    binding.tvFundName.setText(profile.name);
                    if (getSupportActionBar() != null) getSupportActionBar().setTitle(profile.name);
                }
                binding.tvFundType.setText(dash(profile.fundType));
                binding.tvFundEstablish.setText(dash(profile.establishDate));
                binding.tvFundManager.setText(dash(profile.manager));
                binding.tvFundCompany.setText(dash(profile.companyName));
                binding.tvFundCustodian.setText(dash(profile.custodian));
                binding.tvFundBenchmark.setText(dash(profile.benchmark));
                binding.tvFundTracking.setText(dash(profile.trackingError));
                binding.tvFundRisk.setText(dash(profile.riskLevel));
                binding.tvFundScale.setText(Format.fmtMoney(profile.fundScale));
                binding.tvFundUnitnav.setText(Format.fmtPrice(profile.unitNav));
                binding.tvFundPurchase.setText(dash(profile.purchase));
                binding.tvFundDividend.setText(dash(profile.dividend));
                companyId = profile.companyId == null ? "" : profile.companyId;
                renderProfileRows(profile);
                if (selectedManagerId.isEmpty() && profile.managerList != null && !profile.managerList.isEmpty()) {
                    selectedManagerId = profile.managerList.get(0).managerId;
                }
            }
            secHeader.update(state, has);
        }, force);
    }

    private void renderProfileRows(FundModels.FundProfile p) {
        if (p == null) return;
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
        adProfile.setRows(rows);
        secProfile.setSimpleBadge(rows.size() + " 条");
    }

    private void loadNews(boolean force) {
        services().fund().news(code, state -> {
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
            adNews.setRows(rows);
            secNews.update(state, !rows.isEmpty(), binding.listFundNews);
        }, force);
    }

    private void loadNav(boolean force) {
        services().fund().nav(code, navRange, state -> {
            List<FundModels.NavPoint> pts = state.data == null ? List.of() : state.data;
            List<MarketModels.SeriesPoint> unit = new ArrayList<>();
            List<MarketModels.SeriesPoint> adj = new ArrayList<>();
            FundModels.NavPoint last = null;
            for (FundModels.NavPoint p : pts) {
                unit.add(new MarketModels.SeriesPoint(p.time, p.unitNav));
                if (p.adjNav != 0) adj.add(new MarketModels.SeriesPoint(p.time, p.adjNav));
                last = p;
            }
            List<LineChartView.Series> series = new ArrayList<>();
            series.add(new LineChartView.Series(unit, Ui.accentColor(this), "单位净值"));
            if (!adj.isEmpty()) series.add(new LineChartView.Series(adj, Ui.accent2Color(this), "复权净值"));
            binding.chartNav.setSeries(series);
            binding.tvNavNote.setText(last == null ? "" : "最新单位净值 " + Format.fmtPrice(last.unitNav)
                + " · 复权 " + Format.fmtPrice(last.adjNav) + " · 日期 " + Format.fmtDate(last.time));
            secNav.update(state, !pts.isEmpty(), binding.chartNav);
        }, force);
    }

    private void loadReturns(boolean force) {
        services().fund().returns(code, state -> {
            List<FundModels.ReturnRow> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (FundModels.ReturnRow r0 : list) {
                DisplayRow r = new DisplayRow(r0.label, r0.range,
                    Format.fmtPct(r0.value), DisplayRow.toneOf(r0.value));
                r.footer = "排名 " + dashNum(r0.rank) + " / " + dashNum(r0.total);
                rows.add(r);
            }
            adReturns.setRows(rows);
            secReturns.update(state, !rows.isEmpty(), binding.listReturns);
        }, force);
    }

    private void loadDrawdowns(boolean force) {
        services().fund().drawdowns(code, state -> {
            List<FundModels.ReturnRow> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (FundModels.ReturnRow r0 : list) {
                DisplayRow r = new DisplayRow(r0.label, r0.range,
                    Format.fmtPct(r0.value), DisplayRow.Tone.DOWN);
                rows.add(r);
            }
            adDrawdowns.setRows(rows);
            secDrawdowns.update(state, !rows.isEmpty(), binding.listDrawdowns);
        }, force);
    }

    /** 历史行情衍生指标（最新一期数值字段），与 Web 业绩 Tab 展示一致。 */
    private void loadIndicatorsHistorical(boolean force) {
        services().fund().indicatorsHistorical(code, state -> {
            java.util.List<JsonElement> items = state.data;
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
                binding.tvFundIndHist.setText(sb.length() > 0 ? sb.toString() : "最新一期无数值指标");
                has = sb.length() > 0;
            }
            secIndHist.update(state, has, binding.tvFundIndHist);
        }, force);
    }

    private void loadRsi(boolean force) {
        services().fund().navVolatility(List.of(code), state -> {
            Double rsi = null;
            if (state.data != null && !state.data.isEmpty()) rsi = state.data.get(0).rsi;
            binding.tvRsiText.setText(rsi == null ? "暂无 RSI（上游未返回）" : "最新净值波动 RSI（0~1 原值） " + Format.fmtNum(rsi, 4));
            secRsi.update(state, rsi != null, binding.chartRsi);
            if (rsi != null) {
                binding.chartRsi.setSeries(List.of(new LineChartView.Series(
                    List.of(new MarketModels.SeriesPoint(System.currentTimeMillis(), rsi)),
                    Ui.goldColor(this), "RSI")));
            }
        }, force);
    }

    private void loadEtfQuote(boolean force) {
        services().fund().marketQuote(code, state -> {
            List<MarketModels.Quote> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (MarketModels.Quote q : list) rows.add(DisplayRow.quote(q));
            adEtfQuote.setRows(rows);
            secEtfQuote.update(state, !rows.isEmpty(), binding.listEtfQuote);
        }, force);
    }

    private void loadEtfKline(boolean force) {
        services().fund().kline(code, state -> {
            List<MarketModels.Candle> candles = state.data == null ? List.of() : state.data;
            binding.chartEtfKline.setCandles(candles);
            if (!candles.isEmpty()) {
                MarketModels.Candle last = candles.get(candles.size() - 1);
                binding.tvEtfKlineNote.setText("K线 " + Ui.candleInfo(last));
            }
            secEtfKline.update(state, !candles.isEmpty(), binding.chartEtfKline);
        }, force);
    }

    private void loadEtfCompare() {
        String text = binding.etEtfCompare.getText() == null ? "" : binding.etEtfCompare.getText().toString().trim();
        List<String> codes = new ArrayList<>();
        for (String part : text.split("[,，\\s]+")) {
            String c = part.trim().toUpperCase();
            if (!c.isEmpty() && !codes.contains(c)) codes.add(c);
        }
        if (codes.size() > 10) codes = codes.subList(0, 10);
        if (codes.isEmpty()) {
            Ui.toast(this, "请输入场内 ETF 代码");
            return;
        }
        int rangeDays = 365;
        final List<String> etfCodes = codes;
        services().fund().klineBatch(etfCodes, rangeDays, state -> {
            Map<String, List<MarketModels.SeriesPoint>> data = state.data == null ? Map.of() : state.data;
            int[] palette = new int[]{Ui.accentColor(this), Ui.upColor(this), Ui.downColor(this), Ui.goldColor(this), Ui.accent2Color(this)};
            List<LineChartView.Series> series = new ArrayList<>();
            int i = 0;
            for (String c : etfCodes) {
                List<MarketModels.SeriesPoint> pts = data.get(c);
                if (pts != null && !pts.isEmpty()) series.add(new LineChartView.Series(pts, palette[i % palette.length], c));
                i++;
            }
            binding.chartEtfCompare.setSeries(series);
            secEtfCompare.update(state, !series.isEmpty(), binding.chartEtfCompare);
        }, false);
    }

    private void loadHoldings(boolean force) {
        loadCurrentHoldings(force);
        loadReportDates(force);
    }

    private void loadCurrentHoldings(boolean force) {
        services().fund().holdings(code, state -> {
            List<FundModels.HoldingRow> list = state.data == null ? List.of() : state.data;
            // 当前持仓同时作为股票持仓默认列表展示（报告期切换后由历史接口替换）
            adStockHold.setRows(holdingRows(list));
            secStockHold.update(state, !list.isEmpty(), binding.listStockHoldings);
            binding.tvFundCode.setText(code + (list.isEmpty() ? "" : " · 持仓报告期 " + list.get(0).reportDate));
        }, force);
    }

    private void loadReportDates(boolean force) {
        services().fund().stockReportDates(code, sstate -> {
            stockDateOptions.clear();
            if (sstate.data != null) stockDateOptions.addAll(sstate.data);
            bindDateSpinner(binding.spinnerStockDates, stockDateOptions);
        }, false);
        services().fund().bondReportDates(code, bstate -> {
            bondDateOptions.clear();
            if (bstate.data != null) bondDateOptions.addAll(bstate.data);
            bindDateSpinner(binding.spinnerBondDates, bondDateOptions);
        }, false);
    }

    private void bindDateSpinner(android.widget.Spinner spinner, List<FundModels.FundReportDateOption> options) {
        List<String> labels = new ArrayList<>();
        for (FundModels.FundReportDateOption o : options) {
            labels.add(o.label == null || o.label.isEmpty() ? o.endDate : o.label);
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
    }

    private void loadStockHistoryAt(int position) {
        if (position < 0 || position >= stockDateOptions.size()) return;
        String endDate = stockDateOptions.get(position).endDate;
        services().fund().stockHistory(code, endDate, state -> {
            List<FundModels.HoldingRow> list = state.data == null ? List.of() : state.data;
            adStockHold.setRows(holdingRows(list));
            secStockHold.update(state, !list.isEmpty(), binding.listStockHoldings);
        }, false);
    }

    private void loadBondHistoryAt(int position) {
        if (position < 0 || position >= bondDateOptions.size()) return;
        String endDate = bondDateOptions.get(position).endDate;
        services().fund().bondHistory(code, endDate, state -> {
            List<FundModels.HoldingRow> list = state.data == null ? List.of() : state.data;
            adBondHold.setRows(holdingRows(list));
            secBondHold.update(state, !list.isEmpty(), binding.listBondHoldings);
        }, false);
    }

    private List<DisplayRow> holdingRows(List<FundModels.HoldingRow> list) {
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
        services().fund().alloc(code, state -> {
            List<FundModels.AllocItem> list = state.data == null ? List.of() : state.data;
            int[] palette = new int[]{Ui.accentColor(this), Ui.accent2Color(this), Ui.upColor(this), Ui.downColor(this), Ui.goldColor(this), Ui.textTertiary(this)};
            List<com.finaceplay.android.core.ui.DonutChartView.Segment> segs = new ArrayList<>();
            StringBuilder sb = new StringBuilder();
            int i = 0;
            for (FundModels.AllocItem a : list) {
                segs.add(new com.finaceplay.android.core.ui.DonutChartView.Segment(a.name, a.value, palette[i++ % palette.length]));
                if (sb.length() > 0) sb.append(" · ");
                sb.append(a.name).append(" ").append(Format.fmtPct(a.value));
            }
            binding.donutAlloc.setSegments(segs);
            binding.tvAllocText.setText(sb.toString());
            List<DisplayRow> rows = new ArrayList<>();
            for (FundModels.AllocItem a : list) {
                DisplayRow r = new DisplayRow(a.name, "", Format.fmtPct(a.value), DisplayRow.Tone.NEUTRAL);
                if (a.change != null) r.footer = "变动 " + Format.fmtPct(a.change);
                rows.add(r);
            }
            adAlloc.setRows(rows);
            secAlloc.update(state, !list.isEmpty(), binding.donutAlloc);
        }, force);
    }

    private void loadAllocHistory(boolean force) {
        services().fund().allocHistory(code, state -> {
            List<FundModels.AllocHistoryPoint> pts = state.data == null ? List.of() : state.data;
            List<MarketModels.SeriesPoint> stock = new ArrayList<>();
            List<MarketModels.SeriesPoint> bond = new ArrayList<>();
            for (FundModels.AllocHistoryPoint p : pts) {
                stock.add(new MarketModels.SeriesPoint(p.time, p.stock));
                bond.add(new MarketModels.SeriesPoint(p.time, p.bond));
            }
            List<LineChartView.Series> series = new ArrayList<>();
            series.add(new LineChartView.Series(stock, Ui.accentColor(this), "股票"));
            series.add(new LineChartView.Series(bond, Ui.accent2Color(this), "债券"));
            binding.chartAllocHistory.setSeries(series);
            secAllocHist.update(state, !pts.isEmpty(), binding.chartAllocHistory);
        }, force);
    }

    private void loadIndustry(boolean force) {
        services().fund().industry(code, state -> {
            List<FundModels.AllocItem> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (FundModels.AllocItem a : list) {
                DisplayRow r = new DisplayRow(a.name, "", Format.fmtPct(a.value), DisplayRow.Tone.ACCENT);
                if (a.change != null) r.footer = "变动 " + Format.fmtPct(a.change);
                rows.add(r);
            }
            adIndustry.setRows(rows);
            secIndustry.update(state, !rows.isEmpty(), binding.listIndustry);
        }, force);
    }

    private void loadHolders(boolean force) {
        services().fund().holders(code, state -> {
            List<FundModels.HolderRow> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (FundModels.HolderRow h : list) {
                DisplayRow r = new DisplayRow(h.holderName, h.holderType + " · " + h.reportDate,
                    Format.fmtPct(h.weight), DisplayRow.Tone.ACCENT);
                r.footer = "持股 " + Format.fmtNum(h.shares, 0);
                rows.add(r);
            }
            adHolders.setRows(rows);
            secHolders.update(state, !rows.isEmpty(), binding.listHolders);
        }, force);
        services().fund().holderStructure(code, state -> {
            List<FundModels.HolderStructure> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (FundModels.HolderStructure s : list) {
                DisplayRow r = new DisplayRow(s.date, "户数 " + Format.fmtNum(s.holderCount, 0),
                    "机构 " + Format.fmtPct(s.instPct), DisplayRow.Tone.NEUTRAL);
                r.footer = "个人 " + Format.fmtPct(s.retailPct) + " · 人均持有 " + Format.fmtNum(s.avgShare, 0);
                rows.add(r);
            }
            adHolderStruct.setRows(rows);
            secHolderStruct.update(state, !rows.isEmpty(), binding.listHolderStructure);
        }, force);
    }

    private void loadDividends(boolean force) {
        services().fund().dividends(code, state -> {
            List<FundModels.DivRow> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (FundModels.DivRow d : list) {
                DisplayRow r = new DisplayRow(d.date, d.type + " · " + dash(d.status),
                    Format.fmtNum(d.value, 4), DisplayRow.Tone.NEUTRAL);
                r.footer = "登记日 " + dash(d.registrationDate);
                rows.add(r);
            }
            adDividends.setRows(rows);
            secDividends.update(state, !rows.isEmpty(), binding.listDividends);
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
        adManagers.setRows(rows);
        secManagers.setSimpleBadge(rows.size() + " 位");
        if (!selectedManagerId.isEmpty()) loadManagerDetail(selectedManagerId, force);
    }

    private void selectManager(String managerId) {
        if (managerId == null || managerId.isEmpty()) return;
        selectedManagerId = managerId;
        loadManagerDetail(managerId, false);
    }

    private void loadManagerDetail(String managerId, boolean force) {
        services().fund().managerDetail(managerId, state -> {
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
            adMgrDetail.setRows(rows);
            secMgrDetail.update(state, !rows.isEmpty(), binding.listManagerDetail);
        }, force);
        services().fund().managerExperience(managerId, state -> {
            FundRepository.ManagerExperience exp = state.data;
            if (exp != null) {
                StringBuilder sb = new StringBuilder();
                if (!exp.awards.isEmpty()) sb.append("获奖：").append(String.join("；", exp.awards)).append("\n");
                if (!exp.heavyLines.isEmpty()) sb.append("重仓资产：\n").append(String.join("\n", exp.heavyLines)).append("\n");
                if (!exp.historyLines.isEmpty()) sb.append("任职历史：\n").append(String.join("\n", exp.historyLines));
                binding.tvManagerExperience.setText(sb.length() == 0 ? "暂无经历数据" : sb.toString());
            }
            secMgrExp.update(state, exp != null && (!exp.awards.isEmpty() || !exp.historyLines.isEmpty()), binding.tvManagerExperience);
        }, force);
        services().fund().managerStyle(managerId, state -> {
            FundRepository.ManagerStyle st = state.data;
            if (st != null) {
                StringBuilder sb = new StringBuilder();
                sb.append("代表基金：").append(dash(st.repFund)).append("（").append(dash(st.repFundCode)).append("）\n");
                sb.append("管理规模：").append(Format.fmtMoney(st.scale)).append("\n");
                if (!st.idea.isEmpty()) sb.append("投资理念：").append(st.idea).append("\n");
                if (!st.industryLines.isEmpty()) sb.append("行业偏好：\n").append(String.join("\n", st.industryLines));
                binding.tvManagerStyle.setText(sb.toString().trim());
            }
            secMgrStyle.update(state, st != null && !st.repFund.isEmpty(), binding.tvManagerStyle);
        }, force);
        services().fund().managerPerformance(managerId, state -> {
            List<MarketModels.SeriesPoint> pts = state.data == null ? List.of() : state.data;
            binding.chartManagerPerf.setSeries(List.of(new LineChartView.Series(pts, Ui.accentColor(this), "经理累计收益%")));
            secMgrPerf.update(state, !pts.isEmpty(), binding.chartManagerPerf);
        }, force);
    }

    private void loadFinTables(boolean force) {
        services().fund().finTables(code, finKind, state -> {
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
            adFinTables.setRows(rows);
            secFinTables.update(state, !rows.isEmpty(), binding.listFinTables);
        }, force);
    }

    private void loadDiagnostics(boolean force) {
        services().fund().diagnostics(code, state -> {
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
            adDiag.setRows(rows);
            secDiag.update(state, !rows.isEmpty(), binding.listDiagnostics);
        }, force);
    }

    private void loadCompany() {
        if (companyId == null || companyId.isEmpty()) {
            Ui.toast(this, "暂无基金公司信息");
            return;
        }
        services().fund().company(companyId, state -> {
            FundModels.CompanyInfo c = state.data;
            if (c != null && c.name != null && !c.name.isEmpty()) {
                binding.tvFundCompanyLink.setText("基金公司：" + c.name + " · 成立 " + dash(c.establishDate)
                    + " · 旗下 " + Format.fmtNum(c.totalFunds, 0) + " 只 · 规模 " + Format.fmtMoney(c.totalAum));
            }
            secHeader.update(state, c != null && c.name != null && !c.name.isEmpty());
        }, false);
    }

    /** 回测指标列表填充下拉（指标 + 其支持操作符），与 Web BacktestPanel 一致：选中指标后联动买卖操作符默认值。 */
    private void loadBacktestIndicatorsHint() {
        services().fund().backtestIndicators(state -> {
            btIndicators.clear();
            if (state.data != null) btIndicators.addAll(state.data);
            if (!btIndicators.isEmpty()) {
                java.util.List<String> labels = new ArrayList<>();
                for (String[] it : btIndicators) labels.add(it[1] + " (" + it[0] + ")");
                binding.spBtIndicator.setAdapter(new ArrayAdapter<>(this,
                    com.finaceplay.android.core.designsystem.R.layout.fp_spinner_item, labels));
                selectBtIndicator(0);
            }
            secBtForm.setSimpleBadge(state.data == null ? "待配置" : state.data.size() + " 个指标");
        }, false);
    }

    private void selectBtIndicator(int position) {
        if (position < 0 || position >= btIndicators.size()) return;
        String[] it = btIndicators.get(position);
        binding.etBtIndicator.setText(it[0]);
        java.util.List<String> ops = new ArrayList<>();
        for (String op : (it.length > 2 ? it[2] : ">,<").split("/")) {
            if (!op.isEmpty()) ops.add(op);
        }
        if (ops.isEmpty()) ops.add(">");
        binding.spBtBuyOp.setAdapter(new ArrayAdapter<>(this,
            com.finaceplay.android.core.designsystem.R.layout.fp_spinner_item, ops));
        binding.spBtSellOp.setAdapter(new ArrayAdapter<>(this,
            com.finaceplay.android.core.designsystem.R.layout.fp_spinner_item, ops));
        binding.spBtBuyOp.setSelection(0);
        binding.spBtSellOp.setSelection(Math.min(1, ops.size() - 1));
    }

    private static String spinnerText(android.widget.Spinner sp, String fallback) {
        Object sel = sp.getSelectedItem();
        return sel == null ? fallback : sel.toString();
    }

    private void runBacktest() {
        String indText = binding.etBtIndicator.getText() == null ? "" : binding.etBtIndicator.getText().toString().trim();
        String indCode = indText.isEmpty() ? "rsi_pct" : indText;
        String buyOp = spinnerText(binding.spBtBuyOp, ">");
        String sellOp = spinnerText(binding.spBtSellOp, "<");
        double buyVal;
        double sellVal;
        int maxTimes;
        int perAmount;
        try {
            buyVal = Double.parseDouble(binding.etBtBuyVal.getText().toString().trim());
            sellVal = Double.parseDouble(binding.etBtSellVal.getText().toString().trim());
            maxTimes = Integer.parseInt(binding.etBtMaxTimes.getText().toString().trim());
            perAmount = Integer.parseInt(binding.etBtAmount.getText().toString().trim());
        } catch (Exception e) {
            Ui.toast(this, "请填写有效的买卖条件，次数与金额必须为正整数");
            return;
        }
        if (!Double.isFinite(buyVal) || !Double.isFinite(sellVal) || maxTimes < 1 || perAmount <= 0) {
            Ui.toast(this, "请填写有效的买卖条件，次数与金额必须为正整数");
            return;
        }
        String freq = BT_FREQS[Math.max(0, Math.min(binding.spBtFreq.getSelectedItemPosition(), BT_FREQS.length - 1))];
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
        binding.tvBtMetrics.setText("回测计算中（约 5~25 秒），请稍候…");
        services().fund().backtest(params, state -> {
            FundModels.BacktestData bt = state.data;
            boolean has = bt != null && bt.strategyReturn != null;
            if (bt != null) {
                binding.tvBtMetrics.setText("区间 " + dash(bt.startDate) + " ~ " + dash(bt.endDate)
                    + " · 交易 " + Format.fmtNum(bt.tradeCount, 0) + " 笔\n"
                    + "策略收益 " + Format.fmtPct(bt.strategyReturn) + " · 基金收益 " + Format.fmtPct(bt.fundReturn)
                    + " · 超额 " + Format.fmtPct(bt.excessReturn) + "\n"
                    + "最大回撤 " + Format.fmtPct(bt.maxDrawdown) + " · 胜率 " + Format.fmtPct(bt.winRate));
                binding.chartBacktest.setSeries(List.of(new LineChartView.Series(bt.curve, Ui.accentColor(this), "策略累计收益%")));
                List<DisplayRow> rows = new ArrayList<>();
                for (FundModels.BacktestTrade tr : bt.trades) {
                    DisplayRow r = new DisplayRow(tr.date, tr.type,
                        Format.fmtNum(tr.price, 4),
                        "BUY".equalsIgnoreCase(tr.type) ? DisplayRow.Tone.UP : DisplayRow.Tone.DOWN);
                    r.footer = "金额 " + Format.fmtNum(tr.amount, 0) + " · 份额 " + Format.fmtNum(tr.shares, 2)
                        + (tr.profit != null ? " · 盈亏 " + Format.fmtMoney(tr.profit) : "");
                    rows.add(r);
                }
                adBtTrades.setRows(rows);
                secBtTrades.update(state, !rows.isEmpty(), binding.listBtTrades);
            }
            secBtChart.update(state, has, binding.chartBacktest);
            secBtForm.update(state, has, binding.tvBtMetrics);
        }, true);
    }

    private static String dash(String s) {
        return s == null || s.isEmpty() ? Format.Dash : s;
    }

    private static String dashNum(Double v) {
        return v == null ? Format.Dash : Format.fmtNum(v, 0);
    }
}
