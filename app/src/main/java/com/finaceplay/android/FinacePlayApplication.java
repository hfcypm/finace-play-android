package com.finaceplay.android;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;

import androidx.appcompat.app.AppCompatDelegate;

import com.finaceplay.android.core.common.ApiSession;
import com.finaceplay.android.core.common.EmbeddedKey;
import com.finaceplay.android.core.data.AppServices;
import com.finaceplay.android.core.datastore.FinancePrefs;
import com.finaceplay.android.core.ui.RouterBootstrap;

/**
 * 应用入口（对应 Web layout 的主题/字号初始化）：
 * - 按 terminal_theme 固定深/浅（默认深色，与 Web 一致）；
 * - 把持久化的上游地址灌入内存会话；客户端 Key 只存内存（sessionStorage 语义）；
 * - 初始化进程级服务（唯一的 HTTP 客户端、缓存与请求预算）。
 */
public final class FinacePlayApplication extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        String theme = FinancePrefs.getTheme(this);
        AppCompatDelegate.setDefaultNightMode(
            "light".equals(theme) ? AppCompatDelegate.MODE_NIGHT_NO : AppCompatDelegate.MODE_NIGHT_YES);
        FinancePrefs.applyToSession(this);
        // Base URL is public configuration. API credentials are accepted from BuildConfig only in Debug.
        if (BuildConfig.FINANCE_BASE_URL != null && !BuildConfig.FINANCE_BASE_URL.isEmpty()) {
            ApiSession.setBaseUrl(BuildConfig.FINANCE_BASE_URL);
        }
        if (BuildConfig.DEBUG) {
            if (BuildConfig.FINANCE_API_KEY != null && !BuildConfig.FINANCE_API_KEY.isEmpty()) {
                ApiSession.setApiKey(BuildConfig.FINANCE_API_KEY);
            } else {
                // A self-contained debug APK is still reverse-engineerable; use only for internal testing.
                String embeddedKey = EmbeddedKey.embeddedApiKey();
                if (embeddedKey != null && !embeddedKey.isEmpty()) {
                    ApiSession.setApiKey(embeddedKey);
                }
            }
        }
        Handler main = new Handler(Looper.getMainLooper());
        AppServices.init(main::post);
        // Generic router (NavCore): the scanRouteRoots Gradle task scans the
        // runtime classpath artifacts and generates AppRouteRoots.ALL; the bootstrap registers the
        // framework root first, then these module roots, then inits. Adding a
        // feature module with @Route pages needs no edit here (see core/ROUTER.md).
        RouterBootstrap.init(this, BuildConfig.DEBUG, AppRouteRoots.ALL);
        // 设置页保存的 RPM 立即生效（此前只落盘、预算对象不重建，形同虚设）。
        AppServices.get().applyRequestsPerMinute(FinancePrefs.getRequestsPerMinute(this));
    }
}
