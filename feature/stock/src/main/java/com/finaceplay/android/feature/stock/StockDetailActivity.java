package com.finaceplay.android.feature.stock;

import com.finaceplay.android.core.ui.RoutePaths;

import com.finaceplay.android.core.ui.ArticleParam;
import com.finaceplay.android.core.ui.NoticeParam;
import com.finaceplay.android.core.ui.TickerParam;

import io.navcore.router.PageParams;
import io.navcore.router.facade.annotation.Route;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;

import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.finaceplay.android.core.common.CalendarDomain;
import com.finaceplay.android.core.common.Endpoints;
import com.finaceplay.android.core.common.Format;
import com.finaceplay.android.core.datastore.FinancePrefs;
import com.finaceplay.android.core.model.MarketModels;
import com.finaceplay.android.core.model.NewsModels;
import com.finaceplay.android.core.model.StockModels;
import com.finaceplay.android.core.ui.FinanceActivity;
import com.finaceplay.android.core.ui.LineChartView;
import com.finaceplay.android.core.ui.RowAdapter;
import com.finaceplay.android.core.ui.StockDetailParam;
import com.finaceplay.android.core.ui.SectionView;
import com.finaceplay.android.core.ui.Ui;
import com.finaceplay.android.feature.stock.databinding.ActivityStockDetailBinding;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 个股详情（对应 Web `/stock/[code]`）：一年日 K（前/后/不复权切换）、集合竞价、除复权因子、
 * 资金流分钟/历史与分层快照（受限标注）、估值快照、财务指标（报告期切换）、三大报表与多股批量对比（≤10）、
 * 所属行业概念、公告（AI 解读或原文 PDF）、个股资讯时间线、异动原因、龙虎榜机构统计、高频分时/历史。
 * 面板按激活标签懒加载，与 Web 的 panel enabled 语义一致。
 * <p>
 * 本类只负责渲染与控件事件：全部加载编排与行构建在 {@link StockViewModel}，
 * 观察其 UiState 后在 {@link #render(StockViewModel.UiState)} 分区块更新。
 */
@Route(path = RoutePaths.STOCK_DETAIL, name = "个股详情")
public final class StockDetailActivity extends FinanceActivity {
    private ActivityStockDetailBinding binding;
    private StockViewModel viewModel;
    private String code = "";
    private SectionView secHeader, secKline, secAuction, secAdjust, secFlow, secFlowSnap, secFlowHist;
    private SectionView secValuation, secFinInd, secStmt, secStmtBatch, secSectors, secNotices, secTimeline;
    private SectionView secHfIntraday, secHfHist, secAnomaly, secInstitution;
    private RowAdapter adAuction, adAdjust, adValuation, adFinInd, adStmt, adStmtBatch, adSectors, adNotices, adTimeline, adHfHist, adAnomaly, adInstitution;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityStockDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        // 页面级参数优先（站内参数模型导航），缺失时回退常规 extras（深链等外部入口只有 extras）。
        StockDetailParam param = PageParams.read(getIntent(), StockDetailParam.class);
        code = param != null && !param.code.isEmpty() ? param.code : extraCode();
        String initialName = param != null && !param.title.isEmpty() ? param.title : extraTitle();
        setupToolbar(initialName.isEmpty() ? "个股详情" : initialName);
        viewModel = new ViewModelProvider(this,
            new StockViewModel.Factory(services().stock(), code, initialName)).get(StockViewModel.class);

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
            if (!row.code.isEmpty()) navigator.openTicker(this, new TickerParam(row.code, "", row.title));
            else if (row.tag instanceof StockModels.SectorItem s) navigator.openTicker(this, new TickerParam(s.thscode, "", s.name));
        });
        adNotices = new RowAdapter((row, pos) -> {
            if (row.tag instanceof NewsModels.NoticeRow n) navigator.openNotice(this, new NoticeParam(n.seq, n.title, n.url));
        });
        adTimeline = new RowAdapter((row, pos) -> {
            if (row.tag instanceof NewsModels.NewsItem n) navigator.openArticle(this, new ArticleParam(n.id, n.url, n.title));
        });
        adHfHist = new RowAdapter();
        adAnomaly = new RowAdapter((row, pos) -> {
            if (row.tag instanceof com.finaceplay.android.core.model.SpecialsModels.AbnormalRow) {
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
        for (CalendarDomain.ReportOption o : viewModel.reportOptions) labels.add(o.label + "（" + o.value + "）");
        ArrayAdapter<String> spinAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, labels);
        spinAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        binding.spinnerReport.setAdapter(spinAdapter);
        binding.spinnerReport.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                viewModel.loadFinIndicators(viewModel.reportOptions.get(position).value, false);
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
            viewModel.setAdjust(next);
        });
        binding.chipStatementKind.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            String kind = id == binding.chipStmtBalance.getId() ? "balance-sheets"
                : id == binding.chipStmtCashflow.getId() ? "cash-flow-statements" : "income-statements";
            viewModel.setStatementKind(kind);
        });

        binding.chartKline.setOnCandleSelected((candle, index) -> binding.tvKlineInfo.setText("K线 " + StockViewModel.candleInfo(candle)));
        binding.btnStockWatchlist.setOnClickListener(v -> {
            boolean added = FinancePrefs.toggleWatchlist(this, code);
            Ui.toast(this, added ? "已加入自选" : "已移出自选");
            updateWatchlistButton();
        });
        binding.btnCompareLoad.setOnClickListener(v -> {
            String text = binding.etCompareCodes.getText() == null ? "" : binding.etCompareCodes.getText().toString().trim();
            StockViewModel.BatchParse parse = StockViewModel.parseBatchCodes(text);
            if (parse.error != null) {
                Ui.toast(this, parse.error);
                return;
            }
            if (parse.truncated) Ui.toast(this, "最多对比 10 只股票");
            viewModel.loadStatementsBatch(parse.codes);
        });

        binding.refreshLayout.setOnRefreshListener(() -> {
            viewModel.refresh();
            binding.refreshLayout.setRefreshing(false);
        });

        binding.tvStockName.setText(initialName.isEmpty() ? code : initialName);
        binding.tvStockCode.setText(code);
        updateWatchlistButton();
        viewModel.getState().observe(this, this::render);
        viewModel.start();
        startPolling(() -> viewModel.onPollTick(), 15_000, Endpoints.API_A_SHARE_PRICES_SNAPSHOT);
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
        String tab = capital ? "capital" : valuation ? "valuation" : financial ? "financial"
            : news ? "news" : hf ? "hf" : anomaly ? "anomaly" : "quote";
        viewModel.onTabSelected(tab);
    }

    /** 按 UiState 分区块渲染（与原逐回调更新等价，仅装配点从回调移到状态发布）。 */
    private void render(StockViewModel.UiState s) {
        if (s.headerState != null) {
            MarketModels.Quote q = s.quote;
            boolean has = q != null && q.last != null;
            if (!s.displayName.isEmpty()) {
                binding.tvStockName.setText(s.displayName);
            }
            if (q != null) {
                binding.tvStockPrice.setText(Format.fmtPrice(q.last));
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
            secHeader.update(s.headerState, has);
        }
        if (s.klineState != null) {
            binding.chartKline.setCandles(s.candles);
            if (!s.candles.isEmpty()) {
                binding.tvKlineInfo.setText(StockViewModel.candleInfo(s.candles.get(s.candles.size() - 1)));
            }
            secKline.update(s.klineState, !s.candles.isEmpty(), binding.chartKline);
        }
        if (s.auctionState != null) {
            adAuction.setRows(s.auctionRows);
            secAuction.update(s.auctionState, !s.auctionRows.isEmpty(), binding.listAuction);
        }
        if (s.adjustState != null) {
            adAdjust.setRows(s.adjustRows);
            secAdjust.update(s.adjustState, !s.adjustRows.isEmpty(), binding.listAdjust);
        }
        if (s.flowState != null) {
            binding.chartFlow.setSeries(List.of(new LineChartView.Series(s.flowSeries, Ui.accentColor(this), "主力净流入")));
            secFlow.update(s.flowState, !s.flowSeries.isEmpty(), binding.chartFlow);
        }
        if (s.flowSnapState != null) {
            boolean has = !s.flowSnapText.isEmpty();
            if (has) binding.tvFlowSnapshot.setText(s.flowSnapText);
            secFlowSnap.update(s.flowSnapState, has, binding.tvFlowSnapshot);
        }
        if (s.flowHistState != null) {
            binding.chartFlowHist.setSeries(List.of(new LineChartView.Series(s.flowHistSeries, Ui.accent2Color(this), "主力净流入")));
            secFlowHist.update(s.flowHistState, !s.flowHistSeries.isEmpty(), binding.chartFlowHist);
        }
        if (s.valuationState != null) {
            adValuation.setRows(s.valuationRows);
            secValuation.update(s.valuationState, !s.valuationRows.isEmpty(), binding.listValuation);
        }
        if (s.finIndState != null) {
            adFinInd.setRows(s.finIndRows);
            secFinInd.update(s.finIndState, !s.finIndRows.isEmpty(), binding.listFinIndicators);
        }
        if (s.stmtState != null) {
            adStmt.setRows(s.stmtRows);
            secStmt.update(s.stmtState, !s.stmtRows.isEmpty(), binding.listStatements);
        }
        if (s.stmtBatchState != null) {
            adStmtBatch.setRows(s.stmtBatchRows);
            secStmtBatch.update(s.stmtBatchState, !s.stmtBatchRows.isEmpty(), binding.listStatementsBatch);
        }
        if (s.sectorsState != null) {
            adSectors.setRows(s.sectorsRows);
            secSectors.update(s.sectorsState, !s.sectorsRows.isEmpty(), binding.listSectors);
        }
        if (s.noticesState != null) {
            adNotices.setRows(s.noticesRows);
            secNotices.update(s.noticesState, !s.noticesRows.isEmpty(), binding.listNotices);
        }
        if (s.timelineState != null) {
            adTimeline.setRows(s.timelineRows);
            secTimeline.update(s.timelineState, !s.timelineRows.isEmpty(), binding.listTimeline);
        }
        if (s.hfIntradayState != null) {
            List<LineChartView.Series> series = new ArrayList<>();
            series.add(new LineChartView.Series(s.hfPriceSeries, Ui.accentColor(this), "价格"));
            if (!s.hfAvgSeries.isEmpty()) series.add(new LineChartView.Series(s.hfAvgSeries, Ui.goldColor(this), "均价"));
            binding.chartHfIntraday.setSeries(series);
            secHfIntraday.update(s.hfIntradayState, !s.hfPriceSeries.isEmpty(), binding.chartHfIntraday);
        }
        if (s.hfHistState != null) {
            adHfHist.setRows(s.hfHistRows);
            secHfHist.update(s.hfHistState, !s.hfHistRows.isEmpty(), binding.listHfHist);
        }
        if (s.anomalyState != null) {
            adAnomaly.setRows(s.anomalyRows);
            secAnomaly.update(s.anomalyState, !s.anomalyRows.isEmpty(), binding.listAnomaly);
        }
        if (s.institutionState != null) {
            adInstitution.setRows(s.institutionRows);
            secInstitution.update(s.institutionState, !s.institutionRows.isEmpty(), binding.listInstitution);
        }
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
