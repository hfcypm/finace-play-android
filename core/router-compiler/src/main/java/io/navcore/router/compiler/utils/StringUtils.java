/* Modified downstream: package relocation / NavCore adaptation. See core/router-api/NOTICE for upstream attribution and change record. */
package io.navcore.router.compiler.utils;

/**
 * StringUtils：编译器辅助工具：提供注解处理阶段对 CharSequence 的空值/空字符串判断；该工具仅服务于编译期源码生成流程。
 *
 * <p>本类型属于可选 NavCore 编译器的内部辅助实现，不是宿主应用运行时 API。</p>
 */
public final class StringUtils {
    private StringUtils() {
    }

    /** 判断字符序列是否为 null 或长度为零；不额外执行 trim。 */
    public static boolean isEmpty(CharSequence value) {
        return value == null || value.length() == 0;
    }

    /** 判断字符序列是否存在且长度大于零。 */
    public static boolean isNotEmpty(CharSequence value) {
        return !isEmpty(value);
    }
}
