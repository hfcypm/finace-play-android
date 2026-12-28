package com.finaceplay.android.feature.fund;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import androidx.arch.core.executor.ArchTaskExecutor;
import androidx.arch.core.executor.TaskExecutor;

import com.finaceplay.android.core.common.LiveState;
import com.finaceplay.android.core.data.FundRepository;
import com.finaceplay.android.core.data.MetaRepository;
import com.finaceplay.android.core.model.FundModels;
import com.finaceplay.android.core.model.MetaModels;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** FundViewModel 试点单测：假仓库同步回调，验证 UiState 发布与搜索过滤（不依赖 Android 主线程）。 */
public class FundViewModelTest {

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
        FakeFundRepository() {
            super(null, null, null);
        }

        @Override
        public void profilesBatch(List<String> codes,
                                  LiveState.Callback<Map<String, FundModels.FundProfile>> cb, boolean force) {
            Map<String, FundModels.FundProfile> out = new LinkedHashMap<>();
            for (String code : codes) {
                FundModels.FundProfile p = new FundModels.FundProfile();
                p.thscode = code;
                p.name = "基金" + code;
                p.fundType = "股票型";
                p.manager = "张三";
                p.companyName = "测试基金公司";
                p.fundScale = 123.0;
                out.put(code, p);
            }
            cb.onResult(LiveState.live(out, 1000L));
        }

        @Override
        public void navSnapshot(List<String> codes,
                                LiveState.Callback<List<FundModels.NavPoint>> cb, boolean force) {
            List<FundModels.NavPoint> out = new ArrayList<>();
            for (String code : codes) {
                FundModels.NavPoint n = new FundModels.NavPoint();
                n.thscode = code;
                n.unitNav = 1.5;
                n.changePct = 2.0;
                n.time = 1000L;
                out.add(n);
            }
            cb.onResult(LiveState.live(out, 1000L));
        }

        @Override
        public void offerings(String status,
                              LiveState.Callback<List<MetaModels.OfferingRow>> cb, boolean force) {
            MetaModels.OfferingRow o = new MetaModels.OfferingRow();
            o.thscode = "000001.OF";
            o.name = "测试新基金";
            o.startDate = "2026-01-01";
            o.endDate = "2026-01-31";
            o.issuePrice = 1.0;
            o.raiseTarget = "10亿";
            o.listingDate = "2026-02-15";
            cb.onResult(LiveState.live(List.of(o), 1000L));
        }
    }

    private static final class FakeMetaRepository extends MetaRepository {
        FakeMetaRepository() {
            super(null, null, null);
        }
    }

    private FundViewModel newViewModel() {
        return new FundViewModel(new FakeFundRepository(), new FakeMetaRepository());
    }

    @Test
    public void featuredLoadPublishesRowsAndStopsRefreshing() {
        FundViewModel vm = newViewModel();
        FundViewModel.UiState initial = vm.getState().getValue();
        assertNotNull(initial);
        assertTrue(initial.refreshing);

        vm.loadIfNeeded();
        FundViewModel.UiState ui = vm.getState().getValue();
        assertNotNull(ui);
        assertFalse(ui.refreshing);
        assertEquals("精选基金", ui.listLabel);
        assertEquals(12, ui.rows.size());
        assertEquals(12, ui.visibleRows.size());
        assertEquals("510300.SH", ui.rows.get(0).code);
        assertEquals("基金510300.SH", ui.rows.get(0).title);
        assertTrue(ui.rows.get(0).footer.contains("日涨幅"));
        assertEquals(LiveState.Status.LIVE, ui.listState.status);
    }

    @Test
    public void loadIfNeededOnlyLoadsOnce() {
        FundViewModel vm = newViewModel();
        vm.loadIfNeeded();
        int firstRows = vm.getState().getValue().rows.size();
        vm.loadIfNeeded();
        assertEquals(firstRows, vm.getState().getValue().rows.size());
    }

    @Test
    public void searchQueryFiltersVisibleRowsOnly() {
        FundViewModel vm = newViewModel();
        vm.loadIfNeeded();
        vm.applyQuery("510300");
        FundViewModel.UiState ui = vm.getState().getValue();
        assertEquals(12, ui.rows.size());
        assertEquals(1, ui.visibleRows.size());
        assertEquals("510300.SH", ui.visibleRows.get(0).code);

        vm.applyQuery("");
        assertEquals(12, vm.getState().getValue().visibleRows.size());
    }

    @Test
    public void offeringsModePublishesRows() {
        FundViewModel vm = newViewModel();
        vm.setMode("offer");
        vm.load(false);
        FundViewModel.UiState ui = vm.getState().getValue();
        assertEquals("新基金募集（正在发售）", ui.listLabel);
        assertEquals(1, ui.rows.size());
        assertEquals("测试新基金", ui.rows.get(0).title);
        assertTrue(ui.rows.get(0).footer.contains("上市 2026-02-15"));
    }
}
