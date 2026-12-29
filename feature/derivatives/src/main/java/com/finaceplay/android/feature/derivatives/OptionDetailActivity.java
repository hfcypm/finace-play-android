package com.finaceplay.android.feature.derivatives;

import com.finaceplay.android.core.ui.RoutePaths;

import io.navcore.router.facade.annotation.Route;

import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.finaceplay.android.core.common.Format;
import com.finaceplay.android.core.datastore.FinancePrefs;
import com.finaceplay.android.core.model.DerivativesModels;
import com.finaceplay.android.core.model.MarketModels;
import com.finaceplay.android.core.ui.DisplayRow;
import com.finaceplay.android.core.ui.FinanceActivity;
import com.finaceplay.android.core.ui.OptionDetailParam;
import io.navcore.router.PageParams;
import com.finaceplay.android.core.ui.LineChartView;
import com.finaceplay.android.core.ui.RowAdapter;
import com.finaceplay.android.core.ui.SectionView;
import com.finaceplay.android.core.ui.Ui;
import com.finaceplay.android.feature.derivatives.databinding.ActivityOptionDetailBinding;

import java.util.ArrayList;
import java.util.List;

/**
 * 期权详情（对应 Web `/options/[code]`）：合约要素（行权价/标的/乘数/保证金/手续费/认购认沽）、
 * 一年日 K、日内分时、交易日程时间轴。
 */
@Route(path = RoutePaths.OPTION_DETAIL, name = "期权详情")
public final class OptionDetailActivity extends FinanceActivity {
    private ActivityOptionDetailBinding binding;
    private String code = "";
    private String displayName = "";
    private SectionView secHeader, secKline, secIntraday, secSession;
    private RowAdapter adSession;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityOptionDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        OptionDetailParam param = PageParams.read(getIntent(), OptionDetailParam.class);
        code = param != null && !param.code.isEmpty() ? param.code : extraCode();
        displayName = param != null && !param.title.isEmpty() ? param.title : extraTitle();
        setupToolbar(displayName.isEmpty() ? "期权详情" : displayName);

        secHeader = SectionView.of(binding.cardOptHeader);
        secKline = SectionView.of(binding.cardOptKline);
        secIntraday = SectionView.of(binding.cardOptIntraday);
        secSession = SectionView.of(binding.cardOptSession);

        adSession = new RowAdapter();
        binding.listOptSession.setLayoutManager(new LinearLayoutManager(this));
        binding.listOptSession.setNestedScrollingEnabled(false);
        binding.listOptSession.setAdapter(adSession);

        binding.btnOptWatchlist.setOnClickListener(v -> {
            boolean added = FinancePrefs.toggleWatchlist(this, code);
            Ui.toast(this, added ? "已加入自选" : "已移出自选");
            updateWatchlistButton();
        });
        binding.chartOptKline.setOnCandleSelected((candle, index) ->
            binding.tvOptKlineInfo.setText("K线 " + Ui.candleInfo(candle)));
        binding.refreshLayout.setOnRefreshListener(() -> {
            loadDetail(true);
            binding.refreshLayout.setRefreshing(false);
        });

        binding.tvOptName.setText(displayName.isEmpty() ? code : displayName);
        binding.tvOptCode.setText(code);
        updateWatchlistButton();
        loadDetail(false);
    }

    private void updateWatchlistButton() {
        binding.btnOptWatchlist.setText(FinancePrefs.hasWatchlist(this, code) ? "★ 已自选（点击移除）" : "☆ 加入自选");
    }

    private void loadDetail(boolean force) {
        services().derivatives().optionDetail(code, state -> {
            DerivativesModels.ContractInfo c = state.data;
            boolean has = c != null && c.thscode != null && !c.thscode.isEmpty();
            if (has) {
                if (!c.name.isEmpty()) {
                    displayName = c.name;
                    binding.tvOptName.setText(c.name);
                }
                binding.tvOptType.setText(notDash(c.optionType));
                binding.tvOptStrike.setText(Format.fmtPrice(c.strikePrice));
                binding.tvOptUnderlying.setText(notDash(c.underlyingCode));
                binding.tvOptMultiplier.setText(c.contractMultiplier == null ? Format.Dash : Format.fmtNum(c.contractMultiplier, 0));
                binding.tvOptMargin.setText(c.marginRate == null ? Format.Dash : Format.fmtPct(c.marginRate));
                binding.tvOptFee.setText(c.transactionFee == null ? Format.Dash : Format.fmtNum(c.transactionFee));
                binding.tvOptLast.setText(Format.fmtPrice(c.last));
                binding.tvOptChg.setText(Format.fmtPct(c.changePct));
                binding.tvOptVolume.setText(Format.fmtNum(c.volume, 0));
                binding.tvOptOi.setText(Format.fmtNum(c.openInterest, 0));
                binding.tvOptExpire.setText(notDash(c.expireDate));
            }
            secHeader.update(state, has);
            loadCharts(force);
        }, force);
    }

    private void loadCharts(boolean force) {
        services().derivatives().optionKline(code, state -> {
            List<MarketModels.Candle> candles = state.data == null ? List.of() : state.data;
            binding.chartOptKline.setCandles(candles);
            if (!candles.isEmpty()) binding.tvOptKlineInfo.setText("K线 " + Ui.candleInfo(candles.get(candles.size() - 1)));
            secKline.update(state, !candles.isEmpty(), binding.chartOptKline);
        }, force);
        services().derivatives().optionIntraday(code, state -> {
            List<MarketModels.TickPoint> pts = state.data == null ? List.of() : state.data;
            List<MarketModels.SeriesPoint> price = new ArrayList<>();
            for (MarketModels.TickPoint p : pts) price.add(new MarketModels.SeriesPoint(p.time, p.price));
            binding.chartOptIntraday.setSeries(List.of(new LineChartView.Series(price, Ui.accentColor(this), "价格")));
            secIntraday.update(state, !pts.isEmpty(), binding.chartOptIntraday);
        }, force);
        services().derivatives().optionSessionTimeline(code, state -> {
            DerivativesModels.SessionTimeline timeline = state.data;
            List<DisplayRow> rows = new ArrayList<>();
            if (timeline != null && timeline.sessions != null) {
                for (DerivativesModels.SessionSlot s : timeline.sessions) {
                    DisplayRow r = new DisplayRow(s.label, s.kind,
                        s.start + " - " + s.end, DisplayRow.Tone.ACCENT);
                    rows.add(r);
                }
            }
            adSession.setRows(rows);
            secSession.update(state, !rows.isEmpty(), binding.listOptSession);
        }, force);
    }

    private static String notDash(String s) {
        return s == null || s.isEmpty() ? Format.Dash : s;
    }
}
