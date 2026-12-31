# Framework Maven Dependency Policy

## Purpose

The Framework is consumed as published Maven artifacts, not only as Gradle project modules. Its POM files are part of the public integration contract: they determine which libraries a host must resolve and which dependencies appear on the host's compile or runtime classpaths.

The CI dependency audit checks the direct dependency declarations of all ten published Framework modules after Maven publication, then resolves the compile/runtime graphs of every Framework module and the three independent Maven consumer profiles.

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

## Resolved graph enforcement

The root Gradle task `verifyFrameworkResolvedDependencies` resolves compile and runtime configurations for all ten reusable modules. It rejects unresolved/dynamic dependency selectors and Finance product project/artifact leakage, then writes `build/reports/framework-resolved-dependencies.tsv`.

The independent Maven consumers also inspect the actual artifacts resolved from generated POM metadata:

- `sample/published-host`: Debug/Release compile and runtime plus annotationProcessor configurations; allowed Framework artifacts are explicit.
- `sample/minimal-host`: Debug/Release compile and runtime graphs; only config, network-core, store and the store's kernel dependency are allowed.
- `sample/config-only-host`: Debug/Release compile and runtime graphs; only core-config is allowed.

These reports are uploaded by CI. The consumer checks ensure that unused optional modules do not leak into the tested host's resolved graph.

## What this gate does not prove

- It does not prove that a dependency is behaviorally safe, performant, or license-compatible.
- It does not replace review of the resolved graph and upstream advisory/license information.
- It does not prove that every possible host's dependency constraints are conflict-free.
- It does not establish runtime behavior on every OEM device or Android API level.

Dependency vulnerability automation is provided separately by Dependabot, GitHub dependency submission and the PR dependency-review workflow. The repository owner must enable GitHub Dependency Graph and Dependabot alerts in repository settings.
