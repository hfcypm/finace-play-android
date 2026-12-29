package com.finaceplay.android.feature.fund;

import com.finaceplay.android.core.ui.RoutePaths;

import com.finaceplay.android.core.ui.FundDetailParam;

import io.navcore.router.facade.annotation.Route;

import android.os.Bundle;
import android.view.View;
import android.text.Editable;
import android.text.TextWatcher;

import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.finaceplay.android.core.common.LiveState;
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
import java.util.List;

/**
 * 公募基金（对应 Web `/fund`）：精选基金资料卡（批量资料 + 净值快照）、场内 ETF 列表（含行情快照）、
 * 新基金募集（正在/即将）、QDII 额度（热门分类 + 汇总）。搜索按代码/名称/经理在当前列表内过滤，
 * 并支持检索命中基金直达详情。
 * 页面状态由 FundViewModel 以 UiState 发布，本类只负责渲染（试点模式，后续页面照此拆分）。
 */
@Route(path = RoutePaths.FUND, name = "基金列表")
public final class FundActivity extends FinanceActivity {

    private ActivityFundBinding binding;
    private RowAdapter adapter;
    private FundViewModel viewModel;
    private SectionView secEtfFlow;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityFundBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        setupToolbar("公募基金");
        secEtfFlow = SectionView.of(binding.cardFundEtfFlow);
        viewModel = new ViewModelProvider(this,
            new FundViewModel.Factory(services().fund(), services().meta())).get(FundViewModel.class);
        viewModel.getState().observe(this, this::render);

        adapter = new RowAdapter((row, pos) -> {
            String code = row.code;
            if ((code == null || code.isEmpty()) && row.tag instanceof FundModels.FundProfile p) code = p.thscode;
            if ((code == null || code.isEmpty()) && row.tag instanceof MetaModels.OfferingRow o) code = o.thscode;
            if (code != null && !code.isEmpty()) navigator.openFundDetail(this, new FundDetailParam(code, row.title));
        });
        binding.listFundMain.setLayoutManager(new LinearLayoutManager(this));
        binding.listFundMain.setAdapter(adapter);

        binding.etFundSearch.setOnEditorActionListener((v, actionId, event) -> {
            String text = v.getText() == null ? "" : v.getText().toString().trim();
            if (!text.isEmpty()) {
                // 搜索命中优先直达：先尝试以输入作为代码打开，未命中时由列表过滤提示
                if (text.toUpperCase().matches("\\d{6}\\.(OF|SH|SZ)")) {
                    navigator.openFundDetail(this, new FundDetailParam(text.toUpperCase(), text.toUpperCase()));
                    return true;
                }
            }
            return false;
        });
        binding.etFundSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { viewModel.applyQuery(s == null ? "" : s.toString()); }
            @Override public void afterTextChanged(Editable s) { }
        });

        binding.chipFundMode.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            String mode = id == binding.chipFundEtf.getId() ? "etf"
                : id == binding.chipFundOffer.getId() ? "offer"
                : id == binding.chipFundQuota.getId() ? "quota" : "featured";
            binding.cardFundEtfFlow.setVisibility("etf".equals(mode) ? View.VISIBLE : View.GONE);
            viewModel.setMode(mode);
            viewModel.load(false);
        });

        binding.refreshLayout.setOnRefreshListener(() -> viewModel.load(true));
        viewModel.loadIfNeeded();
    }

    /** 渲染 ViewModel 快照：状态条 + 列表 + 可见行 + ETF 净流入图区（与旧 finishRows 语义一致）。 */
    private void render(FundViewModel.UiState ui) {
        if (binding == null || ui == null) return;
        binding.refreshLayout.setRefreshing(ui.refreshing);
        adapter.setRows(ui.visibleRows);
        Ui.applyLive(binding.fundProgressTop, binding.fundErrorTop, binding.listFundMain, null,
            ui.listState, !ui.rows.isEmpty());
        if (ui.listState != null && ui.listState.status == LiveState.Status.LIVE) {
            binding.tvFundStatus.setText(ui.listLabel + " · 共 " + ui.rows.size() + " 条 · 更新 " + Ui.timeHms(ui.listState.updatedAt));
        } else if (ui.listState != null && ui.listState.status == LiveState.Status.LOADING && ui.rows.isEmpty()) {
            binding.tvFundStatus.setText(ui.listLabel + "加载中…");
        }
        if (ui.etfFlowState != null) {
            List<MarketModels.SeriesPoint> series = new ArrayList<>();
            for (MarketModels.FlowPoint pt : ui.etfFlowPoints) {
                series.add(new MarketModels.SeriesPoint(pt.time, pt.main));
            }
            binding.chartFundEtfFlow.setSeries(List.of(
                new LineChartView.Series(series, Ui.accentColor(this), "净流入")));
            secEtfFlow.update(ui.etfFlowState, !ui.etfFlowPoints.isEmpty(), binding.chartFundEtfFlow);
        }
    }
}
