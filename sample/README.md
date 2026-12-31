# Independent Android host sample

This app intentionally contains no finance feature, repository, endpoint, model, preference,
or application-level service locator.

It demonstrates the smallest supported integration:

- :core:config — immutable, platform-neutral host configuration.
- :core:runtime — lifecycle-aware scheduling with host-supplied policies.
- :core:uikit — domain-neutral sparkline View; the host supplies primitive values and owns presentation data.
- ComponentActivity — the host retains ownership of its Activity and Android lifecycle.

Build it with:

```bash
./gradlew :sample:host:assembleDebug
./gradlew :sample:host:lintDebug
```

This is an integration fixture, not a claim that every Android app can migrate without adapting
its minSdk, Gradle/AGP version, lifecycle and dependency constraints.


## Published Maven consumer

`published-host/` is a separate Gradle build, not an included project module. CI first publishes the framework artifacts into the root build's local Maven repository, then builds this consumer using Maven coordinates only:

```bash
./gradlew publishFrameworkToBuildRepository
./gradlew -p sample/published-host assembleDebug lintDebug
```

It validates that a host can resolve the published config, runtime, UI Kit and network artifacts without `project(...)` dependencies. This is a local/CI publication integration test; it is not a public Maven release.

## One-module-only consumer

`config-only-host/` is a third standalone Gradle build. It consumes only the published
`core-config` Maven artifact, builds both Debug and minified Release variants, and checks
the resolved release runtime classpath so no other Framework artifact can enter transitively.

```bash
./gradlew publishFrameworkToBuildRepository
./gradlew -p sample/config-only-host assembleDebug assembleRelease lintDebug lintRelease verifySingleFrameworkModule
```

This proves one-module dependency selection at build time. The published Maven consumer separately runs a minified Release instrumentation smoke test on Android emulator API 26 and 35.

## Module-level adoption guides

Each of the ten published Framework modules now has a focused guide in its own directory:

- core/config/README.md
- core/kernel/README.md
- core/store/README.md
- core/runtime/README.md
- core/uikit/README.md
- core/network-core/README.md
- core/network-okhttp/README.md
- core/router-annotations/README.md
- core/router-compiler/README.md
- core/router-api/README.md

Each guide includes the Maven dependency, a minimal Java integration, and the host-owned threading, lifecycle, cancellation, error, security and R8 responsibilities relevant to that module.
