package com.finaceplay.android.core.ui;

import android.app.Application;
import android.util.Log;

import io.navcore.router.core.LogisticsCenter;
import io.navcore.router.launcher.NavCore;
import io.navcore.router.routes.NavCore$$Root$$navcoreapi;

/**
 * 路由框架初始化的唯一入口：宿主组合根（Application）只需把本应用各业务模块的
 * 生成根类传进来，注册顺序、调试开关与 init 的先后关系全部在本类内部收敛：
 *
 * 1) 框架内部根（{@code NavCore$$Root$$navcoreapi}）永远居首——init 收尾阶段的
 *    afterInit 会解析 /navcore/service/interceptor 等内部服务，缺了它首次导航即 NPE；
 * 2) 再注册宿主传入的模块根类（顺序/相对关系由宿主给出，本类不感知模块名）；
 * 3) debug 时打开日志与调试输出；
 * 4) 最后静态 {@link NavCore#init}（切勿 {@code getInstance().init(...)}，
 *    会先触发未初始化守卫）。
 *
 * 本类幂等：重复调用直接返回（框架本身 init 后再注册根类也不会被装载）。
 * 框架核心（router-api）不依赖本类——依赖方向是宿主层 → 框架，框架保持零业务知识。
 */
public final class RouterBootstrap {
    private static boolean initialized;

    private RouterBootstrap() {
    }

    /**
     * @param application 宿主 Application（透传给 {@link NavCore#init}）
     * @param debug       是否打开 NavCore 日志/调试（宿主传 BuildConfig.DEBUG）
     * @param moduleRoots 本应用各业务模块的生成根类（NavCore$$Root$$&lt;module&gt;），
     *                    不含框架内部根（由本类自动置首）
     */
    public static synchronized void init(Application application, boolean debug, Class<?>... moduleRoots) {
        if (initialized || application == null) {
            return;
        }
        initialized = true;

        if (moduleRoots == null || moduleRoots.length == 0) {
            // 空清单意味着路由表将为空：每次跳转都会 NoRouteFound 并弹 Toast。
            // 正常路径下由构建期 scanRouteRoots 生成 AppRouteRoots.ALL，不应走到这里。
            Log.e("RouterBootstrap", "No module roots registered: navigation will fail. "
                    + "Check the scanRouteRoots task / AppRouteRoots generation.");
        }
        int extra = moduleRoots == null ? 0 : moduleRoots.length;
        Class<?>[] roots = new Class<?>[extra + 1];
        roots[0] = NavCore$$Root$$navcoreapi.class;
        if (extra > 0) {
            System.arraycopy(moduleRoots, 0, roots, 1, extra);
        }
        LogisticsCenter.registerModuleRoots(roots);

        if (debug) {
            NavCore.openLog();
            NavCore.openDebug();
        }
        NavCore.init(application);
    }
}
