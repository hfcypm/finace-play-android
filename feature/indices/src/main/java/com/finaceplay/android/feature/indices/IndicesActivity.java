package com.finaceplay.android.feature.indices;

import com.finaceplay.android.core.ui.RoutePaths;

import com.finaceplay.android.core.ui.IndexDetailParam;

import io.navcore.router.facade.annotation.Route;

import com.finaceplay.android.core.common.Endpoints;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;

import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.finaceplay.android.core.common.LiveState;
import com.finaceplay.android.core.model.MetaModels;
import com.finaceplay.android.core.ui.DisplayRow;
import com.finaceplay.android.core.ui.FinanceActivity;
import com.finaceplay.android.core.ui.RowAdapter;
import com.finaceplay.android.core.ui.Ui;
import com.finaceplay.android.feature.indices.databinding.ActivityIndicesBinding;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 指数与板块（对应 Web `/indices`）：概念/行业/区域/特色四库目录合并指数快照涨跌幅、
 * 涨幅榜排序、新上概念（受限接口按权限状态展示）。点击进入指数详情。
 */
@Route(path = RoutePaths.INDICES, name = "指数列表")
public final class IndicesActivity extends FinanceActivity {
    private ActivityIndicesBinding binding;
    private RowAdapter adapter;
    private final List<MetaModels.IndexInfo> all = new ArrayList<>();
    private String tag = "cn_concept";
    private boolean gainersMode;
    private boolean newConceptsMode;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityIndicesBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        setupToolbar("指数与板块");

        adapter = new RowAdapter((row, pos) -> {
            if (row.tag instanceof MetaModels.IndexInfo i) navigator.openIndexDetail(this, new IndexDetailParam(i.thscode, i.name));
        });
        binding.listIndices.setLayoutManager(new LinearLayoutManager(this));
        binding.listIndices.setAdapter(adapter);

        binding.etIndexSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { applyFilter(); }
            @Override public void afterTextChanged(Editable s) { }
        });

        binding.chipIndexTag.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            gainersMode = id == binding.chipTagGainers.getId();
            newConceptsMode = id == binding.chipTagNew.getId();
            if (id == binding.chipTagIndustry.getId()) tag = "industry";
            else if (id == binding.chipTagRegion.getId()) tag = "region";
            else if (id == binding.chipTagFeature.getId()) tag = "tszs";
            else tag = "cn_concept";
            load(false);
        });

        binding.refreshLayout.setOnRefreshListener(() -> load(true));
        load(false);
        startPolling(() -> load(true), 15_000, Endpoints.API_A_SHARE_INDEX_PRICES_SNAPSHOT);
    }

    private void load(boolean force) {
        if (newConceptsMode) {
            services().indices().newConcepts(state -> render(state, state.data), force);
            return;
        }
        services().indices().catalogWithQuotes(tag, state -> {
            binding.refreshLayout.setRefreshing(false);
            render(state, state.data);
        }, force);
        // gainers 模式在同一次目录结果上按涨跌幅降序（见 applyFilter）
        if (force) {
            // catalogWithQuotes 已由上方回调渲染
        }
    }

    private void render(LiveState<List<MetaModels.IndexInfo>> state, List<MetaModels.IndexInfo> data) {
        binding.refreshLayout.setRefreshing(false);
        all.clear();
        if (data != null) all.addAll(data);
        Ui.applyLive(binding.indexProgressTop, binding.indexErrorTop, binding.listIndices, null, state, !all.isEmpty());
        if (state.status == LiveState.Status.LIVE) {
            binding.tvIndexStatus.setText("共 " + all.size() + " 个指数/板块 · 更新 " + Ui.timeHms(state.updatedAt));
        } else if (state.status == LiveState.Status.LOADING && all.isEmpty()) {
            binding.tvIndexStatus.setText("指数目录加载中…");
        }
        applyFilter();
    }

    private void applyFilter() {
        String query = binding.etIndexSearch.getText() == null ? "" : binding.etIndexSearch.getText().toString().trim().toLowerCase();
        List<MetaModels.IndexInfo> filtered = new ArrayList<>();
        for (MetaModels.IndexInfo info : all) {
            if (!query.isEmpty()) {
                String hay = (info.thscode + " " + info.name).toLowerCase();
                if (!hay.contains(query)) continue;
            }
            filtered.add(info);
        }
        if (gainersMode) {
            filtered.sort(Comparator.comparing((MetaModels.IndexInfo i) -> i.changePct == null ? Double.NEGATIVE_INFINITY : i.changePct).reversed());
        }
        List<DisplayRow> rows = new ArrayList<>();
        for (MetaModels.IndexInfo info : filtered) {
            DisplayRow r = new DisplayRow(info.name.isEmpty() ? info.thscode : info.name,
                info.thscode + " · 最新 " + com.finaceplay.android.core.common.Format.fmtPrice(info.last),
                com.finaceplay.android.core.common.Format.fmtPct(info.changePct),
                DisplayRow.toneOf(info.changePct));
            r.tag = info;
            r.code = info.thscode;
            if (info.amount != null) r.footer = "成交额 " + com.finaceplay.android.core.common.Format.fmtMoney(info.amount);
            rows.add(r);
        }
        adapter.setRows(rows);
    }
}
