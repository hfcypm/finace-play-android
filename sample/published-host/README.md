# Published Maven Consumer

This directory is a separate Gradle build. It consumes the Framework through Maven coordinates from the repository's local build repository; it does not use Gradle project dependencies from the main build.

## What this consumer verifies

- Maven resolution of selected Framework AAR/JAR artifacts.
- Host-side Java 17 and core-library desugaring configuration.
- Optional NavCore adoption: runtime and annotation processor are added explicitly.
- Processor-generated route metadata is registered by the host before `NavCore.init(...)`.
- The Release variant runs R8 minification and resource shrinking. NavCore's consumer rules must arrive transitively from the published `core-router-api` AAR; the host rules file intentionally adds no framework-specific keep rules.

## Router integration contract

The annotation processor generates `io.navcore.router.routes.NavCore$$Root$$publishedhost`. The router API module generates its own `NavCore$$Root$$navcoreapi` root, which must be registered first because it contains NavCore's internal services.

The host therefore performs this order:

1. Register the generated `navcoreapi` root.
2. Register the generated host root.
3. Call `NavCore.init(application)`.
4. Verify the route with `NavCore.getInstance().hasRoute("/published/host")`.

This is intentionally explicit host composition. The Framework does not scan or take ownership of the host's Application class.

## Local validation

From the repository root:

```bash
./gradlew publishFrameworkToBuildRepository
./gradlew -p sample/published-host assembleDebug assembleRelease lintDebug lintRelease
```

CI also asserts that the host-specific generated root source exists. A successful Release build proves that the published consumer's R8 configuration can process the combined host and Framework artifacts; it is not a substitute for an instrumented runtime navigation test on a device.
