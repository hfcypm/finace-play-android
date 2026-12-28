package com.finaceplay.android.core.common;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class EmbeddedKeyTest {

    /** 内嵌密文应在 JVM 上成功解密：验签通过且明文形如 sk- 开头的 Key（不校验明文真值，回环已在构建侧验证）。 */
    @Test
    public void embeddedBlobDecryptsToApiKeyShape() {
        String key = EmbeddedKey.embeddedApiKey();
        assertTrue(key.startsWith("sk-"));
        assertTrue(key.length() >= 20);
        assertFalse(key.contains(" "));
        assertFalse(key.contains("\n"));
    }

    /** 被篡改的密文必须解密失败返回空串（HMAC 拦下），不能输出乱码当 Key 用。 */
    @Test
    public void tamperedBlobDecryptsToEmpty() {
        assertTrue(EmbeddedKey.decrypt("not-base64!!!").isEmpty());
        assertTrue(EmbeddedKey.decrypt("AAAA").isEmpty());
    }
}
