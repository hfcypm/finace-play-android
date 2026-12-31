# core-kernel

```groovy
implementation("io.github.hfcypm.finaceplay:core-kernel:<version>")
```

## Purpose
Shared kernel contracts for state, diagnostics, and request admission. Prefer the neutral APIs for new integrations: DataState<T,E> leaves error meaning to the host; DiagnosticLogger leaves formatting, redaction, storage, and destination to the host; RequestLimiter<E> provides bounded request admission with host-defined failure construction.

## Minimal state use
```java
DataState<String, String> state = DataState.success("ready", System.currentTimeMillis());
if (state.status == DataState.Status.SUCCESS) {
    render(state.data);
}
```

## Contract
- Threading: state values are immutable; logger and limiter callbacks execute on the caller's path unless their host adapter dispatches elsewhere.
- Lifecycle: no Android lifecycle ownership, threads, executors, or global singleton is created.
- Errors: E is host-owned. Kernel does not decide localized messages, retry, authorization, or UI presentation.
- Compatibility: ApiError, LiveState, EventLogger and RequestBudget remain exposed for existing Finance compatibility. They are legacy/product-shaped surfaces; new unrelated hosts should prefer neutral contracts and avoid depending on Finance-specific types.
- Security: diagnostics must redact secrets before forwarding.

## Dependencies and shrinking
JVM module. No reflection-based public entry points; no consumer keep rules are required.
