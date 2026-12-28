package com.finaceplay.android.feature.stock;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.arch.core.executor.ArchTaskExecutor;
import androidx.arch.core.executor.TaskExecutor;

import com.finaceplay.android.core.common.LiveState;
import com.finaceplay.android.core.data.StockRepository;
import com.finaceplay.android.core.model.MarketModels;
import com.finaceplay.android.core.model.StockModels;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/** StockViewModel 单测：假仓库同步回调，验证状态发布、页签懒加载与批量对比解析。 */
public class StockViewModelTest {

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

    private static final class FakeStockRepository extends StockRepository {
        MarketModels.Quote quoteResult;
        String lookupResult = "";
        int valuationCalls;
        final List<String> klineAdjusts = new ArrayList<>();

        FakeStockRepository() {
            super(null, null, null);
        }

        @Override
        public void quote(String code, LiveState.Callback<MarketModels.Quote> cb, boolean force) {
            cb.onResult(LiveState.live(quoteResult, 1000L));
        }

        @Override
        public void nameLookup(String code, LiveState.Callback<String> cb) {
            cb.onResult(LiveState.live(lookupResult, 1000L));
        }

        @Override
        public void kline(String code, String adjust, LiveState.Callback<List<MarketModels.Candle>> cb, boolean force) {
            klineAdjusts.add(adjust);
            MarketModels.Candle c = new MarketModels.Candle();
            c.time = 1700000000000L;
            c.open = 10;
            c.high = 11;
            c.low = 9.5;
            c.close = 10.8;
            c.volume = 12345;
            cb.onResult(LiveState.live(List.of(c), 1000L));
        }

        @Override
        public void auction(String code, LiveState.Callback<List<MarketModels.Quote>> cb, boolean force) {
            MarketModels.Quote q = new MarketModels.Quote();
            q.thscode = code;
            q.last = 10.8;
            cb.onResult(LiveState.live(List.of(q), 1000L));
        }

        @Override
        public void adjustFactors(String code, LiveState.Callback<List<StockModels.AdjustRow>> cb, boolean force) {
            StockModels.AdjustRow a = new StockModels.AdjustRow();
            a.date = "2026-01-01";
            a.type = "split";
            a.factor = 2.0;
            cb.onResult(LiveState.live(List.of(a), 1000L));
        }

        @Override
        public void valuation(String code, LiveState.Callback<List<StockModels.Valuation>> cb, boolean force) {
            valuationCalls++;
            StockModels.Valuation v = new StockModels.Valuation();
            v.thscode = code;
            v.name = "测试银行";
            v.peTtm = 5.5;
            cb.onResult(LiveState.live(List.of(v), 1000L));
        }

        @Override
        public void statementsBatch(List<String> codes, String kind, String period, int limit,
                                    LiveState.Callback<List<StockModels.StatementGroup>> cb, boolean force) {
            StockModels.StatementGroup g = new StockModels.StatementGroup();
            g.thscode = codes.get(0);
            StockModels.StatementRow row = new StockModels.StatementRow();
            row.report = "2025年报";
            row.items.add(new StockModels.Item("营业收入", 100.0));
            g.rows.add(row);
            cb.onResult(LiveState.live(List.of(g), 1000L));
        }
    }

    private static MarketModels.Quote quote(String code, String name) {
        MarketModels.Quote q = new MarketModels.Quote();
        q.thscode = code;
        q.name = name;
        q.last = 10.8;
        q.changePct = 1.25;
        return q;
    }

    @Test
    public void startPublishesQuoteAndQuoteTabOnly() {
        FakeStockRepository repo = new FakeStockRepository();
        repo.quoteResult = quote("000001.SZ", "平安银行");
        StockViewModel vm = new StockViewModel(repo, "000001.SZ", "");
        vm.start();
        StockViewModel.UiState s = vm.getState().getValue();
        assertNotNull(s);
        assertEquals("平安银行", s.displayName);
        assertEquals(1, s.candles.size());
        assertEquals(1, s.auctionRows.size());
        assertEquals(1, s.adjustRows.size());
        // 估值页签未访问前应保持懒加载
        assertNull(s.valuationState);
        assertEquals(0, repo.valuationCalls);

        vm.onTabSelected("valuation");
        s = vm.getState().getValue();
        assertEquals(1, s.valuationRows.size());
        assertEquals("测试银行", s.valuationRows.get(0).title);
        assertEquals(1, repo.valuationCalls);

        // 再次切入同一页签不重复请求；下拉刷新强制重拉
        vm.onTabSelected("valuation");
        assertEquals(1, repo.valuationCalls);
        vm.refresh();
        assertEquals(2, repo.valuationCalls);
    }

    @Test
    public void nameLookupFallbackWhenQuoteHasNoName() {
        FakeStockRepository repo = new FakeStockRepository();
        MarketModels.Quote bare = quote("600000.SH", "");
        bare.last = null;
        repo.quoteResult = bare;
        repo.lookupResult = "浦发银行";
        StockViewModel vm = new StockViewModel(repo, "600000.SH", "");
        vm.loadQuote(false);
        assertEquals("浦发银行", vm.getState().getValue().displayName);
    }

    @Test
    public void adjustSwitchReloadsKlineOnce() {
        FakeStockRepository repo = new FakeStockRepository();
        repo.quoteResult = quote("000001.SZ", "平安银行");
        StockViewModel vm = new StockViewModel(repo, "000001.SZ", "平安银行");
        vm.start();
        vm.setAdjust("backward");
        vm.setAdjust("backward");
        assertEquals(List.of("forward", "backward"), repo.klineAdjusts);
    }

    @Test
    public void batchCodesParseDedupeAndTruncate() {
        StockViewModel.BatchParse ok = StockViewModel.parseBatchCodes("600000.SH, 000001.SZ，600000.SH");
        assertNull(ok.error);
        assertEquals(List.of("600000.SH", "000001.SZ"), ok.codes);

        StockViewModel.BatchParse empty = StockViewModel.parseBatchCodes("  ");
        assertEquals("请输入代码", empty.error);

        StringBuilder many = new StringBuilder();
        for (int i = 0; i < 12; i++) {
            if (i > 0) many.append(',');
            many.append("00000").append(i).append(".SH");
        }
        StockViewModel.BatchParse truncated = StockViewModel.parseBatchCodes(many.toString());
        assertTrue(truncated.truncated);
        assertEquals(10, truncated.codes.size());

        FakeStockRepository repo = new FakeStockRepository();
        repo.quoteResult = quote("000001.SZ", "平安银行");
        StockViewModel vm = new StockViewModel(repo, "000001.SZ", "");
        vm.loadStatementsBatch(ok.codes);
        StockViewModel.UiState s = vm.getState().getValue();
        assertEquals(1, s.stmtBatchRows.size());
        assertEquals("600000.SH", s.stmtBatchRows.get(0).title);
    }
}
