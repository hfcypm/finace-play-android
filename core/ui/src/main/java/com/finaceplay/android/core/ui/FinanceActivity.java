package com.finaceplay.android.core.ui;

import android.content.Context;
import android.content.res.Configuration;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Parcelable;
import android.util.SparseArray;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.finaceplay.android.core.common.CachePolicy;
import com.finaceplay.android.core.common.CalendarDomain;
import com.finaceplay.android.core.common.RouteKeys;
import com.finaceplay.android.core.data.AppServices;
import com.finaceplay.android.core.runtime.PollingController;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;


/**
 * feature 页面基类：初始化进程服务、应用字号偏好（attachBaseContext 按 terminal_font_size 缩放）、
 * 工具栏；轮询/时钟由 PollingController 按生命周期调度。主题切换由 :app Application 按 terminal_theme 设置 AppCompat day-night 模式。
 
 *
 * Finance 产品 UI 与导航层：该类型属于当前 Finance 应用的页面承载、参数传递、导航适配或兼容展示组件。Activity/导航与生命周期由宿主集成，页面参数对象应保持轻量且只表达页面输入；通用可复用图表/列表能力优先沉淀在 core:uikit。该模块依赖 Finance 产品 UI 语义，不等同于宿主无关的基础 UI Framework。
 */
public abstract class FinanceActivity extends AppCompatActivity {
    protected final FinanceNavigator navigator = RouterNavigator.INSTANCE;
    protected final Handler mainHandler = new Handler(Looper.getMainLooper());

    private PollingController polling;

    @Override
    protected void attachBaseContext(Context newBase) {
        float factor = 1.0f;
        try {
            String size = newBase.getSharedPreferences("finace_play_preferences", Context.MODE_PRIVATE)
                .getString(RouteKeys.KEY_FONT_SIZE, "md");
            if ("sm".equals(size)) factor = 0.9f;
            else if ("lg".equals(size)) factor = 1.1f;
            else if ("xl".equals(size)) factor = 1.2f;
        } catch (Exception ignored) {
            factor = 1.0f;
        }
        Context context = newBase;
        if (factor != 1.0f) {
            Configuration config = new Configuration(newBase.getResources().getConfiguration());
            // P2：在系统无障碍字体倍率基础上相对缩放，不再绝对覆盖用户系统设置。
            config.fontScale = newBase.getResources().getConfiguration().fontScale * factor;
            context = newBase.createConfigurationContext(config);
        }
        super.attachBaseContext(context);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppServices.init(r -> mainHandler.post(r));
        applySystemBarInsets();
    }

    /**
     * Edge-to-edge 系统栏占位：目标 SDK 35 起系统强制 edge-to-edge（状态栏透明且不预留高度），
     * 必须手动消费系统栏 inset 给内容留高，否则顶栏会被状态栏(时钟/电量)遮挡。
     * 同时按日/夜切换状态栏与导航栏图标明暗：浅背景用深色图标，深背景用浅色图标。
     */
    private void applySystemBarInsets() {
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        boolean night = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        controller.setAppearanceLightStatusBars(!night);
        controller.setAppearanceLightNavigationBars(!night);

        View decor = getWindow().getDecorView();
        View content = decor.findViewById(android.R.id.content);
        View target = content != null ? content : decor;
        ViewCompat.setOnApplyWindowInsetsListener(target, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        ViewCompat.requestApplyInsets(target);
    }

    protected AppServices services() {
        return AppServices.get();
    }

    protected FinanceNavigator navigator() {
        return navigator;
    }

    protected void setupToolbar(String title) {
        Toolbar toolbar = findViewById(R.id.toolbar);
        // 布局严格对齐 Web：Toolbar 等价于 Web topbar（不显示页名），页面标题由内容区
        // 带 android:tag="fp_page_title" 的标题视图承载（Web PageHeader h1 / 详情页 Hero 名称）。
        TextView pageTitle = null;
        if (getWindow() != null) {
            View found = getWindow().getDecorView().findViewWithTag("fp_page_title");
            if (found instanceof TextView) pageTitle = (TextView) found;
        }
        if (toolbar != null) {
            setSupportActionBar(toolbar);
            if (pageTitle != null) {
                pageTitle.setText(title == null ? "" : title);
                toolbar.setTitle("");
            } else {
                toolbar.setTitle(title == null ? "" : title);
            }
        } else if (getSupportActionBar() != null) {
            if (pageTitle != null) {
                pageTitle.setText(title == null ? "" : title);
                getSupportActionBar().setTitle("");
            } else {
                getSupportActionBar().setTitle(title == null ? "" : title);
            }
        }
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setDisplayShowHomeEnabled(true);
        }
    }

    protected void setupToolbar(String title, boolean showTitle) {
        setupToolbar(title);
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private PollingController polling() {
        if (polling == null) {
            // 领域策略在此注入：CachePolicy 时段节流 + 交易时段时钟文案（PollingController 本身保持项目无关）。
            polling = new PollingController(this, mainHandler,
                    CachePolicy::refreshInterval, FinanceActivity::formatClockText);
        }
        return polling;
    }

    /** “MM-dd HH:mm:ss 北京时间 · 周X · 时段”文案（自 PollingController 解耦时迁回本类，输出不变）。 */
    static String formatClockText(long nowMs) {
        SimpleDateFormat f = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.CHINA);
        f.setTimeZone(TimeZone.getTimeZone("GMT+8"));
        String phase = CalendarDomain.marketPhase(nowMs, null).label;
        String wd = CalendarDomain.weekday(CalendarDomain.shanghaiDate(nowMs));
        return f.format(new Date(nowMs)) + " 北京时间 · 周" + wd + " · " + phase;
    }

    /** 按 CachePolicy 节流规则周期刷新（A 股非交易时段自动降频）；页面退到后台自动暂停，回前台恢复。 */
    protected void startPolling(Runnable task, long intervalMs, String path) {
        if (task == null || intervalMs <= 0) return;
        polling().start(task, intervalMs, path);
    }

    protected void startClock(TextView textView) {
        if (textView == null) return;
        polling().startClock(textView);
    }

    @Override
    protected void onDestroy() {
        if (polling != null) {
            polling.destroy();
        }
        super.onDestroy();
    }

    protected String extraCode() {
        String code = getIntent().getStringExtra(RouteKeys.EXTRA_CODE);
        if (code == null || code.isEmpty()) code = getIntent().getStringExtra(RouteKeys.EXTRA_THCODE);
        // 深链兜底：finaceplay://stock?code=000001.SZ 之类链接的参数在 data 中。
        if (code == null || code.isEmpty()) code = deepLinkParam("code");
        if (code == null || code.isEmpty()) code = deepLinkParam("thscode");
        return code == null ? "" : code.trim();
    }

    protected String extraTitle() {
        String t = getIntent().getStringExtra(RouteKeys.EXTRA_TITLE);
        if (t == null || t.isEmpty()) t = deepLinkParam("title");
        return t == null ? "" : t;
    }

    private String deepLinkParam(String name) {
        try {
            if (getIntent().getData() != null) return getIntent().getData().getQueryParameter(name);
        } catch (Exception ignored) {
            // 非深链启动时无 data，忽略。
        }
        return null;
    }

    // ---- P2：RecyclerView 滚动状态随 Activity 保存/恢复（此前无任何 saved-state，旋转即丢） ----

    private static final String KEY_RECYCLER_STATES = "finaceplay.recycler_states";

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        // SparseArray 不实现 Parcelable（且 Bundle 的 sparse-array API 已在新 SDK 移除），
        // 用 keys/values 两个平行列表承载 id -> 状态映射。
        java.util.ArrayList<Integer> keys = new java.util.ArrayList<>();
        java.util.ArrayList<Parcelable> values = new java.util.ArrayList<>();
        collectRecyclerStates(getWindow().getDecorView(), keys, values);
        outState.putIntegerArrayList(KEY_RECYCLER_STATES + "_keys", keys);
        outState.putParcelableArrayList(KEY_RECYCLER_STATES + "_vals", values);
    }

    @Override
    @SuppressWarnings("unchecked")
    protected void onRestoreInstanceState(@NonNull Bundle savedInstanceState) {
        super.onRestoreInstanceState(savedInstanceState);
        java.util.ArrayList<Integer> keys = savedInstanceState.getIntegerArrayList(KEY_RECYCLER_STATES + "_keys");
        java.util.ArrayList<Parcelable> values = savedInstanceState.getParcelableArrayList(KEY_RECYCLER_STATES + "_vals");
        if (keys == null || values == null || keys.size() != values.size() || keys.isEmpty()) return;
        SparseArray<Parcelable> states = new SparseArray<>();
        for (int i = 0; i < keys.size(); i++) states.put(keys.get(i), values.get(i));
        restoreRecyclerStates(getWindow().getDecorView(), states);
    }

    private static void collectRecyclerStates(View view, java.util.ArrayList<Integer> keys,
                                              java.util.ArrayList<Parcelable> values) {
        if (view instanceof RecyclerView && view.getId() != View.NO_ID) {
            RecyclerView.LayoutManager lm = ((RecyclerView) view).getLayoutManager();
            if (lm != null) {
                Parcelable state = lm.onSaveInstanceState();
                if (state != null) {
                    keys.add(view.getId());
                    values.add(state);
                }
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) collectRecyclerStates(group.getChildAt(i), keys, values);
        }
    }

    private static void restoreRecyclerStates(View view, SparseArray<Parcelable> states) {
        if (view instanceof RecyclerView && view.getId() != View.NO_ID) {
            Parcelable state = states.get(view.getId());
            RecyclerView.LayoutManager lm = ((RecyclerView) view).getLayoutManager();
            if (state != null && lm != null) lm.onRestoreInstanceState(state);
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) restoreRecyclerStates(group.getChildAt(i), states);
        }
    }
}
