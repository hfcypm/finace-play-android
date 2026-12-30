/* Modified downstream: package relocation / NavCore adaptation. See core/router-api/NOTICE for upstream attribution and change record. */
package io.navcore.router.compiler.utils;

import java.util.Collection;

/**
 * CollectionUtils：编译器辅助工具：提供注解处理阶段对 Collection 的空值/空集合判断，供 Processor 代码保持一致的边界检查；不参与生成代码的运行时执行。
 *
 * <p>本类型属于可选 NavCore 编译器的内部辅助实现，不是宿主应用运行时 API。</p>
 */
public final class CollectionUtils {
    private CollectionUtils() {
    }

    /** 判断集合是否为 null 或不包含元素。 */
    public static boolean isEmpty(Collection<?> collection) {
        return collection == null || collection.isEmpty();
    }

    /** 判断集合是否存在且至少包含一个元素。 */
    public static boolean isNotEmpty(Collection<?> collection) {
        return !isEmpty(collection);
    }
}
