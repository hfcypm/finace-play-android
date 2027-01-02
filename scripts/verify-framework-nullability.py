#!/usr/bin/env python3
"""Verify package nullness policy and JSpecify metadata for Framework publications."""

from pathlib import Path
import io
import sys
import re
import xml.etree.ElementTree as ET
import zipfile

ROOT = Path(__file__).resolve().parents[1]
POLICY = {
    "config": {"com.finaceplay.android.core.config": "NullMarked"},
    "kernel": {
        "com.finaceplay.android.core.common": "NullUnmarked",
        "com.finaceplay.android.core.kernel.diagnostics": "NullMarked",
        "com.finaceplay.android.core.kernel.network": "NullMarked",
        "com.finaceplay.android.core.kernel.state": "NullMarked",
        "com.finaceplay.android.core.network": "NullUnmarked",
    },
    "store": {
        "com.finaceplay.android.core.data": "NullUnmarked",
        "com.finaceplay.android.core.store": "NullMarked",
    },
    "runtime": {"com.finaceplay.android.core.runtime": "NullMarked"},
    "uikit": {"com.finaceplay.android.core.uikit": "NullMarked"},
    "network-core": {"com.finaceplay.android.core.network.core": "NullMarked"},
    "network-okhttp": {"com.finaceplay.android.core.network.okhttp": "NullMarked"},
    "router-annotations": {
        "io.navcore.router.facade.annotation": "NullUnmarked",
        "io.navcore.router.facade.enums": "NullUnmarked",
        "io.navcore.router.facade.model": "NullUnmarked",
    },
    "router-compiler": {
        "io.navcore.router.compiler.entity": "NullUnmarked",
        "io.navcore.router.compiler.processor": "NullUnmarked",
        "io.navcore.router.compiler.utils": "NullUnmarked",
    },
    "router-api": {
        "io.navcore.router": "NullUnmarked",
        "io.navcore.router.base": "NullUnmarked",
        "io.navcore.router.core": "NullUnmarked",
        "io.navcore.router.exception": "NullUnmarked",
        "io.navcore.router.facade": "NullUnmarked",
        "io.navcore.router.facade.callback": "NullUnmarked",
        "io.navcore.router.facade.service": "NullUnmarked",
        "io.navcore.router.facade.template": "NullUnmarked",
        "io.navcore.router.launcher": "NullUnmarked",
        "io.navcore.router.thread": "NullUnmarked",
        "io.navcore.router.utils": "NullUnmarked",
    },
}
ARTIFACTS = {
    "config": "core-config", "kernel": "core-kernel", "store": "core-store",
    "runtime": "core-runtime", "uikit": "core-uikit",
    "network-core": "core-network-core", "network-okhttp": "core-network-okhttp",
    "router-annotations": "core-router-annotations",
    "router-compiler": "core-router-compiler", "router-api": "core-router-api",
}
CONTRACTS = {
    "core/kernel/src/main/java/com/finaceplay/android/core/kernel/state/DataState.java": [
        "public final @Nullable T data;", "public final @Nullable E failure;",
        "public final @Nullable Long updatedAt;", "success(@Nullable T data",
    ],
    "core/store/src/main/java/com/finaceplay/android/core/store/DataStore.java": [
        "@Nullable T fetch() throws Exception;", "boolean shouldCache(@Nullable T value);",
        "@Nullable T select(@Nullable T firstSubscriberFallback",
        "final @Nullable T fallback;", "@Nullable E failure;",
        "@Nullable Diagnostics<K> diagnostics,", "@Nullable T fallback,",
        "private void submit(K key, Entry<T, E> entry, @Nullable T fallback",
        "@Nullable Exception failure,",
    ],
    "core/network-core/src/main/java/com/finaceplay/android/core/network/core/NetworkRequest.java": [
        "private final byte @Nullable [] body;", "private byte @Nullable [] body;",
        "public byte @Nullable [] body()", "public Builder body(byte @Nullable [] value)",
        "public Builder headers(@Nullable Map<String, String> values)",
    ],
    "core/network-core/src/main/java/com/finaceplay/android/core/network/core/NetworkResponse.java": [
        "@Nullable Map<String, String> headers, @Nullable byte[] body",
    ],
    "core/network-core/src/main/java/com/finaceplay/android/core/network/core/RetryPolicy.java": [
        "@Nullable NetworkResponse response, @Nullable Throwable failure",
        "long delayMillis(int completedAttempts, @Nullable NetworkResponse response",
    ],
    "core/runtime/src/main/java/com/finaceplay/android/core/runtime/PollingController.java": [
        "long resolveInterval(@Nullable String key", "final @Nullable String key;",
        "Task(Runnable action, long intervalMs, @Nullable String key",
        "public TaskHandle schedule(@Nullable Runnable action",
        "public void startClock(@Nullable TextView textView)",
    ],
    "core/uikit/src/main/java/com/finaceplay/android/core/uikit/UiRow.java": [
        "public final @Nullable Object payload;", "@Nullable Object payload)",
        "public UiRow(@Nullable String title", "public UiRow(@Nullable String id",
        "private static String safe(@Nullable String value)",
    ],
    "core/uikit/src/main/java/com/finaceplay/android/core/uikit/UiRowAdapter.java": [
        "private @Nullable OnRowClick listener;",
        "setOnRowClickListener(@Nullable OnRowClick listener)",
        "submitRows(@Nullable List<UiRow> rows)",
    ],
    "core/uikit/src/main/java/com/finaceplay/android/core/uikit/LineChartView.java": [
        "Series(@Nullable String label, int color, @Nullable List<Point> points)",
        "setEmptyText(@Nullable String text)", "setSeries(@Nullable List<Series> input)",
    ],
    "core/uikit/src/main/java/com/finaceplay/android/core/uikit/SparklineView.java": [
        "setValues(@Nullable List<Double> source)",
    ],
    "core/uikit/src/main/java/com/finaceplay/android/core/uikit/DonutChartView.java": [
        "Segment(@Nullable String label, double value, int color)",
        "setCenterText(@Nullable String value)", "setSegments(@Nullable List<Segment> values)",
    ],
    "core/uikit/src/main/java/com/finaceplay/android/core/uikit/CandleChartView.java": [
        "private @Nullable OnCandleSelected listener;",
        "setOnCandleSelectedListener(@Nullable OnCandleSelected value)",
        "setCandles(@Nullable List<Candle> input)",
    ],
    "core/router-api/src/main/java/io/navcore/router/PageParams.java": [
        "write(@Nullable Postcard postcard, @Nullable PageParam param)",
        "read(@Nullable Intent intent, @Nullable Class<T> type)",
    ],
    "core/router-api/src/main/java/io/navcore/router/launcher/NavCore.java": [
        "public @Nullable Object navigation(",
    ],
}

def fail(message):
    print("ERROR: " + message, file=sys.stderr)
    sys.exit(1)

def main():
    if len(sys.argv) > 2:
        fail("Usage: verify-framework-nullability.py [framework-version]")
    version = sys.argv[1] if len(sys.argv) == 2 else "0.1.0-SNAPSHOT"

    for module, expected in POLICY.items():
        source_root = ROOT / "core" / module / "src" / "main" / "java"
        if not source_root.is_dir():
            fail("Missing source root: " + str(source_root))
        found = set()
        for java_file in source_root.rglob("*.java"):
            if java_file.name == "package-info.java":
                continue
            package_line = next((line.strip() for line in java_file.read_text(encoding="utf-8").splitlines()
                                 if line.strip().startswith("package ") and line.strip().endswith(";")), None)
            if package_line is None:
                fail("Missing package declaration: " + str(java_file.relative_to(ROOT)))
            found.add(package_line[len("package "):-1].strip())
        if found != set(expected):
            fail(module + " package inventory mismatch; missing=" +
                 repr(sorted(set(expected) - found)) + ", unexpected=" +
                 repr(sorted(found - set(expected))))
        for package, annotation in expected.items():
            package_file = source_root.joinpath(*package.split("."), "package-info.java")
            if not package_file.is_file():
                fail("Missing package-info: " + str(package_file.relative_to(ROOT)))
            if "org.jspecify.annotations." + annotation not in package_file.read_text(encoding="utf-8"):
                fail(package + " must declare @" + annotation)

    datastore_source = (ROOT / "core/store/src/main/java/com/finaceplay/android/core/store/DataStore.java").read_text(encoding="utf-8")
    if datastore_source.count("@Nullable Diagnostics<K> diagnostics,") != 2:
        fail("All DataStore overloads with optional diagnostics must mark the argument nullable")

    retry_source = (ROOT / "core/network-core/src/main/java/com/finaceplay/android/core/network/core/RetryPolicy.java").read_text(encoding="utf-8")
    if retry_source.count("@Nullable NetworkResponse response, @Nullable Throwable failure") != 2:
        fail("Both RetryPolicy methods must expose nullable response/failure positions")

    for relative, declarations in CONTRACTS.items():
        source = (ROOT / relative).read_text(encoding="utf-8")
        for declaration in declarations:
            if declaration not in source:
                fail("Missing nullable declaration " + repr(declaration) + " in " + relative)

    repository = ROOT / "build" / "framework-repository"
    if not repository.is_dir():
        fail("Generated Maven repository missing; publish Framework artifacts first.")
    catalog = (ROOT / "gradle/libs.versions.toml").read_text(encoding="utf-8")
    match = re.search(r'(?m)^jspecify\\s*=\\s*"([^"]+)"\\s*
        poms = [p for p in repository.rglob(artifact + "-*.pom")
                if p.parent.name == version]
        if not poms:
            fail("Missing POM for " + artifact)
        pom = poms[0]
        root = ET.parse(pom).getroot()
        dependencies = root.findall("./m:dependencies/m:dependency", ns)
        if not any(
            dep.findtext("m:groupId", default="", namespaces=ns) == "org.jspecify"
            and dep.findtext("m:artifactId", default="", namespaces=ns) == "jspecify"
            and dep.findtext("m:version", default="", namespaces=ns) == jspecify_version
            for dep in dependencies
        ):
            fail(artifact + " POM does not expose org.jspecify:jspecify:" + jspecify_version)

        binaries = [p for p in pom.parent.glob(artifact + "-*.jar")
                    if not p.name.endswith("-sources.jar")]
        binaries += list(pom.parent.glob(artifact + "-*.aar"))
        if not binaries:
            fail("Missing binary artifact for " + artifact)
        binary = binaries[0]
        for package in POLICY[module]:
            class_path = package.replace(".", "/") + "/package-info.class"
            if binary.suffix == ".aar":
                with zipfile.ZipFile(binary) as aar:
                    classes = aar.read("classes.jar")
                with zipfile.ZipFile(io.BytesIO(classes)) as jar:
                    present = class_path in jar.namelist()
            else:
                with zipfile.ZipFile(binary) as jar:
                    present = class_path in jar.namelist()
            if not present:
                fail(artifact + " binary missing " + class_path)

    total = sum(len(packages) for packages in POLICY.values())
    print("Verified " + str(total) + " package policies for " + version + " across ten publications, nullable declarations, JSpecify POM metadata and packaged package-info classes.")

if __name__ == "__main__":
    main()
, catalog)
    if match is None:
        fail("Version catalog is missing the jspecify version")
    jspecify_version = match.group(1)

    ns = {"m": "http://maven.apache.org/POM/4.0.0"}
    for module, artifact in ARTIFACTS.items():
        poms = [p for p in repository.rglob(artifact + "-*.pom")
                if p.parent.name == version]
        if not poms:
            fail("Missing POM for " + artifact)
        pom = poms[0]
        root = ET.parse(pom).getroot()
        dependencies = root.findall("./m:dependencies/m:dependency", ns)
        if not any(
            dep.findtext("m:groupId", default="", namespaces=ns) == "org.jspecify"
            and dep.findtext("m:artifactId", default="", namespaces=ns) == "jspecify"
            and dep.findtext("m:version", default="", namespaces=ns) == "1.0.0"
            for dep in dependencies
        ):
            fail(artifact + " POM does not expose org.jspecify:jspecify:1.0.0")

        binaries = [p for p in pom.parent.glob(artifact + "-*.jar")
                    if not p.name.endswith("-sources.jar")]
        binaries += list(pom.parent.glob(artifact + "-*.aar"))
        if not binaries:
            fail("Missing binary artifact for " + artifact)
        binary = binaries[0]
        for package in POLICY[module]:
            class_path = package.replace(".", "/") + "/package-info.class"
            if binary.suffix == ".aar":
                with zipfile.ZipFile(binary) as aar:
                    classes = aar.read("classes.jar")
                with zipfile.ZipFile(io.BytesIO(classes)) as jar:
                    present = class_path in jar.namelist()
            else:
                with zipfile.ZipFile(binary) as jar:
                    present = class_path in jar.namelist()
            if not present:
                fail(artifact + " binary missing " + class_path)

    total = sum(len(packages) for packages in POLICY.values())
    print("Verified " + str(total) + " package policies for " + version + " across ten publications, nullable declarations, JSpecify POM metadata and packaged package-info classes.")

if __name__ == "__main__":
    main()
