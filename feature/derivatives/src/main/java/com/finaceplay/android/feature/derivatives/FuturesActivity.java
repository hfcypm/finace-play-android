package com.finaceplay.android.feature.derivatives;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.finaceplay.android.core.common.CalendarDomain;
import com.finaceplay.android.core.common.Format;
import com.finaceplay.android.core.model.DerivativesMappers;
import com.finaceplay.android.core.model.DerivativesModels;
import com.finaceplay.android.core.ui.DisplayRow;
import com.finaceplay.android.core.ui.FinanceActivity;
import com.finaceplay.android.core.ui.RowAdapter;
import com.finaceplay.android.core.ui.Ui;
import com.finaceplay.android.feature.derivatives.databinding.ActivityFuturesBinding;
import com.google.android.material.chip.Chip;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 期货（对应 Web `/futures`）：主力/次主力/主连/全部/商品指数合约模式、品种板块筛选、
 * 品种文本筛选、多空持仓（按交易日）、公司品种持仓（1–5 品种）、主连基差最新。
 * 点击合约进入期货详情（日 K/分时/基差/仓单/持仓/交易日程）。
 */
public final class FuturesActivity extends FinanceActivity {
    private ActivityFuturesBinding binding;
    private RowAdapter adContracts, adPositions, adCompany, adBasis;
    private DerivativesRepositoryMode mode = DerivativesRepositoryMode.MAIN;
    private final List<DerivativesModels.ContractInfo> contracts = new ArrayList<>();
    private final List<DerivativesMappers.VarietyPlate> plates = new ArrayList<>();
    private String plateFilter = "";
    private Set<String> plateVarieties = new HashSet<>();

    enum DerivativesRepositoryMode { MAIN, SECONDARY, CONTINUOUS, LIST, COMMODITY }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityFuturesBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        setupToolbar("期货");

        adContracts = new RowAdapter((row, pos) -> {
            if (row.tag instanceof DerivativesModels.ContractInfo c) navigator.openFutures(this, c.thscode, c.name);
        });
        adPositions = new RowAdapter((row, pos) -> {
            if (row.tag instanceof DerivativesModels.PositionRow p && !p.thscode.isEmpty()) {
                navigator.openFutures(this, p.thscode, p.name);
            }
        });
        adCompany = new RowAdapter();
        adBasis = new RowAdapter((row, pos) -> {
            if (row.tag instanceof DerivativesModels.BasisLatest b) navigator.openFutures(this, b.thscode, b.name);
        });

        setupList(binding.listFutures, adContracts);
        setupList(binding.listFuturesPositions, adPositions);
        setupList(binding.listCompanyPositions, adCompany);
        setupList(binding.listMainBasis, adBasis);

        binding.etFuturesFilter.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { applyContractFilter(); }
            @Override public void afterTextChanged(Editable s) { }
        });

        binding.chipFuturesPage.setOnCheckedStateChangeListener((group, ids) -> {
            if (ids.isEmpty()) return;
            int id = ids.get(0);
            boolean contractsPage = id == binding.chipFpageContracts.getId();
            boolean positionsPage = id == binding.chipFpagePositions.getId();
            boolean companyPage = id == binding.chipFpageCompany.getId();
            boolean basisPage = id == binding.chipFpageBasis.getId();
            binding.listFutures.setVisibility(contractsPage ? View.VISIBLE : View.GONE);
            binding.containerFuturesPositions.setVisibility(positionsPage ? View.VISIBLE : View.GONE);
            binding.containerFuturesCompany.setVisibility(companyPage ? View.VISIBLE : View.GONE);
            binding.containerFuturesBasis.setVisibility(basisPage ? View.VISIBLE : View.GONE);
            binding.chipFuturesMode.setVisibility(contractsPage ? View.VISIBLE : View.GONE);
            if (positionsPage) loadPositions(false);
            else if (companyPage) {
                // 公司持仓需输入品种后加载
            } else if (basisPage) loadBasis(false);
            else loadContracts(false);
        });
        binding.chipFuturesMode.setOnCheckedStateChangeListener((group, ids) -> {
            if (ids.isEmpty()) return;
            int id = ids.get(0);
            mode = id == binding.chipFmodeSecondary.getId() ? DerivativesRepositoryMode.SECONDARY
                : id == binding.chipFmodeContinuous.getId() ? DerivativesRepositoryMode.CONTINUOUS
                : id == binding.chipFmodeList.getId() ? DerivativesRepositoryMode.LIST
                : id == binding.chipFmodeCommodity.getId() ? DerivativesRepositoryMode.COMMODITY
                : DerivativesRepositoryMode.MAIN;
            loadContracts(false);
        });

        binding.btnFuturesDateLoad.setOnClickListener(v -> loadPositions(true));
        binding.btnCompanyLoad.setOnClickListener(v -> loadCompanyPositions());

        binding.refreshLayout.setOnRefreshListener(() -> {
            loadContracts(true);
            binding.refreshLayout.setRefreshing(false);
        });

        loadPlates();
        loadContracts(false);
    }

    private void setupList(androidx.recyclerview.widget.RecyclerView rv, RowAdapter adapter) {
        rv.setLayoutManager(new LinearLayoutManager(this));
        rv.setNestedScrollingEnabled(false);
        rv.setAdapter(adapter);
    }

    private void loadPlates() {
        services().derivatives().futuresVarietyPlates(state -> {
            plates.clear();
            if (state.data != null) plates.addAll(state.data);
            binding.chipPlates.removeAllViews();
            Chip all = new Chip(this);
            all.setText("全部板块");
            all.setCheckable(true);
            all.setChecked(true);
            all.setOnCheckedChangeListener((btn, checked) -> {
                if (checked) {
                    plateFilter = "";
                    plateVarieties = new HashSet<>();
                    applyContractFilter();
                }
            });
            binding.chipPlates.addView(all);
            for (DerivativesMappers.VarietyPlate p : plates) {
                Chip chip = new Chip(this);
                chip.setText(p.name + "（" + p.count + "）");
                chip.setCheckable(true);
                chip.setOnCheckedChangeListener((btn, checked) -> {
                    if (checked) {
                        plateFilter = p.name;
                        plateVarieties = new HashSet<>(p.varieties);
                        applyContractFilter();
                    }
                });
                binding.chipPlates.addView(chip);
            }
        }, false);
    }

    private void loadContracts(boolean force) {
        loadContractsMapped(force);
    }

    private void loadContractsMapped(boolean force) {
        com.finaceplay.android.core.data.DerivativesRepository.FuturesMode repoMode;
        switch (mode) {
            case MAIN: repoMode = com.finaceplay.android.core.data.DerivativesRepository.FuturesMode.MAIN; break;
            case SECONDARY: repoMode = com.finaceplay.android.core.data.DerivativesRepository.FuturesMode.SECONDARY; break;
            case CONTINUOUS: repoMode = com.finaceplay.android.core.data.DerivativesRepository.FuturesMode.CONTINUOUS; break;
            case LIST: repoMode = com.finaceplay.android.core.data.DerivativesRepository.FuturesMode.LIST; break;
            case COMMODITY: repoMode = com.finaceplay.android.core.data.DerivativesRepository.FuturesMode.COMMODITY; break;
            default: repoMode = com.finaceplay.android.core.data.DerivativesRepository.FuturesMode.MAIN; break;
        }
        services().derivatives().futuresContracts(repoMode, "", state -> {
            contracts.clear();
            if (state.data != null) contracts.addAll(state.data);
            Ui.applyLive(binding.futuresProgressTop, binding.futuresErrorTop, binding.listFutures, null, state, !contracts.isEmpty());
            if (state.status == com.finaceplay.android.core.common.LiveState.Status.LIVE) {
                binding.tvFuturesStatus.setText(modeLabel() + " · 共 " + contracts.size() + " 个合约 · 更新 " + Ui.timeHms(state.updatedAt));
            }
            applyContractFilter();
        }, force);
    }

    private String modeLabel() {
        switch (mode) {
            case SECONDARY: return "次主力合约";
            case CONTINUOUS: return "主力连续";
            case LIST: return "全部合约（首屏 500）";
            case COMMODITY: return "商品指数";
            default: return "主力合约";
        }
    }

    private void applyContractFilter() {
        String query = binding.etFuturesFilter.getText() == null ? "" : binding.etFuturesFilter.getText().toString().trim().toLowerCase();
        List<DisplayRow> rows = new ArrayList<>();
        for (DerivativesModels.ContractInfo c : contracts) {
            if (!plateVarieties.isEmpty() && !plateVarieties.contains(c.variety)) continue;
            if (!query.isEmpty()) {
                String hay = (c.thscode + " " + c.ticker + " " + c.name + " " + c.variety + " " + c.varietyName).toLowerCase();
                if (!hay.contains(query)) continue;
            }
            DisplayRow r = contractRow(c);
            rows.add(r);
        }
        adContracts.setRows(rows);
        if (!contracts.isEmpty() && !query.isEmpty()) {
            binding.tvFuturesStatus.setText("筛选结果 " + rows.size() + " 个合约");
        }
    }

    static DisplayRow contractRow(DerivativesModels.ContractInfo c) {
        String title = c.name == null || c.name.isEmpty() ? c.thscode : c.name;
        String sub = c.thscode + (c.exchange == null || c.exchange.isEmpty() ? "" : " · " + c.exchange)
            + (c.varietyName == null || c.varietyName.isEmpty() ? "" : " · " + c.varietyName);
        DisplayRow r = new DisplayRow(title, sub, Format.fmtPct(c.changePct), DisplayRow.toneOf(c.changePct));
        r.tag = c;
        r.code = c.thscode;
        r.footer = "最新 " + Format.fmtPrice(c.last) + " · 成交量 " + Format.fmtNum(c.volume, 0)
            + " · 持仓 " + Format.fmtNum(c.openInterest, 0)
            + (c.expireDate == null || c.expireDate.isEmpty() ? "" : " · 到期 " + c.expireDate);
        return r;
    }

    private void loadPositions(boolean force) {
        String date = binding.etFuturesDate.getText() == null ? "" : binding.etFuturesDate.getText().toString().trim();
        if (date.isEmpty()) date = CalendarDomain.recentWeekday();
        final String useDate = date;
        services().derivatives().futuresPositions(useDate, state -> {
            List<DerivativesModels.PositionRow> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (DerivativesModels.PositionRow p : list) {
                DisplayRow r = new DisplayRow(p.member.isEmpty() ? p.name : p.member,
                    p.thscode + " · " + p.date + " · 第 " + Format.fmtNum(p.rank, 0) + " 名",
                    "净 " + Format.fmtNum(p.net, 0),
                    p.net > 0 ? DisplayRow.Tone.UP : (p.net < 0 ? DisplayRow.Tone.DOWN : DisplayRow.Tone.FLAT));
                r.tag = p;
                r.code = p.thscode;
                r.footer = "买持仓 " + Format.fmtNum(p.buy, 0) + "（" + Format.fmtNum(p.buyChange, 0) + "）"
                    + " · 卖持仓 " + Format.fmtNum(p.sell, 0) + "（" + Format.fmtNum(p.sellChange, 0) + "）";
                rows.add(r);
            }
            adPositions.setRows(rows);
            binding.tvFuturesPosStatus.setText(state.status == com.finaceplay.android.core.common.LiveState.Status.LIVE
                ? useDate + " 多空持仓 · 共 " + rows.size() + " 行 · 更新 " + Ui.timeHms(state.updatedAt)
                : (state.error != null ? state.error : "加载中…"));
        }, force);
    }

    private void loadCompanyPositions() {
        String varieties = binding.etCompanyVarieties.getText() == null ? "" : binding.etCompanyVarieties.getText().toString().trim();
        String date = binding.etCompanyDate.getText() == null ? "" : binding.etCompanyDate.getText().toString().trim();
        if (varieties.isEmpty()) {
            Ui.toast(this, "请输入品种代码（1-5 个）");
            return;
        }
        if (date.isEmpty()) date = CalendarDomain.recentWeekday();
        final String useDate = date;
        services().derivatives().futuresCompanyVarietyPositions(varieties.toUpperCase(), useDate, state -> {
            List<DerivativesModels.CompanyPositionRow> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (DerivativesModels.CompanyPositionRow c : list) rows.add(companyRow(c));
            adCompany.setRows(rows);
            binding.tvCompanyStatus.setText(state.error != null && rows.isEmpty() ? state.error
                : useDate + " 公司品种持仓 · 共 " + rows.size() + " 行");
        }, false);
    }

    static DisplayRow companyRow(DerivativesModels.CompanyPositionRow c) {
        DisplayRow r = new DisplayRow(c.companyName, c.varietyCode + " · " + c.date + " · " + c.thscode,
            "净 " + Format.fmtNum(c.netPosition, 0),
            c.netPosition > 0 ? DisplayRow.Tone.UP : (c.netPosition < 0 ? DisplayRow.Tone.DOWN : DisplayRow.Tone.FLAT));
        r.tag = c;
        r.footer = "多 " + Format.fmtNum(c.longPosition, 0) + "（" + Format.fmtNum(c.longPositionChange, 0) + "）"
            + " · 空 " + Format.fmtNum(c.shortPosition, 0) + "（" + Format.fmtNum(c.shortPositionChange, 0) + "）"
            + " · 成交 " + Format.fmtNum(c.volume, 0);
        return r;
    }

    private void loadBasis(boolean force) {
        services().derivatives().futuresMainBasis(state -> {
            List<DerivativesModels.BasisLatest> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (DerivativesModels.BasisLatest b : list) {
                DisplayRow r = new DisplayRow(b.name.isEmpty() ? b.thscode : b.name, b.thscode + " · " + b.variety,
                    Format.fmtPrice(b.basis), b.basis > 0 ? DisplayRow.Tone.UP : (b.basis < 0 ? DisplayRow.Tone.DOWN : DisplayRow.Tone.FLAT));
                r.tag = b;
                r.code = b.thscode;
                r.footer = "基差率 " + Format.fmtPct(b.basisPct) + " · 期货收盘 " + Format.fmtPrice(b.close) + " · 现货 " + Format.fmtPrice(b.spot);
                rows.add(r);
            }
            adBasis.setRows(rows);
        }, force);
    }
}
