/* Modified downstream: package relocation / NavCore adaptation. See core/router-api/NOTICE for upstream attribution and change record. */
package io.navcore.router.core;

import io.navcore.router.base.UniqueKeyTreeMap;
import io.navcore.router.facade.model.RouteMeta;
import io.navcore.router.facade.template.IInterceptor;
import io.navcore.router.facade.template.IProvider;
import io.navcore.router.facade.template.IRouteGroup;

import java.util.HashMap;
import java.util.Map;

/**
 * Storage of route meta and other data.
 *
 * @author zhilong <a href="mailto:zhilong.lzl@alibaba-inc.com">Contact me.</a>
 * @version 1.0
 * @since 2017/2/23 下午1:39
 */
class Warehouse {
    // Cache route and metas
    static Map<String, Class<? extends IRouteGroup>> groupsIndex = new HashMap<>();
    static Map<String, RouteMeta> routes = new HashMap<>();

    // Cache provider
    static Map<Class, IProvider> providers = new HashMap<>();
    static Map<String, RouteMeta> providersIndex = new HashMap<>();

    // Cache interceptor
    static Map<Integer, Class<? extends IInterceptor>> interceptorsIndex = new UniqueKeyTreeMap<>("More than one interceptors use same priority [%s]");

    static void clear() {
        routes.clear();
        groupsIndex.clear();
        providers.clear();
        providersIndex.clear();
        interceptorsIndex.clear();
    }
}
