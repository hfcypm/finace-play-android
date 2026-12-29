package com.finaceplay.android.feature.meta;

import com.finaceplay.android.core.ui.RoutePaths;

import com.finaceplay.android.core.ui.TickerParam;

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
import com.finaceplay.android.feature.meta.databinding.ActivityHkIpoBinding;

import java.util.ArrayList;
import java.util.List;

/**
 * 港股新股（对应 Web `/hk`）：状态（申购中/待上市）筛选的港股 IPO 列表、点选行加载发行详情
 * （issue_code 查询）、公开申请列表（页码分页）。
 */
@Route(path = RoutePaths.HK_IPO, name = "港股新股")
public final class HkIpoActivity extends FinanceActivity {
    private ActivityHkIpoBinding binding;
    private SectionView secList, secDetail, secApps;
    private RowAdapter adList, adApps;
    private String status = "subscribing";
    private int appPage = 1;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityHkIpoBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        setupToolbar("港股新股");

        secList = SectionView.of(binding.cardHkList);
        secDetail = SectionView.of(binding.cardHkDetail);
        secApps = SectionView.of(binding.cardHkApps);

        adList = new RowAdapter((row, pos) -> {
            if (row.tag instanceof MetaModels.HkIpoRow h) loadDetail(h.issueCode);
        });
        adApps = new RowAdapter();
        binding.listHkIpo.setLayoutManager(new LinearLayoutManager(this));
        binding.listHkIpo.setNestedScrollingEnabled(false);
        binding.listHkIpo.setAdapter(adList);
        binding.listHkApps.setLayoutManager(new LinearLayoutManager(this));
        binding.listHkApps.setNestedScrollingEnabled(false);
        binding.listHkApps.setAdapter(adApps);

        binding.chipHkStatus.setOnCheckedStateChangeListener((group, ids) -> {
            if (ids.isEmpty()) return;
            status = ids.get(0) == binding.chipHkListing.getId() ? "listing" : "subscribing";
            loadList(false);
        });
        binding.btnHkPageLoad.setOnClickListener(v -> {
            String text = binding.etHkPage.getText() == null ? "" : binding.etHkPage.getText().toString().trim();
            int page = 1;
            try {
                page = Math.max(1, Integer.parseInt(text));
            } catch (NumberFormatException ignored) {
                page = 1;
            }
            appPage = page;
            loadApps(false);
        });

        binding.refreshLayout.setOnRefreshListener(() -> {
            loadList(true);
            loadApps(true);
            binding.refreshLayout.setRefreshing(false);
        });

        loadList(false);
        loadApps(false);
    }

    private void loadList(boolean force) {
        services().meta().hkIpo(status, state -> {
            List<MetaModels.HkIpoRow> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (MetaModels.HkIpoRow h : list) rows.add(ipoRow(h));
            adList.setRows(rows);
            secList.update(state, !rows.isEmpty(), binding.listHkIpo);
        }, force);
    }

    private void loadDetail(String issueCode) {
        services().meta().hkIssueDetail(issueCode, state -> {
            MetaModels.HkIpoRow h = state.data;
            boolean has = h != null && h.issueCode != null && !h.issueCode.isEmpty();
            if (has) {
                binding.tvHkDetail.setText(
                    dash(h.name) + "（" + dash(h.issueCode) + "）\n"
                        + "发行价区间 " + Format.fmtPrice(h.priceLow) + " – " + Format.fmtPrice(h.priceHigh) + " " + dash(h.statusText) + "\n"
                        + "每手股数 " + Format.fmtNum(h.lots, 0) + " · 状态 " + dash(h.statusText) + "\n"
                        + "上市日 " + dash(h.listingDate) + " · 招股截止 " + dash(h.subscribeEnd));
                binding.btnHkDetailOpen.setVisibility(h.ticker.isEmpty() ? android.view.View.GONE : android.view.View.VISIBLE);
                binding.btnHkDetailOpen.setOnClickListener(v -> navigator.openTicker(this, new TickerParam(h.ticker, "hk", h.name)));
            }
            secDetail.update(state, has, binding.tvHkDetail);
        }, false);
    }

    private void loadApps(boolean force) {
        services().meta().hkApplications(appPage, state -> {
            List<MetaModels.HkAppRow> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (MetaModels.HkAppRow a : list) {
                DisplayRow r = new DisplayRow(a.companyName, a.applicationDate, "", DisplayRow.Tone.FLAT);
                r.tag = a;
                rows.add(r);
            }
            adApps.setRows(rows);
            secApps.update(state, !rows.isEmpty(), binding.listHkApps);
        }, force);
    }

    static DisplayRow ipoRow(MetaModels.HkIpoRow h) {
        String title = !h.name.isEmpty() ? h.name : h.issueCode;
        DisplayRow r = new DisplayRow(title, dash(h.issueCode) + " · " + dash(h.statusText),
            dash(h.listingDate), DisplayRow.Tone.NEUTRAL);
        r.tag = h;
        r.footer = "招股价 " + Format.fmtPrice(h.priceLow) + " – " + Format.fmtPrice(h.priceHigh)
            + " · 每手 " + Format.fmtNum(h.lots, 0) + " 股"
            + " · 截止 " + dash(h.subscribeEnd);
        return r;
    }

    private static String dash(String s) {
        return s == null || s.isEmpty() ? Format.Dash : s;
    }
}
