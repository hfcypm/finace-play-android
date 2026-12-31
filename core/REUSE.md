# Core reuse guide

**新项目完整接入步骤：** [新 Android 项目 Framework 移植与接入指南](NEW_PROJECT_INTEGRATION.md)。该文档覆盖 Maven/源码两种接入方式、模块选择、宿主配置、验证和排障。

The goal is to turn `core/` into a layered reusable Android foundation without breaking the current app. Reuse is determined by dependency direction and imported types, not by folder names.

## Reuse tiers

| Tier | Modules | Reuse contract |
|---|---|---|
| Tier 0 · platform-neutral | `:core:config`, neutral APIs in `:core:kernel` / `:core:store`, `:core:network-core` | JVM contracts have no Android/OkHttp dependency. Kernel/store still retain explicitly documented Finance compatibility types; new hosts should use the neutral APIs. |
| Tier 0 · transport adapter | `:core:network-okhttp` | Optional async OkHttp implementation of network-core; host may supply another adapter instead. |
| Tier 0 · Android runtime | `:core:runtime` | Lifecycle-bound scheduling with injectable scheduler, clock and interval policy. Requires AndroidX Lifecycle. |
| Tier 0 · UI primitives | `:core:uikit` | Domain-neutral RecyclerView row adapter and Line/Candle/Sparkline/Donut Views; host provides values, colors and formatting. |
| Tier 0 · navigation | `:core:router-annotations`, `:core:router-compiler`, `:core:router-api` | Generic NavCore routing; host registers generated route roots at its composition root. Apache-2.0-derived source adaptation; preserve NOTICE and LICENSE. |
| Tier 1 · presentation patterns | `:core:designsystem`, product-bound `:core:ui` facades | Brand/theme and existing Finance screens remain host-specific; migrate component call sites to uikit one at a time. |
| Tier 2 · product-bound | `:core:common`, `:core:model`, `:core:network`, `:core:data`, `:core:datastore`, `:feature:*` | Keep in this application; do not transplant as framework dependencies. |

## Generic state, store and diagnostics

- `:core:kernel` exposes `DataState<T,E>`, `RequestLimiter<E>` and `DiagnosticLogger` as host-neutral contracts. The host owns error meaning, request-limit failures, clocks and diagnostic destinations.
- `:core:store` exposes `DataStore<K,T,E>`. It owns bounded cache mechanics and request coalescing only; executors, time, error mapping, null caching, fresh-hit failure exposure, fallback selection and diagnostics are host policies.
- The legacy Finance `LiveStore`, `LiveState`, `ApiError`, `EventLogger` and `RequestBudget` remain for compatibility. They are not the recommended integration surface for new hosts. See [P0/P1 hardening](../docs/FRAMEWORK_P0_P1_COMPLETION.md) and [DataStore migration](../docs/FRAMEWORK_DATASTORE_MIGRATION.md).

## FrameworkConfig

`:core:config` is a pure-JVM module that exposes immutable host configuration: Logger, TimeSource and debug mode. It has no Android Context, global singleton, hidden initialization, network client or finance dependency.

## Runtime scheduling

`:core:runtime` owns `PollingController`. It depends on AndroidX Lifecycle but does not own the Activity or Application. The host supplies an interval policy, clock formatter, scheduler and time source. The public `schedule(...)` API returns a `TaskHandle` so work can be cancelled when a screen or feature no longer needs it. Existing `start(...)` remains as a compatibility convenience. Clock output can be consumed through the widget-neutral `scheduleClock(Consumer<String>)`; `startClock(TextView)` is a deprecated UI convenience adapter.

All controller calls are main-thread confined. Tasks pause when the LifecycleOwner stops and are permanently cancelled when it is destroyed. Deterministic tests use a fake scheduler and fake time source; no real waiting is required.

## Generic networking

`:core:network-core` defines immutable request/response values, asynchronous transport, callbacks and cancellation handles. It has no dependency on OkHttp, Android, Gson, endpoints, auth, or finance models.

`:core:network-okhttp` provides an optional OkHttp implementation. Hosts can instead implement `NetworkTransport` with another HTTP stack. Auth headers, serialization, endpoint allowlists, retry execution, error mapping and caching remain host responsibilities.

The existing `:core:network` module remains the finance-specific API client. Do not depend on it from a reusable framework module.

## UI Kit

`:core:uikit` exposes `UiRow` / `UiRowAdapter`, `LineChartView`, `CandleChartView`, `SparklineView`, and `DonutChartView`. All models are primitive/presentation-only: the host formats values, supplies colors and maps business data to chart points. It has no Finance model, Format, market calendar, navigation or global theme dependency.

The old `:core:ui` classes remain source-compatible for existing screens. New host projects should depend directly on `:core:uikit`; this repository's sample host demonstrates the independent dependency edge.

## Per-module adoption guides

Every published module has a focused README beside its source: `core/config/README.md`, `core/kernel/README.md`, `core/store/README.md`, `core/runtime/README.md`, `core/uikit/README.md`, `core/network-core/README.md`, `core/network-okhttp/README.md`, `core/router-annotations/README.md`, `core/router-compiler/README.md`, and `core/router-api/README.md`. Each guide documents the minimum dependency, Java usage, ownership, threading/lifecycle, cancellation/error behavior and shrinking requirements.

## Independent host sample

`:sample:host` is intentionally independent from `:app` and all `:feature:*` modules. It consumes only `:core:config`, `:core:runtime` and `:core:uikit`.

Run:

```bash
./gradlew :sample:host:assembleDebug :sample:host:lintDebug
./gradlew :core:config:test :core:runtime:test :core:uikit:testDebugUnitTest verifyArchitecture
./gradlew :core:network-core:test :core:network-okhttp:test
./gradlew publishFrameworkToBuildRepository
```

## Maven publishing

The publishable Tier-0 modules apply `gradle/framework-publishing.gradle`. Default coordinates use group `io.github.hfcypm.finaceplay` and version `0.1.0-SNAPSHOT`; override with `-PframeworkGroup=...` and `-PframeworkVersion=...`. Android libraries publish their release AAR and source JAR; JVM modules publish JAR and sources. CI writes to an isolated repository under `build/framework-repository`. This task does not upload to Maven Central or any remote repository.

Public publishing is blocked until the repository owner selects a license for original framework code, a second independent host verifies the API, and an API compatibility baseline/release notes are reviewed. See `docs/FRAMEWORK_PUBLISHING.md`.

## Frameworkization rules

- No Tier 0/1 module may import app packages, feature packages, endpoint catalogs, finance models, or market-session policies.
- Host policy belongs in the host app and is passed through interfaces.
- Keep compatibility facades during extraction; do not mass-rename packages in the same change.
- A module is not reusable until it has tests, an independent host integration sample and explicit dependency/version requirements.
- Breaking API changes require migration notes and semantic versioning.
