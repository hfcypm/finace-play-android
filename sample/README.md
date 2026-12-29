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
