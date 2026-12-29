# Core reuse guide

The goal is to turn `core/` into a layered reusable Android foundation without breaking the current app. Reuse is determined by dependency direction and imported types, not by folder names.

## Reuse tiers

| Tier | Modules | Reuse contract |
|---|---|---|
| Tier 0 · platform-neutral | `:core:kernel`, `:core:store` | Pure JVM contracts and bounded async cache; no Android or product dependency. |
| Tier 0 · Android runtime | `:core:runtime` | Lifecycle-bound scheduling; host supplies interval and clock policies. Requires AndroidX Lifecycle. |
| Tier 0 · navigation | `:core:router-annotations`, `:core:router-compiler`, `:core:router-api` | Generic NavCore routing; host registers generated route roots at its composition root. |
| Tier 1 · presentation patterns | `:core:designsystem`, generic pieces currently in `:core:ui` | Reuse the system after replacing brand tokens and extracting product-bound helpers. |
| Tier 2 · product-bound | `:core:common`, `:core:model`, `:core:network`, `:core:data`, `:core:datastore`, `:feature:*` | Keep in this application; do not transplant as framework dependencies. |

## First framework extraction

`:core:runtime` now owns `PollingController`. Its package is `com.finaceplay.android.core.runtime`; it has no dependency on finance repositories, endpoint catalogs, market calendars or product UI base classes. The host supplies:

- `IntervalPolicy`: decides whether and how often a task should run.
- `ClockFormatter`: formats the optional clock text.
- `LifecycleOwner` and a main-thread `Handler`: define lifecycle and scheduling context.

The existing `:core:ui` re-exports the runtime module with an `api` dependency, so feature modules already depending on `:core:ui` can access the new capability without adding a direct dependency immediately.

## Adoption example

```groovy
include(":core:runtime")
```

```groovy
dependencies {
    implementation(project(":core:runtime"))
}
```

```java
PollingController polling = new PollingController(
    lifecycleOwner,
    mainHandler,
    (key, requestedMs, nowMs) -> requestedMs,
    nowMs -> DateFormat.getDateTimeInstance().format(new Date(nowMs))
);
polling.start(() -> repository.refresh(), 30_000L, "home-feed");
```

## Frameworkization rules

- No Tier 0/1 module may import app packages, feature packages, endpoint catalogs, finance models, or market-session policies.
- Host policy belongs in the host app and is passed through interfaces.
- Keep compatibility facades during extraction; do not mass-rename packages in the same change.
- A module is not considered reusable until it has module-level tests, a minimal host integration sample, and explicit dependency/version requirements.
- Publish to Maven only after at least two independent host apps have integrated the same API successfully.
