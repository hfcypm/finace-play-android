/* Modified downstream: package relocation / NavCore adaptation. See core/router-api/NOTICE for upstream attribution and change record. */
package io.navcore.router.core;

import android.content.Context;
import android.net.Uri;

import io.navcore.router.exception.HandlerException;
import io.navcore.router.exception.NoRouteFoundException;
import io.navcore.router.facade.Postcard;
import io.navcore.router.facade.enums.TypeKind;
import io.navcore.router.facade.model.RouteMeta;
import io.navcore.router.facade.template.IInterceptorGroup;
import io.navcore.router.facade.template.IProvider;
import io.navcore.router.facade.template.IProviderGroup;
import io.navcore.router.facade.template.IRouteGroup;
import io.navcore.router.facade.template.IRouteRoot;
import io.navcore.router.launcher.NavCore;
import io.navcore.router.utils.ClassUtils;
import io.navcore.router.utils.Consts;
import io.navcore.router.utils.MapUtils;
import io.navcore.router.utils.PackageUtils;
import io.navcore.router.utils.TextUtils;

import java.lang.reflect.InvocationTargetException;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadPoolExecutor;

import static io.navcore.router.launcher.NavCore.logger;
import static io.navcore.router.utils.Consts.NAVCORE_SP_CACHE_KEY;
import static io.navcore.router.utils.Consts.NAVCORE_SP_KEY_MAP;
import static io.navcore.router.utils.Consts.DOT;
import static io.navcore.router.utils.Consts.ROUTE_ROOT_PAKCAGE;
import static io.navcore.router.utils.Consts.SDK_NAME;
import static io.navcore.router.utils.Consts.SEPARATOR;
import static io.navcore.router.utils.Consts.SUFFIX_INTERCEPTORS;
import static io.navcore.router.utils.Consts.SUFFIX_PROVIDERS;
import static io.navcore.router.utils.Consts.SUFFIX_ROOT;
import static io.navcore.router.utils.Consts.TAG;

/**
 * LogisticsCenter contains all of the map.
 * <p>
 * 1. Creates instance when it is first used.
 * 2. Handler Multi-Module relationship map(*)
 * 3. Complex logic to solve duplicate group definition
 *
 * @author Alex <a href="mailto:zhilong.liu@aliyun.com">Contact me.</a>
 * @version 1.0
 * @since 16/8/23 15:02
 
 *
 * NavCore 可选路由运行时：该类型参与导航请求、路由元数据、页面参数、拦截器/Provider 或自动注入的运行时协作。运行时依赖 router-compiler 在编译期生成并由宿主注册的 Root/Group/Syringe 实现；宿主需按初始化约定完成注册后再发起导航。NavCore 是可选方案，不是 Android 宿主必须采用的导航框架。
 */
public class LogisticsCenter {
    private static Context mContext;
    static ThreadPoolExecutor executor;
    private static boolean registerByPlugin;

    static String describeFailure(Throwable failure) {
        if (failure == null) {
            return "unknown";
        }

        String type = failure.getClass().getName();
        return TextUtils.isEmpty(failure.getMessage())
                ? type
                : type + ": " + failure.getMessage();
    }

    // ===== Host-driven registration (vendored NavCore; see NOTICE + ROUTER.md) =====
    // Upstream relies on a gradle plugin to bytecode-inject register(...) calls
    // into loadRouterMap(). This generic core instead takes an explicit,
    // host-supplied list: the application (composition root) calls
    // registerModuleRoots(...) with the generated NavCore$$Root$$<module>
    // classes BEFORE NavCore.init(). loadRouterMap() then drains the pending
    // list and marks the map as registered, skipping dex scanning entirely.
    // The core itself knows no module names, paths, or business concepts.
    private static final java.util.List<Class<?>> PENDING_MODULE_ROOTS = new java.util.ArrayList<>();

    /**
     * Register generated module root classes before init. Each class must be a
     * processor-generated NavCore$$Root$$<module> (implements IRouteRoot; provider /
     * interceptor group classes are dispatched the same way). The framework's own
     * root (navcoreapi) should come first: NavCore.afterInit() resolves internal
     * services such as /navcore/service/interceptor during init.
     */
    public static synchronized void registerModuleRoots(Class<?>... rootClasses) {
        if (rootClasses != null) {
            for (Class<?> c : rootClasses) {
                if (c != null) PENDING_MODULE_ROOTS.add(c);
            }
        }
    }

    /**
     * Register one module root by (binary) class name. Kept for hosts that cannot
     * reference generated classes at compile time (e.g. in a different build).
     */
    public static synchronized void registerModuleRoot(String rootClassName) {
        if (!TextUtils.isEmpty(rootClassName)) {
            register(rootClassName);
            markRegisteredByPlugin();
        }
    }

    private static void loadRouterMap() {
        registerByPlugin = false;
        synchronized (PENDING_MODULE_ROOTS) {
            if (!PENDING_MODULE_ROOTS.isEmpty()) {
                java.util.List<Class<?>> pending = new java.util.ArrayList<>(PENDING_MODULE_ROOTS);
                PENDING_MODULE_ROOTS.clear();
                for (Class<?> root : pending) {
                    register(root);
                }
                markRegisteredByPlugin();
            }
        }
    }

    /**
     * register by class name
     * Sacrificing a bit of efficiency to solve
     * the problem that the main dex file size is too large
     */
    private static void register(String className) {
        if (!TextUtils.isEmpty(className)) {
            try {
                register(Class.forName(className));
            } catch (Exception e) {
                logger.error(TAG, "register class error: " + className, e);
            }
        }
    }

    private static void register(Class<?> clazz) {
        if (clazz == null) return;
        try {
            Object obj = clazz.getConstructor().newInstance();
            if (obj instanceof IRouteRoot) {
                registerRouteRoot((IRouteRoot) obj);
            } else if (obj instanceof IProviderGroup) {
                registerProvider((IProviderGroup) obj);
            } else if (obj instanceof IInterceptorGroup) {
                registerInterceptor((IInterceptorGroup) obj);
            } else {
                logger.info(TAG, "register failed, class: " + clazz.getName()
                        + " should implement one of IRouteRoot/IProviderGroup/IInterceptorGroup.");
            }
        } catch (Exception e) {
            logger.error(TAG, "register class error: " + clazz.getName(), e);
        }
    }

    /**
     * method for navcore-auto-register plugin to register Routers
     * @param routeRoot IRouteRoot implementation class in the package: io.navcore.router.core.routers
     */
    private static void registerRouteRoot(IRouteRoot routeRoot) {
        markRegisteredByPlugin();
        if (routeRoot != null) {
            routeRoot.loadInto(Warehouse.groupsIndex);
        }
    }

    /**
     * method for navcore-auto-register plugin to register Interceptors
     * @param interceptorGroup IInterceptorGroup implementation class in the package: io.navcore.router.core.routers
     */
    private static void registerInterceptor(IInterceptorGroup interceptorGroup) {
        markRegisteredByPlugin();
        if (interceptorGroup != null) {
            interceptorGroup.loadInto(Warehouse.interceptorsIndex);
        }
    }

    /**
     * method for navcore-auto-register plugin to register Providers
     * @param providerGroup IProviderGroup implementation class in the package: io.navcore.router.core.routers
     */
    private static void registerProvider(IProviderGroup providerGroup) {
        markRegisteredByPlugin();
        if (providerGroup != null) {
            providerGroup.loadInto(Warehouse.providersIndex);
        }
    }

    /**
     * mark already registered by navcore-auto-register plugin
     */
    private static void markRegisteredByPlugin() {
        if (!registerByPlugin) {
            registerByPlugin = true;
        }
    }

    /**
     * LogisticsCenter init, load all metas in memory. Demand initialization
     */
    public synchronized static void init(Context context, ThreadPoolExecutor tpe) throws HandlerException {
        mContext = context;
        executor = tpe;

        try {
            long startInit = System.currentTimeMillis();
            //load by plugin first
            loadRouterMap();
            if (registerByPlugin) {
                logger.info(TAG, "Load router map by navcore-auto-register plugin.");
            } else {
                Set<String> routerMap;

                // It will rebuild router map every times when debuggable.
                if (NavCore.debuggable() || PackageUtils.isNewVersion(context)) {
                    logger.info(TAG, "Run with debug mode or new install, rebuild router map.");
                    // These class was generated by navcore-compiler.
                    routerMap = ClassUtils.getFileNameByPackageName(mContext, ROUTE_ROOT_PAKCAGE);
                    if (!routerMap.isEmpty()) {
                        context.getSharedPreferences(NAVCORE_SP_CACHE_KEY, Context.MODE_PRIVATE).edit().putStringSet(NAVCORE_SP_KEY_MAP, routerMap).apply();
                    }

                    PackageUtils.updateVersion(context);    // Save new version name when router map update finishes.
                } else {
                    logger.info(TAG, "Load router map from cache.");
                    routerMap = new HashSet<>(context.getSharedPreferences(NAVCORE_SP_CACHE_KEY, Context.MODE_PRIVATE).getStringSet(NAVCORE_SP_KEY_MAP, new HashSet<String>()));
                }

                logger.info(TAG, "Find router map finished, map size = " + routerMap.size() + ", cost " + (System.currentTimeMillis() - startInit) + " ms.");
                startInit = System.currentTimeMillis();

                for (String className : routerMap) {
                    if (className.startsWith(ROUTE_ROOT_PAKCAGE + DOT + SDK_NAME + SEPARATOR + SUFFIX_ROOT)) {
                        // This one of root elements, load root.
                        ((IRouteRoot) (Class.forName(className).getConstructor().newInstance())).loadInto(Warehouse.groupsIndex);
                    } else if (className.startsWith(ROUTE_ROOT_PAKCAGE + DOT + SDK_NAME + SEPARATOR + SUFFIX_INTERCEPTORS)) {
                        // Load interceptorMeta
                        ((IInterceptorGroup) (Class.forName(className).getConstructor().newInstance())).loadInto(Warehouse.interceptorsIndex);
                    } else if (className.startsWith(ROUTE_ROOT_PAKCAGE + DOT + SDK_NAME + SEPARATOR + SUFFIX_PROVIDERS)) {
                        // Load providerIndex
                        ((IProviderGroup) (Class.forName(className).getConstructor().newInstance())).loadInto(Warehouse.providersIndex);
                    }
                }
            }

            logger.info(TAG, "Load root element finished, cost " + (System.currentTimeMillis() - startInit) + " ms.");

            if (Warehouse.groupsIndex.size() == 0) {
                logger.error(TAG, "No mapping files were found, check your configuration please!");
            }

            if (NavCore.debuggable()) {
                logger.debug(TAG, String.format(Locale.getDefault(), "LogisticsCenter has already been loaded, GroupIndex[%d], InterceptorIndex[%d], ProviderIndex[%d]", Warehouse.groupsIndex.size(), Warehouse.interceptorsIndex.size(), Warehouse.providersIndex.size()));
            }
        } catch (Exception e) {
            throw new HandlerException(
                    TAG + "NavCore init logistics center exception! [" + describeFailure(e) + "]",
                    e
            );
        }
    }

    /**
     * Build postcard by serviceName
     *
     * @param serviceName interfaceName
     * @return postcard
     */
    public static Postcard buildProvider(String serviceName) {
        RouteMeta meta = Warehouse.providersIndex.get(serviceName);

        if (null == meta) {
            return null;
        } else {
            return new Postcard(meta.getPath(), meta.getGroup());
        }
    }

    /**
     * Check whether a route is registered in the current process.
     *
     * <p>The route's group is loaded on demand so the result does not depend on whether another
     * navigation has already visited that group. This method only loads route metadata; it does
     * not instantiate the destination, initialize a provider, or execute interceptors.</p>
     *
     * @param postcard postcard containing the resolved path and group
     * @return {@code true} when the path is registered
     */
    public synchronized static boolean hasRoute(Postcard postcard) {
        if (null == postcard
                || TextUtils.isEmpty(postcard.getPath())
                || TextUtils.isEmpty(postcard.getGroup())) {
            return false;
        }

        if (Warehouse.routes.containsKey(postcard.getPath())) {
            return true;
        }

        if (!Warehouse.groupsIndex.containsKey(postcard.getGroup())) {
            return false;
        }

        try {
            addRouteGroupDynamic(postcard.getGroup(), null);
        } catch (Exception e) {
            throw new HandlerException(
                    TAG + "Fatal exception when loading group meta. [" + describeFailure(e) + "]",
                    e
            );
        }

        return Warehouse.routes.containsKey(postcard.getPath());
    }

    /**
     * Completion the postcard by route metas
     *
     * @param postcard Incomplete postcard, should complete by this method.
     */
    public synchronized static void completion(Postcard postcard) {
        if (null == postcard) {
            throw new NoRouteFoundException(TAG + "No postcard!");
        }

        RouteMeta routeMeta = Warehouse.routes.get(postcard.getPath());
        if (null == routeMeta) {
            // Maybe its does't exist, or didn't load.
            if (!Warehouse.groupsIndex.containsKey(postcard.getGroup())) {
                throw new NoRouteFoundException(TAG + "There is no route match the path [" + postcard.getPath() + "], in group [" + postcard.getGroup() + "]");
            } else {
                // Load route and cache it into memory, then delete from metas.
                try {
                    if (NavCore.debuggable()) {
                        logger.debug(TAG, String.format(Locale.getDefault(), "The group [%s] starts loading, trigger by [%s]", postcard.getGroup(), postcard.getPath()));
                    }

                    addRouteGroupDynamic(postcard.getGroup(), null);

                    if (NavCore.debuggable()) {
                        logger.debug(TAG, String.format(Locale.getDefault(), "The group [%s] has already been loaded, trigger by [%s]", postcard.getGroup(), postcard.getPath()));
                    }
                } catch (Exception e) {
                    throw new HandlerException(
                            TAG + "Fatal exception when loading group meta. [" + describeFailure(e) + "]",
                            e
                    );
                }

                completion(postcard);   // Reload
            }
        } else {
            postcard.setDestination(routeMeta.getDestination());
            postcard.setType(routeMeta.getType());
            postcard.setPriority(routeMeta.getPriority());
            postcard.setExtra(routeMeta.getExtra());

            Uri rawUri = postcard.getUri();
            if (null != rawUri) {   // Try to set params into bundle.
                Map<String, String> resultMap = TextUtils.splitQueryParameters(rawUri);
                Map<String, Integer> paramsType = routeMeta.getParamsType();

                if (MapUtils.isNotEmpty(paramsType)) {
                    // Set value by its type, just for params which annotation by @Param
                    for (Map.Entry<String, Integer> params : paramsType.entrySet()) {
                        setValue(postcard,
                                params.getValue(),
                                params.getKey(),
                                resultMap.get(params.getKey()));
                    }

                    // Save params name which need auto inject.
                    postcard.getExtras().putStringArray(NavCore.AUTO_INJECT, paramsType.keySet().toArray(new String[]{}));
                }

                // Save raw uri
                postcard.withString(NavCore.RAW_URI, rawUri.toString());
            }

            switch (routeMeta.getType()) {
                case PROVIDER:  // if the route is provider, should find its instance
                    // Its provider, so it must implement IProvider
                    Class<? extends IProvider> providerMeta = (Class<? extends IProvider>) routeMeta.getDestination();
                    IProvider instance = Warehouse.providers.get(providerMeta);
                    if (null == instance) { // There's no instance of this provider
                        IProvider provider;
                        try {
                            provider = providerMeta.getConstructor().newInstance();
                            provider.init(mContext);
                            Warehouse.providers.put(providerMeta, provider);
                            instance = provider;
                        } catch (Exception e) {
                            logger.error(TAG, "Init provider failed!", e);
                            throw new HandlerException(
                                    "Init provider failed! provider = [" + providerMeta.getName()
                                            + "], reason = [" + describeFailure(e) + "]",
                                    e
                            );
                        }
                    }
                    postcard.setProvider(instance);
                    postcard.greenChannel();    // Provider should skip all of interceptors
                    break;
                case FRAGMENT:
                    postcard.greenChannel();    // Fragment needn't interceptors
                default:
                    break;
            }
        }
    }

    /**
     * Set value by known type
     *
     * @param postcard postcard
     * @param typeDef  type
     * @param key      key
     * @param value    value
     */
    private static void setValue(Postcard postcard, Integer typeDef, String key, String value) {
        if (TextUtils.isEmpty(key) || TextUtils.isEmpty(value)) {
            return;
        }

        try {
            if (null != typeDef) {
                if (typeDef == TypeKind.BOOLEAN.ordinal()) {
                    postcard.withBoolean(key, Boolean.parseBoolean(value));
                } else if (typeDef == TypeKind.BYTE.ordinal()) {
                    postcard.withByte(key, Byte.parseByte(value));
                } else if (typeDef == TypeKind.SHORT.ordinal()) {
                    postcard.withShort(key, Short.parseShort(value));
                } else if (typeDef == TypeKind.INT.ordinal()) {
                    postcard.withInt(key, Integer.parseInt(value));
                } else if (typeDef == TypeKind.LONG.ordinal()) {
                    postcard.withLong(key, Long.parseLong(value));
                } else if (typeDef == TypeKind.FLOAT.ordinal()) {
                    postcard.withFloat(key, Float.parseFloat(value));
                } else if (typeDef == TypeKind.DOUBLE.ordinal()) {
                    postcard.withDouble(key, Double.parseDouble(value));
                } else if (typeDef == TypeKind.STRING.ordinal()) {
                    postcard.withString(key, value);
                } else if (typeDef == TypeKind.PARCELABLE.ordinal()) {
                    // TODO : How to description parcelable value with string?
                } else if (typeDef == TypeKind.OBJECT.ordinal()) {
                    postcard.withString(key, value);
                } else {    // Compatible compiler sdk 1.0.3, in that version, the string type = 18
                    postcard.withString(key, value);
                }
            } else {
                postcard.withString(key, value);
            }
        } catch (Throwable ex) {
            logger.warning(Consts.TAG, "LogisticsCenter setValue failed! " + ex.getMessage());
        }
    }

    /**
     * Suspend business, clear cache.
     */
    public static void suspend() {
        Warehouse.clear();
    }

    public synchronized static void addRouteGroupDynamic(String groupName, IRouteGroup group) throws NoSuchMethodException, IllegalAccessException, InvocationTargetException, InstantiationException {
        if (Warehouse.groupsIndex.containsKey(groupName)){
            // If this group is included, but it has not been loaded
            // load this group first, because dynamic route has high priority.
            Warehouse.groupsIndex.get(groupName).getConstructor().newInstance().loadInto(Warehouse.routes);
            Warehouse.groupsIndex.remove(groupName);
        }

        // cover old group.
        if (null != group) {
            group.loadInto(Warehouse.routes);
        }
    }
}
