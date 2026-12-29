package com.finaceplay.android.feature.market;

import com.finaceplay.android.core.ui.RoutePaths;

import io.navcore.router.facade.annotation.Route;

import com.finaceplay.android.core.common.Endpoints;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.finaceplay.android.core.common.Fields;
import com.finaceplay.android.core.common.Format;
import com.finaceplay.android.core.common.LiveState;
import com.finaceplay.android.core.datastore.FinancePrefs;
import com.finaceplay.android.core.model.MarketModels;
import com.finaceplay.android.core.ui.DisplayRow;
import com.finaceplay.android.core.ui.FinanceActivity;
import com.finaceplay.android.core.ui.LineChartView;
import com.finaceplay.android.core.ui.RowAdapter;
import com.finaceplay.android.core.ui.StockDetailParam;
import com.finaceplay.android.core.ui.Ui;
import com.finaceplay.android.feature.market.databinding.ActivityMarketBinding;
import com.google.android.material.chip.Chip;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * 行情中心（对应 Web `/market`）：全市场 A 股分页聚合（1000/页）、代码/名称搜索、行业筛选、
 * 自选范围切换与最多 4 只个股归一化走势对比（长按行选择）。行情缺失显示 `--`，不填充。
 */
@Route(path = RoutePaths.MARKET, name = "行情")
public final class MarketActivity extends FinanceActivity {
    private ActivityMarketBinding binding;
    private RowAdapter adapter;
    private final List<MarketModels.Quote> allQuotes = new ArrayList<>();
    private String industryFilter = "";
    private final LinkedHashSet<String> compareCodes = new LinkedHashSet<>();
    private boolean compareMode;
    private boolean industriesBuilt;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMarketBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        setupToolbar("市场行情");

        adapter = new RowAdapter((row, pos) -> {
            if (row.tag instanceof MarketModels.Quote q) navigator.openStockDetail(this, new StockDetailParam(q.thscode, q.name, ""));
        });
        adapter.setOnRowLongClick((row, pos) -> {
            if (row.tag instanceof MarketModels.Quote q) {
                toggleCompare(q.thscode);
                return true;
            }
            return false;
        });
        binding.listMarket.setLayoutManager(new LinearLayoutManager(this));
        binding.listMarket.setAdapter(adapter);

        binding.etMarketSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { applyFilter(); }
            @Override public void afterTextChanged(Editable s) { }
        });

        binding.chipMarketScope.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            compareMode = id == binding.chipScopeCompare.getId();
            binding.containerCompare.setVisibility(compareMode ? View.VISIBLE : View.GONE);
            binding.listMarket.setVisibility(compareMode ? View.GONE : View.VISIBLE);
            if (compareMode) loadCompare();
            else applyFilter();
        });

        binding.btnClearCompare.setOnClickListener(v -> {
            compareCodes.clear();
            updateCompareLabel();
            loadCompare();
        });

        binding.refreshLayout.setOnRefreshListener(() -> loadBoard(true));

        loadBoard(false);
        startPolling(() -> loadBoard(true), 15_000, Endpoints.API_A_SHARE_PRICES_SNAPSHOT);
    }

    private void loadBoard(boolean force) {
        services().market().fullMarket(state -> {
            binding.refreshLayout.setRefreshing(false);
            if (state.data != null) {
                allQuotes.clear();
                allQuotes.addAll(state.data);
                if (!industriesBuilt) {
                    buildIndustryChips();
                    industriesBuilt = true;
                }
                applyFilter();
            }
            boolean hasData = !allQuotes.isEmpty();
            if (state.status == LiveState.Status.LIVE) {
                binding.tvMarketStatus.setText("共 " + allQuotes.size() + " 只 · 更新 " + Ui.timeHms(state.updatedAt));
                binding.tvMarketStatus.setTextColor(Ui.textSecondary(this));
            } else if (state.error != null) {
                binding.tvMarketStatus.setText(hasData
                    ? state.error + " · 已显示上次数据（" + Ui.timeHms(state.updatedAt) + "）"
                    : state.error);
                binding.tvMarketStatus.setTextColor(
                    state.status == LiveState.Status.RESTRICTED || state.status == LiveState.Status.STALE
                        ? Ui.goldColor(this) : Ui.errorColor(this));
            } else if (state.status == LiveState.Status.LOADING) {
                binding.tvMarketStatus.setText("全市场行情加载中…（分页聚合 1000/页）");
            }
            if (compareMode) loadCompare();
        }, force);
    }

    private void buildIndustryChips() {
        Map<String, Integer> counts = new HashMap<>();
        for (MarketModels.Quote q : allQuotes) {
            String ind = industryOf(q);
            if (!ind.isEmpty()) counts.merge(ind, 1, Integer::sum);
        }
        List<Map.Entry<String, Integer>> sorted = new ArrayList<>(counts.entrySet());
        sorted.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        binding.chipIndustry.removeAllViews();
        Chip all = new Chip(this);
        all.setText("全部行业");
        all.setCheckable(true);
        all.setChecked(true);
        all.setOnCheckedChangeListener((btn, checked) -> {
            if (checked) {
                industryFilter = "";
                applyFilter();
            }
        });
        binding.chipIndustry.addView(all);
        int limit = Math.min(40, sorted.size());
        for (int i = 0; i < limit; i++) {
            Map.Entry<String, Integer> e = sorted.get(i);
            Chip chip = new Chip(this);
            chip.setText(e.getKey() + "（" + e.getValue() + "）");
            chip.setCheckable(true);
            chip.setTag(e.getKey());
            chip.setOnCheckedChangeListener((btn, checked) -> {
                if (checked) {
                    industryFilter = e.getKey();
                    applyFilter();
                }
            });
            binding.chipIndustry.addView(chip);
        }
    }

    static String industryOf(MarketModels.Quote q) {
        if (q.raw == null) return "";
        String ind = Fields.pickStr(q.raw, new String[]{"industry", "industry_name", "plate_name", "sector"});
        return ind == null ? "" : ind.trim();
    }

    private void applyFilter() {
        if (compareMode) return;
        String query = binding.etMarketSearch.getText() == null ? "" : binding.etMarketSearch.getText().toString().trim().toLowerCase();
        boolean watchOnly = binding.chipScopeWatch != null
            && binding.chipMarketScope.getCheckedChipId() == binding.chipScopeWatch.getId();
        List<String> watch = watchOnly ? FinancePrefs.getWatchlist(this) : List.of();
        List<DisplayRow> rows = new ArrayList<>();
        for (MarketModels.Quote q : allQuotes) {
            if (watchOnly && !watch.contains(q.thscode)) continue;
            if (!industryFilter.isEmpty() && !industryFilter.equals(industryOf(q))) continue;
            if (!query.isEmpty()) {
                String hay = (q.thscode + " " + q.ticker + " " + q.name).toLowerCase();
                if (!hay.contains(query)) continue;
            }
            rows.add(DisplayRow.quote(q));
        }
        adapter.setRows(rows);
        if (!allQuotes.isEmpty()) {
            binding.tvMarketStatus.setText("筛选结果 " + rows.size() + " 只（共 " + allQuotes.size() + " 只）");
        }
    }

    private void toggleCompare(String code) {
        if (code == null || code.isEmpty()) return;
        if (compareCodes.contains(code)) {
            compareCodes.remove(code);
        } else {
            if (compareCodes.size() >= 4) {
                Ui.toast(this, "最多对比 4 只个股");
                return;
            }
            compareCodes.add(code);
        }
        updateCompareLabel();
        if (compareMode) loadCompare();
        else Ui.toast(this, compareCodes.isEmpty() ? "已取消对比标的" : "已选 " + compareCodes.size() + " 只，切换到“对比走势”查看");
    }

    private void updateCompareLabel() {
        binding.tvCompareSelected.setText(compareCodes.isEmpty()
            ? "尚未选择标的（在行情列表长按行选择）"
            : "已选 " + String.join("、", compareCodes));
    }

    private void loadCompare() {
        if (compareCodes.isEmpty()) {
            binding.chartCompare.setSeries(List.of());
            updateCompareLabel();
            return;
        }
        List<String> codes = new ArrayList<>(compareCodes);
        services().market().batchKline(codes, "stock", state -> {
            Map<String, List<MarketModels.SeriesPoint>> data = state.data == null ? Map.of() : state.data;
            int[] colors = new int[]{
                Ui.accentColor(this), Ui.upColor(this), Ui.downColor(this), Ui.goldColor(this)
            };
            List<LineChartView.Series> series = new ArrayList<>();
            Map<String, String> names = new HashMap<>();
            for (MarketModels.Quote q : allQuotes) names.put(q.thscode, q.name);
            int i = 0;
            for (String code : codes) {
                List<MarketModels.SeriesPoint> pts = data.get(code);
                if (pts != null && !pts.isEmpty()) {
                    String label = names.getOrDefault(code, code);
                    series.add(new LineChartView.Series(pts, colors[i % colors.length], label.isEmpty() ? code : label));
                }
                i++;
            }
            binding.chartCompare.setSeries(series);
            if (state.error != null && series.isEmpty()) {
                binding.chartCompare.setEmptyText(state.error);
            } else {
                binding.chartCompare.setEmptyText("暂无对比数据");
            }
            updateCompareLabel();
        }, false);
    }
}
