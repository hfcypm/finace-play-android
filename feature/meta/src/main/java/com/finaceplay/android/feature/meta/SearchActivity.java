package com.finaceplay.android.feature.meta;

import com.finaceplay.android.core.ui.RoutePaths;

import com.finaceplay.android.core.ui.SearchParam;
import com.finaceplay.android.core.ui.TickerParam;
import io.navcore.router.PageParams;

import io.navcore.router.facade.annotation.Route;

import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.finaceplay.android.core.model.MetaModels;
import com.finaceplay.android.core.ui.DisplayRow;
import com.finaceplay.android.core.ui.FinanceActivity;
import com.finaceplay.android.core.ui.RowAdapter;
import com.finaceplay.android.core.ui.Ui;
import com.finaceplay.android.feature.meta.databinding.ActivitySearchBinding;

import java.util.ArrayList;
import java.util.List;

/**
 * 全局搜索（对应 Web shell 全局搜索）：220ms 防抖后 calling ticker_search（limit 20），
 * 结果按 Router.classify 分发到个股/指数/基金/期货/期权详情。输入完整代码（6 位数字+后缀）可直达。
 */
@Route(path = RoutePaths.SEARCH, name = "搜索")
public final class SearchActivity extends FinanceActivity {
    private ActivitySearchBinding binding;
    private RowAdapter adapter;
    private final List<MetaModels.Ticker> results = new ArrayList<>();
    private final android.os.Handler debounce = new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable pendingSearch;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySearchBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        setupToolbar("全局搜索");

        adapter = new RowAdapter((row, pos) -> {
            if (row.tag instanceof MetaModels.Ticker t) {
                navigator.openTicker(this, new TickerParam(t.thscode, t.assetType, t.name));
            }
        });
        binding.listSearchResults.setLayoutManager(new LinearLayoutManager(this));
        binding.listSearchResults.setAdapter(adapter);

        binding.etSearchQuery.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {
                String q = s == null ? "" : s.toString().trim();
                if (pendingSearch != null) debounce.removeCallbacks(pendingSearch);
                if (q.isEmpty()) {
                    results.clear();
                    adapter.setRows(List.of());
                    binding.tvSearchHint.setText("输入代码、名称或拼音…");
                    return;
                }
                pendingSearch = () -> runSearch(q);
                debounce.postDelayed(pendingSearch, 220);
            }
            @Override public void afterTextChanged(android.text.Editable s) { }
        });

        binding.etSearchQuery.setOnEditorActionListener((v, actionId, event) -> {
            String q = v.getText() == null ? "" : v.getText().toString().trim().toUpperCase();
            if (q.matches("\\d{6}\\.(SH|SZ|BJ|OF|TI|SHF|DCE|CFE|CZC|INE|GFEX)")) {
                navigator.openTicker(this, new TickerParam(q, "", q));
                return true;
            }
            return false;
        });

        SearchParam param = PageParams.read(getIntent(), SearchParam.class);
        String preset = param != null && !param.query.isEmpty() ? param.query
                : getIntent().getStringExtra(com.finaceplay.android.core.common.RouteKeys.EXTRA_QUERY);
        if (preset != null && !preset.isEmpty()) {
            binding.etSearchQuery.setText(preset);
        }
    }

    private void runSearch(String q) {
        services().meta().tickerSearch(q, state -> {
            results.clear();
            if (state.data != null) results.addAll(state.data);
            List<DisplayRow> rows = new ArrayList<>();
            for (MetaModels.Ticker t : results) {
                DisplayRow r = new DisplayRow(t.name.isEmpty() ? t.thscode : t.name,
                    t.thscode + (t.exchange == null || t.exchange.isEmpty() ? "" : " · " + t.exchange),
                    assetLabel(t.assetType), DisplayRow.Tone.NEUTRAL);
                r.tag = t;
                r.code = t.thscode;
                r.assetType = t.assetType;
                rows.add(r);
            }
            adapter.setRows(rows);
            binding.tvSearchHint.setText(rows.isEmpty()
                ? (state.error != null ? state.error : "未找到匹配标的")
                : "共 " + rows.size() + " 个结果 · 更新 " + Ui.timeHms(state.updatedAt));
        }, false);
    }

    private static String assetLabel(String assetType) {
        if (assetType == null) return "";
        switch (assetType.toLowerCase()) {
            case "stock": return "股票";
            case "index": return "指数";
            case "fund": return "基金";
            case "futures": return "期货";
            case "option": return "期权";
            default: return assetType;
        }
    }
}
