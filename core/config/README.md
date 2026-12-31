# core-config

```groovy
implementation("io.github.hfcypm.finaceplay:core-config:<version>")
```

## Purpose
Host-owned, immutable configuration contracts. The module does not read Android Context, an Application singleton, product preferences, or a network client.

## Minimal use
```java
FrameworkConfig config = FrameworkConfig.builder()
    .debug(BuildConfig.DEBUG)
    .logger((level, tag, message, error) -> {
        // Route to the host logger after redacting credentials and personal data.
    })
    .timeSource(System::currentTimeMillis)
    .build();
```

## Contract
- Threading: the value object is immutable; Logger and TimeSource implementations are invoked on the thread chosen by the caller.
- Lifecycle: the host owns the config instance and its adapters. The module creates no threads and registers no global state.
- Errors: Logger failures are host implementation failures; this module does not swallow or translate them.
- Defaults: debug is false, logger is no-op, clock is System.currentTimeMillis.
- Security: never log tokens, secrets, full authorization headers, or personal request payloads.

## Dependencies and shrinking
JVM artifact; no Android runtime dependency. No reflective entry points or consumer keep rules are required. See the generated API baseline for the exact supported surface.
