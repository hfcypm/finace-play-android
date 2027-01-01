#!/usr/bin/env python3
"""Audit the published Framework Maven POMs for intentional dependency surfaces.

This validates the direct dependency contract of every reusable publication.
It does not replace Gradle's full transitive dependency resolution or an
independent consumer build; those remain separate CI gates.
"""
from __future__ import annotations

import sys
import xml.etree.ElementTree as ET
from pathlib import Path

GROUP = "io.github.hfcypm.finaceplay"
VERSION = "0.1.0-SNAPSHOT"
ARTIFACTS = {
    "core-config": {},
    "core-kernel": {
        ("androidx.annotation", "annotation"): "compile",
    },
    "core-store": {
        ("io.github.hfcypm.finaceplay", "core-kernel"): "compile",
        ("androidx.annotation", "annotation"): "compile",
    },
    "core-runtime": {
        ("androidx.lifecycle", "lifecycle-runtime"): "compile",
        ("androidx.annotation", "annotation"): "compile",
    },
    "core-uikit": {
        ("androidx.recyclerview", "recyclerview"): "compile",
        ("androidx.annotation", "annotation"): "compile",
    },
    "core-network-core": {},
    "core-network-okhttp": {
        ("io.github.hfcypm.finaceplay", "core-network-core"): "compile",
        ("com.squareup.okhttp3", "okhttp"): "runtime",
    },
    "core-router-annotations": {
        ("androidx.annotation", "annotation"): "compile",
    },
    "core-router-compiler": {
        ("io.github.hfcypm.finaceplay", "core-router-annotations"): "runtime",
        ("com.squareup", "javapoet"): "runtime",
        ("com.google.code.gson", "gson"): "runtime",
        ("androidx.annotation", "annotation"): "compile",
    },
    "core-router-api": {
        ("io.github.hfcypm.finaceplay", "core-router-annotations"): "compile",
        ("androidx.core", "core"): "compile",
        ("androidx.fragment", "fragment"): "runtime",
        ("androidx.annotation", "annotation"): "compile",
    },
}

# JSpecify annotations are part of every published module's public API metadata.
for expected_dependencies in ARTIFACTS.values():
    expected_dependencies[("org.jspecify", "jspecify")] = "compile"

PRODUCT_ARTIFACTS = {
    "core-common", "core-model", "core-network", "core-data",
    "core-datastore", "core-designsystem", "core-ui",
}


def fail(message: str) -> None:
    print(f"::error title=Maven dependency audit::{message}")
    raise SystemExit(1)


def read_pom(repository: Path, artifact: str, version: str) -> ET.Element:
    matches = sorted(repository.glob(f"**/{artifact}/{version}/{artifact}-*.pom"))
    if len(matches) != 1:
        fail(f"{artifact}: expected exactly one POM, found {len(matches)}")
    try:
        return ET.parse(matches[0]).getroot()
    except ET.ParseError as error:
        fail(f"{artifact}: invalid XML in {matches[0]}: {error}")


def child_text(parent: ET.Element, name: str, ns: dict[str, str]) -> str:
    node = parent.find(f"m:{name}", ns)
    return (node.text or "").strip() if node is not None else ""


def audit(repository: Path, version: str = VERSION) -> None:
    if not repository.is_dir():
        fail(f"Maven repository does not exist: {repository}")

    ns = {"m": "http://maven.apache.org/POM/4.0.0"}
    failures: list[str] = []

    for artifact, expected in ARTIFACTS.items():
        root = read_pom(repository, artifact, version)
        actual_group = child_text(root, "groupId", ns)
        actual_artifact = child_text(root, "artifactId", ns)
        actual_version = child_text(root, "version", ns)
        if (actual_group, actual_artifact, actual_version) != (GROUP, artifact, version):
            failures.append(
                f"{artifact}: coordinates are {actual_group}:{actual_artifact}:{actual_version}, "
                f"expected {GROUP}:{artifact}:{version}"
            )

        dependencies_node = root.find("m:dependencies", ns)
        actual: dict[tuple[str, str], str] = {}
        if dependencies_node is not None:
            for dependency in dependencies_node.findall("m:dependency", ns):
                group = child_text(dependency, "groupId", ns)
                name = child_text(dependency, "artifactId", ns)
                dependency_version = child_text(dependency, "version", ns)
                scope = child_text(dependency, "scope", ns) or "compile"
                coordinate = (group, name)
                if coordinate in actual:
                    failures.append(f"{artifact}: duplicate dependency {group}:{name}")
                actual[coordinate] = scope
                if not dependency_version:
                    failures.append(f"{artifact}: dependency {group}:{name} has no pinned version")
                elif any(token in dependency_version for token in ("+", "latest", "release", "[", "]", "(", ")")):
                    failures.append(f"{artifact}: dependency {group}:{name} uses non-reproducible version {dependency_version}")
                if name in PRODUCT_ARTIFACTS:
                    failures.append(f"{artifact}: leaks Finance product artifact {group}:{name}")

        if actual != expected:
            expected_text = {f"{g}:{a}": scope for (g, a), scope in expected.items()}
            actual_text = {f"{g}:{a}": scope for (g, a), scope in actual.items()}
            failures.append(
                f"{artifact}: published dependency contract differs; "
                f"expected {expected_text}, actual {actual_text}"
            )
        else:
            print(f"Verified Maven dependency contract: {artifact} ({len(actual)} direct dependencies)")

    if failures:
        for failure in failures:
            print(f"::error title=Maven dependency audit::{failure}")
        raise SystemExit(1)

    print("All ten Framework Maven POM dependency contracts are intentional and verified.")


if __name__ == "__main__":
    if len(sys.argv) not in (2, 3):
        raise SystemExit("Usage: verify-framework-maven-dependencies.py <maven-repository> [version]")
    audit(Path(sys.argv[1]), sys.argv[2] if len(sys.argv) == 3 else VERSION)
