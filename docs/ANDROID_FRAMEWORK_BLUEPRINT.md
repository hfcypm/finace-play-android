# Android framework blueprint

## 1. Product goal

Evolve this repository from a well-modularized finance app into a reusable Android foundation that can be adopted by existing Java or Kotlin applications incrementally. “Seamless migration” means a host app can adopt one capability at a time without replacing its Activity stack, UI toolkit, networking stack, or dependency-injection framework.

This is not a promise that every Android app can be migrated with zero integration work. Existing apps differ in minSdk, AGP/Gradle, Kotlin/Java, navigation, lifecycle, UI toolkit, network stack, and product conventions. The framework exposes adapters and explicit compatibility constraints rather than assuming one universal setup.

## 2. Architecture

```text
Host Android Application
  ├── Host composition root / configuration
  ├── Host features and business repositories
  └── Optional framework modules
       ├── core:config          immutable host configuration
       ├── core:kernel          pure JVM result/error/logging contracts
       ├── core:store           bounded cache / request coalescing
       ├── core:runtime         lifecycle-aware scheduling
       ├── core:network-core    backend-neutral request/response/cancellation contracts
       ├── core:network-okhttp  optional OkHttp transport adapter
       ├── core:router-*        routing
       └── core:uikit           future generic UI extraction

Independent sample consumer
  └── sample:host -> core:config + core:runtime
```

Product-bound `:core:common`, `:core:model`, `:core:network`, `:core:data`, `:core:datastore`, and `:feature:*` remain owned by this application. The existing `:core:network` is a finance API client and is not the generic framework network module.

## 3. Non-negotiable design rules

1. Host owns Application, manifest entry points, theme, navigation graph, and process lifecycle.
2. No hidden initialization or mandatory global singleton.
3. Retry, cache TTL, clock, logging, error classification, auth, base URL and scheduling policy are host decisions.
4. Modules are small and optional; adopting runtime does not require adopting networking or UI.
5. Keep existing APIs through adapters while moving implementations.
6. Failures are observable and typed; never log credentials or sensitive query values.
7. Reusable libraries must not ship shared production API keys.
8. No mandatory DI, UI toolkit, or networking implementation.

## 4. Module contract and compatibility

| Module | Responsibility | Dependencies | Adoption |
|---|---|---|---|
| `:core:config` | Immutable host logger/time/debug configuration | Java 17 | Optional |
| `:core:kernel` | Platform-neutral result/error/logging primitives | Java 17 | Optional |
| `:core:store` | Bounded async cache and request coalescing | kernel | Optional |
| `:core:runtime` | Lifecycle-bound polling with injectable scheduler/clock | AndroidX Lifecycle, AndroidX Annotation | Optional |
| `:core:network-core` | Immutable HTTP request/response and async cancellation contracts | Java 17 | Optional |
| `:core:network-okhttp` | OkHttp implementation of network-core transport | network-core, OkHttp | Optional |
| `:core:router-*` | Typed routing and route registration | Android / annotation processor | Optional |
| `:sample:host` | Independent Android consumer fixture | config, runtime | Validation only |

The repository currently builds with JDK 17, AGP 8.9.0, Gradle wrapper, compile/target SDK 35 and minSdk 26. Runtime requires AndroidX Lifecycle 2.8.7 and Annotation 1.9.1. The optional OkHttp adapter uses OkHttp 4.12.0. A consuming app must use compatible Android Gradle Plugin / Gradle versions and resolve AndroidX Lifecycle transitively. These are the current repository constraints, not a promise of compatibility with every older toolchain.

## 5. Host integration

The host creates configuration explicitly:

```java
FrameworkConfig config = FrameworkConfig.builder()
    .debug(BuildConfig.DEBUG)
    .logger(hostLogger)
    .timeSource(hostClock)
    .build();
```

For lifecycle polling, the host owns its LifecycleOwner and may inject a deterministic scheduler and clock:

```java
PollingController polling = new PollingController(
    lifecycleOwner, scheduler, intervalPolicy, clockFormatter, timeSource);
PollingController.TaskHandle handle =
    polling.schedule(() -> repository.refresh(), 30_000L, "home-feed");
// Cancel when the feature no longer needs the task.
handle.cancel();
```

For generic networking, a host may choose the contract and adapter independently:

```java
NetworkTransport transport = new OkHttpNetworkTransport();
NetworkCall call = transport.enqueue(
    NetworkRequest.builder("GET", url).timeoutMillis(10_000L).build(),
    callback);
// Cancellation is best-effort and idempotent.
call.cancel();
```

The framework does not choose auth headers, retry rules, serialization, endpoint allowlists, or error mapping. Those remain host-owned policies.

## 6. Migration path

1. Include only modules needed by the host.
2. Adopt config/kernel contracts and provide host adapters.
3. Adopt store only where cache semantics and key scope match.
4. Adopt runtime for lifecycle-bound work; retain ownership of the lifecycle.
5. Adopt network-core plus one transport adapter; keep backend-specific API clients in the host.
6. Adopt NavCore only if its route model fits; otherwise bridge the existing navigation stack.
7. Adopt UI components individually after domain models and formatting are removed.

## 7. Quality gates and remaining roadmap

### Completed in this phase
- Independent Java Android sample host.
- Runtime scheduler and clock injection, explicit task cancellation, deterministic lifecycle tests.
- Backend-neutral network contracts and optional asynchronous OkHttp adapter.
- Contract and adapter unit tests.
- CI architecture, unit-test, lint, and APK build coverage for the new modules.

### Still intentionally deferred
- Kotlin sample host: requires adding and pinning a Kotlin Gradle plugin to a currently Java-only build; do this as a separately reviewed toolchain change.
- Generic UI Kit extraction: current UI components still share product formatting/model dependencies; extraction requires per-component dependency audits.
- Maven publishing and binary API validation: wait until a second independent real host consumes the modules.
- Generic retry orchestration, auth/session adapters, serialization, cache policy and endpoint policy: remain explicit host responsibilities rather than hidden behavior in the transport.

## 8. Definition of done for a reusable module

- No dependency on `:app`, `:feature:*`, finance endpoint constants, finance models, or product preferences.
- Public API documents threading, lifecycle, cancellation, and error behavior.
- Boundary and concurrency cases have tests.
- An independent host consumes the module.
- Dependency graph and consumer rules are verified.
- Build requires no host secrets.
- Breaking API changes include migration notes and follow semantic versioning.
