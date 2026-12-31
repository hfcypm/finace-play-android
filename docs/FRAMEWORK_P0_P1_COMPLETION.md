# P0/P1 Framework Hardening

> Status: merged to `main` through PR #34. The combined CI and public API compatibility gate passed in Run #266.
> Merge commit: `aad67584318925235519900921f6b54ed4eec4a2`.
> Implementation branch baseline: `fbc19f9faffe3b5399db0f796c75349042e1cecc`.

## Scope delivered

This change completes the planned P0 neutral-engine work and P1 compatibility/boundary work in one review unit. It is additive where practical and keeps existing Finance-facing call sites unchanged.

### P0 — Store engine and migration

- `DataStore.invalidateMatching(Predicate<? super K>)` performs a key/entry snapshot, evaluates host code outside internal locks, and removes only mappings whose entry identity has not changed.
- `DataStore.CachePolicy<T>` controls whether a successful value is cacheable and how TTL freshness is evaluated. The original default is preserved: null is cacheable and a clock rollback is stale.
- `CachePolicy.exposeFailureOnFreshHit()` controls whether a retained refresh failure is surfaced when the value remains fresh. The default preserves DataStore's existing stale-on-hit behavior.
- `DataStore.FallbackPolicy<T>` controls no-data failure fallback selection. The default remains per-subscriber.
- Tests cover null caching defaults and opt-out, host-defined null caching, TTL clock rollback, fresh-hit failure exposure, matching invalidation, predicate exception atomicity, concurrent replacement and LRU recency.

### P1 — Finance compatibility facade

The existing `LiveStore` public class is now a facade over the shared DataStore engine. Existing constructors, method signatures, callback types, IO executor injection, 512-entry capacity and repository call sites remain unchanged.

The facade explicitly opts into the old Finance semantics:

- Null results are not retained.
- Prefix invalidation delegates to the neutral predicate invalidation API.
- A cache hit after a failed refresh is surfaced as `LiveState.LIVE`, matching the old implementation.
- Coalesced no-data failures use the first subscriber's fallback, matching the old cache entry behavior.
- Wall-clock rollback freshness uses the old subtraction rule.
- Existing `ApiError`, restricted-state mapping, Chinese fallback copy and hashed diagnostics stay outside the generic DataStore engine.
- In-flight invalidation detaches the old entry but does not cancel already submitted work.

The adapter uses `DataStore<String, Object, ApiError>` internally because the public legacy `LiveStore` accepts heterogeneous value types across keys. The cast is isolated at this compatibility boundary; new consumers should use a correctly typed `DataStore<K,T,E>` instance.

The existing LiveStore test suite is retained and extended with migration-parity tests for null results, first-subscriber fallback, fresh-hit state and restricted errors.

### P1 — Kernel semantic boundary

The neutral contracts are:

| Contract | Responsibility |
|---|---|
| `DataState<T,E>` | Generic asynchronous data state; the host owns the error type and presentation mapping. |
| `RequestLimiter<E>` | Fixed-window scoped request limiting with injected clock, window, capacity and host failure factory. |
| `DiagnosticLogger` | Minimal host-owned diagnostic sink contract. |
| `DataStore<K,T,E>` | Cache/coalescing mechanics with host-owned executors, clock, errors, cache policy, fallback policy and diagnostics. |

The existing `ApiError`, `LiveState`, `EventLogger` and `RequestBudget` names remain available for compatibility. Their documentation now identifies their Finance-specific defaults and intended legacy role. `RequestBudget` delegates its counting algorithm to neutral `RequestLimiter`; `EventLogger.asDiagnosticLogger()` exposes the neutral `DiagnosticLogger` adapter and allows a host to configure retention, timezone and clock. Generic Framework code should not depend on Finance error classification or UI presentation.

This is an additive semantic separation, not a destructive package move. Removing legacy types from the published kernel artifact would be a breaking API change and is deliberately not bundled into this migration.

### P1 — Network and runtime boundaries

- `:core:network-core` and `:core:network-okhttp` remain separate. The core transport contract is backend- and HTTP-client-neutral; OkHttp is an optional adapter. Retry execution and policy remain host-owned.
- `PollingController.scheduleClock(Consumer<String>, interval)` exposes clock ticks without requiring a TextView. The old `startClock(TextView)` method remains as a deprecated convenience adapter.
- Lifecycle, scheduler, interval, formatter and time-source injection remain explicit. The runtime does not own the host lifecycle or create a hidden global scheduler.

## Compatibility and non-goals

- No Finance repository, ViewModel or Activity call site is changed.
- No Finance endpoint, credential, response-envelope or cache-key rule is added to DataStore or network-core.
- No default null behavior of the existing neutral DataStore is changed.
- No public legacy type is removed or renamed.
- This change does not claim the Framework is release-ready. PR #35 subsequently adds a one-module-only external consumer with a minified Release build (CI Run #269 passed). Remaining work includes the supported toolchain matrix, API/release governance and a complete external-host lifecycle/device smoke test.

## Follow-up P0 — durable public API compatibility

PR #36 adds a committed API-baseline workflow on top of the existing PR-base compatibility comparison:

- Generate the inventory from published Maven JAR/AAR artifacts rather than source-file guesses.
- Record public/protected JVM declarations and descriptors for all ten reusable Framework artifacts.
- Fail CI when a committed signature is removed or changed.
- Report additive API changes for human review.
- Upload a generated baseline snapshot as a workflow artifact so the initial inventory can be reviewed before it is committed.

The initial baseline is a bootstrap step and is not considered complete until the generated inventory has been reviewed and added under `api-baseline/`. The checker does not claim to cover Kotlin metadata/nullability, Android resources/manifests, R8 behavior or semantic compatibility. See [FRAMEWORK_API_COMPATIBILITY.md](FRAMEWORK_API_COMPATIBILITY.md).

## Validation completed

PR #34 was merged after GitHub Actions Run #266 completed successfully (35/35 steps):

1. Public API compatibility check passed.
2. Architecture boundary verification passed.
3. Framework Maven publication checks passed.
4. Both independent Maven consumers (`published-host` and `minimal-host`) built successfully.
5. JVM unit tests passed, including the Finance LiveStore suite.
6. Android Lint and Debug APK assembly passed; Debug APK artifacts were uploaded.

The CI run is the validation evidence; no local Gradle execution is claimed.
