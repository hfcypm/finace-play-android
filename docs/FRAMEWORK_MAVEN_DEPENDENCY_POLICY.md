# Framework Maven Dependency Policy

## Purpose

The Framework is consumed as published Maven artifacts, not only as Gradle project modules. Its POM files are part of the public integration contract: they determine which libraries a host must resolve and which dependencies appear on the host's compile or runtime classpaths.

The CI dependency audit checks the direct dependency declarations of all ten published Framework modules after Maven publication.

## Expected direct dependency surface

| Published artifact | Dependency | Maven scope | Reason |
|---|---|---|---|
| `core-config` | None | — | Platform-neutral configuration contracts |
| `core-kernel` | `androidx.annotation:annotation` | compile | Published by the shared JVM convention plugin as an API dependency |
| `core-store` | `core-kernel` | compile | Public store contracts reuse kernel types |
| `core-store` | `androidx.annotation:annotation` | compile | Published by the shared JVM convention plugin as an API dependency |
| `core-runtime` | `androidx.lifecycle:lifecycle-runtime` | compile | Lifecycle types are part of the runtime integration contract |
| `core-runtime` | `androidx.annotation:annotation` | compile | Published by the Android convention plugin as an API dependency |
| `core-uikit` | `androidx.recyclerview:recyclerview` | compile | Public adapter API is based on RecyclerView |
| `core-uikit` | `androidx.annotation:annotation` | compile | Published by the Android convention plugin as an API dependency |
| `core-network-core` | None | — | Transport-neutral contracts |
| `core-network-okhttp` | `core-network-core` | compile | Adapter implements the public transport contract |
| `core-network-okhttp` | `com.squareup.okhttp3:okhttp` | runtime | Adapter implementation dependency |
| `core-router-annotations` | `androidx.annotation:annotation` | compile | Published by the shared JVM convention plugin as an API dependency |
| `core-router-compiler` | `core-router-annotations` | runtime | Processor reads route annotations |
| `core-router-compiler` | `com.squareup:javapoet` | runtime | Generated-source implementation dependency |
| `core-router-compiler` | `com.google.code.gson:gson` | runtime | Processor implementation dependency |
| `core-router-compiler` | `androidx.annotation:annotation` | compile | Published by the shared JVM convention plugin as an API dependency |
| `core-router-api` | `core-router-annotations` | compile | Public runtime registration API uses route annotations |
| `core-router-api` | `androidx.core:core` | compile | Public runtime integration uses AndroidX Core |
| `core-router-api` | `androidx.fragment:fragment` | runtime | Runtime implementation dependency |
| `core-router-api` | `androidx.annotation:annotation` | compile | Published by the Android convention plugin as an API dependency |

The annotation processor is configured as an `annotationProcessor` dependency of `core-router-api`; it must not become an ordinary runtime dependency of that Android library's POM. A host that uses NavCore configures the published processor explicitly in its own annotation-processing configuration.

## CI enforcement

`scripts/verify-framework-maven-dependencies.py` parses the generated POMs and verifies:

- Every artifact has the expected group, artifact and snapshot version.
- The direct dependency coordinates and Maven scopes exactly match the table above.
- Dependency versions are present and do not use dynamic versions or version ranges.
- Known Finance product artifacts do not leak into reusable Framework POMs.
- No duplicate direct dependency coordinates are published.

This is intentionally a strict allowlist. If a module genuinely needs another direct dependency, update the module's Gradle declaration, this policy table and the script in the same pull request. Explain why the dependency belongs in the public artifact contract.

## What this gate does not prove

- It does not enumerate every dependency selected transitively by Gradle/Maven.
- It does not prove that a dependency is behaviorally safe or small.
- It does not replace a clean external consumer build.
- It does not check vulnerability status or license compatibility.
- It does not prove that optional modules remain absent when a host does not declare them.

The independent Maven consumer build remains a separate CI gate. A future dependency report should capture the resolved runtime and compile graphs for representative hosts and compare them with an approved baseline.
