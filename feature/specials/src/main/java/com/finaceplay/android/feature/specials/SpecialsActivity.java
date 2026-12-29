package com.finaceplay.android.feature.specials;

import com.finaceplay.android.core.ui.RoutePaths;

import com.finaceplay.android.core.ui.StockDetailParam;

import io.navcore.router.facade.annotation.Route;

import android.os.Bundle;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.finaceplay.android.core.common.Format;
import com.finaceplay.android.core.model.MarketModels;
import com.finaceplay.android.core.model.SpecialsModels;
import com.finaceplay.android.core.ui.DisplayRow;
import com.finaceplay.android.core.ui.FinanceActivity;
import com.finaceplay.android.core.ui.LineChartView;
import com.finaceplay.android.core.ui.RowAdapter;
import com.finaceplay.android.core.ui.SectionView;
import com.finaceplay.android.core.ui.Ui;
import com.finaceplay.android.feature.specials.databinding.ActivitySpecialsBinding;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 特色数据（对应 Web `/specials`）：涨停统计与涨停/跌停/炸板池、连板天梯、龙虎榜（全部/机构/游资）
 * 与营业部历史和经典记录、热股榜（含归一化补价）与个股热度趋势、飙升榜、异动监控、异动分析、
 * 竞价风向标与竞价机会、筹码形态（受限）、成交额预测。点击个股行进入个股详情。
 */
@Route(path = RoutePaths.SPECIALS, name = "专题")
public final class SpecialsActivity extends FinanceActivity {
    private ActivitySpecialsBinding binding;
    private final Set<String> loadedTabs = new HashSet<>();
    private SectionView secStats, secLimitUp, secLimitDown, secLimitBreak, secLadder, secDragon, secDeptHist;
    private SectionView secHot, secHotTrend, secSky, secAbnormal, secAnomaly, secAuctionBench, secAuctionOpp;
    private SectionView secDeptSearch, secChip, secTurnover;
    private RowAdapter adLimitUp, adLimitDown, adLimitBreak, adLadder, adDragon, adDeptHist, adHot, adSky, adAbnormal, adAnomaly;
    private RowAdapter adAuctionBench, adAuctionOpp, adDeptSearch, adChip;
    private String dragonType = "all";

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySpecialsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        setupToolbar("市场特色数据");

        secStats = SectionView.of(binding.cardLimitStats);
        secLimitUp = SectionView.of(binding.cardLimitupPool);
        secLimitDown = SectionView.of(binding.cardLimitdownPool);
        secLimitBreak = SectionView.of(binding.cardLimitbreakPool);
        secLadder = SectionView.of(binding.cardLadder);
        secDragon = SectionView.of(binding.cardDragonList);
        secDeptHist = SectionView.of(binding.cardDeptHist);
        secHot = SectionView.of(binding.cardHotList);
        secHotTrend = SectionView.of(binding.cardHotTrend);
        secSky = SectionView.of(binding.cardSkyrocket);
        secAbnormal = SectionView.of(binding.cardAbnormalMonitor);
        secAnomaly = SectionView.of(binding.cardAnomalyList);
        secAuctionBench = SectionView.of(binding.cardAuctionBenchmark);
        secAuctionOpp = SectionView.of(binding.cardAuctionOpp);
        secDeptSearch = SectionView.of(binding.cardDeptSearch);
        secChip = SectionView.of(binding.cardChipShape);
        secTurnover = SectionView.of(binding.cardTurnoverPred);

        adLimitUp = stockAdapter();
        adLimitDown = stockAdapter();
        adLimitBreak = stockAdapter();
        adLadder = stockAdapter();
        adDragon = new RowAdapter((row, pos) -> {
            if (row.tag instanceof SpecialsModels.DragonTigerRow d && !d.thscode.isEmpty()) {
                navigator.openStockDetail(this, new StockDetailParam(d.thscode, d.name, ""));
            }
        });
        adDragon.setOnRowLongClick((row, pos) -> {
            // 长按龙虎榜行以营业部维度查看历史（取行内机构/游资代表席位不可得时提示）
            Ui.toast(this, "请在营业部标签输入营业部 ID 查询");
            return true;
        });
        adDeptHist = new RowAdapter();
        adHot = new RowAdapter((row, pos) -> {
            if (row.tag instanceof SpecialsModels.HotRow h) {
                loadHotTrend(h.thscode, h.name);
                navigator.openStockDetail(this, new StockDetailParam(h.thscode, h.name, ""));
            }
        });
        adSky = stockAdapter();
        adAbnormal = stockAdapter();
        adAnomaly = stockAdapter();
        adAuctionBench = stockAdapter();
        adAuctionOpp = stockAdapter();
        adDeptSearch = new RowAdapter();
        adChip = stockAdapter();

        setupList(binding.listLimitupPool, adLimitUp);
        setupList(binding.listLimitdownPool, adLimitDown);
        setupList(binding.listLimitbreakPool, adLimitBreak);
        setupList(binding.listLadder, adLadder);
        setupList(binding.listDragonTiger, adDragon);
        setupList(binding.listDeptHist, adDeptHist);
        setupList(binding.listHotRank, adHot);
        setupList(binding.listSkyrocket, adSky);
        setupList(binding.listAbnormalMonitor, adAbnormal);
        setupList(binding.listAnomalyList, adAnomaly);
        setupList(binding.listAuctionBenchmark, adAuctionBench);
        setupList(binding.listAuctionOpp, adAuctionOpp);
        setupList(binding.listDeptSearch, adDeptSearch);
        setupList(binding.listChipShape, adChip);

        binding.chipSpecialsTabs.setOnCheckedStateChangeListener((group, ids) -> {
            if (!ids.isEmpty()) switchTab(ids.get(0));
        });
        binding.chipDragonType.setOnCheckedStateChangeListener((group, ids) -> {
            if (ids.isEmpty()) return;
            int id = ids.get(0);
            dragonType = id == binding.chipDtOrg.getId() ? "org" : id == binding.chipDtHot.getId() ? "hot_money" : "all";
            loadDragon(false);
        });
        binding.btnHotHistoryLoad.setOnClickListener(v -> loadHotHistory());

        binding.btnDeptLoad.setOnClickListener(v -> {
            String deptId = binding.etDeptId.getText() == null ? "" : binding.etDeptId.getText().toString().trim();
            if (deptId.isEmpty()) {
                Ui.toast(this, "请输入营业部 ID");
                return;
            }
            loadDept(deptId);
        });

        binding.refreshLayout.setOnRefreshListener(() -> {
            loadedTabs.clear();
            loadActiveTab(true);
            binding.refreshLayout.setRefreshing(false);
        });

        loadActiveTab(false);
    }

    private RowAdapter stockAdapter() {
        return new RowAdapter((row, pos) -> {
            String code = row.code;
            if (code != null && !code.isEmpty()) navigator.openStockDetail(this, new StockDetailParam(code, row.title, ""));
            else if (row.tag instanceof SpecialsModels.PoolRow p) navigator.openStockDetail(this, new StockDetailParam(p.thscode, p.name, ""));
            else if (row.tag instanceof SpecialsModels.HotRow h) navigator.openStockDetail(this, new StockDetailParam(h.thscode, h.name, ""));
            else if (row.tag instanceof SpecialsModels.AbnormalRow a) navigator.openStockDetail(this, new StockDetailParam(a.thscode, a.name, ""));
            else if (row.tag instanceof SpecialsModels.AuctionOppRow a) navigator.openStockDetail(this, new StockDetailParam(a.thscode, a.name, ""));
        });
    }

    private void setupList(androidx.recyclerview.widget.RecyclerView rv, RowAdapter adapter) {
        rv.setLayoutManager(new LinearLayoutManager(this));
        rv.setNestedScrollingEnabled(false);
        rv.setAdapter(adapter);
    }

    private void switchTab(int chipId) {
        binding.secSpecStats.setVisibility(chipId == binding.tabSpecStats.getId() ? View.VISIBLE : View.GONE);
        binding.secSpecLadder.setVisibility(chipId == binding.tabSpecLadder.getId() ? View.VISIBLE : View.GONE);
        binding.secSpecDragon.setVisibility(chipId == binding.tabSpecDragon.getId() ? View.VISIBLE : View.GONE);
        binding.secSpecHot.setVisibility(chipId == binding.tabSpecHot.getId() ? View.VISIBLE : View.GONE);
        binding.secSpecSky.setVisibility(chipId == binding.tabSpecSky.getId() ? View.VISIBLE : View.GONE);
        binding.secSpecAbnormal.setVisibility(chipId == binding.tabSpecAbnormal.getId() ? View.VISIBLE : View.GONE);
        binding.secSpecAnomaly.setVisibility(chipId == binding.tabSpecAnomaly.getId() ? View.VISIBLE : View.GONE);
        binding.secSpecAuction.setVisibility(chipId == binding.tabSpecAuction.getId() ? View.VISIBLE : View.GONE);
        binding.secSpecDept.setVisibility(chipId == binding.tabSpecDept.getId() ? View.VISIBLE : View.GONE);
        binding.secSpecChip.setVisibility(chipId == binding.tabSpecChip.getId() ? View.VISIBLE : View.GONE);
        binding.secSpecTurnover.setVisibility(chipId == binding.tabSpecTurnover.getId() ? View.VISIBLE : View.GONE);
        loadActiveTab(false);
    }

    private void loadActiveTab(boolean force) {
        if (binding.secSpecStats.getVisibility() == View.VISIBLE) {
            if (force || loadedTabs.add("stats")) {
                loadStats(force);
                loadPool("up", force);
                loadPool("down", force);
                loadPool("break", force);
            }
        } else if (binding.secSpecLadder.getVisibility() == View.VISIBLE) {
            if (force || loadedTabs.add("ladder")) loadLadder(force);
        } else if (binding.secSpecDragon.getVisibility() == View.VISIBLE) {
            if (force || loadedTabs.add("dragon")) loadDragon(force);
        } else if (binding.secSpecHot.getVisibility() == View.VISIBLE) {
            if (force || loadedTabs.add("hot")) loadHot(force);
        } else if (binding.secSpecSky.getVisibility() == View.VISIBLE) {
            if (force || loadedTabs.add("sky")) loadSky(force);
        } else if (binding.secSpecAbnormal.getVisibility() == View.VISIBLE) {
            if (force || loadedTabs.add("abnormal")) loadAbnormal(force);
        } else if (binding.secSpecAnomaly.getVisibility() == View.VISIBLE) {
            if (force || loadedTabs.add("anomaly")) loadAnomalyList(force);
        } else if (binding.secSpecAuction.getVisibility() == View.VISIBLE) {
            if (force || loadedTabs.add("auction")) {
                loadAuctionBenchmark(force);
                loadAuctionOpportunities(force);
            }
        } else if (binding.secSpecChip.getVisibility() == View.VISIBLE) {
            if (force || loadedTabs.add("chip")) loadChip(force);
        } else if (binding.secSpecTurnover.getVisibility() == View.VISIBLE) {
            if (force || loadedTabs.add("turnover")) loadTurnover(force);
        }
    }

    private void loadStats(boolean force) {
        services().specials().limitStats("", state -> {
            SpecialsModels.LimitStats stats = state.data;
            boolean has = stats != null && (stats.touchedCount > 0 || stats.limitUpCount > 0);
            if (stats != null) {
                StringBuilder sb = new StringBuilder();
                sb.append("交易日 ").append(dash(stats.date)).append("\n");
                sb.append("封板率 ").append(Format.fmtPct(stats.sealRate))
                    .append(" · 涨停 ").append(Format.fmtNum(stats.limitUpCount, 0))
                    .append(" · 炸板 ").append(Format.fmtNum(stats.openCount, 0))
                    .append(" · 触板 ").append(Format.fmtNum(stats.touchedCount, 0)).append("\n");
                for (SpecialsModels.LevelCount lv : stats.levels) {
                    sb.append(lv.level).append(" ").append(Format.fmtNum(lv.count, 0)).append(" · ");
                }
                if (sb.length() > 0 && sb.charAt(sb.length() - 1) == ' ') sb.deleteCharAt(sb.length() - 1);
                binding.tvLimitStats.setText(sb.toString());
            }
            secStats.update(state, has, binding.tvLimitStats);
        }, force);
    }

    private void loadPool(String kind, boolean force) {
        // 按 kind 分发到对应仓库方法（池接口固定 page=1 size=100）
        if ("up".equals(kind)) {
            services().specials().limitUpPool(null, state -> renderPool(state, adLimitUp, secLimitUp, binding.listLimitupPool), force);
        } else if ("down".equals(kind)) {
            services().specials().limitDownPool(null, state -> renderPool(state, adLimitDown, secLimitDown, binding.listLimitdownPool), force);
        } else {
            services().specials().limitBreakPool(null, state -> renderPool(state, adLimitBreak, secLimitBreak, binding.listLimitbreakPool), force);
        }
    }

    private void renderPool(com.finaceplay.android.core.common.LiveState<List<SpecialsModels.PoolRow>> state,
                            RowAdapter adapter, SectionView section, View content) {
        List<SpecialsModels.PoolRow> list = state.data == null ? List.of() : state.data;
        List<DisplayRow> rows = new ArrayList<>();
        for (SpecialsModels.PoolRow p : list) rows.add(poolRow(p));
        adapter.setRows(rows);
        section.update(state, !rows.isEmpty(), content);
    }

    private void loadLadder(boolean force) {
        services().specials().limitLadder(state -> {
            List<SpecialsModels.PoolRow> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (SpecialsModels.PoolRow p : list) rows.add(poolRow(p));
            adLadder.setRows(rows);
            secLadder.update(state, !rows.isEmpty(), binding.listLadder);
        }, force);
    }

    private void loadDragon(boolean force) {
        services().specials().dragonTiger(dragonType, state -> {
            List<SpecialsModels.DragonTigerRow> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (SpecialsModels.DragonTigerRow d : list) rows.add(dragonRow(d));
            adDragon.setRows(rows);
            secDragon.update(state, !rows.isEmpty(), binding.listDragonTiger);
        }, force);
    }

    private void loadDept(String deptId) {
        services().specials().deptClassic(deptId, state -> {
            SpecialsModels.DeptClassicInfo info = state.data;
            if (info != null && info.departmentName != null && !info.departmentName.isEmpty()) {
                binding.tvDeptClassic.setText("营业部：" + info.departmentName
                    + " · 代表股 " + dash(info.stockName) + "（" + dash(info.thscode) + "）"
                    + " · 龙头模式 " + dash(info.boardPattern));
            }
            secDeptHist.update(state, info != null && info.departmentName != null && !info.departmentName.isEmpty(), binding.tvDeptClassic);
        }, false);
        services().specials().deptHistory(deptId, state -> {
            List<SpecialsModels.DragonTigerRow> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (SpecialsModels.DragonTigerRow d : list) rows.add(dragonRow(d));
            adDeptHist.setRows(rows);
            secDeptHist.update(state, !list.isEmpty(), binding.listDeptHist);
        }, false);
        // 营业部标签页的搜索列表复用同一历史结果
        adDeptSearch.setRows(adDeptHist.rows());
    }

    private void loadHot(boolean force) {
        services().specials().hotListWithQuotes("day", state -> {
            List<SpecialsModels.HotRow> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (SpecialsModels.HotRow h : list) rows.add(hotRow(h));
            adHot.setRows(rows);
            secHot.update(state, !rows.isEmpty(), binding.listHotRank);
        }, force);
    }

    /** 历史热股榜（按自然日查询，hot-stock-list-history）；日期留空回当日榜。 */
    private void loadHotHistory() {
        String date = binding.etHotDate.getText() == null ? "" : binding.etHotDate.getText().toString().trim();
        if (date.isEmpty()) {
            loadHot(true);
            return;
        }
        if (!date.matches("\\d{4}-\\d{2}-\\d{2}")) {
            Ui.toast(this, "日期格式应为 yyyy-MM-dd（留空查询当日榜）");
            return;
        }
        services().specials().hotListHistory(date, state -> {
            List<SpecialsModels.HotRow> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (SpecialsModels.HotRow h : list) rows.add(hotRow(h));
            adHot.setRows(rows);
            secHot.update(state, !rows.isEmpty(), binding.listHotRank);
        }, true);
    }

    private void loadHotTrend(String thscode, String name) {
        services().specials().hotRankTrend(thscode, "", "", state -> {
            List<SpecialsModels.HotRankPoint> pts = state.data == null ? List.of() : state.data;
            List<MarketModels.SeriesPoint> series = new ArrayList<>();
            for (SpecialsModels.HotRankPoint p : pts) series.add(new MarketModels.SeriesPoint(p.time, p.rank));
            binding.chartHotTrend.setSeries(List.of(new LineChartView.Series(series, Ui.accentColor(this), name)));
            binding.tvHotTrendHint.setText(name + "（" + thscode + "）近 14 日热股排名（数字越小越热门）");
            secHotTrend.update(state, !pts.isEmpty(), binding.chartHotTrend);
        }, false);
    }

    private void loadSky(boolean force) {
        services().specials().skyrocket("hour", state -> {
            List<SpecialsModels.HotRow> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (SpecialsModels.HotRow h : list) rows.add(hotRow(h));
            adSky.setRows(rows);
            secSky.update(state, !rows.isEmpty(), binding.listSkyrocket);
        }, force);
    }

    private void loadAbnormal(boolean force) {
        services().specials().abnormalMonitor("current", state -> {
            List<SpecialsModels.AbnormalRow> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (SpecialsModels.AbnormalRow a : list) rows.add(abnormalRow(a));
            adAbnormal.setRows(rows);
            secAbnormal.update(state, !rows.isEmpty(), binding.listAbnormalMonitor);
        }, force);
    }

    private void loadAnomalyList(boolean force) {
        services().specials().anomalyList("", state -> {
            List<SpecialsModels.AbnormalRow> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (SpecialsModels.AbnormalRow a : list) rows.add(abnormalRow(a));
            adAnomaly.setRows(rows);
            secAnomaly.update(state, !rows.isEmpty(), binding.listAnomalyList);
        }, force);
    }

    private void loadAuctionBenchmark(boolean force) {
        services().specials().auctionBenchmark(state -> {
            List<SpecialsModels.HotRow> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (SpecialsModels.HotRow h : list) rows.add(hotRow(h));
            adAuctionBench.setRows(rows);
            secAuctionBench.update(state, !rows.isEmpty(), binding.listAuctionBenchmark);
        }, force);
        services().specials().auctionOpportunityDates(state -> {
            List<String> dates = state.data == null ? List.of() : state.data;
            binding.tvAuctionDates.setText(dates.isEmpty() ? "暂无竞价机会日期" : "可选日期：" + String.join("、", dates.subList(0, Math.min(6, dates.size()))));
        }, force);
    }

    private void loadAuctionOpportunities(boolean force) {
        services().specials().auctionOpportunities("", state -> {
            List<SpecialsModels.AuctionOppRow> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (SpecialsModels.AuctionOppRow a : list) {
                DisplayRow r = new DisplayRow(a.name.isEmpty() ? a.thscode : a.name,
                    a.thscode + " · " + a.warnName + " · " + a.relatedBlock,
                    Format.fmtPct(a.bidChangeRatio), DisplayRow.toneOf(a.bidChangeRatio));
                r.tag = a;
                r.code = a.thscode;
                r.footer = "竞价价 " + Format.fmtPrice(a.bidPrice) + " · 竞价额 " + Format.fmtMoney(a.bidAmount)
                    + (a.explain == null || a.explain.isEmpty() ? "" : " · " + a.explain)
                    + (a.grade == null || a.grade.isEmpty() ? "" : " · 分级 " + a.grade);
                rows.add(r);
            }
            adAuctionOpp.setRows(rows);
            secAuctionOpp.update(state, !rows.isEmpty(), binding.listAuctionOpp);
        }, force);
    }

    private void loadChip(boolean force) {
        services().specials().chipShape("double_peak", "", state -> {
            List<SpecialsModels.AbnormalRow> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (SpecialsModels.AbnormalRow a : list) rows.add(abnormalRow(a));
            adChip.setRows(rows);
            secChip.update(state, !rows.isEmpty(), binding.listChipShape);
        }, force);
    }

    private void loadTurnover(boolean force) {
        services().specials().turnoverPrediction(state -> {
            List<SpecialsModels.TurnoverPredictionPoint> pts = state.data == null ? List.of() : state.data;
            List<MarketModels.SeriesPoint> predicted = new ArrayList<>();
            List<MarketModels.SeriesPoint> actual = new ArrayList<>();
            for (SpecialsModels.TurnoverPredictionPoint p : pts) {
                predicted.add(new MarketModels.SeriesPoint(p.time, p.predicted));
                actual.add(new MarketModels.SeriesPoint(p.time, p.actual));
            }
            binding.chartTurnover.setSeries(List.of(
                new LineChartView.Series(predicted, Ui.accentColor(this), "预测"),
                new LineChartView.Series(actual, Ui.accent2Color(this), "实际")));
            binding.tvTurnoverNote.setText(pts.isEmpty() ? "" : "预测（青）/ 实际（靛蓝）· 成交额预测快照");
            secTurnover.update(state, !pts.isEmpty(), binding.chartTurnover);
        }, force);
    }

    static DisplayRow poolRow(SpecialsModels.PoolRow p) {
        String title = !p.name.isEmpty() ? p.name : (!p.ticker.isEmpty() ? p.ticker : p.thscode);
        String sub = p.thscode;
        if (!p.continueText.isEmpty()) sub += " · " + p.continueText;
        if (!p.industry.isEmpty()) sub += " · " + p.industry;
        if (!p.tradeDate.isEmpty()) sub += " · " + p.tradeDate;
        DisplayRow r = new DisplayRow(title, sub, Format.fmtPct(p.changePct), DisplayRow.toneOf(p.changePct));
        r.tag = p;
        r.code = p.thscode;
        r.footer = "最新 " + Format.fmtPrice(p.last) + " · 封板 " + dash(p.limitTime)
            + " · 封单 " + Format.fmtMoney(p.sealMoney) + " · 开板 " + Format.fmtNum(p.openTimes, 0) + " 次"
            + " · 换手 " + Format.fmtPct(p.turnover) + " · 成交额 " + Format.fmtMoney(p.amount);
        return r;
    }

    static DisplayRow dragonRow(SpecialsModels.DragonTigerRow d) {
        DisplayRow r = new DisplayRow(d.name.isEmpty() ? d.thscode : d.name,
            d.thscode + " · " + dash(d.tradeDate) + (d.boardType == null || d.boardType.isEmpty() ? "" : " · " + d.boardType),
            Format.fmtMoney(d.netBuy),
            d.netBuy > 0 ? DisplayRow.Tone.UP : (d.netBuy < 0 ? DisplayRow.Tone.DOWN : DisplayRow.Tone.FLAT));
        r.tag = d;
        r.code = d.thscode;
        StringBuilder foot = new StringBuilder();
        foot.append("涨幅 ").append(Format.fmtPct(d.changePct));
        if (d.orgNet != null) foot.append(" · 机构净买 ").append(Format.fmtMoney(d.orgNet));
        if (d.hotMoneyNet != null) foot.append(" · 游资净买 ").append(Format.fmtMoney(d.hotMoneyNet));
        if (!d.conceptList.isEmpty()) foot.append(" · ").append(String.join("、", d.conceptList));
        else if (!d.limitReason.isEmpty()) foot.append(" · ").append(d.limitReason);
        r.footer = foot.toString();
        return r;
    }

    static DisplayRow hotRow(SpecialsModels.HotRow h) {
        String trend = "flat".equals(h.rankTrend) ? "持平" : "up".equals(h.rankTrend) ? "↑上升" : "down".equals(h.rankTrend) ? "↓下降" : "未知";
        DisplayRow r = new DisplayRow(h.name.isEmpty() ? h.thscode : h.name,
            h.thscode + " · 热度 " + dash(h.heat) + " · " + trend,
            h.changePct != null ? Format.fmtPct(h.changePct) : Format.Dash,
            DisplayRow.toneOf(h.changePct));
        r.tag = h;
        r.code = h.thscode;
        r.footer = "排名 #" + Format.fmtNum(h.rank, 0) + " · 最新 " + Format.fmtPrice(h.last);
        return r;
    }

    static DisplayRow abnormalRow(SpecialsModels.AbnormalRow a) {
        DisplayRow r = new DisplayRow(a.name.isEmpty() ? a.thscode : a.name,
            a.thscode + " · " + dash(a.monitorLabel) + " · " + dash(a.startTime),
            Format.fmtPct(a.changePct), DisplayRow.toneOf(a.changePct));
        r.tag = a;
        r.code = a.thscode;
        StringBuilder foot = new StringBuilder();
        if (!a.reason.isEmpty()) foot.append(a.reason);
        if (!a.keywords.isEmpty()) {
            if (foot.length() > 0) foot.append(" · ");
            foot.append(String.join("、", a.keywords));
        }
        r.footer = foot.toString();
        return r;
    }

    private static String dash(String s) {
        return s == null || s.isEmpty() ? Format.Dash : s;
    }
}
