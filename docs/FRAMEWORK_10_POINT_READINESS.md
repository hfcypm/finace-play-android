# Framework 10/10 Readiness Standard

> Scope: reusable Android Framework modules in this repository.
> Purpose: define an evidence-based acceptance bar for a framework that can be adopted by unrelated Android applications.
> This document is a target and audit checklist, not a claim that every item is already complete.
> P0/P1 implementation is merged through PR #34. PR #35 adds the one-module-only external consumer proof; its CI Run #269 passed. PR #36 adds the committed API-baseline workflow. PR #37 commits the ten generated API inventories from CI Run #52869294909; the baseline is now checked as a durable repository contract. The remaining gates below are intentionally not represented as completed without separate evidence.

## 1. What a 10/10 Framework means

A framework is not 10/10 because it has many modules, interfaces, or comments. It reaches this bar only when an independent team can adopt, operate, test, upgrade, and remove its capabilities without inheriting the original Finance application's business architecture.

The acceptance standard is evidence-based:

1. **Product isolation** — reusable modules have no dependency on Finance app/features, Finance endpoints, Finance models, product preferences, or product UI.
2. **Host ownership** — the host keeps control of Application, lifecycle entry points, navigation, DI, theme, auth, serialization, error policy, logging, threading, and business models.
3. **Composable modules** — every module is optional; a host can use one capability without adopting unrelated modules.
4. **Explicit contracts** — public API, threading, lifecycle, cancellation, errors, defaults, and resource ownership are documented.
5. **Binary/API compatibility** — public API changes are reviewed and checked against a committed baseline; breaking changes have migration notes and a major-version plan.
6. **Consumer validation** — a separate Gradle build consumes published artifacts, not project dependencies, and verifies compile, lint, shrinker, and runtime integration.
7. **Dependency hygiene** — published POMs, transitive dependencies, Android AAR metadata, consumer ProGuard rules, and dependency versions are intentional.
8. **Testability** — deterministic unit tests cover success, failure, cancellation, concurrency, lifecycle transitions, and boundary conditions.
9. **Release governance** — licensing, versioning, release notes, artifact provenance, credentials, and vulnerability updates are managed.
10. **Operational quality** — startup cost, thread use, memory bounds, failure behavior, and diagnostics are measured and documented.

A score should not be raised just because documentation exists. Each item needs a reproducible check or a clearly identified owner and remaining gap.

## 2. Current module classification

### Reusable Framework candidates

| Module | Intended role | Adoption notes |
|---|---|---|
| `:core:config` | Host-supplied immutable configuration contracts | JVM-only; no Android Context or global singleton |
| `:core:kernel` | Platform-neutral result/error/logging primitives | JVM-only; `kernel.state.DataState<T,E>` is now an additive host-neutral state contract; legacy Finance-shaped types remain for compatibility |
| `:core:store` | Bounded cache and request coalescing | `DataStore<K,T,E>` is the new host-neutral path; legacy Finance-shaped `LiveStore` remains for compatibility |
| `:core:runtime` | Lifecycle-aware scheduling | AndroidX Lifecycle is a deliberate dependency |
| `:core:network-core` | Transport-neutral request/response/cancellation contracts | No auth, endpoints, JSON stack or retry execution policy |
| `:core:network-okhttp` | Optional OkHttp transport adapter | Host may implement another NetworkTransport |
| `:core:uikit` | Domain-neutral rows and chart Views | Host owns formatting, colors, models and theme integration |
| `:core:router-annotations` | Route metadata annotations | Optional NavCore stack |
| `:core:router-compiler` | Annotation processor | Consumer must configure the processor explicitly |
| `:core:router-api` | NavCore runtime | Optional; must not become a mandatory dependency of other modules |

### Finance product modules

The following modules remain product-bound and must not be advertised as generic Framework artifacts without a separate extraction and redesign:

- `:core:common`
- `:core:model`
- `:core:network`
- `:core:data`
- `:core:datastore`
- `:core:designsystem`
- `:core:ui`
- `:feature:*`

The directory name `core` does not make a module reusable. The decisive evidence is its API, imports, dependency graph, runtime assumptions, and domain semantics.

## 3. Quality gates added in this iteration

### 3.1 Gradle dependency boundary

The existing `verifyArchitecture` task checks direct Gradle `ProjectDependency` edges. This catches forbidden project-module relationships but does not, by itself, detect a Finance type imported from a source package or a dependency introduced through a published artifact.

### 3.2 Source-level isolation

A new `verifyFrameworkSourceIsolation` task scans Java/Kotlin production sources in the ten reusable Framework modules and rejects imports from known Finance product packages and Finance-specific types.

The aggregate `verifyArchitecture` task now depends on this source-level gate, so the existing CI architecture step runs both checks.

Run locally:

```bash
./gradlew verifyFrameworkSourceIsolation
./gradlew verifyArchitecture
```

The blocked import list is intentionally explicit. The historical package `com.finaceplay.android.core.common` also contains generic kernel classes, so banning that entire package would incorrectly reject legitimate shared primitives. Instead, the gate blocks known Finance-specific classes such as endpoint catalogs, market calendars, product cache policies and session types.

**Known limitation:** source import scanning is a guardrail, not a proof of isolation. It does not fully detect reflection, dynamically assembled class names, service loading, resource-name coupling, manifest assumptions, or business meaning hidden behind generic interfaces. Those require code review and consumer integration tests.

### 3.3 Network-core value-object tests

The `core-network-core` JVM test suite now covers request and response snapshot semantics: defensive copies of headers and byte arrays, builder mutation after build, null response payload normalization, HTTP success status boundaries, and rejection of negative response status codes.

These tests protect the transport-neutral data contracts without introducing a concrete HTTP client or changing the public API. The optional OkHttp adapter also has a delayed-response cancellation test that verifies cancellation reaches the in-flight call, is observable through `NetworkCall.isCancelled()`, and completes through the failure callback path. Callback race behavior across arbitrary host-provided transports remains a separate open validation item.

### 3.4 LiveStore cache concurrency and invalidation tests

The `core:store` suite now uses a manually advanced executor to test concurrency deterministically without sleeps or timing assumptions:

- Two overlapping loads for the same key enqueue one fetch and both subscribers receive the same successful value.
- Invalidating a key while its fetch is in flight detaches the old cache entry. The already submitted fetch is not cancelled, while a subsequent load creates a new entry and starts an independent fetch.
- LRU access order is verified: a recently accessed entry survives the next capacity eviction, while the least recently used entry is reloaded.
- Existing tests continue to cover the capacity ceiling, TTL reuse, stale-data preservation and rejected IO work.

These tests describe the current invalidation contract; they do not claim that invalidation cancels in-flight network work. A future cancellable store API would require a separate public contract and host-consumer tests.

### 3.5 Kernel semantic boundary audit

The source audit in [`FRAMEWORK_KERNEL_SEMANTIC_AUDIT.md`](FRAMEWORK_KERNEL_SEMANTIC_AUDIT.md) found that Gradle dependency isolation is not yet equivalent to semantic isolation:

- `ApiError` contains Finance envelope codes, API-Key/permission/quota parsing and Finance-specific Chinese messages.
- `LiveState` includes the Finance-specific `RESTRICTED` branch and directly exposes `ApiError`.
- `EventLogger` retains Finance defaults but now supports host-configured retention, timezone and clock, and implements the neutral `DiagnosticLogger` contract.
- `RequestBudget` remains a Finance compatibility adapter but delegates its counting algorithm to neutral `RequestLimiter<E>` with host-provided failure mapping.
- `LiveStore` now delegates cache mechanics to `DataStore` while preserving Finance-specific mapping and legacy behavior.

The old `ApiError` and `LiveState` public types remain in place to avoid a breaking API move. New generic modules use `DataState<T,E>` and host-owned errors instead. The neutral rate-limit and diagnostics contracts are additive; Finance-specific defaults remain isolated in compatibility adapters.

**Migration rule:** do not rename/move existing public classes in place. Keep the compatibility surface while new hosts adopt neutral contracts. See [P0/P1 completion](FRAMEWORK_P0_P1_COMPLETION.md) for implemented boundaries and remaining P2 gates.

### 3.6 Additive host-neutral data-state contract

The kernel now exposes `com.finaceplay.android.core.kernel.state.DataState<T, E>` as a new immutable state contract:

- The host supplies `E`; the kernel does not prescribe an error class, code system, localized message or retry policy.
- Its states are `IDLE`, `LOADING`, `SUCCESS`, `STALE` and `ERROR`; there is no Finance-specific permission/entitlement state.
- Stale data and the host-owned failure value can be retained together after a failed refresh.
- Existing `LiveState` and `ApiError` APIs are unchanged. This is an additive state contract; the separate neutral `DataStore` path is described in section 3.7.

JVM tests use a host-defined failure value to verify that the kernel preserves it without interpreting it. The first neutral store implementation and independent consumer wiring are now added in this iteration. The independent-host build and validation passed in [CI run #52842584903](https://github.com/hfcypm/finace-play-android/actions/runs/52842584903).


### 3.7 Host-neutral DataStore implementation

The `:core:store` module exposes `com.finaceplay.android.core.store.DataStore<K,T,E>`. The Finance-facing `LiveStore` now delegates to this engine through a compatibility facade; its public methods and existing callers remain unchanged.

The new path provides:

- Generic cache keys and host-defined data/error types; fetch failures are mapped through the host's `ErrorMapper<E>`.
- Host-injected IO and callback executors, `TimeSource`, cache capacity and optional diagnostics sink. The store creates and owns no threads.
- TTL reuse, bounded access-order LRU eviction, same-key request coalescing, one-shot fetches, exact-key/all-entry invalidation and race-safe predicate invalidation.
- Host-configurable null caching, freshness evaluation, fresh-hit failure exposure and subscriber fallback selection. Defaults preserve the original neutral DataStore behavior.
- Stale-data retention after failed refreshes and explicit detach-without-cancel invalidation semantics.

The new JVM suite covers injected-clock TTL boundaries, request coalescing, subscriber-specific fallbacks, stale retention, configurable LRU capacity, in-flight invalidation, executor rejection and one-shot isolation. The standalone `sample/minimal-host` now consumes the published `core-store` Maven artifact and instantiates `DataStore<String,String,String>` without Finance types.

The Finance compatibility facade now maps the neutral state back to the legacy `LiveState` API, including prefix invalidation, null-as-absent behavior, first-subscriber fallback, fresh-hit state mapping, restricted errors and existing executor ownership. See [`FRAMEWORK_DATASTORE_MIGRATION.md`](FRAMEWORK_DATASTORE_MIGRATION.md) for the parity matrix and tests.

### 3.8 Public API compatibility baseline

The public API compatibility workflow now combines immediate PR-base comparison with a durable, committed baseline for all ten published reusable Framework artifacts. PR #37 commits the generated inventories from CI Run #52869294909; each of the ten files was checked against the downloaded artifact's expected byte and line counts.

The checker inventories public/protected JVM declarations from the generated Maven JAR/AAR artifacts using `javap -protected -s -constants`. CI keeps the immediate PR-base comparison and adds a comparison against `api-baseline/*.api`, so an accidental API removal cannot become silently accepted after merge.

The bootstrap snapshot was generated from the published artifacts, uploaded by CI Run #52869294909, reviewed for all ten expected module files, and committed under `api-baseline/`. The post-merge main CI Run #281 has already executed the committed baseline check successfully; the remainder of that run and this branch's expanded gates still require their own final CI evidence. This is a binary JVM signature guardrail; it does not replace Kotlin metadata/nullability review, Android resource/manifest checks, R8 rules, or behavioral compatibility tests.

Policy and limitations: [FRAMEWORK_API_COMPATIBILITY.md](FRAMEWORK_API_COMPATIBILITY.md).

## 4. Required next gates before calling the Framework production-ready

### P0 — contract and artifact correctness

- [x] Commit an API baseline for every published module and fail CI on unintended public API changes. Ten generated module inventories are committed by PR #37; the first post-merge CI run must still confirm the durable check executes successfully.
- [x] Review and document the public API contracts for mutability, threading, lifecycle ownership, cancellation and error semantics in `FRAMEWORK_PUBLIC_API_REVIEW.md` and the ten module guides. Java nullability is documented at the module boundary; a complete machine-readable annotation contract remains open.
- [x] Add neutral state, request-limiting and diagnostics contracts; keep Finance `ApiError`, `LiveState`, `EventLogger` and `RequestBudget` as documented compatibility types/adapters. Finance `LiveStore` now delegates to `DataStore`; see [P0/P1 completion](FRAMEWORK_P0_P1_COMPLETION.md). Removing legacy public types remains a future breaking-version decision.
- [x] Enforce the direct dependency coordinates and Maven scopes in all ten generated POMs with `scripts/verify-framework-maven-dependencies.py`; see `docs/FRAMEWORK_MAVEN_DEPENDENCY_POLICY.md`. The new `verifyFrameworkResolvedDependencies` task audits resolved compile/runtime graphs for all ten modules and uploads a report; its first PR CI run is the acceptance evidence.
- [x] Verify the published consumer with R8/minification enabled, not only Debug (`sample/published-host` Release build in CI).
- [ ] Verify consumer ProGuard/R8 rules for annotation-generated router classes and reflective entry points by running the minified Release consumer instrumentation test on a physical Android device and retaining the result in the device acceptance record.
- [ ] Confirm the documented Android API 26/35 and AGP 8.9.0 / Gradle 8.13 / JDK 17 compatibility matrix through physical-device validation; do not count an unexecuted emulator matrix as evidence.
- [ ] Decide the original Framework license; do not infer it from third-party NavCore source notices.

### P1 — real consumer experience

- [x] Add a second independent consumer with a different integration profile and host-owned HTTP transport; the minimal Maven consumer is built independently in CI. Its current sample uses platform `HttpURLConnection`; a second existing DI framework is not part of this sample.
- [x] Demonstrate one-module-only adoption and verify no unrelated Framework artifacts are pulled in (`sample/config-only-host`, enforced by `verifySingleFrameworkModule`).
- [x] Add module-level Java/Maven adoption guides for all ten published modules under `core/<module>/README.md`.
- [x] Document NavCore annotation processor and runtime dependency setup separately in `core/router-compiler/README.md` and `core/router-api/README.md`.
- [x] Verify cancellation propagation from the optional OkHttp transport to the host-facing `NetworkCall` handle, including cancellation state and failure callback delivery. Host-provided transport implementations still require their own contract tests.
- [x] Add deterministic tests for same-key request coalescing, in-flight invalidation semantics, LRU access-order eviction, and rejected work.
- [x] Add widget-neutral clock callbacks and deterministic lifecycle scheduler tests for stop, restart, destroy, cancellation and clock scheduling. A minified published Maven consumer instrumentation test exercises Activity CREATED/RESUMED transitions and route discovery. The test is available for local execution on a connected physical device; GitHub-hosted CI does not run Android Emulator jobs.

### P2 — long-term engineering maturity

- [ ] First authenticated remote publication remains gated on the owner-selected root license and FRAMEWORK_MAVEN_* repository secrets; the guarded release workflow and aggregate publish task are implemented.
- [x] Define SemVer, release notes, deprecation/migration policy and a manual main-only release workflow in `FRAMEWORK_RELEASE_POLICY.md`.
- [x] Add weekly Gradle/GitHub Actions Dependabot updates and OSV Scanner scans of the ten generated Maven POM dependency trees on PRs, main updates and a weekly schedule. GitHub-native dependency review/submission is optional and activates only after Dependency Graph is enabled and `ENABLE_GITHUB_DEPENDENCY_GRAPH=true`.
- [ ] Track performance budgets for startup, memory, thread count and UI rendering.
- [ ] Execute the minified Maven consumer instrumentation test on physical Android devices, covering API 26 minimum and API 35 reference environments where available; attach reproducible device evidence.
- [x] Add CycloneDX SBOM generation and Maven SHA-256 checksums to the release workflow. A complete license inventory still requires the owner license decision and dependency-license review.

## 5. Independent consumer acceptance matrix

A release candidate should pass all applicable rows:

| Scenario | Required evidence |
|---|---|
| JVM-only adoption | Resolve and test config/kernel/store/network-core without Android artifacts |
| Android runtime adoption | Build and run runtime against the documented Lifecycle version |
| Alternative HTTP stack | Host-provided NetworkTransport works without network-okhttp |
| OkHttp adapter | Adapter resolves OkHttp transitively and cancellation is observable; delayed-response cancellation is covered by a MockWebServer test |
| UI Kit adoption | Host supplies its own model, colors and formatted values |
| Router adoption | Annotation processing generates routes and runtime resolves them |
| Shrunk release | R8/minified consumer builds in CI; route registration and lifecycle instrumentation test passes on a recorded physical device (API 26 minimum / API 35 reference where available) |
| Version upgrade | Previous supported consumer compiles against the candidate version |
| Partial adoption | Unused modules are absent from the consumer dependency graph |
| Removal | Removing a module does not require cleanup of hidden global state or manifests |
| Lifecycle | Real Activity transitions do not leave stale scheduled work or crash on restart |

## 6. Release checklist

Before tagging a Framework release:

1. Confirm the target commit is green on CI.
2. Run the source and Gradle architecture gates.
3. Run JVM tests, Android lint, and independent Maven consumer tests.
4. Inspect all POMs, AAR metadata, source JARs, R8 rules and transitive dependencies.
5. Run minified consumer build and smoke tests.
6. Review API baseline diff and compatibility notes.
7. Verify license notices, SBOM and dependency vulnerability report.
8. Publish immutable artifacts and attach checksums.
9. Publish release notes with supported toolchain matrix and migration instructions.
10. Keep the previous stable version available for rollback.

## 7. Honest current assessment

The repository already has meaningful foundations: modular reusable candidates, an internal sample host, a separate Maven consumer build, local Maven publication, and CI coverage for architecture, publication, consumer build, tests and lint.

The recent iterations strengthen network contracts and LiveStore concurrency behavior with deterministic tests and independent consumer validation.

PR #34 merged the P0/P1 implementation into `main` at `aad67584318925235519900921f6b54ed4eec4a2`. GitHub Actions Run #266 passed the public API compatibility check, architecture boundaries, Maven publication checks, both existing independent Maven consumers, JVM tests, Android Lint and Debug APK assembly. This is the validation evidence for the P0/P1 implementation.

PR #35 adds a third standalone `sample/config-only-host` consumer that declares only `core-config`. GitHub Actions Run #269 passed its Debug build, minified/resource-shrunk Release build, lint checks and resolved release runtime-classpath assertion. This demonstrates one-module dependency selection at build time, not device runtime compatibility.

It does **not** yet establish a 10/10 production-ready Framework. The remaining acceptance gates include physical-device instrumentation evidence, a machine-readable nullability policy, owner selection of the original Framework license, repository-level Dependabot alert enablement, and the first authenticated remote Maven publication. OEM coverage and measured performance budgets remain separate operational validation.

The correct goal is not to maximize abstraction. It is to make each capability independently understandable, adoptable, testable, upgradeable and removable.


## 8. CI runner and physical-device validation policy

The repository's GitHub-hosted runner is not used to boot Android Emulator. The previous API 26/35 emulator jobs failed while waiting for the emulator to boot, so those jobs were removed rather than weakened with longer waits or retries.

This does not mark device runtime validation complete. The minified published-host instrumentation test remains in the project and must be run on a connected physical Android device from a Mac. Record the exact commit/version, model, Android API level, test command and result in [ANDROID_DEVICE_ACCEPTANCE.md](ANDROID_DEVICE_ACCEPTANCE.md). The manual release workflow requires an HTTPS link to that record; the release owner must review it.

The CI checks still required on every applicable change are architecture/source isolation, Maven publication and resolved dependency graph checks, API compatibility/baseline, independent Maven consumers, JVM tests, Android Lint, R8/minified Release builds and security scanning.
