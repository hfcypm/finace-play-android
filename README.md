# finace-play-android

Android port of [hfcypm/fiance-play](https://github.com/hfcypm/fiance-play) — a personal finance
data terminal (A-share / index / fund / futures / options / HK IPO / news / specials).

The whole product surface of the Web app is reproduced 1:1 in native Android:

- **Pages**: dashboard, market board (~1000/page) & watchlist, stock detail (7 tabs:
  quote/fund-flow/valuation/financials/news/high-frequency/anomaly), indices & index detail,
  funds (10 tabs incl. holdings, allocation, managers, diagnostics, strategy backtest),
  futures & options (+detail), specials (11 tabs: limit pools, ladder, dragon-tiger, hot
  ranks, abnormal, auction, chip shape, turnover prediction), news center (7×24 flash with
  seq-cursor paging, topics, events, notices + PDF), A-share & HK IPO, data dump
  (presigned links), API browser (130 endpoints), settings.
- **Data layer**: same 130 GET endpoints, same envelope (`{code,message,data,request_id}`),
  same proxy admission rules (param whitelist, 300/min budget, 45–50s timeout, retry ×1),
  same cache tiers (12h / 1h / 5min / 15s) and market-session polling throttle.
- **No fake data**: missing values render as `--`; restricted endpoints (`code 2004`) surface
  the real error state instead of placeholder numbers.
- **Preferences 1:1 with Web localStorage semantics**: theme (`terminal_theme`, dark default),
  font scale (`terminal_font_size`: 0.9/1.0/1.1/1.2), watchlist (`terminal_watchlist`).
  The API key is session-only (memory), exactly like the Web client.

## Tech / architecture

Pure **Java 17 + XML/ViewBinding** — no Kotlin, no Hilt, no Room — mirroring
[android-play-java](https://github.com/hfcypm/android-play-java):

| Module | Role |
|---|---|
| `:app` | Application, launcher shell, manifest (all activities registered here) |
| `:core:config` | Immutable pure-JVM host configuration (logger, time source, debug mode) |
| `:core:kernel` | Neutral state, request limiter and diagnostics contracts (legacy Finance compatibility types retained) |
| `:core:store` | Host-configured bounded DataStore, TTL, request coalescing and invalidation |
| `:core:router-*` | Optional NavCore annotations, compiler and Android runtime |
| `:core:runtime` | Lifecycle-aware scheduling primitives with host-injected policies |
| `:core:uikit` | Domain-neutral rows and chart Views (RecyclerView, line, candle, sparkline, donut) |
| `:core:network-core` | Backend-neutral HTTP request/response, transport and cancellation contracts |
| `:core:network-okhttp` | Optional asynchronous OkHttp adapter for network-core |
| `:sample:host` | Independent Android consumer app proving framework adoption without finance modules |
| `:core:common` | Endpoint catalog (130), formatting, errors, cache policy, calendar |
| `:core:model` | 1:1 response normalizers per domain |
| `:core:network` | Product-bound `FinanceApiClient` (admission/budget/transport/retry) and finance API rules |
| `:core:data` | Per-domain repositories returning `LiveState`, board paginator, notice-PDF client, `AppServices` locator |
| `:core:datastore` | `FinancePrefs` (theme/font/watchlist/base-url/RPM) |
| `:core:designsystem` | Colors/themes/dimens/drawables |
| `:core:ui` | `FinanceActivity`, `SectionView` live-state panels, charts and product navigation |
| `:feature:*` | dashboard / market / stock / indices / fund / derivatives / specials / news / meta |

`./gradlew verifyArchitecture` enforces the module boundaries above.

Full architecture reference — module map, runtime data flow, network/cache contracts, secret
handling, testing layout, iteration history and known debt — lives in
[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) (theme implementation & switching:
[docs/THEME.md](docs/THEME.md)). Recent architecture iterations: typed endpoint
cache tiers + network-responsibility split, lifecycle-aware polling, ViewModel+UiState rollout
on the fund and stock pages, Aliyun Maven mirrors ahead of the official repositories, and the
P0–P2 hardening round (diagnostics logging and structured errors, container-based composition
with bounded executors and credential-scoped LRU caching, DiffUtil lists, deep links, and a
release build that excludes the embedded-key material and applies R8).

## Framework direction

This repository is being evolved into a reusable Android foundation. The product-specific app remains the integration host; reusable capabilities are extracted behind explicit module boundaries and host-supplied policies.

- Consolidated framework architecture: [docs/FRAMEWORK_ARCHITECTURE.md](docs/FRAMEWORK_ARCHITECTURE.md)
- Android CI learning guide: [docs/ANDROID_CI_GUIDE.md](docs/ANDROID_CI_GUIDE.md)
- ViewBinding setup and practice guide: [docs/VIEW_BINDING_GUIDE.md](docs/VIEW_BINDING_GUIDE.md)
- Framework architecture and migration plan: [docs/ANDROID_FRAMEWORK_BLUEPRINT.md](docs/ANDROID_FRAMEWORK_BLUEPRINT.md)
- Module reuse tiers and integration guidance: [core/REUSE.md](core/REUSE.md)
- Detailed new-project migration and integration guide: [core/NEW_PROJECT_INTEGRATION.md](core/NEW_PROJECT_INTEGRATION.md)
- Independent consumer sample: [sample/README.md](sample/README.md)
- Public API review: [docs/FRAMEWORK_PUBLIC_API_REVIEW.md](docs/FRAMEWORK_PUBLIC_API_REVIEW.md)
- Release, SemVer, SBOM and dependency security policy: [docs/FRAMEWORK_RELEASE_POLICY.md](docs/FRAMEWORK_RELEASE_POLICY.md)
- Maven publication and release workflow: [docs/FRAMEWORK_PUBLISHING.md](docs/FRAMEWORK_PUBLISHING.md)

The independent host sample depends only on `:core:config`, `:core:runtime`, and `:core:uikit`; it does not depend on finance repositories, endpoint catalogs, business models, or feature modules.

```bash
./gradlew verifyArchitecture
./gradlew :core:config:test :core:runtime:test
./gradlew :core:network-core:test :core:network-okhttp:test
./gradlew :sample:host:assembleDebug :sample:host:lintDebug :core:uikit:lintDebug
./gradlew publishFrameworkToBuildRepository
```

## Build

Requires JDK 17 and Android SDK 35 (compile/target), minSdk 26.

```bash
./gradlew :app:assembleDebug   # debug APK
./gradlew testDebugUnitTest :core:common:test :core:model:test
./gradlew :app:lintDebug
```

CI (`.github/workflows/ci.yml`) verifies architecture boundaries, all ten Maven publications, direct and resolved dependency graphs, the committed public API baseline, three independent Maven consumers, JVM tests, Android Lint, R8/minified Release consumer builds and Debug APKs. GitHub-hosted CI does not boot Android Emulator; the minified consumer instrumentation smoke test must be run on a connected physical device and recorded using [docs/ANDROID_DEVICE_ACCEPTANCE.md](docs/ANDROID_DEVICE_ACCEPTANCE.md).

All builds sign with the fixed debug keystore committed at `keystore/debug.keystore`
(public debug-only key, passwords `android`) so CI artifacts always carry the same
signature and can overwrite-install each other. Switching from the old ephemeral CI
debug keys requires a one-time uninstall of the previously installed build; after that,
installs overwrite cleanly. Replace with your own release keystore before publishing —
never commit a real release key.

## Configuration

Server base URL and requests-per-minute are persisted in Settings (`/settings` equivalent);
the API client key is kept in memory only for the current process. The built-in default base
URL is the official public API host `https://fuyao.aicubes.cn` (wired in `ApiSession` and as
the `app/build.gradle` fallback when `finance.local.properties` has no `finance.base.url`);
override it via that local file or the Settings page if you use a different deployment.

## Local secrets (never committed)

Copy `finance.local.properties.example` to `finance.local.properties` (gitignored) and fill in
`finance.api.key` (and optionally `finance.base.url`). At build time the values are injected into
`BuildConfig`; at startup `FinacePlayApplication` seeds them into the in-memory session only —
mirroring the Web session-key semantics. CI and other checkouts build without the file: the base URL falls back to the built-in official
default, and startup decrypts the embedded ciphertext key (`EmbeddedKey`, AES-256-CTR + HMAC;
the repo stores ciphertext only) into the memory session when no local key is present. A key
entered on the Settings page also lives in memory only. See the security model in
[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).
