# Minimal Framework Consumer

This is a second, deliberately different standalone Android Gradle build. It consumes published Maven coordinates from the root build's local Maven repository and never uses project dependencies from the main Gradle build.

## Minimal adoption profile

The app declares only:

- `core-config` for host-provided logging/time/debug configuration.
- `core-network-core` for transport-neutral request/response/cancellation contracts.

It deliberately does **not** declare:

- `core-network-okhttp` — the host supplies a small adapter based on platform `HttpURLConnection`.
- `core-router-api` or `core-router-compiler` — navigation remains host-owned.
- `core-runtime` — lifecycle scheduling is not needed by this consumer.
- `core-uikit` — UI remains native Android Views owned by the host.

The example shows dependency selection and compilation, not a production-ready HTTP client. Real hosts must define TLS, credential, endpoint, redirect, proxy, retry, logging and threading policies.

## Build

From the repository root:

```bash
./gradlew publishFrameworkToBuildRepository
./gradlew -p sample/minimal-host assembleDebug assembleRelease lintDebug lintRelease
```

This consumer complements `sample/published-host`: that host opts into multiple adapters and NavCore, while this one intentionally adopts only two small contracts and supplies its own transport.
