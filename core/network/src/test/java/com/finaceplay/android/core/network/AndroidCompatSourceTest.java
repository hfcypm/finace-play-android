package com.finaceplay.android.core.network;

import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Android 兼容源码门禁：core:common/model/network/data 是纯 JVM 模块，编译于桌面 JDK，
 * 但字节码最终跑在 Android 运行时。凡是「JDK 有、Android libcore 没有且 desugar 不重写」
 * 的 API（如 Java 10+ 的 {@code URLEncoder.encode(String, Charset)}），JVM 单测全绿也会在
 * 实机抛 NoSuchMethodError。本测试以源码扫描方式拦截再犯（扫描列表只放此类已知雷区）。
 */
public class AndroidCompatSourceTest {

    /** 每行禁止出现的一组子串（任一行同时命中两串即判违规）。 */
    private static final String[][] FORBIDDEN_PAIRS = {
        {"URLEncoder.encode(", "StandardCharsets"},
        {"URLDecoder.decode(", "StandardCharsets"},
    };
    private static final String[] FORBIDDEN_TOKENS = {
        ".readAllBytes(",
        "Files.readString(",
        "Files.writeString(",
        ".isBlank()",
        ".strip()",
        "requireNonNullElse",
        "toUnmodifiableList",
        "toUnmodifiableMap",
        "toUnmodifiableSet",
    };

    @Test
    public void jvmModulesAvoidApisMissingFromAndroidRuntime() throws IOException {
        List<Path> roots = new ArrayList<>();
        roots.add(Paths.get("src/main/java/com/finaceplay/android/core/network"));
        roots.add(Paths.get("../common/src/main/java/com/finaceplay/android/core/common"));
        roots.add(Paths.get("../model/src/main/java/com/finaceplay/android/core/model"));
        roots.add(Paths.get("../data/src/main/java/com/finaceplay/android/core/data"));

        // 自身模块必须扫得到（工作目录不是模块目录时测试无效，宁可失败也不能假绿）。
        assertTrue("QueryCodec.java not found from " + Paths.get("").toAbsolutePath(),
            Files.exists(roots.get(0).resolve("QueryCodec.java")));

        List<String> violations = new ArrayList<>();
        for (Path root : roots) {
            if (!Files.isDirectory(root)) continue;
            try (Stream<Path> walk = Files.walk(root)) {
                for (Path file : walk.filter(f -> f.toString().endsWith(".java")).collect(Collectors.toList())) {
                    List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
                    for (int i = 0; i < lines.size(); i++) {
                        String line = lines.get(i);
                        String where = file + ":" + (i + 1);
                        for (String[] pair : FORBIDDEN_PAIRS) {
                            if (line.contains(pair[0]) && line.contains(pair[1])) {
                                violations.add(where + " -> " + line.trim());
                            }
                        }
                        for (String token : FORBIDDEN_TOKENS) {
                            if (line.contains(token)) {
                                violations.add(where + " token " + token + " -> " + line.trim());
                            }
                        }
                    }
                }
            }
        }
        if (!violations.isEmpty()) {
            fail("Found APIs that exist on desktop JDK but not on Android runtime:\n"
                + String.join("\n", violations));
        }
    }
}
