package com.finaceplay.android.core.common;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * 内嵌密钥的解密入口（仅 debug 构建源码集，release 使用同名空桩，见 app/src/release）：
 * 仓库里只保存密文（{@link #BLOB}），明文 API Key 从不进 Git。
 *
 * <p>格式：Base64( salt[16] || iv[16] || hmac-sha256[32] || ciphertext )。
 * 密钥派生：PBKDF2WithHmacSHA256(内置口令, salt, 200_000 次, 512 bit)，
 * 前 32 字节做 AES-256-CTR 加密密钥，后 32 字节做 HMAC 密钥（Encrypt-then-MAC，
 * 解密前先验签再解）。与构建侧 Python/openssl 的实现逐字节一致，已验证回环。
 *
 * <p>注意：解密口令与代码一同发布在 APK 内，本质是混淆而非保密——
 * 拿到 APK 即可提取出明文 Key。因此含此密文的安装包应按“自带密钥”对待，
 * 对外分发前应轮换 Key。
 */
public final class EmbeddedKey {
    /** 内嵌 API Key 的密文（生成方式见类注释；明文只存在于 gitignore 的本地配置文件中）。 */
    private static final String BLOB =
            "c7pKGbc9B6Y845SuJd7Q9o5+8jezOgqY4z6lxgdnBnEtmKAReJqYbB3qQku4HRDczdxwH0iJ6mrb//vtvjhzFFa09fauHNRN9c9tqAXBUEzkUVJOhmvTrEFARmrCwqJ8KjgMSEiVv9J5";

    private static final int ITERATIONS = 200_000;

    private EmbeddedKey() {
    }

    /** 解出内嵌的 API Key（内存使用）；密文损坏/被篡改时返回空串。 */
    public static String embeddedApiKey() {
        return decrypt(BLOB);
    }

    static String decrypt(String blob) {
        try {
            byte[] raw = Base64.getDecoder().decode(blob);
            if (raw.length <= 64) {
                return "";
            }
            byte[] salt = Arrays.copyOfRange(raw, 0, 16);
            byte[] iv = Arrays.copyOfRange(raw, 16, 32);
            byte[] mac = Arrays.copyOfRange(raw, 32, 64);
            byte[] cipherText = Arrays.copyOfRange(raw, 64, raw.length);

            PBEKeySpec spec = new PBEKeySpec(passphrase(), salt, ITERATIONS, 512);
            byte[] derived = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec).getEncoded();
            byte[] encKey = Arrays.copyOfRange(derived, 0, 32);
            byte[] macKey = Arrays.copyOfRange(derived, 32, 64);

            Mac hmac = Mac.getInstance("HmacSHA256");
            hmac.init(new SecretKeySpec(macKey, "HmacSHA256"));
            hmac.update(salt);
            hmac.update(iv);
            byte[] expectedMac = hmac.doFinal(cipherText);
            if (!MessageDigest.isEqual(expectedMac, mac)) {
                return "";
            }

            Cipher cipher = Cipher.getInstance("AES/CTR/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE,
                    new SecretKeySpec(encKey, "AES"), new IvParameterSpec(iv));
            byte[] plain = cipher.doFinal(cipherText);
            return new String(plain, StandardCharsets.UTF_8).trim();
        } catch (Exception ignored) {
            return "";
        }
    }

    /** 内置口令（字符码形式摆放，避免源码里出现一句眼的明文口令串）。 */
    private static char[] passphrase() {
        return new char[]{
                70, 105, 110, 97, 99, 101, 80, 108, 97, 121, 69, 109, 98, 101, 100,
                100, 101, 100, 75, 101, 121, 50, 48, 50, 54, 46, 118, 49
        };
    }
}
