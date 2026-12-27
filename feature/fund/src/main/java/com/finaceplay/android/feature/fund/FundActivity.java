package com.finaceplay.android.feature.fund;

import android.os.Bundle;
import android.view.View;
import android.text.Editable;
import android.text.TextWatcher;

import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.finaceplay.android.core.common.Format;
import com.finaceplay.android.core.model.FundModels;
import com.finaceplay.android.core.model.MarketModels;
import com.finaceplay.android.core.model.MetaModels;
import com.finaceplay.android.core.ui.DisplayRow;
import com.finaceplay.android.core.ui.FinanceActivity;
import com.finaceplay.android.core.ui.LineChartView;
import com.finaceplay.android.core.ui.SectionView;
import com.finaceplay.android.core.ui.RowAdapter;
import com.finaceplay.android.core.ui.Ui;
import com.finaceplay.android.feature.fund.databinding.ActivityFundBinding;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 公募基金（对应 Web `/fund`）：精选基金资料卡（批量资料 + 净值快照）、场内 ETF 列表（含行情快照）、
 * 新基金募集（正在/即将）、QDII 额度（热门分类 + 汇总）。搜索按代码/名称/经理在当前列表内过滤，
 * 并支持检索命中基金直达详情。
 */
public final class FundActivity extends FinanceActivity {
    private static final String[] FEATURED_CODES = {
        "510300.SH", "510500.SH", "159915.SZ", "588000.SH", "510050.SH", "512880.SH",
        "005827.OF", "110011.OF", "161725.OF", "000001.OF", "110022.OF", "070010.OF"
    };

    private ActivityFundBinding binding;
    private RowAdapter adapter;
    private String mode = "featured";
    private final Map<String, FundModels.FundProfile> profiles = new HashMap<>();
    private final Map<String, FundModels.NavPoint> navLatest = new HashMap<>();
    private final List<DisplayRow> currentRows = new ArrayList<>();
    private SectionView secEtfFlow;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityFundBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        setupToolbar("公募基金");
        secEtfFlow = SectionView.of(binding.cardFundEtfFlow);

        adapter = new RowAdapter((row, pos) -> {
            String code = row.code;
            if ((code == null || code.isEmpty()) && row.tag instanceof FundModels.FundProfile p) code = p.thscode;
            if ((code == null || code.isEmpty()) && row.tag instanceof MetaModels.OfferingRow o) code = o.thscode;
            if (code != null && !code.isEmpty()) navigator.openFund(this, code, row.title);
        });
        binding.listFundMain.setLayoutManager(new LinearLayoutManager(this));
        binding.listFundMain.setAdapter(adapter);

        binding.etFundSearch.setOnEditorActionListener((v, actionId, event) -> {
            String text = v.getText() == null ? "" : v.getText().toString().trim();
            if (!text.isEmpty()) {
                // 搜索命中优先直达：先尝试以输入作为代码打开，未命中时由列表过滤提示
                if (text.toUpperCase().matches("\\d{6}\\.(OF|SH|SZ)")) {
                    navigator.openFund(this, text.toUpperCase(), text.toUpperCase());
                    return true;
                }
            }
            return false;
        });
        binding.etFundSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { applySearchFilter(); }
            @Override public void afterTextChanged(Editable s) { }
        });

        binding.chipFundMode.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            mode = id == binding.chipFundEtf.getId() ? "etf"
                : id == binding.chipFundOffer.getId() ? "offer"
                : id == binding.chipFundQuota.getId() ? "quota" : "featured";
            binding.cardFundEtfFlow.setVisibility("etf".equals(mode) ? View.VISIBLE : View.GONE);
            load(false);
        });

        binding.refreshLayout.setOnRefreshListener(() -> load(true));
        load(false);
    }

    private void load(boolean force) {
        switch (mode) {
            case "etf": loadEtfFlow(force); loadEtf(force); break;
            case "offer": loadOfferings(force); break;
            case "quota": loadQuota(force); break;
            default: loadFeatured(force); break;
        }
    }

    /** 宽基 ETF 申购净流入历史（etf-flow/net-inflow-historical，受限接口），与 Web 基金列表页章节一致。 */
    private void loadEtfFlow(boolean force) {
        services().fund().etfFlow(state -> {
            List<MarketModels.FlowPoint> pts = state.data == null ? List.of() : state.data;
            List<MarketModels.SeriesPoint> series = new ArrayList<>();
            for (MarketModels.FlowPoint p : pts) series.add(new MarketModels.SeriesPoint(p.time, p.main));
            binding.chartFundEtfFlow.setSeries(List.of(
                new LineChartView.Series(series, Ui.accentColor(this), "净流入")));
            secEtfFlow.update(state, !pts.isEmpty(), binding.chartFundEtfFlow);
        }, force);
    }

    private void loadFeatured(boolean force) {
        List<String> codes = List.of(FEATURED_CODES);
        services().fund().profilesBatch(codes, pstate -> {
            profiles.clear();
            if (pstate.data != null) profiles.putAll(pstate.data);
            services().fund().navSnapshot(codes, nstate -> {
                binding.refreshLayout.setRefreshing(false);
                navLatest.clear();
                if (nstate.data != null) {
                    for (FundModels.NavPoint p : nstate.data) {
                        FundModels.NavPoint old = navLatest.get(p.thscode);
                        if (old == null || p.time > old.time) navLatest.put(p.thscode, p);
                    }
                }
                List<DisplayRow> rows = new ArrayList<>();
                for (String code : codes) rows.add(featuredRow(code));
                finishRows(pstate.error != null ? pstate : nstate, rows, "精选基金");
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
        services().meta().tickerList("fund-etf", 12, 0, tstate -> {
            List<MetaModels.Ticker> tickers = tstate.data == null ? List.of() : tstate.data;
            if (tickers.isEmpty()) {
                binding.refreshLayout.setRefreshing(false);
                finishRows(tstate, List.of(), "场内 ETF");
                return;
            }
            List<String> codes = new ArrayList<>();
            Map<String, String> names = new HashMap<>();
            for (MetaModels.Ticker t : tickers) {
                codes.add(t.thscode);
                names.put(t.thscode, t.name);
            }
            services().fund().marketBatch(codes, qstate -> {
                binding.refreshLayout.setRefreshing(false);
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
                finishRows(qstate, rows, "场内 ETF（首屏 12 只）");
            }, force);
        }, force);
    }

    private void loadOfferings(boolean force) {
        services().fund().offerings("active", state -> {
            binding.refreshLayout.setRefreshing(false);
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
            finishRows(state, rows, "新基金募集（正在发售）");
        }, force);
    }

    private void loadQuota(boolean force) {
        String tab = "[\"remen\"]";
        services().fund().quotaSummary(tab, sstate -> {
            services().fund().quota(tab, null, qstate -> {
                binding.refreshLayout.setRefreshing(false);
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
                finishRows(qstate, rows, "QDII 额度（热门）");
            }, force);
        }, force);
    }

    private void finishRows(com.finaceplay.android.core.common.LiveState<?> state, List<DisplayRow> rows, String label) {
        currentRows.clear();
        currentRows.addAll(rows);
        Ui.applyLive(binding.fundProgressTop, binding.fundErrorTop, binding.listFundMain, null, state, !rows.isEmpty());
        if (state.status == com.finaceplay.android.core.common.LiveState.Status.LIVE) {
            binding.tvFundStatus.setText(label + " · 共 " + rows.size() + " 条 · 更新 " + Ui.timeHms(state.updatedAt));
        } else if (state.status == com.finaceplay.android.core.common.LiveState.Status.LOADING && rows.isEmpty()) {
            binding.tvFundStatus.setText(label + "加载中…");
        }
        applySearchFilter();
    }

    private void applySearchFilter() {
        if (binding == null || currentRows.isEmpty()) return;
        String query = binding.etFundSearch.getText() == null ? "" : binding.etFundSearch.getText().toString().trim().toLowerCase();
        if (query.isEmpty()) {
            adapter.setRows(currentRows);
            return;
        }
        List<DisplayRow> filtered = new ArrayList<>();
        for (DisplayRow r : currentRows) {
            String hay = (r.title + " " + r.subtitle + " " + (r.code == null ? "" : r.code)).toLowerCase();
            if (hay.contains(query)) filtered.add(r);
        }
        adapter.setRows(filtered);
    }

    private static String dash(String s) {
        return s == null || s.isEmpty() ? Format.Dash : s;
    }
}
