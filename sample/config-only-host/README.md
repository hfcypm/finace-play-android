# Config-only Framework Consumer

This is a standalone Android Gradle build that consumes exactly one published Framework artifact: `core-config`.

It is intentionally independent from the root Gradle project and uses a Maven coordinate rather than `project(...)`. The host keeps ownership of its Activity, lifecycle, UI, logger and time source.

## What this proves

- A host can adopt `core-config` without adopting `core-kernel`, `core-store`, `core-runtime`, UIKit, networking or NavCore.
- The published `core-config` artifact is usable from a separate Android application.
- The release variant is minified and resource-shrunk.
- `verifySingleFrameworkModule` inspects the resolved release runtime artifacts and fails if another Framework artifact is present.

This is a dependency-boundary and build integration proof, not a device-runtime compatibility matrix.

## Build

From the repository root:

```bash
./gradlew publishFrameworkToBuildRepository
./gradlew -p sample/config-only-host :app:assembleDebug :app:assembleRelease :app:lintDebug :app:lintRelease :app:verifySingleFrameworkModule
```
