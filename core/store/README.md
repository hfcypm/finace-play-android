# core-store

```groovy
implementation("io.github.hfcypm.finaceplay:core-store:<version>")
```

## Purpose
Bounded in-memory cache, TTL reuse, same-key request coalescing, and explicit invalidation. It does not own threads, persistence, retry policy, or domain error meaning.

## Minimal use
```java
ExecutorService io = Executors.newFixedThreadPool(2);
Executor callbacks = command -> new Handler(Looper.getMainLooper()).post(command);
DataStore<String, String, String> store = new DataStore<>(
    io, callbacks, DataStore.TimeSource.system(), 64,
    Throwable::getMessage, DataStore.Diagnostics.noop());
store.load("profile:42", "loading", 30_000L,
    () -> repository.fetchProfile("42"), false,
    state -> render(state));
// On logout/account switch, invalidate affected keys or call invalidateAll().
```

## Contract
- Threading: Fetcher runs on the injected IO executor; callbacks are dispatched on the injected callback executor. The host owns both executors and their shutdown.
- Lifecycle: the store does not observe Android lifecycle and does not cancel already-submitted work on invalidation. The host must scope stores and keys to account/tenant boundaries.
- Errors: ErrorMapper converts fetch/executor exceptions to host type E. Rejected executor submissions are mapped through the same error contract.
- Cache: capacity must be positive; TTL and cache/fallback policies are explicit. Default policy caches successful values (including null); review the chosen policy for your data.
- Invalidation: invalidate(key), invalidateAll(), and invalidateMatching(predicate) detach cache entries; in-flight work already submitted may still notify its original subscribers.
- Security: do not use this in-memory cache as encrypted persistence for secrets.

## Compatibility
The legacy LiveStore adapter remains for Finance callers. New hosts should use DataStore<K,T,E> and avoid Finance ApiError/LiveState coupling.

## Dependencies and shrinking
JVM artifact; no Android or reflective dependency. No consumer keep rules are required.
