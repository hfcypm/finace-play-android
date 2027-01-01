/* Modified downstream: package relocation / NavCore adaptation. See core/router-api/NOTICE for upstream attribution and change record. */
package io.navcore.router.launcher;

import android.app.Application;
import android.content.Context;
import android.net.Uri;

import io.navcore.router.exception.InitException;
import io.navcore.router.facade.Postcard;
import io.navcore.router.facade.callback.NavigationCallback;
import io.navcore.router.facade.callback.NavigationLauncher;
import io.navcore.router.facade.model.RouteMeta;
import io.navcore.router.facade.template.ILogger;
import io.navcore.router.facade.template.IRouteGroup;
import io.navcore.router.utils.Consts;
import org.jspecify.annotations.Nullable;

import java.util.concurrent.ThreadPoolExecutor;

/**
 * NavCore facade
 *
 * @author Alex <a href="mailto:zhilong.liu@aliyun.com">Contact me.</a>
 * @version 1.0
 * @since 16/8/16 14:36
 
 *
 * NavCore 可选路由运行时：该类型参与导航请求、路由元数据、页面参数、拦截器/Provider 或自动注入的运行时协作。运行时依赖 router-compiler 在编译期生成并由宿主注册的 Root/Group/Syringe 实现；宿主需按初始化约定完成注册后再发起导航。NavCore 是可选方案，不是 Android 宿主必须采用的导航框架。
 */
public final class NavCore {
    // Key of raw uri
    public static final String RAW_URI = "NTeRQWvye18AkPd6G";
    public static final String AUTO_INJECT = "wmHzgD4lOj5o4241";

    private volatile static NavCore instance = null;
    private volatile static boolean hasInit = false;
    public static ILogger logger;

    private NavCore() {
    }

    /**
     * Init, it must be call before used router.
     */
    public static void init(Application application) {
        if (!hasInit) {
            logger = _NavCore.logger;
            _NavCore.logger.info(Consts.TAG, "NavCore init start.");
            hasInit = _NavCore.init(application);

            if (hasInit) {
                _NavCore.afterInit();
            }

            _NavCore.logger.info(Consts.TAG, "NavCore init over.");
        }
    }

    /**
     * Get instance of router. A
     * All feature U use, will be starts here.
     */
    public static NavCore getInstance() {
        if (!hasInit) {
            throw new InitException("NavCore::Init::Invoke init(context) first!");
        } else {
            if (instance == null) {
                synchronized (NavCore.class) {
                    if (instance == null) {
                        instance = new NavCore();
                    }
                }
            }
            return instance;
        }
    }

    public static synchronized void openDebug() {
        _NavCore.openDebug();
    }

    public static boolean debuggable() {
        return _NavCore.debuggable();
    }

    public static synchronized void openLog() {
        _NavCore.openLog();
    }

    public static synchronized void printStackTrace() {
        _NavCore.printStackTrace();
    }

    public static synchronized void setExecutor(ThreadPoolExecutor tpe) {
        _NavCore.setExecutor(tpe);
    }

    public synchronized void destroy() {
        _NavCore.destroy();
        hasInit = false;
    }

    /**
     * The interface is not stable enough, use 'NavCore.inject();';
     */
    @Deprecated
    public static synchronized void enableAutoInject() {
        _NavCore.enableAutoInject();
    }

    @Deprecated
    public static boolean canAutoInject() {
        return _NavCore.canAutoInject();
    }

    /**
     * The interface is not stable enough, use 'NavCore.inject();';
     */
    @Deprecated
    public static void attachBaseContext() {
        _NavCore.attachBaseContext();
    }

    public static synchronized void monitorMode() {
        _NavCore.monitorMode();
    }

    public static boolean isMonitorMode() {
        return _NavCore.isMonitorMode();
    }

    public static void setLogger(ILogger userLogger) {
        _NavCore.setLogger(userLogger);
    }

    /**
     * Inject params and services.
     */
    public void inject(Object thiz) {
        _NavCore.inject(thiz);
    }

    /**
     * Build the roadmap, draw a postcard.
     *
     * @param path Where you go.
     */
    public Postcard build(String path) {
        return _NavCore.getInstance().build(path);
    }

    /**
     * Build the roadmap, draw a postcard.
     *
     * @param path  Where you go.
     * @param group The group of path.
     */
    @Deprecated
    public Postcard build(String path, String group) {
        return _NavCore.getInstance().build(path, group, false);
    }

    /**
     * Build the roadmap, draw a postcard.
     *
     * @param url the path
     */
    public Postcard build(Uri url) {
        return _NavCore.getInstance().build(url);
    }

    /**
     * Check whether a path is registered without navigating to its destination.
     *
     * <p>This query honors {@link io.navcore.router.facade.service.PathReplaceService}
     * and loads route-group metadata on demand. It does not launch a page, execute interceptors,
     * or instantiate the provider referenced by the queried path. Invalid paths return
     * {@code false}.</p>
     *
     * @param path route path
     * @return {@code true} when the path is registered in the current process
     */
    public boolean hasRoute(String path) {
        return _NavCore.getInstance().hasRoute(path);
    }

    /**
     * Launch the navigation by type
     *
     * @param service interface of service
     * @param <T>     return type
     * @return instance of service
     */
    public <T> T navigation(Class<? extends T> service) {
        return _NavCore.getInstance().navigation(service);
    }

    /**
     * Launch the navigation.
     *
     * @param mContext    .
     * @param postcard    .
     * @param requestCode Set for startActivityForResult
     * @param callback    cb
     */
    public @Nullable Object navigation(Context mContext, Postcard postcard, int requestCode, NavigationCallback callback) {
        return _NavCore.getInstance().navigation(mContext, postcard, requestCode, callback);
    }

    /**
     * Launch the navigation through a caller-owned activity launcher.
     *
     * @param mContext context used for route completion and pretreatment
     * @param postcard route meta
     * @param launcher caller-owned activity launcher
     * @param callback navigation lifecycle callback
     * @return provider or fragment instance for non-activity routes; otherwise {@code null}
     */
    public @Nullable Object navigation(Context mContext, Postcard postcard, NavigationLauncher launcher,
                             NavigationCallback callback) {
        return _NavCore.getInstance().navigation(mContext, postcard, -1, launcher, callback);
    }

    /**
     * Add route group dynamic.
     * @param group route group.
     * @return add result.
     */
    public boolean addRouteGroup(IRouteGroup group) {
        return _NavCore.getInstance().addRouteGroup(group);
    }
}
