# finace-play-android

Android port of [hfcypm/fiance-play](https://github.com/hfcypm/fiance-play) — a personal finance data terminal.

This repository is also being evolved into a reusable Android foundation. The product-specific app remains the integration host; reusable capabilities are extracted behind explicit module boundaries and host-supplied policies.

## Framework direction

The frameworkization strategy, module tiers, host integration contract, migration sequence and acceptance criteria are documented in [docs/ANDROID_FRAMEWORK_BLUEPRINT.md](docs/ANDROID_FRAMEWORK_BLUEPRINT.md). Reuse tiers and copy/publish guidance remain in [core/REUSE.md](core/REUSE.md).

## Current architecture

- `:core:config`: immutable, platform-neutral configuration contracts.
- `:core:kernel`: pure-JVM error/state/logging contracts.
- `:core:store`: bounded async cache and request coalescing.
- `:core:runtime`: lifecycle-aware scheduling primitives; policies are supplied by the host.
- `:core:router-*`: NavCore routing API, annotations and compiler.
- `:core:common`, `:core:model`, `:core:network`, `:core:data`: current product's domain and backend implementation.
- `:core:designsystem`, `:core:ui`: Android presentation infrastructure (still being separated from product-specific UI).
- `:feature:*`: product features; these are not framework modules.
- `:sample:host`: independent consumer app with no dependency on finance business modules.

## Build

Requires JDK 17 and Android SDK 35.

```bash
./gradlew verifyArchitecture
./gradlew :core:config:test
./gradlew :sample:host:assembleDebug :sample:host:lintDebug
./gradlew :app:assembleDebug
```

## Frameworkization principles

1. Generic modules must not depend on product names, endpoint paths, business models, or backend error codes.
2. Host-specific behavior is injected through small interfaces at the composition root.
3. Keep existing package/API compatibility while extracting modules; deprecate adapters only after downstream migration.
4. Every extracted module needs isolated tests, a minimal integration sample, and documented Android/Gradle requirements.
5. Do not publish unstable APIs to Maven before a second real host app proves the contract.
