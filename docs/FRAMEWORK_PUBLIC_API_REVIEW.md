# Framework Public API Review

## Scope and evidence

This review covers the ten Maven publications listed in api-baseline/ and the public/protected JVM signatures captured from their generated JAR/AAR artifacts. CI compares every candidate against the committed baseline. The baseline detects signature removals and changes; it is not a substitute for source-level semantic review.

The module-level adoption guides under core/*/README.md document construction, ownership, threading, lifecycle, cancellation, error interpretation, dependency and shrinking expectations.

## Cross-module contract findings

| Area | Current contract / review note |
|---|---|
| Nullability | JSpecify 1.0.0 is exposed as an API dependency by all ten publications. New host-neutral packages are `@NullMarked`; legacy Finance compatibility and NavCore-derived packages are explicitly `@NullUnmarked` until their nullable behavior is fully audited. See [Framework nullability contract](FRAMEWORK_NULLABILITY.md). |
| Mutability | FrameworkConfig and DataState are immutable value snapshots. NetworkRequest/NetworkResponse copy mutable byte arrays and expose unmodifiable header maps. UiRow fields are final, but payload is an opaque host-owned reference and is not deep-copied. |
| Threading | DataStore fetch and callback executors are host supplied. Network callback threads are transport-specific. PollingController public methods are main-thread confined; injected Scheduler controls task execution context. Android View/adapter mutation is main-thread work. |
| Lifecycle | Framework does not own Application or Activity. PollingController observes the supplied LifecycleOwner; hosts should use viewLifecycleOwner for view-bound work. DataStore and network transports do not automatically bind to lifecycle. |
| Cancellation | NetworkCall cancellation is best effort and may race with callbacks. PollingController TaskHandle cancels scheduled future work but cannot interrupt an action already running. DataStore invalidation detaches cache entries but does not cancel already-submitted fetch work. |
| Errors | Kernel-neutral DataState<T,E> and DataStore<K,T,E> leave error meaning to the host. Network transport exceptions and HTTP response status are separate outcomes. Router failures use NavigationCallback. |
| Ownership | Executors, clients, loggers, time sources, schedulers, navigation bootstrap, data mapping, credentials and error presentation belong to the host. |
| R8 | core-router-api ships consumer rules for generated route roots and reflectively loaded injectors. The published-host Release variant enables minification/resource shrinking in CI. Its instrumentation smoke test remains available for execution on connected physical devices; GitHub-hosted CI does not run Android Emulator jobs, so API 26/35 runtime evidence must be recorded separately. |

## Nullability verification

CI verifies the package-policy inventory, nullable declarations, JSpecify POM metadata and packaged `package-info.class` entries. A strict Kotlin consumer compiles against the generated Maven artifacts. The three NavCore-derived publications and legacy Finance compatibility packages remain explicit migration exceptions; they are not represented as fully null-marked.

## Compatibility classification

- Additive, host-neutral entry points: FrameworkConfig, DataState, DiagnosticLogger, RequestLimiter, DataStore, NetworkRequest/Response/Transport/Call, and widget-neutral PollingController scheduling.
- Legacy Finance compatibility types remain public in kernel/store artifacts. They are retained to avoid breaking current Finance call sites; new independent hosts should prefer the neutral contracts.
- NavCore is an optional routing product. Its annotations, compiler and runtime are a coordinated set; processor setup and generated-root registration are documented separately.
- No existing public API is intentionally removed in this readiness work. Any baseline change must be reviewed and described in release notes.

## Remaining owner decision

The repository-wide license for original Framework code is an owner/legal decision and must not be inferred from the Apache-2.0 notices retained for NavCore. Public remote publication remains blocked until the repository owner selects a license and the root LICENSE file is added.
