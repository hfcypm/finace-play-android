# DataStore to LiveStore Compatibility Audit

> Status: P0/P1 implementation merged to `main` through PR #34; GitHub Actions Run #266 passed.
> Implementation baseline: `main` after PR #33 (`fbc19f9faffe3b5399db0f796c75349042e1cecc`).
> Merge commit: `aad67584318925235519900921f6b54ed4eec4a2`.

## 1. Goal

Move the Finance product's existing cache usage onto the host-neutral `:core:store` engine without breaking public APIs or changing observable Finance behavior.

The migration must preserve the existing `LiveStore` class, constructors, `Fetcher<T>`, `load`, `fetchOnce`, `invalidate`, `invalidateAll`, and `ioExecutor` signatures. Finance repositories and feature ViewModels must not need a coordinated source migration just to change the store implementation.

The intended end state is:

- `DataStore<K,T,E>` owns generic cache mechanics.
- A Finance compatibility facade owns Finance-specific `ApiError`, `LiveState`, `EventLogger`, fallback text, retry classification and prefix-key conventions.
- Existing callers continue to speak `LiveState<T>` and `ApiError`.
- Independent hosts depend only on neutral contracts and never need the Finance facade.

## 2. Current dependency and call-site shape

- `:core:store` publishes both `DataStore<K,T,E>` and the legacy `LiveStore`.
- `LiveStore` currently imports `ApiError`, `LiveState` and `EventLogger`.
- `AppContainer` creates one `LiveStore` and injects it into the Finance repositories.
- `BaseRepository` centralizes keyed `load`, combined loads and one-shot loads.
- `AppContainer.invalidateAll()` and settings flows rely on cache-wide invalidation.
- `LiveStore.invalidate(String)` is prefix invalidation, not exact-key invalidation. This is used as a public semantic contract even though the method name is broad.

Therefore, migrating only the implementation class is feasible in principle, but a drop-in facade must preserve more than the method signatures.

## 3. Behavior compatibility matrix

| Concern | Existing LiveStore behavior | Neutral DataStore behavior | Migration requirement |
|---|---|---|---|
| Cache capacity | Fixed LRU cap of 512 | Host-configured positive capacity | Configure Finance facade with 512 and test eviction parity |
| Keying | String keys; callers include credential scope and request parameters | Generic key type | Keep exact existing key construction |
| Same-key coalescing | One fetch; all pending callbacks receive completion | One fetch; subscriber callbacks receive completion | Preserve and test |
| Fresh cache hit | Returns `LiveState.live`; cached error is not surfaced on this path | Defaults to surfacing retained failure | Finance cache policy opts out; parity test added |
| Failed refresh | Retains prior non-null data and emits stale/restricted state | Retains data and emits stale state with host error | Map `ApiError` and preserve restricted status |
| No-data failure | Uses the first fallback captured by the cache entry / request | Defaults to each subscriber's fallback | Finance facade injects first-subscriber fallback policy; parity test added |
| Null result | A null data field is treated as no reusable cache value | Default policy caches null; hosts can opt out | Finance facade opts out; neutral default remains unchanged; tests added |
| TTL clock rollback | Existing wall-clock subtraction may treat a backwards clock as fresh | Default policy treats rollback as stale | Finance facade injects legacy subtraction policy; parity test added |
| Prefix invalidation | Removes all keys beginning with the supplied prefix | Exact-key and all-entry invalidation only | Add a neutral matching invalidation primitive or a bounded, correct facade index |
| In-flight invalidation | Detaches the old entry; submitted work may still complete for original subscribers | Same detach-without-cancel behavior | Preserve and test |
| Executor rejection | Emits a Finance queue-busy `ApiError`; does not run network work on caller thread | Maps rejected work through host `ErrorMapper` | Map rejection to the existing queue-busy error |
| Other unexpected exceptions | Maps to Finance network error and existing Chinese copy | Host maps exception to `E` | Keep mapping outside generic engine |
| One-shot fetch | No cache; callback receives Finance `LiveState` | No cache; caller supplies fallback and receives `DataState` | Preserve null fallback and error mapping |
| Diagnostics | Finance event names, key hashes and error-kind detail | Host-provided diagnostics callbacks | Adapt without putting Finance strings in neutral module |
| Callback executor | Main executor is host-injected; callbacks are posted through it | Callback executor is host-injected | Preserve callback thread and document rejection behavior |

## 4. Required design decisions before implementation

### 4.1 Prefix invalidation

Do not emulate prefix invalidation with an unbounded side map. That would create a second cache index with its own retention and concurrency bugs.

Preferred option: add a generic `invalidateMatching(Predicate<? super K>)` operation to `DataStore`. The implementation must:

1. Snapshot key/entry pairs under the entry-map lock.
2. Evaluate the host predicate outside internal locks.
3. Remove only if the current mapping still points to the snapshotted entry, so a concurrent replacement is not accidentally removed.
4. Document that in-flight work is detached, not cancelled.
5. Test prefix matching, concurrent replacement, predicate exceptions and LRU interaction.

This is a neutral capability: it does not encode Finance prefixes or string keys.

### 4.2 Null caching policy

Implemented as a host-supplied `CachePolicy<T>`. The default neutral policy continues to cache every successful value, including null, preserving the original DataStore behavior. The Finance facade opts into non-null-only caching. Hosts can choose either behavior without introducing Finance-specific rules into DataStore.

### 4.3 State translation

Implemented by the compatibility facade. It translates neutral statuses into the existing `LiveState` model while preserving:

- `RESTRICTED` mapping when the mapped `ApiError.Kind` is restricted.
- Existing loading flags and timestamps.
- `LiveState.fresh` semantics (only `LIVE` is fresh).
- The distinction between a cached refresh state and a final stale result.
- Existing fallback behavior for coalesced subscribers.

If the neutral callback does not expose enough information to distinguish these cases, extend the neutral contract additively rather than guessing in the Finance facade.

### 4.4 Error and diagnostics policy

The neutral store does not import or construct `ApiError`, Chinese messages, Finance event names, or retry classifications. The Finance facade owns those mappings. A host-neutral `DiagnosticLogger` contract and configurable EventLogger implementation are also available.

The Finance facade owns the mapping:
- Existing `ApiError` passes through unchanged.
- `RejectedExecutionException` maps to the existing queue-busy error.
- Other exceptions map to the existing network fallback error.
- Diagnostics continue to use hashed keys; never log credentials or raw request keys.

### 4.5 Threading and resource ownership

The Finance facade must keep the current injected IO executor and main callback executor behavior. It must not shut down an executor it did not create. The legacy default IO executor remains bounded (4 core / 8 max / 128 queue) and must not fall back to caller-runs behavior.

The neutral store must continue to own no threads.

## 5. Implementation sequence

### P0 — Neutral engine capabilities

- [x] Add generic predicate-based invalidation with race-safe detach semantics.
- [x] Add an explicit generic cache-value policy so hosts can choose whether null results are reusable; retain the original default (null is cacheable).
- [x] Add host-configurable fresh-hit failure exposure and subscriber fallback selection so compatibility adapters can preserve legacy behavior.
- [x] Add deterministic JVM tests for null policy, TTL policy, fresh-hit failure behavior, predicate failures, concurrent replacement and LRU interaction.

### P1 — Finance compatibility facade

- [x] Refactor `LiveStore` internals to delegate to the shared `DataStore` engine through a heterogeneous typed facade (`DataStore<String, Object, ApiError>`).
- [x] Preserve existing public signatures and the 512-entry LRU limit.
- [x] Keep Finance error mapping, restricted-state conversion and EventLogger formatting in the facade.
- [x] Preserve prefix invalidation, in-flight invalidation, null-as-absent, first-subscriber fallback, fresh-hit LIVE state and wall-clock rollback semantics.
- [x] Add parity tests for null results, failed-refresh-then-cache-hit, coalesced fallback, restricted mapping, rejected IO and one-shot failures. Existing callback executor injection remains unchanged.

### P2 — Consumer migration and release proof

- [x] Keep `BaseRepository`, all Finance repositories, `AppContainer` and feature callers source-compatible at source level; no call-site migration was required.
- [x] Retain and extend the existing `LiveStoreTest` suite against the delegated implementation.
- [x] Run Finance repository and feature tests, architecture checks, API compatibility checks and lint in CI for PR #34 (Run #266 passed).
- [x] Rebuild both independent Maven consumers (`published-host` and `minimal-host`) to prove neutral consumers still compile without Finance dependencies.
- [x] Update public API documentation and migration notes alongside the implementation.

## 6. Non-goals

- Do not rename or delete `LiveStore`, `LiveState` or `ApiError`.
- Do not move Finance endpoint, credential-scope or cache-policy logic into `:core:store`.
- Do not migrate all repositories in one change.
- Do not change retry policy, request scheduling, cache TTL values or UI state semantics as incidental refactoring.
- Do not claim that the Framework is production-ready merely because the adapter is implemented.

## 7. Acceptance criteria

The migration was merged in PR #34 after the following acceptance criteria passed:

1. Existing public API compatibility checks pass.
2. Every behavior in section 3 has an explicit parity test or a documented, approved intentional change.
3. The full repository CI passes, including independent Maven consumer validation.
4. No Finance-specific imports or strings are introduced into the neutral `DataStore` implementation.
5. A failed migration can be reverted without changing repository and feature call sites.
