/* Modified downstream: package relocation / NavCore adaptation. See core/router-api/NOTICE for upstream attribution and change record. */
package io.navcore.router;

import android.content.Intent;
import android.os.Build;

import io.navcore.router.facade.Postcard;
import org.jspecify.annotations.Nullable;

/**
 * 页面级模型参数的统一读写点（框架通用机制，不含任何业务类型）：
 * 发送方写、页面方读，都只经过这里；extras 键名 {@link #KEY} 框架统一治理。
 
 *
 * NavCore 可选路由运行时：该类型参与导航请求、路由元数据、页面参数、拦截器/Provider 或自动注入的运行时协作。运行时依赖 router-compiler 在编译期生成并由宿主注册的 Root/Group/Syringe 实现；宿主需按初始化约定完成注册后再发起导航。NavCore 是可选方案，不是 Android 宿主必须采用的导航框架。
 */
public final class PageParams {

    /** 页面级参数在 Intent 中的键。与框架内部键同前缀管理，避免与宿主业务键冲突。 */
    public static final String KEY = "navcore_page_param";

    private PageParams() {
    }

    /** 写入导航卡（null 安全）。 */
    public static @Nullable Postcard write(@Nullable Postcard postcard, @Nullable PageParam param) {
        if (postcard != null && param != null) {
            postcard.withParcelable(KEY, param);
        }
        return postcard;
    }

    /** 写入 Intent（回退路径或非 NavCore 发起时使用，null 安全）。 */
    public static @Nullable Intent write(@Nullable Intent intent, @Nullable PageParam param) {
        if (intent != null && param != null) {
            intent.putExtra(KEY, param);
        }
        return intent;
    }

    /**
     * 读取参数；无参数、类型不符或旧系统不支持类型化读取时返回 null，
     * 调用方据此回退到常规 extras（深链等外部入口天然只有 extras）。
     */
    @SuppressWarnings("deprecation")
    public static <T extends PageParam> @Nullable T read(@Nullable Intent intent, @Nullable Class<T> type) {
        if (intent == null || type == null) return null;
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                return intent.getParcelableExtra(KEY, type);
            }
            Object value = intent.getParcelableExtra(KEY);
            return type.isInstance(value) ? type.cast(value) : null;
        } catch (Exception ignored) {
            return null;
        }
    }
}
