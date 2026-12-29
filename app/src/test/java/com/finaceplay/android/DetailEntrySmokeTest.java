package com.finaceplay.android;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Intent;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowActivity;
import org.robolectric.shadows.ShadowLooper;

import java.util.concurrent.atomic.AtomicBoolean;

import io.navcore.router.facade.Postcard;
import io.navcore.router.facade.callback.NavigationCallback;
import io.navcore.router.PageParam;
import io.navcore.router.PageParams;
import io.navcore.router.launcher.NavCore;
import com.finaceplay.android.core.common.RouteKeys;
import com.finaceplay.android.core.ui.RoutePaths;
import com.finaceplay.android.core.ui.Router;
import com.finaceplay.android.core.ui.FundDetailParam;
import com.finaceplay.android.core.ui.FuturesDetailParam;
import com.finaceplay.android.core.ui.IndexDetailParam;
import com.finaceplay.android.core.ui.OptionDetailParam;
import com.finaceplay.android.core.ui.StockDetailParam;
import com.finaceplay.android.core.ui.TickerParam;
import com.finaceplay.android.core.ui.RouterNavigator;
import com.finaceplay.android.feature.dashboard.DashboardActivity;
import com.finaceplay.android.feature.derivatives.FuturesActivity;
import com.finaceplay.android.feature.derivatives.FuturesDetailActivity;
import com.finaceplay.android.feature.derivatives.OptionDetailActivity;
import com.finaceplay.android.feature.derivatives.OptionsActivity;
import com.finaceplay.android.feature.fund.FundActivity;
import com.finaceplay.android.feature.fund.FundDetailActivity;
import com.finaceplay.android.feature.indices.IndexDetailActivity;
import com.finaceplay.android.feature.indices.IndicesActivity;
import com.finaceplay.android.feature.market.MarketActivity;
import com.finaceplay.android.feature.market.WatchlistActivity;
import com.finaceplay.android.feature.meta.ApiBrowserActivity;
import com.finaceplay.android.feature.meta.DumpActivity;
import com.finaceplay.android.feature.meta.HkIpoActivity;
import com.finaceplay.android.feature.meta.IpoActivity;
import com.finaceplay.android.feature.meta.SearchActivity;
import com.finaceplay.android.feature.meta.SettingsActivity;
import com.finaceplay.android.feature.news.ArticleActivity;
import com.finaceplay.android.feature.news.NewsActivity;
import com.finaceplay.android.feature.news.NoticeActivity;
import com.finaceplay.android.feature.specials.SpecialsActivity;
import com.finaceplay.android.feature.stock.StockDetailActivity;

/**
 * 页面进入冒烟测试（Robolectric）：真实执行 onCreate/布局膨胀/首帧渲染，
 * 复现「进入个股崩溃」类问题（按钮缺 layout_height 导致 InflateException）。
 * ViewModel 的网络加载在后台线程进行，这里只验证同步路径与主线程回调
 * （ShadowLooper.idleMainLooper 刷出首帧）。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {35})
public class DetailEntrySmokeTest {

    private static Intent intent(String code, String title) {
        Intent i = new Intent();
        i.putExtra(RouteKeys.EXTRA_CODE, code);
        i.putExtra(RouteKeys.EXTRA_TITLE, title);
        return i;
    }

    /** R.id lookup that avoids depending on non-transitive library R fields from the app module. */
    private static int idOf(Activity a, String name) {
        return a.getResources().getIdentifier(name, "id", a.getPackageName());
    }

    private static <T extends Activity> T create(Class<T> cls, String code, String title) {
        T activity = Robolectric.buildActivity(cls, intent(code, title))
            .create().start().resume().get();
        ShadowLooper.idleMainLooper();
        assertNotNull(activity);
        assertFalse(activity.isFinishing());
        return activity;
    }

    private static <T extends Activity> void createPlain(Class<T> cls) {
        create(cls, "600519.SH", "贵州茅台");
    }

    @Test
    public void stockDetailCreatesAndShowsHeroTitle() {
        StockDetailActivity a = create(StockDetailActivity.class, "600519.SH", "贵州茅台");
        TextView name = a.findViewById(idOf(a, "tv_stock_name"));
        assertNotNull(name);
        assertEquals("贵州茅台", name.getText().toString());
        assertNotNull(a.findViewById(idOf(a, "tv_stock_price")));
        assertNotNull(a.findViewById(idOf(a, "tv_stat_open")));
    }

    @Test
    public void arouterRouteTableResolvesStockDetail() {
        // Direct NavCore check: generated root table must resolve the stock detail path.
        StockDetailActivity host = create(StockDetailActivity.class, "600519.SH", "贵州茅台");
        AtomicBoolean arrived = new AtomicBoolean(false);
        AtomicBoolean lost = new AtomicBoolean(false);
        NavCore.getInstance().build(RoutePaths.STOCK_DETAIL).navigation(host, new NavigationCallback() {
            @Override public void onFound(Postcard p) { }
            @Override public void onLost(Postcard p) { lost.set(true); }
            @Override public void onArrival(Postcard p) { arrived.set(true); }
            @Override public void onInterrupt(Postcard p) { lost.set(true); }
        });
        ShadowLooper.idleMainLooper();
        assertTrue("expected onArrival from NavCore", arrived.get());
        assertFalse("route must not be lost", lost.get());
    }

    @Test
    public void routeRootsScanFindsAllFeatureModules() {
        // scanRouteRoots (Gradle) 生成的 AppRouteRoots.ALL 必须覆盖全部 9 个 feature 模块根类；
        // 少一个模块，该模块全部页面跳转都会 NoRouteFound（CI 此前只验了 stock 单点，这里全量锁定）。
        java.util.Set<String> names = new java.util.TreeSet<>();
        for (Class<?> c : AppRouteRoots.ALL) {
            names.add(c.getSimpleName());
        }
        assertEquals(java.util.Arrays.asList(
                "NavCore$$Root$$dashboard",
                "NavCore$$Root$$derivatives",
                "NavCore$$Root$$fund",
                "NavCore$$Root$$indices",
                "NavCore$$Root$$market",
                "NavCore$$Root$$meta",
                "NavCore$$Root$$news",
                "NavCore$$Root$$specials",
                "NavCore$$Root$$stock"),
            new java.util.ArrayList<>(names));
    }

    @Test
    public void navigatorOpenStockStartsStockDetailExactlyOnce() {
        // RouterNavigator -> Router -> NavCore: exactly one activity launch (no double-start fallback).
        StockDetailActivity host = create(StockDetailActivity.class, "600519.SH", "贵州茅台");
        RouterNavigator.INSTANCE.openStockDetail(host, new StockDetailParam("000858.SZ", "五粮液", ""));
        ShadowLooper.idleMainLooper();
        ShadowActivity shadow = Shadows.shadowOf(host);
        Intent started = shadow.getNextStartedActivity();
        assertNotNull(started);
        assertNotNull(started.getComponent());
        assertEquals(StockDetailActivity.class.getName(), started.getComponent().getClassName());
        StockDetailParam delivered = PageParams.read(started, StockDetailParam.class);
        assertNotNull(delivered);
        assertEquals("000858.SZ", delivered.code);
        assertEquals("五粮液", delivered.title);
        assertNull("navigation must start exactly one activity", shadow.peekNextStartedActivity());
    }

    @Test
    public void stockDetailReadsPageParamOnlyIntent() {
        // 只有页面级模型参数、没有 code/title extras（模拟参数模型导航）：
        // 详情页应从参数取 code/title 渲染 Hero。
        StockDetailParam param = new StockDetailParam("000858.SZ", "五粮液", "A_SH");
        Intent intent = PageParams.write(new Intent(), param);
        StockDetailActivity a = Robolectric.buildActivity(StockDetailActivity.class, intent)
            .create().start().resume().get();
        ShadowLooper.idleMainLooper();
        assertFalse(a.isFinishing());
        TextView name = a.findViewById(idOf(a, "tv_stock_name"));
        assertNotNull(name);
        assertEquals("五粮液", name.getText().toString());
    }

    @Test
    public void navigatorOpenStockDetailDeliversParam() {
        // 类型安全门面：参数模型应完整到达目标 Intent，且只启动一次。
        StockDetailActivity host = create(StockDetailActivity.class, "600519.SH", "贵州茅台");
        RouterNavigator.INSTANCE.openStockDetail(host, new StockDetailParam("000858.SZ", "五粮液", "A_SH"));
        ShadowLooper.idleMainLooper();
        ShadowActivity shadow = Shadows.shadowOf(host);
        Intent started = shadow.getNextStartedActivity();
        assertNotNull(started);
        assertNotNull(started.getComponent());
        assertEquals(StockDetailActivity.class.getName(), started.getComponent().getClassName());
        PageParam delivered = PageParams.read(started, StockDetailParam.class);
        assertNotNull(delivered);
        StockDetailParam p = (StockDetailParam) delivered;
        assertEquals("000858.SZ", p.code);
        assertEquals("五粮液", p.title);
        assertEquals("A_SH", p.assetType);
        assertNull(shadow.peekNextStartedActivity());
    }

    private static <T extends Activity> T createWithParam(Class<T> cls, io.navcore.router.PageParam param) {
        Intent intent = PageParams.write(new Intent(), param);
        T activity = Robolectric.buildActivity(cls, intent).create().start().resume().get();
        ShadowLooper.idleMainLooper();
        assertNotNull(activity);
        assertFalse(activity.isFinishing());
        return activity;
    }

    @Test
    public void detailPagesReadParamOnlyIntents() {
        // 四详情页：只有参数模型、无 code/title extras 时应正常创建（消费侧参数优先逻辑）。
        createWithParam(FundDetailActivity.class, new FundDetailParam("000001.OF", "测试基金"));
        createWithParam(IndexDetailActivity.class, new IndexDetailParam("000001.SH", "上证指数"));
        createWithParam(FuturesDetailActivity.class, new FuturesDetailParam("RB2605.SHF", "螺纹钢"));
        createWithParam(OptionDetailActivity.class, new OptionDetailParam("10010001.SHO", "测试期权"));
        createWithParam(ArticleActivity.class,
            new com.finaceplay.android.core.ui.ArticleParam("seq1", "https://example.com/a", "测试文章"));
    }

    @Test
    public void tickerNavigationClassifiesToFundDetail() {
        // TickerParam(.OF) 应经 Router.classify 分发到基金详情页并转换为 FundDetailParam。
        StockDetailActivity host = create(StockDetailActivity.class, "600519.SH", "贵州茅台");
        RouterNavigator.INSTANCE.openTicker(host, new TickerParam("000001.OF", "", "测试基金"));
        ShadowLooper.idleMainLooper();
        ShadowActivity shadow = Shadows.shadowOf(host);
        Intent started = shadow.getNextStartedActivity();
        assertNotNull(started);
        assertNotNull(started.getComponent());
        assertEquals(FundDetailActivity.class.getName(), started.getComponent().getClassName());
        Object delivered = PageParams.read(started, FundDetailParam.class);
        assertNotNull(delivered);
        assertEquals("000001.OF", ((FundDetailParam) delivered).code);
        assertNull(shadow.peekNextStartedActivity());
    }

    @Test
    public void fundDetailCreates() {
        create(FundDetailActivity.class, "000001.OF", "测试基金");
    }

    @Test
    public void indexDetailCreates() {
        create(IndexDetailActivity.class, "000001.SH", "上证指数");
    }

    @Test
    public void futuresDetailCreates() {
        create(FuturesDetailActivity.class, "RB2605.SHF", "螺纹钢");
    }

    @Test
    public void optionDetailCreates() {
        create(OptionDetailActivity.class, "10010001.SHO", "测试期权");
    }

    @Test
    public void mainCreates() {
        createPlain(MainActivity.class);
    }

    @Test
    public void dashboardCreates() {
        createPlain(DashboardActivity.class);
    }

    @Test
    public void marketCreates() {
        createPlain(MarketActivity.class);
    }

    @Test
    public void watchlistCreates() {
        createPlain(WatchlistActivity.class);
    }

    @Test
    public void indicesCreates() {
        createPlain(IndicesActivity.class);
    }

    @Test
    public void fundCreates() {
        createPlain(FundActivity.class);
    }

    @Test
    public void futuresCreates() {
        createPlain(FuturesActivity.class);
    }

    @Test
    public void optionsCreates() {
        createPlain(OptionsActivity.class);
    }

    @Test
    public void specialsCreates() {
        createPlain(SpecialsActivity.class);
    }

    @Test
    public void newsCreates() {
        createPlain(NewsActivity.class);
    }

    @Test
    public void articleCreates() {
        createPlain(ArticleActivity.class);
    }

    @Test
    public void noticeCreates() {
        createPlain(NoticeActivity.class);
    }

    @Test
    public void searchCreates() {
        createPlain(SearchActivity.class);
    }

    @Test
    public void settingsCreates() {
        createPlain(SettingsActivity.class);
    }

    @Test
    public void apiBrowserCreates() {
        createPlain(ApiBrowserActivity.class);
    }

    @Test
    public void dumpCreates() {
        createPlain(DumpActivity.class);
    }

    @Test
    public void hkIpoCreates() {
        createPlain(HkIpoActivity.class);
    }

    @Test
    public void ipoCreates() {
        createPlain(IpoActivity.class);
    }
}
