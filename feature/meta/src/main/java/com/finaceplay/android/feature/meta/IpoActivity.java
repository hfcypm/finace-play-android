package com.finaceplay.android.feature.meta;

import com.finaceplay.android.core.ui.RoutePaths;

import com.finaceplay.android.core.ui.StockDetailParam;

import io.navcore.router.facade.annotation.Route;

import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.finaceplay.android.core.common.Format;
import com.finaceplay.android.core.model.MetaModels;
import com.finaceplay.android.core.ui.DisplayRow;
import com.finaceplay.android.core.ui.FinanceActivity;
import com.finaceplay.android.core.ui.RowAdapter;
import com.finaceplay.android.core.ui.SectionView;
import com.finaceplay.android.core.ui.Ui;
import com.finaceplay.android.feature.meta.databinding.ActivityIpoBinding;

import java.util.ArrayList;
import java.util.List;

/**
 * A股新股申购（对应 Web `/ipo`）：市场（沪深/北交所）× 状态（申购/待上市/已上市）筛选的新股日历列表，
 * 以及交易日历（最近交易日高亮，含交易时段文案）。点击新股行直达个股（上市代码可识别时）。
 */
@Route(path = RoutePaths.IPO, name = "新股发行")
public final class IpoActivity extends FinanceActivity {
    private ActivityIpoBinding binding;
    private SectionView secList, secCalendar;
    private RowAdapter adIpos, adCalendar;
    private String market = "";
    private String status = "subscribing";

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityIpoBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        setupToolbar("新股申购");

        secList = SectionView.of(binding.cardIpoList);
        secCalendar = SectionView.of(binding.cardIpoCalendar);

        adIpos = new RowAdapter((row, pos) -> {
            if (row.tag instanceof MetaModels.OfferingRow o && !o.thscode.isEmpty()) {
                navigator.openStockDetail(this, new StockDetailParam(o.thscode, o.name, ""));
            }
        });
        adCalendar = new RowAdapter();
        binding.listIpo.setLayoutManager(new LinearLayoutManager(this));
        binding.listIpo.setNestedScrollingEnabled(false);
        binding.listIpo.setAdapter(adIpos);
        binding.listCalendar.setLayoutManager(new LinearLayoutManager(this));
        binding.listCalendar.setNestedScrollingEnabled(false);
        binding.listCalendar.setAdapter(adCalendar);

        binding.chipIpoMarket.setOnCheckedStateChangeListener((group, ids) -> {
            if (ids.isEmpty()) return;
            market = ids.get(0) == binding.chipIpoBj.getId() ? "bj" : "";
            loadIpos(false);
        });
        binding.chipIpoStatus.setOnCheckedStateChangeListener((group, ids) -> {
            if (ids.isEmpty()) return;
            int id = ids.get(0);
            status = id == binding.chipIpoUpcoming.getId() ? "upcoming"
                : id == binding.chipIpoListing.getId() ? "listed" : "subscribing";
            loadIpos(false);
        });

        binding.refreshLayout.setOnRefreshListener(() -> {
            loadIpos(true);
            loadCalendar(true);
            binding.refreshLayout.setRefreshing(false);
        });

        loadIpos(false);
        loadCalendar(false);
    }

    private void loadIpos(boolean force) {
        services().meta().ashareIpo(market, status, state -> {
            List<MetaModels.OfferingRow> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (MetaModels.OfferingRow o : list) rows.add(ipoRow(o));
            adIpos.setRows(rows);
            secList.update(state, !rows.isEmpty(), binding.listIpo);
        }, force);
    }

    private void loadCalendar(boolean force) {
        services().meta().tradingCalendar(state -> {
            List<MetaModels.CalendarDay> days = state.data == null ? List.of() : state.data;
            String latest = services().meta().latestTradingDay(days);
            binding.tvLatestTradingDay.setText("最近确认交易日：" + latest);
            List<DisplayRow> rows = new ArrayList<>();
            for (MetaModels.CalendarDay d : days) {
                boolean isLatest = d.date.equals(latest);
                DisplayRow r = new DisplayRow(d.date + (isLatest ? "（最近交易日）" : ""),
                    d.session, d.isTrading ? "交易" : "休市",
                    isLatest ? DisplayRow.Tone.ACCENT : (d.isTrading ? DisplayRow.Tone.UP : DisplayRow.Tone.FLAT));
                if (!d.note.isEmpty()) r.footer = d.note;
                rows.add(r);
            }
            adCalendar.setRows(rows);
            secCalendar.update(state, !rows.isEmpty(), binding.listCalendar);
        }, force);
    }

    static DisplayRow ipoRow(MetaModels.OfferingRow o) {
        String title = !o.name.isEmpty() ? o.name : o.thscode;
        String sub = o.thscode + " · " + dash(o.subscriptionCode);
        DisplayRow r = new DisplayRow(title, sub, dash(o.subscriptionDate), DisplayRow.Tone.NEUTRAL);
        r.tag = o;
        r.code = o.thscode;
        StringBuilder foot = new StringBuilder();
        foot.append("申购日 ").append(dash(o.subscriptionDate));
        foot.append(" · 上市日 ").append(dash(o.listingDate));
        if (o.issuePrice != null) foot.append(" · 发行价 ").append(Format.fmtPrice(o.issuePrice));
        if (!o.raiseTarget.isEmpty()) foot.append(" · ").append(o.raiseTarget);
        if (!o.manager.isEmpty()) foot.append(" · ").append(o.manager);
        r.footer = foot.toString();
        return r;
    }

    private static String dash(String s) {
        return s == null || s.isEmpty() ? Format.Dash : s;
    }
}
