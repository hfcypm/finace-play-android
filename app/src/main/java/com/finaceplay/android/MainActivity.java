package com.finaceplay.android;

import com.finaceplay.android.core.ui.IndexDetailParam;
import com.finaceplay.android.core.ui.SearchParam;
import com.finaceplay.android.core.ui.EntryParam;

import com.finaceplay.android.core.common.Endpoints;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.finaceplay.android.core.common.Format;
import com.finaceplay.android.core.datastore.FinancePrefs;
import com.finaceplay.android.core.model.MarketModels;
import com.finaceplay.android.core.ui.DisplayRow;
import com.finaceplay.android.core.ui.FinanceActivity;
import com.finaceplay.android.core.ui.RowAdapter;
import com.finaceplay.android.core.ui.Router;
import com.finaceplay.android.core.ui.Ui;
import com.finaceplay.android.databinding.ActivityMainBinding;

import java.util.ArrayList;
import java.util.List;

/**
 * 应用外壳（对应 Web shell.tsx）：顶栏（含搜索/主题入口）、北京时间时钟与市场阶段、
 * 指数行情 ticker 无缝滚动、总览导航网格（工作台/行情中心/自选股、指数与板块/公募基金/
 * 期货/期权/港股新股/新股申购、特色数据/资讯事件、工具）。
 * 内容区最大宽度等价于移动端全宽；底部指数状态卡由“主要指数”面板承担。
 */
public final class MainActivity extends FinanceActivity {
    private ActivityMainBinding binding;
    private RowAdapter indexAdapter;
    private final List<MarketModels.Quote> tickerQuotes = new ArrayList<>();
    private final Handler tickerHandler = new Handler(Looper.getMainLooper());
    private Runnable tickerScroll;
    private LinearLayoutManager tickerLayout;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        setupToolbar("总览");
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(false);
        }

        startClock(binding.tvClock);

        binding.navDashboard.setOnClickListener(v -> Router.openEntry(this, Router.ACT_DASHBOARD, EntryParam.of("bottom_nav")));
        binding.navMarket.setOnClickListener(v -> Router.openEntry(this, Router.ACT_MARKET, EntryParam.of("bottom_nav")));
        binding.navWatchlist.setOnClickListener(v -> Router.openEntry(this, Router.ACT_WATCHLIST, EntryParam.of("bottom_nav")));
        binding.navIndices.setOnClickListener(v -> Router.openEntry(this, Router.ACT_INDICES, EntryParam.of("bottom_nav")));
        binding.navFund.setOnClickListener(v -> Router.openEntry(this, Router.ACT_FUND, EntryParam.of("bottom_nav")));
        binding.navFutures.setOnClickListener(v -> Router.openEntry(this, Router.ACT_FUTURES, EntryParam.of("bottom_nav")));
        binding.navOptions.setOnClickListener(v -> Router.openEntry(this, Router.ACT_OPTIONS, EntryParam.of("bottom_nav")));
        binding.navSpecials.setOnClickListener(v -> Router.openEntry(this, Router.ACT_SPECIALS, EntryParam.of("bottom_nav")));
        binding.navNews.setOnClickListener(v -> Router.openEntry(this, Router.ACT_NEWS, EntryParam.of("bottom_nav")));
        binding.navIpo.setOnClickListener(v -> Router.openEntry(this, Router.ACT_IPO, EntryParam.of("bottom_nav")));
        binding.navHk.setOnClickListener(v -> Router.openEntry(this, Router.ACT_HK, EntryParam.of("bottom_nav")));
        binding.navTools.setOnClickListener(v -> Router.openEntry(this, Router.ACT_DUMP, EntryParam.of("bottom_nav")));
        binding.navApi.setOnClickListener(v -> Router.openEntry(this, Router.ACT_API_BROWSER, EntryParam.of("bottom_nav")));
        binding.navSettings.setOnClickListener(v -> Router.openEntry(this, Router.ACT_SETTINGS, EntryParam.of("bottom_nav")));

        indexAdapter = new RowAdapter((row, pos) -> {
            if (row.tag instanceof MarketModels.Quote q) {
                navigator.openIndexDetail(this, new IndexDetailParam(q.thscode, q.name));
            }
        });
        binding.mainIndexRecycler.setLayoutManager(new LinearLayoutManager(this));
        binding.mainIndexRecycler.setNestedScrollingEnabled(false);
        binding.mainIndexRecycler.setAdapter(indexAdapter);

        tickerLayout = new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false);
        binding.tickerRecycler.setLayoutManager(tickerLayout);
        binding.tickerRecycler.setAdapter(new TickerAdapter());

        loadIndices(false);
        startPolling(() -> loadIndices(true), 15_000, Endpoints.API_A_SHARE_INDEX_PRICES_SNAPSHOT);
    }

    private void loadIndices(boolean force) {
        services().market().indexQuotes(state -> {
            List<MarketModels.Quote> quotes = state.data == null ? List.of() : state.data;
            Ui.applyLive(binding.mainIndexProgress, binding.mainIndexError,
                binding.mainIndexRecycler, binding.mainIndexBadge, state, !quotes.isEmpty());
            List<DisplayRow> rows = new ArrayList<>();
            for (MarketModels.Quote q : quotes) rows.add(DisplayRow.quote(q));
            indexAdapter.setRows(rows);
            tickerQuotes.clear();
            tickerQuotes.addAll(quotes);
            RecyclerView.Adapter<?> adapter = binding.tickerRecycler.getAdapter();
            if (adapter != null) adapter.notifyDataSetChanged();
        }, force);
    }

    @Override
    protected void onResume() {
        super.onResume();
        startTickerScroll();
    }

    @Override
    protected void onPause() {
        stopTickerScroll();
        super.onPause();
    }

    private void startTickerScroll() {
        stopTickerScroll();
        tickerScroll = () -> {
            if (tickerQuotes.isEmpty() || binding == null) return;
            RecyclerView rv = binding.tickerRecycler;
            int count = rv.getAdapter() == null ? 0 : rv.getAdapter().getItemCount();
            if (count <= 0) return;
            int x = rv.computeHorizontalScrollOffset() + 2;
            int max = rv.computeHorizontalScrollRange() - rv.computeHorizontalScrollExtent();
            if (max <= 0) return;
            if (x >= max / 2) {
                rv.scrollToPosition(0);
            } else {
                rv.scrollBy(2, 0);
            }
            tickerHandler.postDelayed(tickerScroll, 30L);
        };
        tickerHandler.postDelayed(tickerScroll, 30L);
    }

    private void stopTickerScroll() {
        if (tickerScroll != null) tickerHandler.removeCallbacks(tickerScroll);
    }

    final class TickerAdapter extends RecyclerView.Adapter<TickerAdapter.Holder> {
        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_ticker, parent, false);
            return new Holder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            if (tickerQuotes.isEmpty()) {
                holder.title.setText("Finace Play");
                holder.sub.setText("--");
                holder.sub.setTextColor(Ui.textSecondary(holder.itemView.getContext()));
                return;
            }
            MarketModels.Quote q = tickerQuotes.get(position % tickerQuotes.size());
            String name = q.name.isEmpty() ? q.thscode : q.name;
            holder.title.setText(name + " " + Format.fmtPrice(q.last));
            holder.sub.setText(q.changePct == null ? Format.Dash : Format.fmtPct(q.changePct));
            holder.sub.setTextColor(q.changePct == null || q.changePct == 0
                ? Ui.textTertiary(holder.itemView.getContext())
                : (q.changePct > 0 ? Ui.upColor(holder.itemView.getContext()) : Ui.downColor(holder.itemView.getContext())));
            holder.itemView.setOnClickListener(v -> navigator.openIndexDetail(MainActivity.this, new IndexDetailParam(q.thscode, q.name)));
        }

        @Override
        public int getItemCount() {
            // 双倍拼接实现无缝滚动（与 Web MarketTicker 一致）
            return tickerQuotes.isEmpty() ? 1 : tickerQuotes.size() * 2;
        }

        final class Holder extends RecyclerView.ViewHolder {
            final TextView title;
            final TextView sub;

            Holder(View itemView) {
                super(itemView);
                title = itemView.findViewById(R.id.ticker_title);
                sub = itemView.findViewById(R.id.ticker_sub);
            }
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_main, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.action_search) {
            navigator.openSearch(this, new SearchParam(""));
            return true;
        }
        if (item.getItemId() == R.id.action_settings) {
            Router.openEntry(this, Router.ACT_SETTINGS, EntryParam.of("main"));
            return true;
        }
        if (item.getItemId() == R.id.action_theme) {
            String next = "light".equals(FinancePrefs.getTheme(this)) ? "dark" : "light";
            FinancePrefs.setTheme(this, next);
            AppCompatDelegate.setDefaultNightMode("light".equals(next)
                ? AppCompatDelegate.MODE_NIGHT_NO : AppCompatDelegate.MODE_NIGHT_YES);
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    protected void onDestroy() {
        stopTickerScroll();
        super.onDestroy();
    }
}
