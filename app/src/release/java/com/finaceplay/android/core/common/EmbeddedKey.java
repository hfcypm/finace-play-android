package com.finaceplay.android.core.common;

/**
 * Release 空桩：内嵌密钥的密文与解密口令只允许出现在 debug 构建的源码集中
 * （见 app/src/debug 同名类），release 包中既不含密文也不含口令。
 * 正式分发时用户通过设置页填入自己的 Key（仅存内存会话）。
 */
public final class EmbeddedKey {
    private EmbeddedKey() {
    }

    public static String embeddedApiKey() {
        return "";
    }

    static String decrypt(String blob) {
        return "";
    }
}
