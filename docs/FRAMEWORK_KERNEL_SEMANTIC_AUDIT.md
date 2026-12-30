# Kernel Semantic Boundary Audit

> Historical baseline: `main` at `c31c18d2c544fee9e506368aeb2d2ddbc0c71d3b` (after PR #28).
> Current implementation: see [FRAMEWORK_P0_P1_COMPLETION.md](FRAMEWORK_P0_P1_COMPLETION.md).
> Status: the additive P0/P1 neutral contracts and Finance compatibility adapters described below have now been implemented; combined CI validation is pending.

## 1. Executive finding

The current Gradle boundary is clean at the project-dependency level: `:core:store` declares `:core:kernel` as its API dependency, and `:core:kernel` has no Gradle project dependency. That is useful, but it does not prove semantic neutrality.

The current kernel contains several APIs whose implementation or defaults encode Finance-product assumptions. Therefore the accurate classification is:

- `:core:kernel` is a JVM-only module with reusable algorithms and data structures, but it is **not yet a fully domain-neutral kernel**.
- `:core:store` has a reusable bounded-cache/coalescing core, but its public and runtime behavior currently depends on Finance-shaped error and state contracts.
- This is a migration risk, not proof that the store cannot be reused. A new host can potentially adapt to the current API, but it would inherit concepts and defaults that should not be part of a general Framework contract.

## 2. Evidence by type

### 2.1 `ApiError` — Finance API classification inside the kernel

File: `core/kernel/src/main/java/com/finaceplay/android/core/common/ApiError.java`

Observed product semantics include:

- Finance-specific envelope codes such as 2001, 2003, 2004, 3001, 3002, 3004, 4001, 5001, 5002 and 5003.
- Message matching for `daily_limited`, Chinese quota messages, `AI` client restrictions and API-Key wording.
- User-facing Chinese messages referring to API Keys,行情 services, instrument availability and Finance permissions.
- `classify(...)` maps a particular backend's status/code/message conventions into `CREDENTIALS`, `RESTRICTED`, `QUOTA`, `RATE`, `TIMEOUT`, `NETWORK`, `CONTRACT` and `REQUEST`.
- `isRetryable()` embeds a retry classification for the product's current error taxonomy.

The enum shape may be useful as inspiration, but the code-to-kind mapping, message parsing, localized messages and retry policy are backend/product policy. A generic kernel should not infer these from arbitrary host responses.

### 2.2 `LiveState` — mostly reusable state shape with a product-specific branch

File: `core/kernel/src/main/java/com/finaceplay/android/core/common/LiveState.java`

Reusable concepts include idle/loading/success/stale/error, cached data preservation, timestamps and callback delivery.

Product coupling includes:

- `Status.RESTRICTED`, whose meaning is tied to API permission and key entitlement.
- A direct dependency on `ApiError` through the public `apiError` field and constructors.
- Factories that turn `ApiError.Kind.RESTRICTED` into the special `RESTRICTED` state.
- Chinese fallback text such as “接口请求失败”.
- The `fresh` property being defined specifically as `status == LIVE`, which should be an explicitly documented freshness contract rather than an implicit universal meaning.

A neutral state contract should carry a host-defined failure value (or a neutral failure abstraction) and should not prescribe what “restricted” means. The Finance UI can map its own permission failure to its own presentation state.

### 2.3 `EventLogger` — concrete diagnostic buffer with host-specific defaults

File: `core/kernel/src/main/java/com/finaceplay/android/core/common/EventLogger.java`

Reusable behavior includes a bounded in-memory event buffer, synchronized access, recent-event retrieval and short hashing.

Host/product assumptions include:

- A hard-coded `Asia/Shanghai` timezone in the event string representation.
- A fixed capacity of 500 events.
- Direct use of `System.currentTimeMillis()` rather than an injected clock.
- Class documentation tied to Finance endpoint paths, API Key redaction and a Finance data-export “运行诊断” screen.
- A concrete implementation rather than a small host-owned logging/diagnostic contract.

A reusable diagnostics component should make clock, zone/formatting and retention policy explicit, or expose only a sink contract and let the host own storage and presentation. Redaction requirements should be documented as a contract, not implied by a generic logger name.

### 2.4 `RequestBudget` — rate-limit algorithm with Finance policy in the kernel

File: `core/kernel/src/main/java/com/finaceplay/android/core/network/RequestBudget.java`

The bounded sliding-window counter is potentially reusable. Its current API/defaults are not neutral:

- It reads the system property `finance.requestsPerMinute`.
- The default error factory constructs Finance `ApiError` values, uses envelope code 4001 and Chinese service-specific messages.
- The injected `ErrorFactory` still returns the concrete Finance `ApiError`, so it does not remove the type dependency.
- The time source and 60-second window are fixed to `System.currentTimeMillis()` and a constant duration.

The counter should be separated from the Finance error mapping and Finance environment property. The host should supply the clock, window/limit policy and over-budget outcome (or consume a neutral result).

## 3. Store-specific coupling

File: `core/store/src/main/java/com/finaceplay/android/core/data/LiveStore.java`

Current direct imports from the kernel are:

- `ApiError`
- `EventLogger`
- `LiveState`

Observed semantic assumptions in the store include:

- `Fetcher.fetch()` throws the Finance `ApiError` type.
- Retryability is read from `ApiError.isRetryable()`.
- Error results are converted to `LiveState.error/stale`, including the special restricted-state mapping.
- Unexpected exceptions become a NETWORK-kind `ApiError` with the hard-coded “行情服务暂不可用” message.
- Rejected IO work becomes a NETWORK-kind `ApiError` with the hard-coded “请求队列繁忙，请稍后重试” message.
- Diagnostics are emitted through the concrete `EventLogger`.

The bounded LRU, same-key request coalescing, TTL reuse and stale-data mechanics are separable from those policies. The store should accept host-defined error conversion and diagnostics, or use a neutral result/failure contract. It must not invent Finance UI copy for an arbitrary host.

## 4. Compatibility and consumer impact

The extraction cannot be treated as a simple package rename:

- `:core:common` re-exports `:core:kernel` with an `api project(":core:kernel")` dependency for existing consumers.
- Finance modules and feature modules use `ApiError` and/or `LiveState` directly; `core:network` calls `ApiError.classify(...)`.
- `:core:store` public signatures expose `ApiError`, `LiveState` and `EventLogger`.
- `RequestBudget` is used by the Finance network stack and its error factory currently exposes `ApiError`.
- The repository has a public API compatibility gate. Moving or changing these public types without a staged compatibility strategy risks breaking already published consumers.

The historical package name `com.finaceplay.android.core.common` is also shared by both generic-looking and Finance-specific types. A package-wide source ban would create false positives; isolation checks must operate on exact types/modules and semantic review.

## 5. Recommended target boundaries

| Concern | Neutral Framework contract | Finance-owned policy/adapter |
|---|---|---|
| Failure | Host-neutral failure/result representation, or host-supplied error type | Envelope codes, API-Key/permission/quota mapping, localized messages, retry classification |
| Data state | Idle/loading/success/stale/error with explicit freshness/timestamp semantics | Restricted/entitlement presentation and Finance UI copy |
| Store | Bounded cache, coalescing, TTL, LRU, executor and callback mechanics | Mapping thrown host errors to state; product-specific diagnostics text |
| Diagnostics | Event sink contract and/or configurable bounded buffer | Finance diagnostic screen, event taxonomy, timezone/display format and redaction policy |
| Rate limiting | Clock-driven bounded window counter returning neutral outcome | Finance RPM property, 4001 mapping and Finance-facing error message |

Do not introduce a large generic abstraction layer merely to satisfy this table. Prefer the smallest interfaces/value objects that allow an unrelated host to provide its own policy.

## 6. Safe migration sequence

### Phase 0 — audit (this change)

- Record exact semantic leakage and affected public APIs.
- Preserve all existing source and binary contracts.
- Do not modify production behavior until the consumer/reference inventory is complete.

### Phase 1 — add neutral contracts alongside legacy APIs

- Introduce a neutral failure/result contract without Finance codes, localized copy or backend parsing.
- Introduce a neutral data-state contract whose states do not encode API-key entitlement.
- Introduce a diagnostic sink/clock abstraction and a configurable bounded buffer only if a consumer actually needs the implementation.
- Extract a clock-driven rate-window counter that returns a neutral decision/result.
- Keep legacy `ApiError`, `LiveState`, `EventLogger` and `RequestBudget` as compatibility facades/adapters. Do not delete or relocate public types in this phase.

### Phase 2 — migrate the reusable store behind compatible overloads

- Add a host-neutral store API or adapter path while preserving the existing constructors and method signatures.
- Remove Finance-specific fallback messages from the new neutral path; require a host-supplied failure mapper or return a neutral failure.
- Keep the existing Finance-facing path delegating to the neutral implementation.
- Add tests for both the new neutral host and the legacy Finance facade.
- Validate a separate consumer using only the published store/kernel artifacts.

### Phase 3 — migrate Finance product modules

- Move Finance envelope parsing, code mapping, retry decisions and localized messages into Finance product/network code.
- Map neutral data states to Finance UI states at the product boundary.
- Configure diagnostics formatting/retention for the Finance app explicitly.
- Replace the Finance `finance.requestsPerMinute` property with product-owned configuration.
- Update call sites incrementally and retain compatibility adapters for the supported deprecation window.

### Phase 4 — deprecate only with evidence

- Publish migration notes and a versioning decision.
- Verify the public API baseline and a previous-version consumer.
- Remove legacy adapters only in an explicitly breaking release after usage and dependency checks.
- Keep the independent Maven host test proving that the neutral store works without Finance modules or Finance types.

## 7. Required tests before implementation can be called complete

- A JVM-only host can use the neutral store with its own error type/message policy and diagnostic sink.
- No Finance error codes, API-Key strings, Chinese Finance copy, endpoint names or Finance system-property names appear in the neutral API/implementation.
- The host controls clock/time behavior in TTL and rate-window tests.
- Store concurrency, invalidation, LRU, TTL, stale fallback and rejected-executor tests pass for both neutral and compatibility paths.
- The legacy Finance app retains current observable behavior during migration.
- Public API compatibility checks pass for non-breaking stages; any breaking change has an explicit major-version/migration plan.
- A one-module consumer resolves only the selected artifact and its intentional transitive dependencies.

## 8. Compatibility decision

**Do not rename or move the existing public classes in this non-breaking migration.** Keep `ApiError`, `LiveState`, `EventLogger` and `RequestBudget` available as legacy Finance compatibility types. New generic consumers should use `DataState<T,E>`, `DiagnosticLogger`, `RequestLimiter<E>` and `DataStore<K,T,E>`. The legacy `RequestBudget` now delegates its counter to `RequestLimiter`; `EventLogger` implements `DiagnosticLogger` and accepts host-configured retention, timezone and clock.


## 9. Phase 1 implementation progress — additive neutral state contract

The first additive kernel contract is now implemented at:

`core/kernel/src/main/java/com/finaceplay/android/core/kernel/state/DataState.java`

It is a generic immutable `DataState<T, E>` with `IDLE`, `LOADING`, `SUCCESS`, `STALE` and `ERROR` states. The host owns the type and meaning of `E`. The kernel does not parse error codes, create user-facing messages, classify retryability or define authorization states.

The new contract intentionally lives in a new package and does not modify or relocate the existing `ApiError`, `LiveState`, `EventLogger` or `RequestBudget` public types. This keeps the first step additive and limits compatibility risk.

A JVM test suite uses a host-defined failure value to verify:
- successful values and freshness metadata;
- preservation of an arbitrary host failure without interpretation;
- stale-data retention after a failed refresh;
- immutable loading-state copies;
- idle/loading states with nullable fallback data.

**Scope limitation:** this does not yet make `:core:store` neutral. The existing `LiveStore` still uses Finance-shaped `ApiError`, `LiveState` and `EventLogger`. The next implementation step is a separate neutral store path or a carefully designed generic engine with a compatibility facade, followed by an independent Maven consumer test. No legacy public API should be removed or changed as part of that step.


## 10. P0/P1 implementation result

The combined P0/P1 branch now implements the planned additive separation:

- `DataStore` provides race-safe predicate invalidation and host-controlled cache value/TTL/fresh-hit/fallback policies. The original neutral defaults are preserved.
- Finance `LiveStore` delegates to the neutral engine while retaining its public API, 512-entry LRU, prefix invalidation, null-as-absent behavior, legacy clock arithmetic, first-subscriber fallback, fresh-hit LIVE mapping, Finance error mapping and diagnostic event names.
- `RequestLimiter<E>` owns the generic fixed-window counting algorithm. `RequestBudget` is now only the Finance configuration/error adapter.
- `DiagnosticLogger` is the host-neutral sink. `EventLogger` implements it and supports host-defined retention, timezone and clock while preserving Finance defaults in its no-arg constructor.
- `PollingController.scheduleClock(Consumer<String>)` provides a widget-neutral clock callback; `startClock(TextView)` remains a deprecated adapter.
- `:core:network-core` remains independent of Finance and OkHttp; `:core:network-okhttp` remains optional.

The old Finance types remain in the kernel artifact solely for compatibility. Removing them from that artifact is a separate breaking-version decision, not a hidden side effect of this migration. See [the P0/P1 completion record](FRAMEWORK_P0_P1_COMPLETION.md) for the exact scope and pending CI gate.
