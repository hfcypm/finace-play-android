# DataStore to LiveStore Compatibility Audit

> Status: audit and migration design. This document does not authorize replacing the Finance-facing `LiveStore` yet.
> Baseline: `main` after PR #31 (merge commit `3251453466d1f2bd252bd2576ab487d7732c5160`).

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
| Fresh cache hit | Returns `LiveState.live`; cached error is not surfaced on this path | May return `DataState.stale` when a previous refresh failure is retained | Decide and test explicit compatibility mapping |
| Failed refresh | Retains prior non-null data and emits stale/restricted state | Retains data and emits stale state with host error | Map `ApiError` and preserve restricted status |
| No-data failure | Uses the fallback captured by the cache entry / request | Preserves a fallback per subscriber | Choose an explicit policy; do not silently change UI fallback behavior |
| Null result | A null data field is treated as no reusable cache value | `hasData` tracks presence separately and can cache null | Preserve old null-as-no-cache behavior or document an intentional change |
| TTL clock rollback | Existing wall-clock subtraction may treat a backwards clock as fresh | Neutral store rejects negative age as fresh | Keep the safer neutral behavior unless a tested compatibility need says otherwise |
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

The generic store currently treats a successful null as a present value. Finance's legacy store treats null as absent. Add an explicit cache-value policy only if it remains generic and well documented; do not add Finance-specific null rules to `DataStore`.

The default neutral behavior should remain unchanged for existing consumers. The Finance facade can opt into a non-null caching policy.

### 4.3 State translation

The facade must translate all five neutral statuses into the existing `LiveState` model while preserving:

- `RESTRICTED` mapping when the mapped `ApiError.Kind` is restricted.
- Existing loading flags and timestamps.
- `LiveState.fresh` semantics (only `LIVE` is fresh).
- The distinction between a cached refresh state and a final stale result.
- Existing fallback behavior for coalesced subscribers.

If the neutral callback does not expose enough information to distinguish these cases, extend the neutral contract additively rather than guessing in the Finance facade.

### 4.4 Error and diagnostics policy

The neutral store must not import or construct `ApiError`, Chinese messages, Finance event names, or retry classifications.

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

- [ ] Add generic predicate-based invalidation with race-safe detach semantics.
- [ ] Add an explicit generic cache-value policy so hosts can choose whether null results are reusable; retain the current default.
- [ ] If needed, expose enough callback metadata to distinguish cache-hit state from final refresh completion without embedding product concepts.
- [ ] Add deterministic JVM tests for each new contract and concurrency boundary.

### P1 — Finance compatibility facade

- [ ] Refactor `LiveStore` internals to delegate to `DataStore<String, T, ApiError>` (or a small typed wrapper around it).
- [ ] Preserve all existing public signatures and the 512-entry LRU limit.
- [ ] Keep Finance error mapping, restricted-state conversion and EventLogger formatting in the facade.
- [ ] Preserve prefix invalidation and in-flight invalidation semantics.
- [ ] Add parity tests for every row in the behavior matrix, including null results, failed-refresh-then-cache-hit, per-subscriber fallback, rejected IO, one-shot failures and callback thread delivery.

### P2 — Consumer migration and release proof

- [ ] Keep `BaseRepository`, all Finance repositories, `AppContainer` and feature callers source-compatible.
- [ ] Run the complete existing `LiveStoreTest` suite against the delegated implementation.
- [ ] Run all Finance repository and feature tests, architecture checks, API compatibility checks and lint.
- [ ] Rebuild the independent Maven host to prove neutral consumers still compile without Finance dependencies.
- [ ] Update public API documentation and migration notes only after parity evidence passes.

## 6. Non-goals

- Do not rename or delete `LiveStore`, `LiveState` or `ApiError`.
- Do not move Finance endpoint, credential-scope or cache-policy logic into `:core:store`.
- Do not migrate all repositories in one change.
- Do not change retry policy, request scheduling, cache TTL values or UI state semantics as incidental refactoring.
- Do not claim that the Framework is production-ready merely because the adapter is implemented.

## 7. Acceptance criteria

The migration is ready to merge only when:

1. Existing public API compatibility checks pass.
2. Every behavior in section 3 has an explicit parity test or a documented, approved intentional change.
3. The full repository CI passes, including independent Maven consumer validation.
4. No Finance-specific imports or strings are introduced into the neutral `DataStore` implementation.
5. A failed migration can be reverted without changing repository and feature call sites.
