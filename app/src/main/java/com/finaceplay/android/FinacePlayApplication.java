package com.finaceplay.android;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;

import androidx.appcompat.app.AppCompatDelegate;

import io.navcore.router.core.LogisticsCenter;
import io.navcore.router.launcher.NavCore;
import io.navcore.router.routes.NavCore$$Root$$dashboard;
import io.navcore.router.routes.NavCore$$Root$$derivatives;
import io.navcore.router.routes.NavCore$$Root$$fund;
import io.navcore.router.routes.NavCore$$Root$$indices;
import io.navcore.router.routes.NavCore$$Root$$market;
import io.navcore.router.routes.NavCore$$Root$$meta;
import io.navcore.router.routes.NavCore$$Root$$navcoreapi;
import io.navcore.router.routes.NavCore$$Root$$news;
import io.navcore.router.routes.NavCore$$Root$$specials;
import io.navcore.router.routes.NavCore$$Root$$stock;
import com.finaceplay.android.core.common.ApiSession;
import com.finaceplay.android.core.common.EmbeddedKey;
import com.finaceplay.android.core.data.AppServices;
import com.finaceplay.android.core.datastore.FinancePrefs;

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
        // 本地构建注入的密钥/地址（finance.local.properties → BuildConfig，文件本身不入 git）：
        // 仅灌入内存会话，Settings 页可覆盖或清除。
        if (BuildConfig.FINANCE_BASE_URL != null && !BuildConfig.FINANCE_BASE_URL.isEmpty()) {
            ApiSession.setBaseUrl(BuildConfig.FINANCE_BASE_URL);
        }
        if (BuildConfig.FINANCE_API_KEY != null && !BuildConfig.FINANCE_API_KEY.isEmpty()) {
            ApiSession.setApiKey(BuildConfig.FINANCE_API_KEY);
        } else {
            // 无本地文件注入时（CI 构建）解内嵌密文：仓库只存密文，明文仅在进程内存中。
            String embeddedKey = EmbeddedKey.embeddedApiKey();
            if (embeddedKey != null && !embeddedKey.isEmpty()) {
                ApiSession.setApiKey(embeddedKey);
            }
        }
        Handler main = new Handler(Looper.getMainLooper());
        AppServices.init(main::post);
        // Generic router (NavCore): the composition root registers every module's
        // generated route-table root by class reference, then inits the framework.
        // The router core itself contains no module names (see core/ROUTER.md).
        LogisticsCenter.registerModuleRoots(
            NavCore$$Root$$navcoreapi.class,
            NavCore$$Root$$dashboard.class,
            NavCore$$Root$$market.class,
            NavCore$$Root$$stock.class,
            NavCore$$Root$$indices.class,
            NavCore$$Root$$fund.class,
            NavCore$$Root$$derivatives.class,
            NavCore$$Root$$specials.class,
            NavCore$$Root$$news.class,
            NavCore$$Root$$meta.class);
        if (BuildConfig.DEBUG) {
            NavCore.openLog();
            NavCore.openDebug();
        }
        NavCore.init(this);
        // 设置页保存的 RPM 立即生效（此前只落盘、预算对象不重建，形同虚设）。
        AppServices.get().applyRequestsPerMinute(FinancePrefs.getRequestsPerMinute(this));
    }
}
