package com.finaceplay.android.feature.fund;

import com.finaceplay.android.core.ui.RoutePaths;

import com.finaceplay.android.core.ui.StockDetailParam;
import com.finaceplay.android.core.ui.ArticleParam;

import io.navcore.router.facade.annotation.Route;

import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;

import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.finaceplay.android.core.data.FundRepository;
import com.finaceplay.android.core.common.Format;
import com.finaceplay.android.core.datastore.FinancePrefs;
import com.finaceplay.android.core.model.FundModels;
import com.finaceplay.android.core.model.MarketModels;
import com.finaceplay.android.core.model.NewsModels;
import com.finaceplay.android.core.ui.DisplayRow;
import com.finaceplay.android.core.ui.FinanceActivity;
import com.finaceplay.android.core.ui.FundDetailParam;
import io.navcore.router.PageParams;
import com.finaceplay.android.core.ui.LineChartView;
import com.finaceplay.android.core.ui.RowAdapter;
import com.finaceplay.android.core.ui.SectionView;
import com.finaceplay.android.core.ui.Ui;
import com.finaceplay.android.feature.fund.databinding.ActivityFundDetailBinding;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 基金详情（对应 Web `/fund/[code]` 十标签）：概况（资料/费率/交易规则/资讯/公司）、
 * 收益走势（区间净值、收益排名、最大回撤、RSI）、场内行情（快照/五年日 K/多 ETF 对比）、
 * 股/债独立报告期持仓、资产与行业配置、持有人与结构、分红、基金经理（经历/风格/业绩）、
 * 财务三表与诊断评分、在线指标策略回测。
 * 页面状态由 FundDetailViewModel 以分区块 UiState 发布，本类只负责渲染与控件事件（与 FundViewModel 同一推广模式）。
 */
@Route(path = RoutePaths.FUND_DETAIL, name = "基金详情")
public final class FundDetailActivity extends FinanceActivity {
    private ActivityFundDetailBinding binding;
    private String code = "";
    private String displayName = "";
    private SectionView secHeader, secProfile, secNews, secNav, secReturns, secDrawdowns, secRsi;
    private SectionView secEtfQuote, secEtfKline, secEtfCompare, secStockHold, secBondHold;
    private SectionView secIndHist;
    private static final String[] BT_FREQS = {"WEEKLY", "MONTHLY"};
    private SectionView secAlloc, secAllocHist, secIndustry, secHolders, secHolderStruct, secDividends;
    private SectionView secManagers, secMgrExp, secMgrStyle, secMgrPerf, secMgrDetail, secFinTables, secDiag;
    private SectionView secBtForm, secBtChart, secBtTrades;
    private RowAdapter adProfile, adNews, adReturns, adDrawdowns, adEtfQuote, adStockHold, adBondHold;
    private RowAdapter adAlloc, adIndustry, adHolders, adHolderStruct, adDividends, adManagers, adMgrDetail, adFinTables, adDiag, adBtTrades;
    private FundDetailViewModel viewModel;
    private int lastStockDateSeq = -1;
    private int lastBondDateSeq = -1;
    private int lastBtIndicatorSeq = -1;
    /** 回测指标镜像（渲染层绑定下拉时同步，供 selectBtIndicator 联动操作符用）。 */
    private final List<String[]> btIndicators = new ArrayList<>();

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityFundDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        FundDetailParam param = PageParams.read(getIntent(), FundDetailParam.class);
        code = (param != null && !param.code.isEmpty() ? param.code : extraCode()).toUpperCase();
        displayName = param != null && !param.title.isEmpty() ? param.title : extraTitle();
        setupToolbar(displayName.isEmpty() ? "基金详情" : displayName);
        viewModel = new ViewModelProvider(this,
            new FundDetailViewModel.Factory(services().fund())).get(FundDetailViewModel.class);
        viewModel.initFund(code);
        viewModel.getState().observe(this, this::render);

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
            if (row.tag instanceof NewsModels.NewsItem n) navigator.openArticle(this, new ArticleParam(n.id, n.url, n.title));
        });
        adReturns = new RowAdapter();
        adDrawdowns = new RowAdapter();
        adEtfQuote = new RowAdapter();
        adStockHold = new RowAdapter((row, pos) -> {
            if (row.tag instanceof FundModels.HoldingRow h && !h.thscode.isEmpty()) navigator.openStockDetail(this, new StockDetailParam(h.thscode, h.thscode, ""));
        });
        adBondHold = new RowAdapter();
        adAlloc = new RowAdapter();
        adIndustry = new RowAdapter();
        adHolders = new RowAdapter();
        adHolderStruct = new RowAdapter();
        adDividends = new RowAdapter();
        adManagers = new RowAdapter((row, pos) -> {
            if (row.tag instanceof FundModels.ManagerInfo m) viewModel.selectManager(m.managerId);
            else if (row.tag instanceof FundModels.ManagerBrief b) viewModel.selectManager(b.managerId);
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

        binding.spinnerStockDates.setOnItemSelectedListener(simpleSpinner(pos -> viewModel.loadStockHistoryAt(pos)));
        binding.spinnerBondDates.setOnItemSelectedListener(simpleSpinner(pos -> viewModel.loadBondHistoryAt(pos)));

        binding.chipFundTabs.setOnCheckedStateChangeListener((group, ids) -> {
            if (!ids.isEmpty()) switchTab(ids.get(0));
        });
        binding.chipNavRange.setOnCheckedStateChangeListener((group, ids) -> {
            if (ids.isEmpty()) return;
            int id = ids.get(0);
            String range = id == binding.chipRangeWeek.getId() ? "week"
                : id == binding.chipRangeMonth.getId() ? "month"
                : id == binding.chipRange3m.getId() ? "tmonth"
                : id == binding.chipRange1y.getId() ? "year"
                : id == binding.chipRange3y.getId() ? "tyear"
                : id == binding.chipRange5y.getId() ? "fyear"
                : id == binding.chipRangeFyear.getId() ? "fyear" : "hyear";
            viewModel.onNavRangeChanged(range);
        });
        binding.chipFinKind.setOnCheckedStateChangeListener((group, ids) -> {
            if (ids.isEmpty()) return;
            int id = ids.get(0);
            String kind = id == binding.chipFinBalance.getId() ? "balance"
                : id == binding.chipFinIndicators.getId() ? "indicators" : "income";
            viewModel.onFinKindChanged(kind);
        });

        binding.btnFundWatchlist.setOnClickListener(v -> {
            boolean added = FinancePrefs.toggleWatchlist(this, code);
            Ui.toast(this, added ? "已加入自选" : "已移出自选");
            updateWatchlistButton();
        });
        binding.tvFundCompanyLink.setOnClickListener(v -> {
            if (!viewModel.hasCompanyId()) Ui.toast(this, "暂无基金公司信息");
            else viewModel.loadCompany();
        });
        binding.btnEtfCompare.setOnClickListener(v -> loadEtfCompareFromInput());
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
            viewModel.refresh();
            binding.refreshLayout.setRefreshing(false);
        });

        binding.tvFundName.setText(displayName.isEmpty() ? code : displayName);
        binding.tvFundCode.setText(code);
        updateWatchlistButton();
        viewModel.start();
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
        String tab;
        if (chipId == binding.tabFundOverview.getId()) tab = "overview";
        else if (chipId == binding.tabFundPerf.getId()) tab = "perf";
        else if (chipId == binding.tabFundMarket.getId()) tab = "market";
        else if (chipId == binding.tabFundHoldings.getId()) tab = "holdings";
        else if (chipId == binding.tabFundAlloc.getId()) tab = "alloc";
        else if (chipId == binding.tabFundHolders.getId()) tab = "holders";
        else if (chipId == binding.tabFundDividend.getId()) tab = "dividend";
        else if (chipId == binding.tabFundManager.getId()) tab = "manager";
        else if (chipId == binding.tabFundFinancial.getId()) tab = "financial";
        else if (chipId == binding.tabFundBacktest.getId()) tab = "backtest";
        else tab = "overview";
        binding.secFundOverview.setVisibility("overview".equals(tab) ? View.VISIBLE : View.GONE);
        binding.secFundPerf.setVisibility("perf".equals(tab) ? View.VISIBLE : View.GONE);
        binding.secFundMarket.setVisibility("market".equals(tab) ? View.VISIBLE : View.GONE);
        binding.secFundHoldings.setVisibility("holdings".equals(tab) ? View.VISIBLE : View.GONE);
        binding.secFundAlloc.setVisibility("alloc".equals(tab) ? View.VISIBLE : View.GONE);
        binding.secFundHolders.setVisibility("holders".equals(tab) ? View.VISIBLE : View.GONE);
        binding.secFundDividend.setVisibility("dividend".equals(tab) ? View.VISIBLE : View.GONE);
        binding.secFundManager.setVisibility("manager".equals(tab) ? View.VISIBLE : View.GONE);
        binding.secFundFinancial.setVisibility("financial".equals(tab) ? View.VISIBLE : View.GONE);
        binding.secFundBacktest.setVisibility("backtest".equals(tab) ? View.VISIBLE : View.GONE);
        viewModel.onTabSelected(tab);
    }

    /** 场内 ETF 对比输入解析（只读控件，加载与状态在 ViewModel）。 */
    private void loadEtfCompareFromInput() {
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
        viewModel.loadEtfCompare(codes);
    }

    /** 分区块渲染快照（语义与旧各 load* 回调的渲染逐项一致；未到达区块的状态为 null 则跳过）。 */
    private void render(FundDetailViewModel.UiState ui) {
        if (binding == null || ui == null) return;
        if (ui.profile != null) {
            FundModels.FundProfile profile = ui.profile;
            if (!profile.name.isEmpty()) {
                binding.tvFundName.setText(profile.name);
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
        }
        if (ui.profileState != null) secHeader.update(ui.profileState, ui.headerHas);
        if (ui.companyState != null) {
            FundModels.CompanyInfo c = ui.companyInfo;
            if (c != null && c.name != null && !c.name.isEmpty()) {
                binding.tvFundCompanyLink.setText("基金公司：" + c.name + " · 成立 " + dash(c.establishDate)
                    + " · 旗下 " + Format.fmtNum(c.totalFunds, 0) + " 只 · 规模 " + Format.fmtMoney(c.totalAum));
            }
            secHeader.update(ui.companyState, ui.companyHas);
        }
        if (ui.profileRows != null) {
            adProfile.setRows(ui.profileRows);
            secProfile.setSimpleBadge(ui.profileRows.size() + " 条");
        }
        if (ui.newsState != null) {
            adNews.setRows(ui.newsRows);
            secNews.update(ui.newsState, !ui.newsRows.isEmpty(), binding.listFundNews);
        }
        if (ui.navState != null) {
            List<LineChartView.Series> series = new ArrayList<>();
            series.add(new LineChartView.Series(ui.navUnit, Ui.accentColor(this), "单位净值"));
            if (ui.navAdj != null && !ui.navAdj.isEmpty()) {
                series.add(new LineChartView.Series(ui.navAdj, Ui.accent2Color(this), "复权净值"));
            }
            binding.chartNav.setSeries(series);
            binding.tvNavNote.setText(ui.navNote == null ? "" : ui.navNote);
            secNav.update(ui.navState, ui.navPoints != null && !ui.navPoints.isEmpty(), binding.chartNav);
        }
        if (ui.returnsState != null) {
            adReturns.setRows(ui.returnsRows);
            secReturns.update(ui.returnsState, !ui.returnsRows.isEmpty(), binding.listReturns);
        }
        if (ui.drawdownState != null) {
            adDrawdowns.setRows(ui.drawdownRows);
            secDrawdowns.update(ui.drawdownState, !ui.drawdownRows.isEmpty(), binding.listDrawdowns);
        }
        if (ui.indHistState != null) {
            if (ui.indHistText != null) binding.tvFundIndHist.setText(ui.indHistText);
            secIndHist.update(ui.indHistState, ui.indHistHas, binding.tvFundIndHist);
        }
        if (ui.rsiState != null) {
            binding.tvRsiText.setText(ui.rsiValue == null ? "暂无 RSI（上游未返回）" : "最新净值波动 RSI（0~1 原值） " + Format.fmtNum(ui.rsiValue, 4));
            secRsi.update(ui.rsiState, ui.rsiValue != null, binding.chartRsi);
            if (ui.rsiValue != null) {
                binding.chartRsi.setSeries(List.of(new LineChartView.Series(
                    List.of(new MarketModels.SeriesPoint(System.currentTimeMillis(), ui.rsiValue)),
                    Ui.goldColor(this), "RSI")));
            }
        }
        if (ui.etfQuoteState != null) {
            adEtfQuote.setRows(ui.etfQuoteRows);
            secEtfQuote.update(ui.etfQuoteState, !ui.etfQuoteRows.isEmpty(), binding.listEtfQuote);
        }
        if (ui.etfKlineState != null) {
            binding.chartEtfKline.setCandles(ui.etfCandles);
            if (ui.etfCandles != null && !ui.etfCandles.isEmpty()) {
                MarketModels.Candle last = ui.etfCandles.get(ui.etfCandles.size() - 1);
                binding.tvEtfKlineNote.setText("K线 " + Ui.candleInfo(last));
            }
            secEtfKline.update(ui.etfKlineState, ui.etfCandles != null && !ui.etfCandles.isEmpty(), binding.chartEtfKline);
        }
        if (ui.etfCompareState != null) {
            int[] palette = new int[]{Ui.accentColor(this), Ui.upColor(this), Ui.downColor(this), Ui.goldColor(this), Ui.accent2Color(this)};
            List<LineChartView.Series> series = new ArrayList<>();
            int i = 0;
            for (String c : ui.etfCompareCodes) {
                List<MarketModels.SeriesPoint> pts = ui.etfCompareData.get(c);
                if (pts != null && !pts.isEmpty()) series.add(new LineChartView.Series(pts, palette[i % palette.length], c));
                i++;
            }
            binding.chartEtfCompare.setSeries(series);
            secEtfCompare.update(ui.etfCompareState, !series.isEmpty(), binding.chartEtfCompare);
        }
        if (ui.stockHoldState != null) {
            adStockHold.setRows(ui.stockHoldRows);
            secStockHold.update(ui.stockHoldState, ui.stockHoldRows != null && !ui.stockHoldRows.isEmpty(), binding.listStockHoldings);
            binding.tvFundCode.setText(code + (ui.holdingsCodeSuffix == null ? "" : ui.holdingsCodeSuffix));
        }
        if (ui.stockDateSeq != lastStockDateSeq) {
            lastStockDateSeq = ui.stockDateSeq;
            bindDateSpinner(binding.spinnerStockDates, ui.stockDateOptions);
        }
        if (ui.bondHoldState != null) {
            adBondHold.setRows(ui.bondHoldRows);
            secBondHold.update(ui.bondHoldState, ui.bondHoldRows != null && !ui.bondHoldRows.isEmpty(), binding.listBondHoldings);
        }
        if (ui.bondDateSeq != lastBondDateSeq) {
            lastBondDateSeq = ui.bondDateSeq;
            bindDateSpinner(binding.spinnerBondDates, ui.bondDateOptions);
        }
        if (ui.allocState != null) {
            int[] palette = new int[]{Ui.accentColor(this), Ui.accent2Color(this), Ui.upColor(this), Ui.downColor(this), Ui.goldColor(this), Ui.textTertiary(this)};
            List<com.finaceplay.android.core.ui.DonutChartView.Segment> segs = new ArrayList<>();
            int i = 0;
            if (ui.allocItems != null) {
                for (FundModels.AllocItem a : ui.allocItems) {
                    segs.add(new com.finaceplay.android.core.ui.DonutChartView.Segment(a.name, a.value, palette[i++ % palette.length]));
                }
            }
            binding.donutAlloc.setSegments(segs);
            binding.tvAllocText.setText(ui.allocText == null ? "" : ui.allocText);
            adAlloc.setRows(ui.allocRows);
            secAlloc.update(ui.allocState, ui.allocItems != null && !ui.allocItems.isEmpty(), binding.donutAlloc);
        }
        if (ui.allocHistState != null) {
            List<LineChartView.Series> series = new ArrayList<>();
            series.add(new LineChartView.Series(ui.allocStockSeries, Ui.accentColor(this), "股票"));
            series.add(new LineChartView.Series(ui.allocBondSeries, Ui.accent2Color(this), "债券"));
            binding.chartAllocHistory.setSeries(series);
            secAllocHist.update(ui.allocHistState, ui.allocStockSeries != null && !ui.allocStockSeries.isEmpty(), binding.chartAllocHistory);
        }
        if (ui.industryState != null) {
            adIndustry.setRows(ui.industryRows);
            secIndustry.update(ui.industryState, !ui.industryRows.isEmpty(), binding.listIndustry);
        }
        if (ui.holdersState != null) {
            adHolders.setRows(ui.holdersRows);
            secHolders.update(ui.holdersState, !ui.holdersRows.isEmpty(), binding.listHolders);
        }
        if (ui.holderStructState != null) {
            adHolderStruct.setRows(ui.holderStructRows);
            secHolderStruct.update(ui.holderStructState, !ui.holderStructRows.isEmpty(), binding.listHolderStructure);
        }
        if (ui.dividendsState != null) {
            adDividends.setRows(ui.dividendsRows);
            secDividends.update(ui.dividendsState, !ui.dividendsRows.isEmpty(), binding.listDividends);
        }
        if (ui.managersLoaded) {
            adManagers.setRows(ui.managersRows);
            secManagers.setSimpleBadge(ui.managersRows.size() + " 位");
        }
        if (ui.managerDetailState != null) {
            adMgrDetail.setRows(ui.managerDetailRows);
            secMgrDetail.update(ui.managerDetailState, !ui.managerDetailRows.isEmpty(), binding.listManagerDetail);
        }
        if (ui.managerExpState != null) {
            if (ui.managerExpText != null) binding.tvManagerExperience.setText(ui.managerExpText);
            secMgrExp.update(ui.managerExpState, ui.managerExpHas, binding.tvManagerExperience);
        }
        if (ui.managerStyleState != null) {
            if (ui.managerStyleText != null) binding.tvManagerStyle.setText(ui.managerStyleText);
            secMgrStyle.update(ui.managerStyleState, ui.managerStyleHas, binding.tvManagerStyle);
        }
        if (ui.managerPerfState != null) {
            binding.chartManagerPerf.setSeries(List.of(new LineChartView.Series(ui.managerPerfPoints, Ui.accentColor(this), "经理累计收益%")));
            secMgrPerf.update(ui.managerPerfState, ui.managerPerfPoints != null && !ui.managerPerfPoints.isEmpty(), binding.chartManagerPerf);
        }
        if (ui.finState != null) {
            adFinTables.setRows(ui.finRows);
            secFinTables.update(ui.finState, !ui.finRows.isEmpty(), binding.listFinTables);
        }
        if (ui.diagState != null) {
            adDiag.setRows(ui.diagRows);
            secDiag.update(ui.diagState, !ui.diagRows.isEmpty(), binding.listDiagnostics);
        }
        if (ui.btIndicatorSeq != lastBtIndicatorSeq) {
            lastBtIndicatorSeq = ui.btIndicatorSeq;
            btIndicators.clear();
            if (ui.btIndicators != null) btIndicators.addAll(ui.btIndicators);
            if (ui.btIndicators != null && !ui.btIndicators.isEmpty()) {
                List<String> labels = new ArrayList<>();
                for (String[] it : ui.btIndicators) labels.add(it[1] + " (" + it[0] + ")");
                binding.spBtIndicator.setAdapter(new ArrayAdapter<>(this,
                    com.finaceplay.android.core.designsystem.R.layout.fp_spinner_item, labels));
                selectBtIndicator(0);
            }
        }
        if (ui.btIndicatorBadge != null) secBtForm.setSimpleBadge(ui.btIndicatorBadge);
        if (ui.btState != null) {
            FundModels.BacktestData bt = ui.btState.data;
            boolean has = bt != null && bt.strategyReturn != null;
            if (bt != null) {
                binding.tvBtMetrics.setText(ui.btMetricsText == null ? "" : ui.btMetricsText);
                binding.chartBacktest.setSeries(List.of(new LineChartView.Series(ui.btCurve, Ui.accentColor(this), "策略累计收益%")));
                adBtTrades.setRows(ui.btTradeRows);
                secBtTrades.update(ui.btState, ui.btTradeRows != null && !ui.btTradeRows.isEmpty(), binding.listBtTrades);
            }
            secBtChart.update(ui.btState, has, binding.chartBacktest);
            secBtForm.update(ui.btState, has, binding.tvBtMetrics);
        }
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
        binding.tvBtMetrics.setText("回测计算中（约 5~25 秒），请稍候…");
        viewModel.runBacktest(indCode, buyOp, sellOp, buyVal, sellVal, freq, maxTimes, perAmount);
    }

    private static String dash(String s) {
        return s == null || s.isEmpty() ? Format.Dash : s;
    }

}
