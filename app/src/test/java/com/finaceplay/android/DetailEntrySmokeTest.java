package com.finaceplay.android;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;

import android.app.Activity;
import android.content.Intent;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

import com.finaceplay.android.core.common.RouteKeys;
import com.finaceplay.android.feature.derivatives.FuturesDetailActivity;
import com.finaceplay.android.feature.derivatives.OptionDetailActivity;
import com.finaceplay.android.feature.fund.FundDetailActivity;
import com.finaceplay.android.feature.indices.IndexDetailActivity;
import com.finaceplay.android.feature.stock.StockDetailActivity;

/**
 * 详情页进入冒烟测试（Robolectric）：真实执行 onCreate/布局膨胀/首帧渲染，
 * 复现「进入个股崩溃」类问题。ViewModel 的网络加载在后台线程进行，
 * 这里只验证同步路径与主线程回调（ShadowLooper.idleMainLooper 刷出首帧）。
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
}
