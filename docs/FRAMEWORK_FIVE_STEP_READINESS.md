# Framework five-step readiness delivery

This document tracks the five-step readiness work as a single reviewable change. It distinguishes repository automation from actions that require repository-owner or physical-device access.

## Step 1 — Public API nullability audit

- Added JSpecify 1.0.0 as an API dependency of all ten published modules.
- Added explicit package nullness policy to every Java package in the ten publications.
- Applied `@NullMarked` to new host-neutral Framework API packages.
- Kept Finance compatibility and NavCore-derived package families `@NullUnmarked` until their legacy nullable behavior can be audited safely.
- Added explicit `@Nullable` annotations to documented optional values and nullable return/input positions in the neutral APIs and PageParams/navigation boundaries.
- Added a source/POM policy verifier and a strict Kotlin Maven consumer compile.

This is an explicit staged policy, not a claim that every vendored NavCore method is already fully null-marked.

## Step 2 — Performance baseline

- Added a separate JMH project that consumes published Maven artifacts.
- Benchmarks configuration creation, DataState creation, NetworkRequest construction and DataStore cache hits.
- CI runs the benchmark and retains the JSON result per commit.
- No hard timing threshold is used until repeatable same-runner history exists.
- Android startup, memory and UI rendering profiling remain device-specific follow-up evidence.

## Step 3 — Independent host validation

The repository already had independent published, minimal and one-module Maven hosts. This change adds a Kotlin host that resolves only Maven artifacts and compiles with strict JSpecify interpretation. CI continues to build the Java Maven consumers in Debug and minified Release, lint them, and audit their resolved dependency graphs.

The physical instrumentation test is not considered complete until it actually runs on a connected device.

## Step 4 — Release governance

- Release remains SemVer-based and restricted to main.
- Release gates verify Maven publications, API baseline, source nullability policy, strict Kotlin consumer, independent Maven hosts, tests, lint, R8 consumer rules, SBOM and checksums.
- Release workflow still refuses publication without an owner-selected root LICENSE, matching license metadata, configured Maven credentials and a physical-device evidence URL.
- Dependabot's references to repository labels that do not exist have been removed; no dependency update automation is disabled.

## Step 5 — Repository security and operational controls

The repository automation continues to run OSV independently of GitHub Dependency Graph. Native Dependency Review and Gradle Dependency Submission remain gated until an administrator enables Dependency Graph / Dependabot alerts and sets `ENABLE_GITHUB_DEPENDENCY_GRAPH=true`.

The current GitHub connection can inspect repository state but cannot apply administrative branch protection or repository Actions variables. See [repository admin setup](REPOSITORY_ADMIN_SETUP.md) for the exact owner actions. Do not treat those controls as enabled until GitHub confirms them.

## Owner actions still required before public release

| Action | Why it cannot be completed in this code PR |
|---|---|
| Select the repository-wide license for original Framework code and add root `LICENSE` | Legal/ownership decision; NavCore's Apache-2.0 notice does not license unrelated code |
| Run `connectedReleaseAndroidTest` on a physical device and retain evidence | Requires the owner's Mac, Android SDK/device and device authorization |
| Enable GitHub Dependency Graph and Dependabot alerts; set the Actions variable | Repository administration setting |
| Configure main branch protection / ruleset | Repository administration permission |
| Configure remote Maven URL, username and password secrets | Owner-controlled publishing destination and credentials |

## Local verification commands

```bash
./gradlew verifyArchitecture publishFrameworkToBuildRepository verifyFrameworkResolvedDependencies
python3 scripts/verify-framework-nullability.py
./gradlew -p sample/published-host assembleDebug assembleRelease lintDebug lintRelease verifyPublishedFrameworkDependencyGraph
./gradlew -p sample/minimal-host assembleDebug assembleRelease lintDebug lintRelease verifyMinimalFrameworkDependencyGraph
./gradlew -p sample/config-only-host assembleDebug assembleRelease lintDebug lintRelease verifySingleFrameworkModule
./gradlew -p sample/kotlin-host compileDebugKotlin
./gradlew -p benchmarks jmh
```

The complete Android device command and evidence template remain in [ANDROID_DEVICE_ACCEPTANCE.md](ANDROID_DEVICE_ACCEPTANCE.md).
