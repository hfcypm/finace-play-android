package com.finaceplay.android.feature.market;

import com.finaceplay.android.core.ui.RoutePaths;

import com.finaceplay.android.core.ui.TickerParam;

import io.navcore.router.facade.annotation.Route;

import com.finaceplay.android.core.common.Endpoints;

import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.finaceplay.android.core.common.LiveState;
import com.finaceplay.android.core.datastore.FinancePrefs;
import com.finaceplay.android.core.model.MarketModels;
import com.finaceplay.android.core.ui.DisplayRow;
import com.finaceplay.android.core.ui.FinanceActivity;
import com.finaceplay.android.core.ui.RowAdapter;
import com.finaceplay.android.core.ui.Ui;
import com.finaceplay.android.feature.market.databinding.ActivityWatchlistBinding;

import java.util.ArrayList;
import java.util.List;

/**
 * 自选股（对应 Web `/watchlist`）：terminal_watchlist 自选集合的行情 + 估值快照补齐市盈率；
 * 换手率与总市值上游未提供时显示 `--`。空自选给出明确引导，不展示演示行情。
 */
@Route(path = RoutePaths.WATCHLIST, name = "自选股")
public final class WatchlistActivity extends FinanceActivity {
    private ActivityWatchlistBinding binding;
    private RowAdapter adapter;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityWatchlistBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        setupToolbar("自选股");

        adapter = new RowAdapter((row, pos) -> {
            String code = row.code;
            if (code == null || code.isEmpty()) code = row.subtitle;
            RouterOpen(code, row.title);
        });
        binding.listWatchlist.setLayoutManager(new LinearLayoutManager(this));
        binding.listWatchlist.setAdapter(adapter);

        binding.btnWatchlistClear.setOnClickListener(v -> {
            FinancePrefs.clearWatchlist(this);
            Ui.toast(this, "自选已清空");
            load(false);
        });
        binding.refreshLayout.setOnRefreshListener(() -> load(true));

        load(false);
        startPolling(() -> load(true), 15_000, Endpoints.API_A_SHARE_PRICES_SNAPSHOT);
    }

    private void RouterOpen(String code, String title) {
        if (code == null || code.isEmpty()) return;
        com.finaceplay.android.core.ui.Router.openTicker(this, new TickerParam(code, "", title));
    }

    @Override
    protected void onResume() {
        super.onResume();
        load(false);
    }

    private void load(boolean force) {
        List<String> codes = FinancePrefs.getWatchlist(this);
        if (codes.isEmpty()) {
            binding.refreshLayout.setRefreshing(false);
            adapter.setRows(List.of());
            binding.tvWatchlistStatus.setText("暂无自选：在个股、基金、指数等详情页点 ☆ 加入自选");
            return;
        }
        services().market().watchlistQuotesWithValuation(codes, state -> {
            binding.refreshLayout.setRefreshing(false);
            List<MarketModels.Quote> quotes = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (MarketModels.Quote q : quotes) {
                DisplayRow r = DisplayRow.quote(q);
                r.footer = r.footer + " · PE " + Ui.price(q.pe) + " · 总市值 " + Ui.money(q.marketCap);
                rows.add(r);
            }
            adapter.setRows(rows);
            if (state.status == LiveState.Status.LIVE) {
                binding.tvWatchlistStatus.setText("自选 " + codes.size() + " 只 · 更新 " + Ui.timeHms(state.updatedAt)
                    + "（换手率/总市值上游未提供时显示 --）");
            } else if (state.error != null) {
                binding.tvWatchlistStatus.setText(state.error);
                binding.tvWatchlistStatus.setTextColor(Ui.errorColor(this));
            }
        }, force);
    }
}
