package com.finaceplay.android.feature.fund;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import com.finaceplay.android.core.common.Format;
import com.finaceplay.android.core.common.LiveState;
import com.finaceplay.android.core.data.FundRepository;
import com.finaceplay.android.core.data.MetaRepository;
import com.finaceplay.android.core.model.FundModels;
import com.finaceplay.android.core.model.MarketModels;
import com.finaceplay.android.core.model.MetaModels;
import com.finaceplay.android.core.ui.DisplayRow;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 公募基金页面的 ViewModel 试点（自 FundActivity 拆出）：
 * 持有模式/搜索词/行数据与各区块 LiveState，对外只发布不可变 {@link UiState}；
 * Activity 负责渲染（列表、状态条、ETF 净流入图表）。行构建与加载编排逻辑
 * 与原 Activity 实现逐字一致，仅把直接操作视图的调用换成状态发布。
 */
public final class FundViewModel extends ViewModel {

    /** 页面快照：列表行（未过滤/已过滤）、列表状态与文案、下拉刷新标志、ETF 净流入区块状态。 */
    public static final class UiState {
        public final List<DisplayRow> rows;
        public final List<DisplayRow> visibleRows;
        public final LiveState<?> listState;
        public final String listLabel;
        public final boolean refreshing;
        public final LiveState<List<MarketModels.FlowPoint>> etfFlowState;
        public final List<MarketModels.FlowPoint> etfFlowPoints;

        UiState(List<DisplayRow> rows, List<DisplayRow> visibleRows, LiveState<?> listState,
                String listLabel, boolean refreshing,
                LiveState<List<MarketModels.FlowPoint>> etfFlowState,
                List<MarketModels.FlowPoint> etfFlowPoints) {
            this.rows = rows;
            this.visibleRows = visibleRows;
            this.listState = listState;
            this.listLabel = listLabel;
            this.refreshing = refreshing;
            this.etfFlowState = etfFlowState;
            this.etfFlowPoints = etfFlowPoints;
        }
    }

    private static final String[] FEATURED_CODES = {
            "510300.SH", "510500.SH", "159915.SZ", "588000.SH", "510050.SH", "512880.SH",
            "005827.OF", "110011.OF", "161725.OF", "000001.OF", "110022.OF", "070010.OF"
    };

    private final FundRepository fundRepo;
    private final MetaRepository metaRepo;
    private final MutableLiveData<UiState> state = new MutableLiveData<>();

    private String mode = "featured";
    private String query = "";
    private boolean loadStarted;
    private final Map<String, FundModels.FundProfile> profiles = new HashMap<>();
    private final Map<String, FundModels.NavPoint> navLatest = new HashMap<>();
    private List<DisplayRow> currentRows = List.of();
    private LiveState<?> listState = LiveState.loading(List.of());
    private String listLabel = "";
    private boolean refreshing = true;
    private LiveState<List<MarketModels.FlowPoint>> etfFlowState;
    private List<MarketModels.FlowPoint> etfFlowPoints = List.of();

    public FundViewModel(FundRepository fundRepo, MetaRepository metaRepo) {
        this.fundRepo = fundRepo;
        this.metaRepo = metaRepo;
        publish();
    }

    public LiveData<UiState> getState() {
        return state;
    }

    public void setMode(String mode) {
        this.mode = mode == null ? "featured" : mode;
    }

    /** 首次进入才加载（页面重建时状态已保留，不重复发请求）。 */
    public void loadIfNeeded() {
        if (loadStarted) return;
        loadStarted = true;
        load(false);
    }

    public void load(boolean force) {
        refreshing = true;
        publish();
        switch (mode) {
            case "etf":
                loadEtfFlow(force);
                loadEtf(force);
                break;
            case "offer":
                loadOfferings(force);
                break;
            case "quota":
                loadQuota(force);
                break;
            default:
                loadFeatured(force);
                break;
        }
    }

    /** 搜索过滤在状态层计算：visibleRows 为当前 query 过滤后的行。 */
    public void applyQuery(String queryText) {
        this.query = queryText == null ? "" : queryText.trim().toLowerCase();
        publish();
    }

    /** 宽基 ETF 申购净流入历史（etf-flow/net-inflow-historical，受限接口），与 Web 基金列表页章节一致。 */
    private void loadEtfFlow(boolean force) {
        fundRepo.etfFlow(etfState -> {
            etfFlowState = etfState;
            etfFlowPoints = etfState.data == null ? List.of() : etfState.data;
            publish();
        }, force);
    }

    private void loadFeatured(boolean force) {
        List<String> codes = List.of(FEATURED_CODES);
        fundRepo.profilesBatch(codes, pstate -> {
            profiles.clear();
            if (pstate.data != null) profiles.putAll(pstate.data);
            fundRepo.navSnapshot(codes, nstate -> {
                navLatest.clear();
                if (nstate.data != null) {
                    for (FundModels.NavPoint p : nstate.data) {
                        FundModels.NavPoint old = navLatest.get(p.thscode);
                        if (old == null || p.time > old.time) navLatest.put(p.thscode, p);
                    }
                }
                List<DisplayRow> rows = new ArrayList<>();
                for (String code : codes) rows.add(featuredRow(code));
                publishRows(pstate.error != null ? pstate : nstate, rows, "精选基金");
            }, force);
        }, force);
    }

    private DisplayRow featuredRow(String code) {
        FundModels.FundProfile p = profiles.get(code);
        FundModels.NavPoint nav = navLatest.get(code);
        String name = p != null && !p.name.isEmpty() ? p.name : code;
        String sub = code + (p != null && p.fundType != null && !p.fundType.isEmpty() ? " · " + p.fundType : "")
                + (p != null && p.manager != null && !p.manager.isEmpty() ? " · 经理 " + p.manager : "");
        String right = nav != null ? Format.fmtPrice(nav.unitNav) : Format.Dash;
        DisplayRow r = new DisplayRow(name, sub, right,
                nav != null ? DisplayRow.toneOf(nav.changePct) : DisplayRow.Tone.NEUTRAL);
        r.code = code;
        r.tag = p;
        String foot = "";
        if (nav != null && nav.changePct != 0) foot += "日涨幅 " + Format.fmtPct(nav.changePct) + " · ";
        if (p != null) {
            foot += "规模 " + Format.fmtMoney(p.fundScale) + " · " + (p.companyName == null ? "" : p.companyName);
        }
        r.footer = foot;
        return r;
    }

    private void loadEtf(boolean force) {
        metaRepo.tickerList("fund-etf", 12, 0, tstate -> {
            List<MetaModels.Ticker> tickers = tstate.data == null ? List.of() : tstate.data;
            if (tickers.isEmpty()) {
                publishRows(tstate, List.of(), "场内 ETF");
                return;
            }
            List<String> codes = new ArrayList<>();
            Map<String, String> names = new HashMap<>();
            for (MetaModels.Ticker t : tickers) {
                codes.add(t.thscode);
                names.put(t.thscode, t.name);
            }
            fundRepo.marketBatch(codes, qstate -> {
                List<DisplayRow> rows = new ArrayList<>();
                if (qstate.data != null && !qstate.data.isEmpty()) {
                    for (MarketModels.Quote q : qstate.data) {
                        DisplayRow r = DisplayRow.quote(q);
                        String n = names.get(q.thscode);
                        if (n != null && !n.isEmpty()) {
                            // 保持行情行价格语义，仅在名称缺失时补目录名称
                            if (q.name == null || q.name.isEmpty()) r.title = n;
                        }
                        rows.add(r);
                    }
                } else {
                    for (MetaModels.Ticker t : tickers) {
                        DisplayRow r = new DisplayRow(t.name.isEmpty() ? t.thscode : t.name, t.thscode, Format.Dash, DisplayRow.Tone.NEUTRAL);
                        r.tag = t;
                        r.code = t.thscode;
                        rows.add(r);
                    }
                }
                publishRows(qstate, rows, "场内 ETF（首屏 12 只）");
            }, force);
        }, force);
    }

    private void loadOfferings(boolean force) {
        fundRepo.offerings("active", state -> {
            List<DisplayRow> rows = new ArrayList<>();
            if (state.data != null) {
                for (MetaModels.OfferingRow o : state.data) {
                    DisplayRow r = new DisplayRow(o.name.isEmpty() ? o.thscode : o.name,
                            o.thscode + " · 认购 " + o.startDate + " ~ " + o.endDate,
                            o.issuePrice != null ? Format.fmtPrice(o.issuePrice) + " 元" : "发行价待定",
                            DisplayRow.Tone.ACCENT);
                    r.tag = o;
                    r.code = o.thscode;
                    r.footer = o.raiseTarget + " · 上市 " + o.listingDate;
                    rows.add(r);
                }
            }
            publishRows(state, rows, "新基金募集（正在发售）");
        }, force);
    }

    private void loadQuota(boolean force) {
        String tab = "[\"remen\"]";
        fundRepo.quotaSummary(tab, sstate -> {
            fundRepo.quota(tab, null, qstate -> {
                List<DisplayRow> rows = new ArrayList<>();
                if (sstate.data != null) {
                    for (FundModels.QuotaSummaryRow s : sstate.data) {
                        DisplayRow r = new DisplayRow(s.name, "QDII 汇总 · 剩余额度 " + dash(s.unlimited),
                                dash(s.totalLimit), DisplayRow.Tone.ACCENT);
                        r.footer = "总额度 " + dash(s.total) + " · 可申购 " + dash(s.buy);
                        rows.add(r);
                    }
                }
                if (qstate.data != null) {
                    for (FundModels.QuotaFund f : qstate.data.funds) {
                        DisplayRow r = new DisplayRow(f.fundName.isEmpty() ? f.thscode : f.fundName,
                                f.thscode + " · " + f.group,
                                dash(f.quota), DisplayRow.Tone.NEUTRAL);
                        r.tag = f;
                        r.code = f.thscode;
                        r.footer = f.year == null || f.year.isEmpty() ? "" : "年份 " + f.year;
                        rows.add(r);
                    }
                }
                publishRows(qstate, rows, "QDII 额度（热门）");
            }, force);
        }, force);
    }

    private void publishRows(LiveState<?> state, List<DisplayRow> rows, String label) {
        this.currentRows = List.copyOf(rows);
        this.listState = state;
        this.listLabel = label;
        this.refreshing = false;
        publish();
    }

    private void publish() {
        List<DisplayRow> visible;
        if (query.isEmpty()) {
            visible = currentRows;
        } else {
            visible = new ArrayList<>();
            for (DisplayRow r : currentRows) {
                String hay = (r.title + " " + r.subtitle + " " + (r.code == null ? "" : r.code)).toLowerCase();
                if (hay.contains(query)) visible.add(r);
            }
        }
        state.setValue(new UiState(
                Collections.unmodifiableList(new ArrayList<>(currentRows)),
                Collections.unmodifiableList(new ArrayList<>(visible)),
                listState, listLabel, refreshing,
                etfFlowState, List.copyOf(etfFlowPoints)));
    }

    private static String dash(String s) {
        return s == null || s.isEmpty() ? Format.Dash : s;
    }

    /** 手动工厂：仓库由 AppServices 组合根提供（保持本仓无 DI 框架的既有风格）。 */
    public static final class Factory implements ViewModelProvider.Factory {
        private final FundRepository fundRepo;
        private final MetaRepository metaRepo;

        public Factory(FundRepository fundRepo, MetaRepository metaRepo) {
            this.fundRepo = fundRepo;
            this.metaRepo = metaRepo;
        }

        @NonNull
        @Override
        @SuppressWarnings("unchecked")
        public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
            if (modelClass == FundViewModel.class) {
                return (T) new FundViewModel(fundRepo, metaRepo);
            }
            throw new IllegalArgumentException("Unknown ViewModel class: " + modelClass.getName());
        }
    }
}
