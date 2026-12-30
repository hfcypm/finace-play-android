/* Modified downstream: package relocation / NavCore adaptation. See core/router-api/NOTICE for upstream attribution and change record. */
package io.navcore.router.compiler.utils;

import java.util.Map;

/**
 * MapUtils：编译器辅助工具：提供注解处理阶段对 Map 的空值/空映射判断，避免各 Processor 重复编写相同的防御式判断。
 *
 * <p>本类型属于可选 NavCore 编译器的内部辅助实现，不是宿主应用运行时 API。</p>
 */
public final class MapUtils {
    private MapUtils() {
    }

    /** 判断映射是否存在且至少包含一个键值对。 */
    public static boolean isNotEmpty(Map<?, ?> map) {
        return map != null && !map.isEmpty();
    }
}
