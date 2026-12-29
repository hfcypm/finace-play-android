package com.finaceplay.android.feature.dashboard;

import com.finaceplay.android.core.ui.RoutePaths;

import com.finaceplay.android.core.ui.StockDetailParam;
import com.finaceplay.android.core.ui.IndexDetailParam;
import com.finaceplay.android.core.ui.ArticleParam;

import io.navcore.router.facade.annotation.Route;

import com.finaceplay.android.core.common.Endpoints;

import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.finaceplay.android.core.common.Format;
import com.finaceplay.android.core.model.DomainQuotes;
import com.finaceplay.android.core.model.MarketModels;
import com.finaceplay.android.core.model.MetaModels;
import com.finaceplay.android.core.model.NewsModels;
import com.finaceplay.android.core.model.SpecialsModels;
import com.finaceplay.android.core.ui.DonutChartView;
import com.finaceplay.android.core.ui.DisplayRow;
import com.finaceplay.android.core.ui.FinanceActivity;
import com.finaceplay.android.core.ui.LineChartView;
import com.finaceplay.android.core.ui.RowAdapter;
import com.finaceplay.android.core.ui.SectionView;
import com.finaceplay.android.core.ui.Ui;
import com.finaceplay.android.feature.dashboard.databinding.ActivityDashboardBinding;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * 工作台（对应 Web `/`）：主要指数近 180 日归一化 sparkline、市场情绪（封板率径向环 + 连板分布）、
 * 涨跌分布计数环、成交额预测双线、指数涨跌表、涨停池/热股/龙虎榜前 10、快讯前 8、专题前 6、概念涨幅前 8。
 * 全部为真实接口数据；成交额预测受限时面板明确标注，不作任何填充。
 */
@Route(path = RoutePaths.DASHBOARD, name = "首页")
public final class DashboardActivity extends FinanceActivity {
    private ActivityDashboardBinding binding;
    private SectionView secIndices, secSentiment, secBreadth, secPrediction, secLimit, secHot, secDragon, secFlash, secTopics, secConcepts;
    private RowAdapter adIndex, adLimit, adHot, adDragon, adFlash, adTopics, adConcepts;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityDashboardBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        setupToolbar("市场总览");

        secIndices = SectionView.of(binding.cardIndices);
        secSentiment = SectionView.of(binding.cardSentiment);
        secBreadth = SectionView.of(binding.cardBreadth);
        secPrediction = SectionView.of(binding.cardPrediction);
        secLimit = SectionView.of(binding.cardLimitup);
        secHot = SectionView.of(binding.cardHot);
        secDragon = SectionView.of(binding.cardDragon);
        secFlash = SectionView.of(binding.cardFlash);
        secTopics = SectionView.of(binding.cardTopics);
        secConcepts = SectionView.of(binding.cardConcepts);

        adIndex = new RowAdapter((row, pos) -> {
            if (row.tag instanceof MarketModels.Quote q) navigator.openIndexDetail(this, new IndexDetailParam(q.thscode, q.name));
        });
        adLimit = new RowAdapter((row, pos) -> {
            if (row.tag instanceof SpecialsModels.PoolRow p) navigator.openStockDetail(this, new StockDetailParam(p.thscode, p.name, ""));
        });
        adHot = new RowAdapter((row, pos) -> {
            if (row.tag instanceof SpecialsModels.HotRow h) navigator.openStockDetail(this, new StockDetailParam(h.thscode, h.name, ""));
        });
        adDragon = new RowAdapter((row, pos) -> {
            if (row.tag instanceof SpecialsModels.DragonTigerRow d) navigator.openStockDetail(this, new StockDetailParam(d.thscode, d.name, ""));
        });
        adFlash = new RowAdapter((row, pos) -> {
            if (row.tag instanceof NewsModels.NewsItem n) navigator.openArticle(this, new ArticleParam(n.id, n.url, n.title));
        });
        adTopics = new RowAdapter((row, pos) -> {
            if (row.tag instanceof NewsModels.TopicRow t) Ui.openUrl(this, t.url);
        });
        adConcepts = new RowAdapter((row, pos) -> {
            if (row.tag instanceof MetaModels.IndexInfo i) navigator.openIndexDetail(this, new IndexDetailParam(i.thscode, i.name));
        });

        setupList(binding.listIndexTable, adIndex);
        setupList(binding.listLimitup, adLimit);
        setupList(binding.listHot, adHot);
        setupList(binding.listDragon, adDragon);
        setupList(binding.listFlash, adFlash);
        setupList(binding.listTopics, adTopics);
        setupList(binding.listConcepts, adConcepts);

        binding.refreshLayout.setOnRefreshListener(() -> {
            loadAll(true);
            binding.refreshLayout.setRefreshing(false);
        });

        loadAll(false);
        startPolling(() -> {
            loadIndices(true);
            loadLimitUp(true);
            loadHot(true);
        }, 15_000, Endpoints.API_A_SHARE_PRICES_SNAPSHOT);
    }

    private void setupList(androidx.recyclerview.widget.RecyclerView rv, RowAdapter adapter) {
        rv.setLayoutManager(new LinearLayoutManager(this));
        rv.setNestedScrollingEnabled(false);
        rv.setAdapter(adapter);
    }

    private void loadAll(boolean force) {
        loadIndices(force);
        loadSparklines();
        loadSentiment(force);
        loadBreadth(force);
        loadPrediction(force);
        loadLimitUp(force);
        loadHot(force);
        loadDragon(force);
        loadFlash(force);
        loadTopics(force);
        loadConcepts(force);
    }

    private void loadIndices(boolean force) {
        services().market().indexQuotes(state -> {
            List<MarketModels.Quote> quotes = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (MarketModels.Quote q : quotes) rows.add(DisplayRow.quote(q));
            adIndex.setRows(rows);
            secIndices.update(state, !rows.isEmpty(), binding.listIndexTable);
        }, force);
    }

    private void loadSparklines() {
        List<String> codes = List.of("000001.SH", "399001.SZ", "399006.SZ", "000300.SH");
        services().market().batchKline(codes, "index", state -> {
            Map<String, List<MarketModels.SeriesPoint>> data = state.data == null ? Map.of() : state.data;
            List<MarketModels.SeriesPoint> sse = data.get("000001.SH");
            List<MarketModels.SeriesPoint> sz = data.get("399001.SZ");
            List<MarketModels.SeriesPoint> cyb = data.get("399006.SZ");
            List<MarketModels.SeriesPoint> hs300 = data.get("000300.SH");
            if (sse != null) binding.sparkSse.setSeriesPoints(sse);
            if (sz != null) binding.sparkSzse.setSeriesPoints(sz);
            if (cyb != null) binding.sparkCyb.setSeriesPoints(cyb);
            if (hs300 != null) binding.sparkHs300.setSeriesPoints(hs300);
        }, false);
    }

    private void loadSentiment(boolean force) {
        services().specials().limitStats("", state -> {
            SpecialsModels.LimitStats stats = state.data;
            boolean has = stats != null && (stats.touchedCount > 0 || stats.limitUpCount > 0);
            if (has) {
                double unsealed = Math.max(0, stats.touchedCount - stats.limitUpCount - stats.openCount);
                List<DonutChartView.Segment> segs = new ArrayList<>();
                segs.add(new DonutChartView.Segment("封板", stats.limitUpCount, Ui.upColor(this)));
                segs.add(new DonutChartView.Segment("炸板", stats.openCount, Ui.goldColor(this)));
                segs.add(new DonutChartView.Segment("未封板", unsealed, Ui.textTertiary(this)));
                binding.donutSentiment.setSegments(segs);
                binding.donutSentiment.setCenterText(Format.fmtPct(stats.sealRate));
                binding.tvSentimentStats.setText("封板率 " + Format.fmtPct(stats.sealRate)
                    + " · 涨停 " + Format.fmtNum(stats.limitUpCount, 0)
                    + " · 炸板 " + Format.fmtNum(stats.openCount, 0)
                    + " · 触板 " + Format.fmtNum(stats.touchedCount, 0));
                StringBuilder sb = new StringBuilder();
                for (SpecialsModels.LevelCount lv : stats.levels) {
                    if (sb.length() > 0) sb.append(" · ");
                    sb.append(lv.level).append(" ").append(Format.fmtNum(lv.count, 0));
                }
                binding.tvSentimentLevels.setText(sb.length() == 0 ? "暂无连板分布" : sb.toString());
            }
            secSentiment.update(state, has, binding.donutSentiment);
        }, force);
    }

    private void loadBreadth(boolean force) {
        services().market().marketBreadth(state -> {
            DomainQuotes.Breadth b = state.data;
            boolean has = b != null && b.total > 0;
            if (has) {
                List<DonutChartView.Segment> segs = new ArrayList<>();
                segs.add(new DonutChartView.Segment("上涨", b.up, Ui.upColor(this)));
                segs.add(new DonutChartView.Segment("下跌", b.down, Ui.downColor(this)));
                segs.add(new DonutChartView.Segment("平盘", b.flat, Ui.textTertiary(this)));
                segs.add(new DonutChartView.Segment("停牌/无价", b.unavailable, Ui.goldColor(this)));
                binding.donutBreadth.setSegments(segs);
                binding.donutBreadth.setCenterText(Format.fmtNum(b.total, 0));
                binding.tvBreadthStats.setText("上涨 " + Format.fmtNum(b.up, 0)
                    + " · 下跌 " + Format.fmtNum(b.down, 0)
                    + " · 平盘 " + Format.fmtNum(b.flat, 0)
                    + " · 无有效价格 " + Format.fmtNum(b.unavailable, 0)
                    + " · 合计 " + Format.fmtNum(b.total, 0));
            }
            secBreadth.update(state, has, binding.donutBreadth);
        }, force);
    }

    private void loadPrediction(boolean force) {
        services().specials().turnoverPrediction(state -> {
            List<SpecialsModels.TurnoverPredictionPoint> pts = state.data == null ? List.of() : state.data;
            List<MarketModels.SeriesPoint> actual = new ArrayList<>();
            List<MarketModels.SeriesPoint> predicted = new ArrayList<>();
            for (SpecialsModels.TurnoverPredictionPoint p : pts) {
                actual.add(new MarketModels.SeriesPoint(p.time, p.actual));
                predicted.add(new MarketModels.SeriesPoint(p.time, p.predicted));
            }
            List<LineChartView.Series> series = new ArrayList<>();
            series.add(new LineChartView.Series(predicted, Ui.accentColor(this), "预测"));
            series.add(new LineChartView.Series(actual, Ui.accent2Color(this), "实际"));
            binding.chartPrediction.setSeries(series);
            binding.tvPredictionNote.setText(pts.isEmpty() ? "" : "预测（青）/ 实际（靛蓝）· 成交额口径以接口返回为准");
            secPrediction.update(state, !pts.isEmpty(), binding.chartPrediction);
        }, force);
    }

    private void loadLimitUp(boolean force) {
        services().specials().limitUpPool(null, state -> {
            List<SpecialsModels.PoolRow> pools = topPool(state.data, 10);
            List<DisplayRow> rows = new ArrayList<>();
            for (SpecialsModels.PoolRow p : pools) rows.add(poolRow(p));
            adLimit.setRows(rows);
            secLimit.update(state, !rows.isEmpty(), binding.listLimitup);
        }, force);
    }

    private void loadHot(boolean force) {
        services().specials().hotListWithQuotes("day", state -> {
            List<SpecialsModels.HotRow> hot = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (int i = 0; i < Math.min(10, hot.size()); i++) {
                SpecialsModels.HotRow h = hot.get(i);
                DisplayRow r = new DisplayRow(
                    (h.name.isEmpty() ? h.thscode : h.name),
                    h.thscode + " · 热度 " + (h.heat == null || h.heat.isEmpty() ? "--" : h.heat) + " · " + trendText(h),
                    h.changePct != null ? Format.fmtPct(h.changePct) : Format.Dash,
                    DisplayRow.toneOf(h.changePct));
                r.tag = h;
                r.code = h.thscode;
                r.footer = "最新 " + Format.fmtPrice(h.last) + " · 排名 #" + Format.fmtNum(h.rank, 0);
                rows.add(r);
            }
            adHot.setRows(rows);
            secHot.update(state, !rows.isEmpty(), binding.listHot);
        }, force);
    }

    private void loadDragon(boolean force) {
        services().specials().dragonTiger("all", state -> {
            List<SpecialsModels.DragonTigerRow> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (int i = 0; i < Math.min(10, list.size()); i++) {
                SpecialsModels.DragonTigerRow d = list.get(i);
                DisplayRow r = new DisplayRow(
                    (d.name.isEmpty() ? d.thscode : d.name),
                    d.thscode + " · " + (d.tradeDate == null ? "" : d.tradeDate),
                    Format.fmtMoney(d.netBuy),
                    d.netBuy > 0 ? DisplayRow.Tone.UP : (d.netBuy < 0 ? DisplayRow.Tone.DOWN : DisplayRow.Tone.FLAT));
                r.tag = d;
                r.code = d.thscode;
                r.footer = "涨幅 " + Format.fmtPct(d.changePct) + " · 成交额 " + Format.fmtMoney(d.amount)
                    + (d.limitReason.isEmpty() ? "" : " · " + d.limitReason);
                rows.add(r);
            }
            adDragon.setRows(rows);
            secDragon.update(state, !rows.isEmpty(), binding.listDragon);
        }, force);
    }

    private void loadFlash(boolean force) {
        services().news().flash(21103, state -> {
            List<NewsModels.NewsItem> items = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (int i = 0; i < Math.min(8, items.size()); i++) {
                NewsModels.NewsItem n = items.get(i);
                String title = !n.title.isEmpty() ? n.title : n.summary;
                DisplayRow r = new DisplayRow(title,
                    (n.time != null ? Format.fmtTime(n.time) : "--") + " · " + n.tag + " · " + n.source,
                    "", DisplayRow.Tone.NEUTRAL);
                r.tag = n;
                r.footer = n.summary;
                rows.add(r);
            }
            adFlash.setRows(rows);
            secFlash.update(state, !rows.isEmpty(), binding.listFlash);
        }, force);
    }

    private void loadTopics(boolean force) {
        services().news().topics(state -> {
            List<NewsModels.TopicRow> topics = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (int i = 0; i < Math.min(6, topics.size()); i++) {
                NewsModels.TopicRow t = topics.get(i);
                DisplayRow r = new DisplayRow(t.title,
                    (t.time != null ? Format.fmtDateTime(t.time) : "--") + " · " + t.source,
                    Format.fmtNum(t.heat), DisplayRow.Tone.ACCENT);
                r.tag = t;
                r.footer = t.summary;
                rows.add(r);
            }
            adTopics.setRows(rows);
            secTopics.update(state, !rows.isEmpty(), binding.listTopics);
        }, force);
    }

    private void loadConcepts(boolean force) {
        services().indices().catalogWithQuotes("cn_concept", state -> {
            List<MetaModels.IndexInfo> list = state.data == null ? new ArrayList<>() : new ArrayList<>(state.data);
            list.sort(Comparator.comparing((MetaModels.IndexInfo i) -> i.changePct == null ? Double.NEGATIVE_INFINITY : i.changePct).reversed());
            List<DisplayRow> rows = new ArrayList<>();
            for (int i = 0; i < Math.min(8, list.size()); i++) {
                MetaModels.IndexInfo info = list.get(i);
                DisplayRow r = new DisplayRow(info.name.isEmpty() ? info.thscode : info.name,
                    info.thscode + " · 最新 " + Format.fmtPrice(info.last),
                    Format.fmtPct(info.changePct), DisplayRow.toneOf(info.changePct));
                r.tag = info;
                r.code = info.thscode;
                rows.add(r);
            }
            adConcepts.setRows(rows);
            secConcepts.update(state, !rows.isEmpty(), binding.listConcepts);
        }, force);
    }

    private static String trendText(SpecialsModels.HotRow h) {
        if (h.rankTrend == null) return "--";
        switch (h.rankTrend) {
            case "up": return "↑上升";
            case "down": return "↓下降";
            case "flat": return "持平";
            default: return "未知";
        }
    }

    private static List<SpecialsModels.PoolRow> topPool(List<SpecialsModels.PoolRow> data, int n) {
        if (data == null) return List.of();
        return data.size() <= n ? data : new ArrayList<>(data.subList(0, n));
    }

    static DisplayRow poolRow(SpecialsModels.PoolRow p) {
        String title = !p.name.isEmpty() ? p.name : (!p.ticker.isEmpty() ? p.ticker : p.thscode);
        String sub = p.thscode;
        if (!p.continueText.isEmpty()) sub += " · " + p.continueText;
        if (!p.industry.isEmpty()) sub += " · " + p.industry;
        DisplayRow r = new DisplayRow(title, sub, Format.fmtPct(p.changePct), DisplayRow.toneOf(p.changePct));
        r.tag = p;
        r.code = p.thscode;
        r.footer = "最新 " + Format.fmtPrice(p.last)
            + " · 封板 " + (p.limitTime.isEmpty() ? "--" : p.limitTime)
            + " · 封单 " + Format.fmtMoney(p.sealMoney)
            + " · 换手 " + Format.fmtPct(p.turnover);
        return r;
    }
}
