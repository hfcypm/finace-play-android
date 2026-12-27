package com.finaceplay.android;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;

import androidx.appcompat.app.AppCompatDelegate;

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
        Handler main = new Handler(Looper.getMainLooper());
        AppServices.init(main::post);
    }
}
