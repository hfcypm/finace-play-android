package com.finaceplay.android.feature.derivatives;

import com.finaceplay.android.core.ui.RoutePaths;

import com.finaceplay.android.core.ui.OptionDetailParam;

import io.navcore.router.facade.annotation.Route;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;

import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.finaceplay.android.core.model.DerivativesModels;
import com.finaceplay.android.core.ui.DisplayRow;
import com.finaceplay.android.core.ui.FinanceActivity;
import com.finaceplay.android.core.ui.RowAdapter;
import com.finaceplay.android.core.ui.Ui;
import com.finaceplay.android.feature.derivatives.databinding.ActivityOptionsBinding;
import com.google.android.material.chip.Chip;

import java.util.ArrayList;
import java.util.List;

/**
 * 期权（对应 Web `/options`）：期权品种筛选 + 合约列表（limit 1000 分页取数）、
 * 文本筛选（品种/代码/名称/认购认沽）。点击合约进入期权详情。
 */
@Route(path = RoutePaths.OPTIONS, name = "期权列表")
public final class OptionsActivity extends FinanceActivity {
    private ActivityOptionsBinding binding;
    private RowAdapter adapter;
    private final List<DerivativesModels.ContractInfo> contracts = new ArrayList<>();
    private String varietyFilter = "";

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityOptionsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        setupToolbar("期权");

        adapter = new RowAdapter((row, pos) -> {
            if (row.tag instanceof DerivativesModels.ContractInfo c) navigator.openOptionDetail(this, new OptionDetailParam(c.thscode, c.name));
        });
        binding.listOptions.setLayoutManager(new LinearLayoutManager(this));
        binding.listOptions.setAdapter(adapter);

        binding.etOptionFilter.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { applyFilter(); }
            @Override public void afterTextChanged(Editable s) { }
        });

        binding.refreshLayout.setOnRefreshListener(() -> loadContracts(true));
        loadVarieties();
        loadContracts(false);
    }

    private void loadVarieties() {
        services().derivatives().optionsVarieties(state -> {
            List<DerivativesModels.VarietyInfo> varieties = state.data == null ? List.of() : state.data;
            binding.chipOptionVarieties.removeAllViews();
            Chip all = new Chip(this);
            all.setText("全部品种");
            all.setCheckable(true);
            all.setChecked(true);
            all.setOnCheckedChangeListener((btn, checked) -> {
                if (checked) {
                    varietyFilter = "";
                    applyFilter();
                }
            });
            binding.chipOptionVarieties.addView(all);
            for (DerivativesModels.VarietyInfo v : varieties) {
                Chip chip = new Chip(this);
                chip.setText((v.name == null || v.name.isEmpty() ? v.code : v.name));
                chip.setCheckable(true);
                chip.setOnCheckedChangeListener((btn, checked) -> {
                    if (checked) {
                        varietyFilter = v.code == null ? "" : v.code;
                        applyFilter();
                    }
                });
                binding.chipOptionVarieties.addView(chip);
            }
        }, false);
    }

    private void loadContracts(boolean force) {
        services().derivatives().optionsContracts(state -> {
            binding.refreshLayout.setRefreshing(false);
            contracts.clear();
            if (state.data != null) contracts.addAll(state.data);
            Ui.applyLive(binding.optionProgressTop, binding.optionErrorTop, binding.listOptions, null, state, !contracts.isEmpty());
            if (state.status == com.finaceplay.android.core.common.LiveState.Status.LIVE) {
                binding.tvOptionStatus.setText("共 " + contracts.size() + " 个期权合约 · 更新 " + Ui.timeHms(state.updatedAt));
            }
            applyFilter();
        }, force);
    }

    private void applyFilter() {
        String query = binding.etOptionFilter.getText() == null ? "" : binding.etOptionFilter.getText().toString().trim().toLowerCase();
        List<DisplayRow> rows = new ArrayList<>();
        for (DerivativesModels.ContractInfo c : contracts) {
            if (!varietyFilter.isEmpty() && !varietyFilter.equals(c.variety)) continue;
            if (!query.isEmpty()) {
                String hay = (c.thscode + " " + c.ticker + " " + c.name + " " + c.variety + " " + c.optionType).toLowerCase();
                if (!hay.contains(query)) continue;
            }
            DisplayRow r = FuturesActivity.contractRow(c);
            // 期权行补充行权价与认购/认沽语义
            r.footer = r.footer + (c.strikePrice != null ? " · 行权价 " + com.finaceplay.android.core.common.Format.fmtPrice(c.strikePrice) : "")
                + (c.optionType == null || c.optionType.isEmpty() ? "" : " · " + c.optionType);
            rows.add(r);
        }
        adapter.setRows(rows);
    }
}
