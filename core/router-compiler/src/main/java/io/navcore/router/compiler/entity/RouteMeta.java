/* Modified downstream: package relocation / NavCore adaptation. See core/router-api/NOTICE for upstream attribution and change record. */
package io.navcore.router.compiler.entity;

import io.navcore.router.facade.annotation.Route;
import io.navcore.router.facade.enums.RouteType;

import java.util.Map;

import javax.lang.model.element.Element;

/**
 * Compile-time route metadata.
 *
 * <p>The annotation-processing {@link Element} must remain in the compiler
 * artifact and must not leak into the runtime route model consumed by Android
 * applications.</p>
 
 *
 * NavCore 编译期处理模块：该类型参与路由/自动注入注解的扫描、元数据收集、校验或源码生成。处理器生成的 Root/Group/Syringe 必须遵循 core:router-api 的运行时接口与注册约定；本模块只在编译期运行，不属于应用运行时网络或业务逻辑。
 */
public class RouteMeta extends io.navcore.router.facade.model.RouteMeta {
    private Element rawType;

    public RouteMeta() {
    }

    public RouteMeta(Route route, Element rawType, RouteType type, Map<String, Integer> paramsType) {
        this(type, rawType, null, route.name(), route.path(), route.group(), paramsType, route.priority(), route.extras());
    }

    public RouteMeta(RouteType type, Element rawType, Class<?> destination, String name, String path, String group,
                     Map<String, Integer> paramsType, int priority, int extra) {
        super(type, destination, name, path, group, paramsType, priority, extra);
        this.rawType = rawType;
    }

    public Element getRawType() {
        return rawType;
    }

    public RouteMeta setRawType(Element rawType) {
        this.rawType = rawType;
        return this;
    }

    @Override
    public String toString() {
        return super.toString() + " rawType=" + rawType;
    }
}
