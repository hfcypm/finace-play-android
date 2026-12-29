package com.finaceplay.android.feature.indices;

import com.finaceplay.android.core.ui.RoutePaths;

import com.finaceplay.android.core.ui.StockDetailParam;

import io.navcore.router.facade.annotation.Route;

import com.finaceplay.android.core.common.Endpoints;

import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.finaceplay.android.core.common.Format;
import com.finaceplay.android.core.datastore.FinancePrefs;
import com.finaceplay.android.core.model.MarketModels;
import com.finaceplay.android.core.model.MetaModels;
import com.finaceplay.android.core.ui.DisplayRow;
import com.finaceplay.android.core.ui.FinanceActivity;
import com.finaceplay.android.core.ui.IndexDetailParam;
import io.navcore.router.PageParams;
import com.finaceplay.android.core.ui.LineChartView;
import com.finaceplay.android.core.ui.RowAdapter;
import com.finaceplay.android.core.ui.SectionView;
import com.finaceplay.android.core.ui.Ui;
import com.finaceplay.android.feature.indices.databinding.ActivityIndexDetailBinding;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 指数详情（对应 Web `/indices/[code]`）：PE/PB 与行情快照、一年日 K（不复权）、
 * 半年与沪深 300 归一化对比、资金流分时（受限标注）、成分股批量行情。
 */
@Route(path = RoutePaths.INDEX_DETAIL, name = "指数详情")
public final class IndexDetailActivity extends FinanceActivity {
    private ActivityIndexDetailBinding binding;
    private String code = "";
    private String displayName = "";
    private SectionView secHeader, secKline, secCompare, secFlow, secConst;
    private RowAdapter adConst;
    private final List<MetaModels.Ticker> constituentTickers = new ArrayList<>();

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityIndexDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        IndexDetailParam param = PageParams.read(getIntent(), IndexDetailParam.class);
        code = param != null && !param.code.isEmpty() ? param.code : extraCode();
        displayName = param != null && !param.title.isEmpty() ? param.title : extraTitle();
        setupToolbar(displayName.isEmpty() ? "指数详情" : displayName);

        secHeader = SectionView.of(binding.cardIndexHeader);
        secKline = SectionView.of(binding.cardIndexKline);
        secCompare = SectionView.of(binding.cardIndexCompare);
        secFlow = SectionView.of(binding.cardIndexFlow);
        secConst = SectionView.of(binding.cardConstituents);

        adConst = new RowAdapter((row, pos) -> navigator.openStockDetail(this, new StockDetailParam(row.code, row.title, "")));
        binding.listConstituents.setLayoutManager(new LinearLayoutManager(this));
        binding.listConstituents.setNestedScrollingEnabled(false);
        binding.listConstituents.setAdapter(adConst);

        binding.btnIndexWatchlist.setOnClickListener(v -> {
            boolean added = FinancePrefs.toggleWatchlist(this, code);
            Ui.toast(this, added ? "已加入自选" : "已移出自选");
            updateWatchlistButton();
        });
        binding.chartIndexKline.setOnCandleSelected((candle, index) ->
            binding.tvIndexKlineInfo.setText("K线 " + Ui.candleInfo(candle)));
        binding.refreshLayout.setOnRefreshListener(() -> {
            loadQuote(true);
            loadKline(true);
            loadFlow(true);
            loadConstituents(true, true);
            loadCompare();
            binding.refreshLayout.setRefreshing(false);
        });

        binding.tvIndexName.setText(displayName.isEmpty() ? code : displayName);
        binding.tvIndexCode.setText(code);
        updateWatchlistButton();
        loadQuote(false);
        loadKline(false);
        loadFlow(false);
        loadCompare();
        loadConstituents(false, true);
        startPolling(() -> {
            loadQuote(true);
        }, 15_000, Endpoints.API_A_SHARE_INDEX_PRICES_SNAPSHOT);
    }

    private void updateWatchlistButton() {
        binding.btnIndexWatchlist.setText(FinancePrefs.hasWatchlist(this, code) ? "★ 已自选（点击移除）" : "☆ 加入自选");
    }

    private void loadQuote(boolean force) {
        services().indices().quote(code, state -> {
            MarketModels.Quote q = state.data;
            boolean has = q != null && q.last != null;
            if (q != null) {
                if (!q.name.isEmpty()) {
                    displayName = q.name;
                    binding.tvIndexName.setText(q.name);
                }
                binding.tvIndexPrice.setText(Format.fmtPrice(q.last));
                binding.tvIndexChange.setText((q.change != null ? Format.fmtPrice(q.change) : "--")
                    + "  " + Format.fmtPct(q.changePct));
                binding.tvIndexChange.setTextColor(q.changePct == null || q.changePct == 0
                    ? Ui.textSecondary(this) : (q.changePct > 0 ? Ui.upColor(this) : Ui.downColor(this)));
                binding.tvIndexVolume.setText(Format.fmtVolume(q.volume));
                binding.tvIndexAmount.setText(Format.fmtMoney(q.amount));
                binding.tvIndexPe.setText(Format.fmtPrice(q.pe));
                binding.tvIndexPb.setText(Format.fmtPrice(q.pb));
                binding.chartIndexKline.setPrevClose(q.prevClose);
            }
            secHeader.update(state, has);
        }, force);
    }

    private void loadKline(boolean force) {
        services().indices().kline(code, state -> {
            List<MarketModels.Candle> candles = state.data == null ? List.of() : state.data;
            binding.chartIndexKline.setCandles(candles);
            if (!candles.isEmpty()) {
                binding.tvIndexKlineInfo.setText("K线 " + Ui.candleInfo(candles.get(candles.size() - 1)));
            }
            secKline.update(state, !candles.isEmpty(), binding.chartIndexKline);
        }, force);
    }

    private void loadFlow(boolean force) {
        services().indices().flow(code, state -> {
            List<MarketModels.FlowPoint> pts = state.data == null ? List.of() : state.data;
            List<MarketModels.SeriesPoint> series = new ArrayList<>();
            for (MarketModels.FlowPoint p : pts) series.add(new MarketModels.SeriesPoint(p.time, p.main));
            binding.chartIndexFlow.setSeries(List.of(new LineChartView.Series(series, Ui.accentColor(this), "主力净流入")));
            secFlow.update(state, !series.isEmpty(), binding.chartIndexFlow);
        }, force);
    }

    private void loadCompare() {
        List<String> codes = new ArrayList<>();
        codes.add(code);
        if (!"000300.SH".equals(code)) codes.add("000300.SH");
        services().market().batchKline(codes, "index", state -> {
            Map<String, List<MarketModels.SeriesPoint>> data = state.data == null ? Map.of() : state.data;
            List<LineChartView.Series> series = new ArrayList<>();
            int i = 0;
            int[] palette = new int[]{Ui.accentColor(this), Ui.goldColor(this)};
            Map<String, String> labels = Map.of("000001.SH", "上证指数", "399001.SZ", "深证成指", "399006.SZ", "创业板指", "000300.SH", "沪深300");
            for (String c : codes) {
                List<MarketModels.SeriesPoint> pts = data.get(c);
                if (pts != null && !pts.isEmpty()) {
                    String label = c.equals(code) && !displayName.isEmpty() ? displayName : labels.getOrDefault(c, c);
                    series.add(new LineChartView.Series(pts, palette[i % palette.length], label));
                }
                i++;
            }
            binding.chartIndexCompare.setSeries(series);
            secCompare.update(state, !series.isEmpty(), binding.chartIndexCompare);
        }, false);
    }

    private void loadConstituents(boolean force, boolean withQuotes) {
        services().indices().constituentsRaw(code, state -> {
            List<MetaModels.Ticker> tickers = state.data == null ? List.of() : state.data;
            constituentTickers.clear();
            constituentTickers.addAll(tickers);
            if (!withQuotes || tickers.isEmpty()) {
                List<DisplayRow> rows = new ArrayList<>();
                for (MetaModels.Ticker t : tickers) {
                    DisplayRow r = new DisplayRow(t.name.isEmpty() ? t.thscode : t.name, t.thscode, "--", DisplayRow.Tone.NEUTRAL);
                    r.tag = t;
                    r.code = t.thscode;
                    rows.add(r);
                }
                adConst.setRows(rows);
                secConst.update(state, !rows.isEmpty(), binding.listConstituents);
                return;
            }
            List<String> codes = new ArrayList<>();
            MapHolder names = new MapHolder();
            for (MetaModels.Ticker t : tickers) {
                codes.add(t.thscode);
                names.put(t.thscode, t.name);
            }
            services().indices().constituentQuotes(codes, names.map, qstate -> {
                List<MarketModels.Quote> quotes = qstate.data == null ? List.of() : qstate.data;
                List<DisplayRow> rows = new ArrayList<>();
                for (MarketModels.Quote q : quotes) {
                    DisplayRow r = DisplayRow.quote(q);
                    rows.add(r);
                }
                adConst.setRows(rows);
                // 合并两段状态：成分目录成功且行情成功才算 live；任一失败保留已得数据由 secConst 提示
                secConst.update(qstate.status == com.finaceplay.android.core.common.LiveState.Status.LIVE ? qstate : state,
                    !rows.isEmpty(), binding.listConstituents);
            }, force);
        }, force);
    }

    private static final class MapHolder {
        final java.util.Map<String, String> map = new java.util.HashMap<>();
        void put(String k, String v) { map.put(k, v); }
    }
}
