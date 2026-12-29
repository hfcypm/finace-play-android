# Android framework blueprint

## 1. Product goal

Evolve this repository from a well-modularized finance app into a reusable Android foundation that can be adopted by existing Java or Kotlin applications incrementally. “Seamless migration” means a host app can adopt one capability at a time without replacing its Activity stack, UI toolkit, networking stack, or dependency-injection framework.

This is not a promise that every Android app can be migrated with zero integration work. Existing apps differ in minSdk, AGP/Gradle, Kotlin/Java, navigation, lifecycle, UI toolkit, network stack, and product conventions. The framework must expose adapters and explicit compatibility constraints instead of assuming one universal setup.

## 2. Architecture: separate framework from product

```text
Host Android Application
  ├── Host composition root / configuration
  ├── Host features and business repositories
  └── Framework adapters
       ├── core:kernel       (pure JVM contracts)
       ├── core:store        (bounded cache / request coalescing)
       ├── core:runtime      (lifecycle scheduling)
       ├── core:router-*     (routing)
       ├── core:network-*    (optional transport adapters; not yet generic)
       └── core:uikit        (future extraction from core:ui)
```

The existing `:core:common`, `:core:model`, `:core:network`, `:core:data`, `:core:datastore`, and all `:feature:*` modules remain product-owned until their domain types and backend assumptions have been removed.

## 3. Non-negotiable design rules

1. **Host owns the application.** The framework must not own the host Application class, manifest entry points, theme, navigation graph, or global process lifecycle.
2. **No hidden initialization.** Every framework capability is created from an explicit configuration object at the host composition root.
3. **Policies are injected.** Retry, cache TTL, clock, logging, error classification, auth, base URL and scheduling policy are host decisions.
4. **Small modules, optional adoption.** A host may use kernel/store without adopting router or UI components.
5. **Compatibility first.** Keep existing APIs through adapters while moving implementations; avoid broad package renames and forced migrations.
6. **Observable failures.** Configuration errors fail early with actionable messages; runtime overload and network errors are typed results.
7. **No secrets in SDKs.** A reusable client library must never ship a shared production API key.
8. **No framework dependency on a specific DI or UI stack.** Provide plain Java constructors first; offer Hilt/Koin/Compose adapters separately only when demand is demonstrated.

## 4. Target module map

| Module | Responsibility | State |
|---|---|---|
| `:core:kernel` | Result/error/logging/time primitives | Existing Tier 0 |
| `:core:store` | Bounded async cache and request coalescing | Existing Tier 0 |
| `:core:runtime` | Lifecycle-bound task scheduling | Extracted in this phase |
| `:core:router-*` | Typed navigation contracts and route registration | Existing, needs host sample |
| `:core:network-core` | Request/response contracts, cancellation, retry policy | Future; current network remains product-bound |
| `:core:network-okhttp` | Optional OkHttp adapter | Future |
| `:core:config` | Immutable framework config and validation | Future |
| `:core:diagnostics` | Structured logging, redaction, performance hooks | Future |
| `:core:uikit` | Generic RecyclerView adapters, section state views, charts | Future extraction |
| `:core:designsystem` | Brand-neutral design tokens/components | Partially generic today |
| `:sample:host` | Minimal app proving adoption without finance code | Future acceptance fixture |

Do not create empty modules merely to match this diagram. Add a module only when it owns a stable contract and can be tested independently.

## 5. Host integration contract

The future public entry point should be a small immutable configuration, not a global service locator:

```java
FrameworkConfig config = FrameworkConfig.builder()
    .logger(hostLogger)
    .clock(hostClock)
    .build();

FrameworkRuntime runtime = FrameworkRuntime.create(application, config);
```

This is a target API sketch, not an API implemented in this change. Each optional capability should have its own module and explicit constructor/configuration. Avoid a mandatory mega-initializer that forces every host to adopt every feature.

## 6. Migration path for an existing app

1. Add the framework modules to `settings.gradle` and dependency catalog.
2. Adopt `:core:kernel`; map host errors/logging at the boundary.
3. Adopt `:core:store` only where cache semantics match; configure TTL, key scope and eviction deliberately.
4. Adopt `:core:runtime` for lifecycle-bound polling; inject the host's scheduling and clock policies.
5. Adopt NavCore only if the host wants its route model; keep existing navigation behind an adapter during migration.
6. Adopt UI components one at a time after removing finance-specific model/format dependencies.
7. Add a sample host and compatibility tests before publishing artifacts.

## 7. Highest-value next improvements

### P0 — API and dependency contracts
- Define semantic versioning and API compatibility checks for published modules.
- Declare minSdk, compileSdk, AGP/Gradle, Java bytecode and AndroidX requirements per module.
- Add a host integration sample that builds independently of finance features.
- Review vendored router licensing, notices and upstream synchronization process.

### P1 — runtime correctness
- Add request cancellation handles and propagate cancellation from ViewModel to transport.
- Add injectable Clock and deterministic scheduler tests.
- Add cache key namespaces, invalidation contracts and concurrency tests.
- Make initialization idempotency and multi-process behavior explicit.
- Redact credentials and sensitive query values from diagnostics.

### P2 — adoption experience
- Extract generic UI components into `:core:uikit` with no domain model imports.
- Provide a version-catalog / convention-plugin starter template.
- Add Java and Kotlin host samples, plus a Compose host sample only if required.
- Publish to an internal Maven repository only after two independent host apps validate the API.

## 8. Definition of done for a reusable module

- No dependency on `:app`, `:feature:*`, finance endpoint constants, finance models, or product-specific preferences.
- Public API documented with examples and explicit threading/lifecycle behavior.
- Unit tests for boundary cases and concurrency.
- At least one independent sample host consumes it.
- Dependency graph and consumer rules are verified.
- Release artifact can be built without any host app secrets.
- API changes follow semantic versioning; breaking changes have migration notes.

## 9. Current phase

This change extracts lifecycle polling into `:core:runtime` while keeping the controller API's behavior and injecting host policies. It does not yet claim the whole repository is a general-purpose framework. The next phase should establish the independent sample host and configuration contracts before extracting more UI or network code.
