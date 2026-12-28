package com.finaceplay.android.feature.fund;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import androidx.arch.core.executor.ArchTaskExecutor;
import androidx.arch.core.executor.TaskExecutor;

import com.finaceplay.android.core.common.LiveState;
import com.finaceplay.android.core.data.FundRepository;
import com.finaceplay.android.core.model.FundModels;
import com.finaceplay.android.core.model.MarketModels;
import com.finaceplay.android.core.model.NewsModels;
import com.finaceplay.android.core.ui.DisplayRow;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** FundDetailViewModel 单测：假仓库同步回调，验证分区块发布、标签页懒加载与回测链路。 */
public class FundDetailViewModelTest {

    @Before
    public void setMainThreadDelegate() {
        ArchTaskExecutor.getInstance().setDelegate(new TaskExecutor() {
            @Override
            public void executeOnDiskIO(Runnable command) {
                command.run();
            }

            @Override
            public void postToMainThread(Runnable command) {
                command.run();
            }

            @Override
            public boolean isMainThread() {
                return true;
            }
        });
    }

    @After
    public void clearMainThreadDelegate() {
        ArchTaskExecutor.getInstance().setDelegate(null);
    }

    private static final class FakeFundRepository extends FundRepository {
        int navCalls;
        int profileCalls;
        String lastManagerId = "";
        Map<String, Object> lastBacktestParams;

        FakeFundRepository() {
            super(null, null, null);
        }

        @Override
        public void profile(String code, LiveState.Callback<FundModels.FundProfile> cb, boolean force) {
            profileCalls++;
            FundModels.FundProfile p = new FundModels.FundProfile();
            p.thscode = code;
            p.name = "测试基金";
            p.companyId = "C1";
            p.unitNav = 2.0;
            p.fundScale = 10.0;
            FundModels.ManagerBrief brief = new FundModels.ManagerBrief();
            brief.managerId = "M1";
            brief.name = "李四";
            brief.tenureReturnPct = 30.0;
            brief.tenureDays = 100.0;
            p.managerList = new ArrayList<>(List.of(brief));
            cb.onResult(LiveState.live(p, 1000L));
        }

        @Override
        public void news(String code, LiveState.Callback<List<NewsModels.NewsItem>> cb, boolean force) {
            cb.onResult(LiveState.live(List.of(), 1000L));
        }

        @Override
        public void nav(String code, String range, LiveState.Callback<List<FundModels.NavPoint>> cb, boolean force) {
            navCalls++;
            FundModels.NavPoint a = new FundModels.NavPoint();
            a.time = 1000L;
            a.unitNav = 1.0;
            a.adjNav = 0;
            a.thscode = code;
            FundModels.NavPoint b = new FundModels.NavPoint();
            b.time = 2000L;
            b.unitNav = 1.2;
            b.adjNav = 1.1;
            b.thscode = code;
            cb.onResult(LiveState.live(List.of(a, b), 1000L));
        }

        @Override
        public void returns(String code, LiveState.Callback<List<FundModels.ReturnRow>> cb, boolean force) {
            FundModels.ReturnRow r = new FundModels.ReturnRow();
            r.label = "近1年";
            r.range = "2026";
            r.value = 12.5;
            r.rank = 3.0;
            r.total = 100.0;
            cb.onResult(LiveState.live(List.of(r), 1000L));
        }

        @Override
        public void drawdowns(String code, LiveState.Callback<List<FundModels.ReturnRow>> cb, boolean force) {
            cb.onResult(LiveState.live(List.of(), 1000L));
        }

        @Override
        public void indicatorsHistorical(String code,
                                         LiveState.Callback<List<com.google.gson.JsonElement>> cb, boolean force) {
            cb.onResult(LiveState.live(List.of(), 1000L));
        }

        @Override
        public void navVolatility(List<String> codes,
                                  LiveState.Callback<List<FundModels.FundVolatilityRow>> cb, boolean force) {
            cb.onResult(LiveState.live(List.of(), 1000L));
        }

        private FundModels.HoldingRow holding(String thscode, String name) {
            FundModels.HoldingRow h = new FundModels.HoldingRow();
            h.thscode = thscode;
            h.name = name;
            h.reportDate = "2026-06-30";
            h.weight = 5.0;
            h.changePct = 1.0;
            h.shares = 1000;
            h.marketValue = 12345;
            return h;
        }

        @Override
        public void holdings(String code, LiveState.Callback<List<FundModels.HoldingRow>> cb, boolean force) {
            cb.onResult(LiveState.live(List.of(holding("600519.SH", "贵州茅台")), 1000L));
        }

        @Override
        public void stockReportDates(String code,
                                     LiveState.Callback<List<FundModels.FundReportDateOption>> cb, boolean force) {
            FundModels.FundReportDateOption o = new FundModels.FundReportDateOption();
            o.label = "2026半年报";
            o.endDate = "2026-06-30";
            cb.onResult(LiveState.live(List.of(o), 1000L));
        }

        @Override
        public void bondReportDates(String code,
                                    LiveState.Callback<List<FundModels.FundReportDateOption>> cb, boolean force) {
            cb.onResult(LiveState.live(List.of(), 1000L));
        }

        @Override
        public void stockHistory(String code, String endDate,
                                 LiveState.Callback<List<FundModels.HoldingRow>> cb, boolean force) {
            cb.onResult(LiveState.live(List.of(holding("000858.SZ", "五粮液")), 1000L));
        }

        @Override
        public void managerDetail(String managerId,
                                  LiveState.Callback<List<FundModels.ManagerInfo>> cb, boolean force) {
            lastManagerId = managerId;
            FundModels.ManagerInfo m = new FundModels.ManagerInfo();
            m.name = "李四";
            m.company = "测试基金公司";
            m.tenure = "2020-01-01";
            m.annualReturnPct = 20.0;
            m.tenureDays = 100;
            m.maxReturnPct = 50.0;
            m.totalAum = 88.0;
            m.fundCount = 3;
            cb.onResult(LiveState.live(List.of(m), 1000L));
        }

        @Override
        public void managerExperience(String managerId,
                                      LiveState.Callback<FundRepository.ManagerExperience> cb, boolean force) {
            cb.onResult(LiveState.live(new FundRepository.ManagerExperience(), 1000L));
        }

        @Override
        public void managerStyle(String managerId,
                                 LiveState.Callback<FundRepository.ManagerStyle> cb, boolean force) {
            cb.onResult(LiveState.live(new FundRepository.ManagerStyle(), 1000L));
        }

        @Override
        public void managerPerformance(String managerId,
                                       LiveState.Callback<List<MarketModels.SeriesPoint>> cb, boolean force) {
            cb.onResult(LiveState.live(List.of(), 1000L));
        }

        @Override
        public void backtestIndicators(LiveState.Callback<List<String[]>> cb, boolean force) {
            List<String[]> out = new ArrayList<>();
            out.add(new String[]{"rsi_pct", "RSI指标", ">,<"});
            cb.onResult(LiveState.live(out, 1000L));
        }

        @Override
        public void backtest(Map<String, Object> params,
                             LiveState.Callback<FundModels.BacktestData> cb, boolean force) {
            lastBacktestParams = params;
            FundModels.BacktestData bt = new FundModels.BacktestData();
            bt.startDate = "2026-01-01";
            bt.endDate = "2026-12-01";
            bt.strategyReturn = 10.0;
            bt.fundReturn = 5.0;
            bt.excessReturn = 5.0;
            bt.winRate = 60.0;
            bt.maxDrawdown = -3.0;
            bt.tradeCount = 4;
            bt.curve = new ArrayList<>(List.of(new MarketModels.SeriesPoint(1000L, 1.0)));
            FundModels.BacktestTrade tr = new FundModels.BacktestTrade();
            tr.date = "2026-02-01";
            tr.type = "BUY";
            tr.price = 1.2;
            tr.amount = 1000;
            tr.shares = 800;
            tr.profit = 50.0;
            bt.trades = new ArrayList<>(List.of(tr));
            cb.onResult(LiveState.live(bt, 1000L));
        }
    }

    private FundDetailViewModel newViewModel(FakeFundRepository fake) {
        FundDetailViewModel vm = new FundDetailViewModel(fake);
        vm.initFund("000001.OF");
        return vm;
    }

    @Test
    public void startPublishesProfileAndPerfTabLoadsLazily() {
        FakeFundRepository fake = new FakeFundRepository();
        FundDetailViewModel vm = newViewModel(fake);
        vm.start();

        FundDetailViewModel.UiState ui = vm.getState().getValue();
        assertNotNull(ui);
        assertNotNull(ui.profile);
        assertEquals("测试基金", ui.profile.name);
        assertTrue(ui.headerHas);
        assertEquals(1, ui.profileRows.size());
        assertEquals("测试基金", ui.profileRows.get(0).title);
        assertTrue(vm.hasCompanyId());
        // 初始在概况页：净值未加载
        assertEquals(0, fake.navCalls);
        assertEquals(null, ui.navState);

        vm.onTabSelected("perf");
        ui = vm.getState().getValue();
        assertEquals(1, fake.navCalls);
        assertEquals(2, ui.navPoints.size());
        assertEquals(2, ui.navUnit.size());
        assertEquals(1, ui.navAdj.size()); // adjNav=0 的点被过滤（原逻辑）
        assertTrue(ui.navNote.contains("最新单位净值"));
        assertEquals(1, ui.returnsRows.size());
        assertEquals("近1年", ui.returnsRows.get(0).title);

        // 同标签页重选不重复加载；下拉刷新强制重拉
        vm.onTabSelected("perf");
        assertEquals(1, fake.navCalls);
        vm.refresh();
        assertEquals(2, fake.navCalls);
        assertEquals(2, fake.profileCalls);
    }

    @Test
    public void holdingsDatesPublishAndHistoryReplacesRows() {
        FakeFundRepository fake = new FakeFundRepository();
        FundDetailViewModel vm = newViewModel(fake);
        vm.start();
        vm.onTabSelected("holdings");

        FundDetailViewModel.UiState ui = vm.getState().getValue();
        assertEquals(1, ui.stockHoldRows.size());
        assertEquals("贵州茅台", ui.stockHoldRows.get(0).title);
        assertEquals(" · 持仓报告期 2026-06-30", ui.holdingsCodeSuffix);
        assertEquals(1, ui.stockDateOptions.size());
        assertEquals(1, ui.stockDateSeq);

        vm.loadStockHistoryAt(0);
        ui = vm.getState().getValue();
        assertEquals("五粮液", ui.stockHoldRows.get(0).title);
        // 历史加载不改变日期选项序列
        assertEquals(1, ui.stockDateSeq);
    }

    @Test
    public void managerTabUsesProfileDefaultSelection() {
        FakeFundRepository fake = new FakeFundRepository();
        FundDetailViewModel vm = newViewModel(fake);
        vm.start();
        vm.onTabSelected("manager");

        FundDetailViewModel.UiState ui = vm.getState().getValue();
        assertTrue(ui.managersLoaded);
        assertEquals(1, ui.managersRows.size());
        assertEquals("李四", ui.managersRows.get(0).title);
        // 概况到达时已默认选首位经理，进经理页自动加载其明细
        assertEquals("M1", fake.lastManagerId);
        assertEquals(1, ui.managerDetailRows.size());
    }

    @Test
    public void backtestPublishesMetricsTradesAndParams() {
        FakeFundRepository fake = new FakeFundRepository();
        FundDetailViewModel vm = newViewModel(fake);
        vm.start();
        vm.onTabSelected("backtest");

        FundDetailViewModel.UiState ui = vm.getState().getValue();
        assertEquals(1, ui.btIndicators.size());
        assertEquals("1 个指标", ui.btIndicatorBadge);

        vm.runBacktest("rsi_pct", ">", "<", 30, 80, "WEEKLY", 5, 1000);
        assertEquals("000001.OF", fake.lastBacktestParams.get("thscode"));
        assertEquals("WEEKLY", fake.lastBacktestParams.get("buy_frequency_type"));
        assertEquals(5, fake.lastBacktestParams.get("max_buy_times"));
        assertTrue(String.valueOf(fake.lastBacktestParams.get("buy_conditions")).contains("rsi_pct"));

        ui = vm.getState().getValue();
        assertNotNull(ui.btState);
        assertEquals(10.0, ui.btState.data.strategyReturn, 0.0);
        assertTrue(ui.btMetricsText.contains("策略收益"));
        assertEquals(1, ui.btCurve.size());
        assertEquals(1, ui.btTradeRows.size());
        assertEquals(DisplayRow.Tone.UP, ui.btTradeRows.get(0).tone);
        assertFalse(ui.btTradeRows.get(0).footer.isEmpty());
    }
}
