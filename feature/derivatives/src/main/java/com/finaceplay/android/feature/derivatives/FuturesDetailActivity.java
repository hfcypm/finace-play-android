package com.finaceplay.android.feature.derivatives;

import com.finaceplay.android.core.ui.RoutePaths;

import io.navcore.router.facade.annotation.Route;

import android.os.Bundle;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.finaceplay.android.core.common.CalendarDomain;
import com.finaceplay.android.core.common.Format;
import android.widget.ArrayAdapter;

import com.finaceplay.android.core.data.DerivativesRepository;
import com.finaceplay.android.core.datastore.FinancePrefs;
import com.finaceplay.android.core.model.DerivativesModels;
import com.finaceplay.android.core.model.MarketModels;
import com.finaceplay.android.core.model.MetaModels;
import com.finaceplay.android.core.ui.DisplayRow;
import com.finaceplay.android.core.ui.FinanceActivity;
import com.finaceplay.android.core.ui.FuturesDetailParam;
import io.navcore.router.PageParams;
import com.finaceplay.android.core.ui.LineChartView;
import com.finaceplay.android.core.ui.RowAdapter;
import com.finaceplay.android.core.ui.SectionView;
import com.finaceplay.android.core.ui.Ui;
import com.finaceplay.android.feature.derivatives.databinding.ActivityFuturesDetailBinding;

import java.util.ArrayList;
import java.util.List;

/**
 * 期货合约详情（对应 Web `/futures/[code]`）：一年日 K、日内分时、基差（45 日）、
 * 仓单（45 日）、合约多空持仓与公司多空历史、公司品种持仓、未来 30 日交易日程、F10 基本面（受限标注）。
 */
@Route(path = RoutePaths.FUTURES_DETAIL, name = "期货详情")
public final class FuturesDetailActivity extends FinanceActivity {
    private ActivityFuturesDetailBinding binding;
    private String code = "";
    private String displayName = "";
    private DerivativesModels.ContractInfo contract;
    private SectionView secHeader, secKline, secIntraday, secBasis, secWarehouse, secPositions, secHist, secCompany, secSession, secTimeline, secF10;
    private final List<DerivativesRepository.CompanyOption> companies = new ArrayList<>();
    private RowAdapter adPositions, adCompany, adSession, adTimeline, adWarehouse;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityFuturesDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        FuturesDetailParam param = PageParams.read(getIntent(), FuturesDetailParam.class);
        code = param != null && !param.code.isEmpty() ? param.code : extraCode();
        displayName = param != null && !param.title.isEmpty() ? param.title : extraTitle();
        setupToolbar(displayName.isEmpty() ? "期货合约详情" : displayName);

        secHeader = SectionView.of(binding.cardFutHeader);
        secKline = SectionView.of(binding.cardFutKline);
        secIntraday = SectionView.of(binding.cardFutIntraday);
        secBasis = SectionView.of(binding.cardFutBasis);
        secWarehouse = SectionView.of(binding.cardFutWarehouse);
        secPositions = SectionView.of(binding.cardFutPositions);
        secHist = SectionView.of(binding.cardFutHist);
        secCompany = SectionView.of(binding.cardFutCompany);
        secSession = SectionView.of(binding.cardFutSession);
        secTimeline = SectionView.of(binding.cardFutTimeline);
        secF10 = SectionView.of(binding.cardFutF10);

        adPositions = new RowAdapter();
        adCompany = new RowAdapter();
        adSession = new RowAdapter();
        adTimeline = new RowAdapter();
        adWarehouse = new RowAdapter();

        setupList(binding.listFutPositions, adPositions);
        setupList(binding.listFutCompany, adCompany);
        setupList(binding.listFutSession, adSession);
        setupList(binding.listFutTimeline, adTimeline);
        setupList(binding.listWarehouse, adWarehouse);

        binding.spFutCompanyHist.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                if (position <= 0 || position - 1 >= companies.size()) return;
                DerivativesRepository.CompanyOption c = companies.get(position - 1);
                binding.tvFutHistHint.setText("已选择期货公司：" + c.name);
                loadCompanyHistorical(c.id, false);
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) { }
        });

        binding.btnFutWatchlist.setOnClickListener(v -> {
            boolean added = FinancePrefs.toggleWatchlist(this, code);
            Ui.toast(this, added ? "已加入自选" : "已移出自选");
            updateWatchlistButton();
        });
        binding.chartFutKline.setOnCandleSelected((candle, index) ->
            binding.tvFutKlineInfo.setText("K线 " + Ui.candleInfo(candle)));
        binding.refreshLayout.setOnRefreshListener(() -> {
            loadDetail(true);
            binding.refreshLayout.setRefreshing(false);
        });

        binding.tvFutName.setText(displayName.isEmpty() ? code : displayName);
        binding.tvFutCode.setText(code);
        updateWatchlistButton();
        loadDetail(false);
    }

    private void setupList(androidx.recyclerview.widget.RecyclerView rv, RowAdapter adapter) {
        rv.setLayoutManager(new LinearLayoutManager(this));
        rv.setNestedScrollingEnabled(false);
        rv.setAdapter(adapter);
    }

    private void updateWatchlistButton() {
        binding.btnFutWatchlist.setText(FinancePrefs.hasWatchlist(this, code) ? "★ 已自选（点击移除）" : "☆ 加入自选");
    }

    private void loadDetail(boolean force) {
        services().derivatives().futuresDetail(code, state -> {
            contract = state.data;
            boolean has = contract != null && contract.thscode != null && !contract.thscode.isEmpty();
            if (has) {
                if (!contract.name.isEmpty()) {
                    displayName = contract.name;
                    binding.tvFutName.setText(contract.name);
                }
                binding.tvFutVariety.setText(notDash(contract.varietyName) + "（" + notDash(contract.variety) + "）");
                binding.tvFutExchange.setText(notDash(contract.exchange));
                binding.tvFutLast.setText(Format.fmtPrice(contract.last));
                binding.tvFutChg.setText(Format.fmtPct(contract.changePct));
                binding.tvFutVolume.setText(Format.fmtNum(contract.volume, 0));
                binding.tvFutOi.setText(Format.fmtNum(contract.openInterest, 0));
                binding.tvFutExpire.setText(notDash(contract.expireDate));
                binding.tvFutList.setText(notDash(contract.listDate));
            }
            secHeader.update(state, has);
            loadRest(force);
        }, force);
    }

    private void loadRest(boolean force) {
        String variety = contract == null ? "" : notDash(contract.variety);
        services().derivatives().futuresKline(code, state -> {
            List<MarketModels.Candle> candles = state.data == null ? List.of() : state.data;
            binding.chartFutKline.setCandles(candles);
            if (!candles.isEmpty()) binding.tvFutKlineInfo.setText("K线 " + Ui.candleInfo(candles.get(candles.size() - 1)));
            secKline.update(state, !candles.isEmpty(), binding.chartFutKline);
        }, force);
        services().derivatives().futuresIntraday(code, state -> {
            List<MarketModels.TickPoint> pts = state.data == null ? List.of() : state.data;
            List<MarketModels.SeriesPoint> price = new ArrayList<>();
            for (MarketModels.TickPoint p : pts) price.add(new MarketModels.SeriesPoint(p.time, p.price));
            binding.chartFutIntraday.setSeries(List.of(new LineChartView.Series(price, Ui.accentColor(this), "价格")));
            secIntraday.update(state, !pts.isEmpty(), binding.chartFutIntraday);
        }, force);
        services().derivatives().futuresBasis(code, state -> {
            List<DerivativesModels.BasisPoint> pts = state.data == null ? List.of() : state.data;
            List<MarketModels.SeriesPoint> basis = new ArrayList<>();
            List<MarketModels.SeriesPoint> basisPct = new ArrayList<>();
            DerivativesModels.BasisPoint last = null;
            for (DerivativesModels.BasisPoint p : pts) {
                basis.add(new MarketModels.SeriesPoint(p.time, p.basis));
                basisPct.add(new MarketModels.SeriesPoint(p.time, p.basisPct));
                last = p;
            }
            binding.chartFutBasis.setSeries(List.of(
                new LineChartView.Series(basis, Ui.accentColor(this), "基差"),
                new LineChartView.Series(basisPct, Ui.goldColor(this), "基差率%")));
            binding.tvFutBasisLatest.setText(last == null ? "" : "最新基差 " + Format.fmtPrice(last.basis)
                + "（率 " + Format.fmtPct(last.basisPct) + "）· 期货 " + Format.fmtPrice(last.futuresPrice)
                + " · 现货 " + Format.fmtPrice(last.spotPrice));
            secBasis.update(state, !pts.isEmpty(), binding.chartFutBasis);
        }, force);
        services().derivatives().futuresWarehouse(code, CalendarDomain.isoDate(-45), CalendarDomain.isoDate(0), state -> {
            List<DerivativesModels.WRRow> list = state.data == null ? List.of() : state.data;
            List<MarketModels.SeriesPoint> series = new ArrayList<>();
            List<DisplayRow> rows = new ArrayList<>();
            for (DerivativesModels.WRRow w : list) {
                long t = com.finaceplay.android.core.common.Fields.toMs(w.date);
                if (t > 0) series.add(new MarketModels.SeriesPoint(t, w.receipt));
                DisplayRow r = new DisplayRow(w.date, w.thscode,
                    Format.fmtNum(w.receipt, 0), w.change > 0 ? DisplayRow.Tone.UP : (w.change < 0 ? DisplayRow.Tone.DOWN : DisplayRow.Tone.FLAT));
                r.footer = "变动 " + Format.fmtNum(w.change, 0);
                rows.add(r);
            }
            binding.chartFutWarehouse.setSeries(List.of(new LineChartView.Series(series, Ui.accent2Color(this), "仓单量")));
            adWarehouse.setRows(rows);
            secWarehouse.update(state, !list.isEmpty(), binding.chartFutWarehouse);
        }, force);
        String date = CalendarDomain.recentWeekday();
        services().derivatives().futuresContractPositions(code, variety, date, state -> {
            List<DerivativesModels.PositionRow> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (DerivativesModels.PositionRow p : list) {
                DisplayRow r = new DisplayRow(p.member, p.date + " · 第 " + Format.fmtNum(p.rank, 0) + " 名",
                    "净 " + Format.fmtNum(p.net, 0),
                    p.net > 0 ? DisplayRow.Tone.UP : (p.net < 0 ? DisplayRow.Tone.DOWN : DisplayRow.Tone.FLAT));
                r.tag = p;
                r.footer = "买 " + Format.fmtNum(p.buy, 0) + "（" + Format.fmtNum(p.buyChange, 0) + "）"
                    + " · 卖 " + Format.fmtNum(p.sell, 0) + "（" + Format.fmtNum(p.sellChange, 0) + "）";
                rows.add(r);
            }
            adPositions.setRows(rows);
            secPositions.update(state, !rows.isEmpty(), binding.listFutPositions);
        }, force);
        loadCompaniesHist(force);
        if (!variety.isEmpty()) {
            services().derivatives().futuresCompanyVarietyPositions(variety, date, state -> {
                List<DerivativesModels.CompanyPositionRow> list = state.data == null ? List.of() : state.data;
                List<DisplayRow> rows = new ArrayList<>();
                for (DerivativesModels.CompanyPositionRow c : list) rows.add(FuturesActivity.companyRow(c));
                adCompany.setRows(rows);
                secCompany.update(state, !rows.isEmpty(), binding.listFutCompany);
            }, force);
        }
        services().derivatives().futuresSessionTimeline(code, state -> {
            DerivativesModels.SessionTimeline timeline = state.data;
            List<DisplayRow> rows = new ArrayList<>();
            if (timeline != null && timeline.sessions != null) {
                for (DerivativesModels.SessionSlot s : timeline.sessions) {
                    rows.add(new DisplayRow(s.label, s.kind, s.start + " - " + s.end, DisplayRow.Tone.ACCENT));
                }
            }
            adTimeline.setRows(rows);
            secTimeline.update(state, !rows.isEmpty(), binding.listFutTimeline);
        }, force);
        services().derivatives().futuresCalendar(code, state -> {
            List<MetaModels.CalendarDay> days = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (MetaModels.CalendarDay d : days) {
                DisplayRow r = new DisplayRow(d.date + " 周" + CalendarDomain.weekday(d.date),
                    d.isTrading ? "交易日" : "非交易日",
                    d.session, d.isTrading ? DisplayRow.Tone.ACCENT : DisplayRow.Tone.FLAT);
                if (!d.note.isEmpty()) r.footer = d.note;
                rows.add(r);
            }
            adSession.setRows(rows);
            secSession.update(state, !rows.isEmpty(), binding.listFutSession);
        }, force);
        // F10 为受限接口（AI 客户端专用权限），以 Web 列表页默认指标 ID 与近 180 天窗口加载，呈现真实权限状态
        services().derivatives().futuresF10("2825232,2825233", CalendarDomain.isoDate(-180), CalendarDomain.isoDate(0), state -> {
            List<DerivativesModels.F10Indicator> list = state.data;
            boolean has = list != null && !list.isEmpty();
            if (has) {
                StringBuilder sb = new StringBuilder();
                for (DerivativesModels.F10Indicator f : list) {
                    if (sb.length() > 0) sb.append("\n");
                    sb.append(f.indicatorId).append("：").append(f.observations.size()).append(" 个观测点");
                }
                binding.tvFutF10.setText(sb.toString());
            }
            secF10.update(state, has, binding.tvFutF10);
        }, force);
    }

    /** 期货公司列表（company-list）填充选择器；选中公司后按其 ID 拉取多空历史（与 Web 详情页一致）。 */
    private void loadCompaniesHist(boolean force) {
        services().derivatives().futuresCompanies(state -> {
            companies.clear();
            if (state.data != null) companies.addAll(state.data);
            List<String> labels = new ArrayList<>();
            labels.add("请选择期货公司");
            for (DerivativesRepository.CompanyOption c : companies) labels.add(c.name);
            binding.spFutCompanyHist.setAdapter(new ArrayAdapter<>(this,
                com.finaceplay.android.core.designsystem.R.layout.fp_spinner_item, labels));
        }, force);
    }

    private void loadCompanyHistorical(String companyId, boolean force) {
        String variety = contract == null ? "" : notDash(contract.variety);
        services().derivatives().futuresContractHistorical(code, variety, companyId, CalendarDomain.isoDate(-90), state -> {
            DerivativesModels.ContractHistoryData data = state.data;
            boolean has = data != null && (!data.positions.isEmpty() || !data.averages.isEmpty());
            if (data != null) {
                List<MarketModels.SeriesPoint> longs = new ArrayList<>();
                List<MarketModels.SeriesPoint> shorts = new ArrayList<>();
                for (DerivativesModels.CompanyPositionRow c : data.positions) {
                    long t = com.finaceplay.android.core.common.Fields.toMs(c.date);
                    if (t <= 0) continue;
                    longs.add(new MarketModels.SeriesPoint(t, c.longPosition));
                    shorts.add(new MarketModels.SeriesPoint(t, c.shortPosition));
                }
                binding.chartFutHist.setSeries(List.of(
                    new LineChartView.Series(longs, Ui.upColor(this), "多头持仓"),
                    new LineChartView.Series(shorts, Ui.downColor(this), "空头持仓")));
            }
            secHist.update(state, has, binding.chartFutHist);
        }, force);
    }

    private static String notDash(String s) {
        return s == null || s.isEmpty() ? Format.Dash : s;
    }
}
