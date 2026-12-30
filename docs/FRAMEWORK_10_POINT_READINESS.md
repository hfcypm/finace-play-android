# Framework 10/10 Readiness Standard

> Scope: reusable Android Framework modules in this repository.
> Purpose: define an evidence-based acceptance bar for a framework that can be adopted by unrelated Android applications.
> This document is a target and audit checklist, not a claim that every item is already complete.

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
- `EventLogger` hard-codes the Shanghai timezone, a 500-event retention limit and Finance diagnostics assumptions.
- `RequestBudget` reads a Finance system property and defaults to Finance error code 4001/messages; its error factory still returns the concrete Finance `ApiError`.
- `LiveStore` imports these types and also emits a Finance-specific fallback message for unexpected failures.

This is a confirmed semantic-coupling risk, not a claim that the algorithms are unusable by another host. The bounded cache/coalescing mechanics can be retained while error mapping, state policy, diagnostics formatting and rate-limit policy move behind neutral contracts.

**Migration rule:** do not rename/move existing public classes in place. Add neutral contracts and compatibility adapters first, then migrate Finance consumers and validate an independent Maven host before deprecating legacy APIs. See the audit document for evidence, affected consumers, phases and required tests.

### 3.6 Additive host-neutral data-state contract

The kernel now exposes `com.finaceplay.android.core.kernel.state.DataState<T, E>` as a new immutable state contract:

- The host supplies `E`; the kernel does not prescribe an error class, code system, localized message or retry policy.
- Its states are `IDLE`, `LOADING`, `SUCCESS`, `STALE` and `ERROR`; there is no Finance-specific permission/entitlement state.
- Stale data and the host-owned failure value can be retained together after a failed refresh.
- Existing `LiveState` and `ApiError` APIs are unchanged. This is an additive state contract; the separate neutral `DataStore` path is described in section 3.7.

JVM tests use a host-defined failure value to verify that the kernel preserves it without interpreting it. The first neutral store implementation and independent consumer wiring are now added in this iteration. The independent-host build and validation passed in [CI run #52842584903](https://github.com/hfcypm/finace-play-android/actions/runs/52842584903).


### 3.7 Host-neutral DataStore implementation

The `:core:store` module now adds `com.finaceplay.android.core.store.DataStore<K,T,E>` alongside the existing Finance-facing `LiveStore`. The legacy class and its callers are unchanged.

The new path provides:

- Generic cache keys and host-defined data/error types; fetch failures are mapped through the host's `ErrorMapper<E>`.
- Host-injected IO and callback executors, `TimeSource`, cache capacity and optional diagnostics sink. The store creates and owns no threads.
- TTL reuse, bounded access-order LRU eviction, same-key request coalescing, one-shot fetches and exact-key/all-entry invalidation.
- Stale-data retention after failed refreshes. Each coalesced subscriber retains its own fallback value when no cached value exists.
- Explicit invalidation semantics: already submitted work is not cancelled and may still complete for its original subscribers; subsequent loads use a new cache entry.

The new JVM suite covers injected-clock TTL boundaries, request coalescing, subscriber-specific fallbacks, stale retention, configurable LRU capacity, in-flight invalidation, executor rejection and one-shot isolation. The standalone `sample/minimal-host` now consumes the published `core-store` Maven artifact and instantiates `DataStore<String,String,String>` without Finance types.

This is an additive neutral path, not a migration of Finance's existing `LiveStore`. Cancellation, lifecycle-aware subscription management, prefix invalidation, cache persistence and a compatibility adapter for existing Finance consumers remain out of scope for this first iteration. The independent host build and test evidence passed in [CI run #52842584903](https://github.com/hfcypm/finace-play-android/actions/runs/52842584903).


The next migration work is governed by [`FRAMEWORK_DATASTORE_MIGRATION.md`](FRAMEWORK_DATASTORE_MIGRATION.md), which records the legacy behavior matrix, required neutral-engine capabilities, compatibility-facade design, and acceptance gates. The audit deliberately precedes implementation so that null caching, prefix invalidation, stale refresh semantics, fallback values, error mapping and callback threading are not changed accidentally.

## 4. Required next gates before calling the Framework production-ready

### P0 — contract and artifact correctness

- [ ] Commit an API baseline for every published module and fail CI on unintended public API changes.
- [ ] Review all public types for nullability, mutability, threading, lifecycle ownership, cancellation and error semantics.
- [ ] Complete neutral kernel contracts and compatibility adapters for the remaining Finance-specific error/state/diagnostics/rate-limit APIs. The additive `DataState<T,E>` and `DataStore<K,T,E>` paths are implemented, and independent-host CI proof passed in run [#52842584903](https://github.com/hfcypm/finace-play-android/actions/runs/52842584903); migration of Finance consumers remains pending.
- [x] Enforce the direct dependency coordinates and Maven scopes in all ten generated POMs with `scripts/verify-framework-maven-dependencies.py`; see `docs/FRAMEWORK_MAVEN_DEPENDENCY_POLICY.md`. Full resolved transitive-graph review remains open.
- [ ] Verify the published consumer with R8/minification enabled, not only Debug.
- [ ] Verify consumer ProGuard/R8 rules for annotation-generated router classes and reflective entry points.
- [ ] Define the supported Android/AGP/Gradle/JDK compatibility matrix from actual CI builds.
- [ ] Decide the original Framework license; do not infer it from third-party NavCore source notices.

### P1 — real consumer experience

- [x] Add a second independent consumer with a different integration profile and host-owned HTTP transport; the minimal Maven consumer is built independently in CI. Its current sample uses platform `HttpURLConnection`; a second existing DI framework is not part of this sample.
- [ ] Demonstrate one-module-only adoption and verify no unrelated transitive dependencies are pulled in.
- [ ] Add copy-paste minimal examples for each public module.
- [ ] Document router annotation processor setup separately from runtime dependency setup.
- [x] Verify cancellation propagation from the optional OkHttp transport to the host-facing `NetworkCall` handle, including cancellation state and failure callback delivery. Host-provided transport implementations still require their own contract tests.
- [x] Add deterministic tests for same-key request coalescing, in-flight invalidation semantics, LRU access-order eviction, and rejected work.
- [ ] Test runtime behavior across Activity/Fragment stop, restart, destroy and configuration changes.

### P2 — long-term engineering maturity

- [ ] Publish versioned artifacts to a controlled remote Maven repository only after the release checklist is satisfied.
- [ ] Adopt semantic versioning, release notes, deprecation windows and migration guides.
- [ ] Add dependency vulnerability scanning and a scheduled dependency update workflow.
- [ ] Track performance budgets for startup, memory, thread count and UI rendering.
- [ ] Add sample app smoke tests and a small device/API-level matrix.
- [ ] Maintain an SBOM and third-party license inventory for each release.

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
| Shrunk release | R8/minified consumer builds and route registration still works |
| Version upgrade | Previous supported consumer compiles against the candidate version |
| Partial adoption | Unused modules are absent from the consumer dependency graph |
| Removal | Removing a module does not require cleanup of hidden global state or manifests |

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

The semantic audit found that legacy `:core:kernel` and `:core:store` APIs are not fully domain-neutral despite their Gradle/JVM boundaries. The additive `DataState<T,E>` contract and a separate `DataStore<K,T,E>` execution path are now implemented, with host-owned failure mapping, clock, executors and diagnostics. The standalone Maven host has been wired to consume the new store, and the architecture, publication, independent-consumer, JVM test, lint and build checks passed in [CI run #52842584903](https://github.com/hfcypm/finace-play-android/actions/runs/52842584903). Migration of Finance consumers through a compatibility adapter remains future work.

It does **not** yet establish a 10/10 production-ready Framework. In particular, API compatibility baselines, Finance-consumer migration, a minified external consumer, a one-module-only adoption proof, complete publication metadata review, formal license/release governance, and full lifecycle automation remain acceptance work.

The correct goal is not to maximize abstraction. It is to make each capability independently understandable, adoptable, testable, upgradeable and removable.
