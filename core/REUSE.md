# Core reuse guide

The goal is to turn `core/` into a layered reusable Android foundation without breaking the current app. Reuse is determined by dependency direction and imported types, not by folder names.

## Reuse tiers

| Tier | Modules | Reuse contract |
|---|---|---|
| Tier 0 · platform-neutral | `:core:config`, `:core:kernel`, `:core:store`, `:core:network-core` | Pure JVM contracts; no Android, OkHttp, or product dependency. |
| Tier 0 · transport adapter | `:core:network-okhttp` | Optional async OkHttp implementation of network-core; host may supply another adapter instead. |
| Tier 0 · Android runtime | `:core:runtime` | Lifecycle-bound scheduling with injectable scheduler, clock and interval policy. Requires AndroidX Lifecycle. |
| Tier 0 · navigation | `:core:router-annotations`, `:core:router-compiler`, `:core:router-api` | Generic NavCore routing; host registers generated route roots at its composition root. |
| Tier 1 · presentation patterns | `:core:designsystem`, generic pieces currently in `:core:ui` | Reuse the system after replacing brand tokens and extracting product-bound helpers. |
| Tier 2 · product-bound | `:core:common`, `:core:model`, `:core:network`, `:core:data`, `:core:datastore`, `:feature:*` | Keep in this application; do not transplant as framework dependencies. |

## FrameworkConfig

`:core:config` is a pure-JVM module that exposes an immutable `FrameworkConfig`:

- `Logger`: host-owned logging adapter.
- `TimeSource`: host-owned clock abstraction.
- `debug`: host build/runtime mode signal.

It has no Android Context, global singleton, hidden initialization, network client or finance dependency. Defaults are no-op logging and system time.

## Runtime scheduling

`:core:runtime` owns `PollingController`. It depends on AndroidX Lifecycle but does not own the Activity or Application. The host supplies an interval policy, clock formatter, scheduler and time source. The public `schedule(...)` API returns a `TaskHandle` so work can be cancelled when a screen or feature no longer needs it. Existing `start(...)` remains as a compatibility convenience.

All controller calls are main-thread confined. Tasks pause when the LifecycleOwner stops and are permanently cancelled when it is destroyed. Deterministic tests use a fake scheduler and fake time source; no real waiting is required.

## Generic networking

`:core:network-core` defines immutable `NetworkRequest` / `NetworkResponse` values, asynchronous `NetworkTransport`, `NetworkCallback`, `NetworkCall` cancellation, and an optional host-owned `RetryPolicy`. It has no dependency on OkHttp, Android, Gson, endpoints, auth, or finance models.

`:core:network-okhttp` provides an optional OkHttp implementation. Hosts can instead implement `NetworkTransport` with another HTTP stack. Auth headers, serialization, endpoint allowlists, retry execution, error mapping and caching remain host responsibilities. Cancellation is best-effort and idempotent.

The existing `:core:network` module remains the finance-specific API client. Do not depend on it from a reusable framework module.

## Independent host sample

`:sample:host` is intentionally independent from `:app` and all `:feature:*` modules. It consumes only `:core:config` and `:core:runtime`, and proves that a normal `ComponentActivity` can own the lifecycle while the framework provides optional scheduling.

Run:

```bash
./gradlew :sample:host:assembleDebug :sample:host:lintDebug
./gradlew :core:config:test :core:runtime:test verifyArchitecture
./gradlew :core:network-core:test :core:network-okhttp:test
```

## Frameworkization rules

- No Tier 0/1 module may import app packages, feature packages, endpoint catalogs, finance models, or market-session policies.
- Host policy belongs in the host app and is passed through interfaces.
- Keep compatibility facades during extraction; do not mass-rename packages in the same change.
- A module is not considered reusable until it has module-level tests, a minimal host integration sample, and explicit dependency/version requirements.
- Publish to Maven only after at least two independent host apps have integrated the same API successfully.
