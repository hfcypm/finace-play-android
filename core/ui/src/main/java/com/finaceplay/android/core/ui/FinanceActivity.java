package com.finaceplay.android.core.ui;

import android.content.Context;
import android.content.res.Configuration;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.finaceplay.android.core.common.RouteKeys;
import com.finaceplay.android.core.data.AppServices;


/**
 * feature 页面基类：初始化进程服务、应用字号偏好（attachBaseContext 按 terminal_font_size 缩放）、
 * 工具栏；轮询/时钟由 PollingController 按生命周期调度。主题切换由 :app Application 按 terminal_theme 设置 AppCompat day-night 模式。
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
            config.fontScale = factor;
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
        if (toolbar != null) {
            setSupportActionBar(toolbar);
            toolbar.setTitle(title == null ? "" : title);
        } else if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle(title == null ? "" : title);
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
            polling = new PollingController(this, mainHandler);
        }
        return polling;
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
        return code == null ? "" : code.trim();
    }

    protected String extraTitle() {
        String t = getIntent().getStringExtra(RouteKeys.EXTRA_TITLE);
        return t == null ? "" : t;
    }
}
