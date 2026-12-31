# Android Physical-Device Acceptance

## Purpose

This checklist covers runtime validation that is not executed by the repository's GitHub-hosted CI. The GitHub runner is used for build-time and static quality gates; it is not treated as a reliable Android Emulator host.

The acceptance test installs and runs the minified Release variant of the independent Maven consumer. It verifies that the published Framework artifacts can be consumed by an external Android application, that R8 preserves generated NavCore route registration, and that the host Activity can move through lifecycle states.

## 1. Prerequisites

- macOS with the repository checked out at the commit under test.
- JDK 17 and the Android SDK installed.
- A physical Android device with USB debugging enabled.
- Android API 26 or newer. For the documented compatibility matrix, use API 26 as the minimum-level device and API 35 as the reference device when available.
- The device is trusted by the Mac and visible to ADB.
- No production signing key is required: this sample consumer uses the debug signing config for its minified Release test APK only.

Verify the device connection:

```bash
adb devices -l
adb shell getprop ro.build.version.sdk
adb shell getprop ro.product.manufacturer
adb shell getprop ro.product.model
```

If more than one device is connected, select the intended serial with `adb -s <serial>` for inspection and disconnect other devices before invoking Gradle, or use the appropriate Gradle device targeting configuration.

## 2. Build the Framework Maven artifacts

From the repository root:

```bash
./gradlew publishFrameworkToBuildRepository
```

For a release candidate, use the exact candidate version consistently:

```bash
./gradlew publishFrameworkToBuildRepository -PframeworkVersion=1.0.0-rc.1
```

The independent consumer resolves the local Maven repository configured by its settings. Do not replace the Maven coordinates with project dependencies: the purpose is to test the published artifacts.

## 3. Run the minified Release instrumentation test

For the default development version:

```bash
./gradlew -p sample/published-host connectedReleaseAndroidTest --stacktrace
```

For a release candidate:

```bash
./gradlew -p sample/published-host connectedReleaseAndroidTest -PframeworkVersion=1.0.0-rc.1 --stacktrace
```

The `release` build type has R8 minification and resource shrinking enabled. The test runner is configured to execute `PublishedHostReleaseSmokeTest` against that Release variant.

A passing run should establish that:

1. The consumer app installs and launches on the connected device.
2. The generated NavCore internal and host route roots are registered.
3. The expected published-host route remains discoverable after R8.
4. The Activity can move through CREATED and RESUMED lifecycle states without crashing.

A successful Gradle build alone is not a device test. The `connectedReleaseAndroidTest` task must actually execute and finish successfully.

## 4. Evidence to retain

Record the following for each tested device:

| Field | Value |
|---|---|
| Repository | `hfcypm/finace-play-android` |
| Commit SHA | Exact tested commit |
| Framework version | Exact Maven version |
| Test date | Local date and time |
| Tester | Person who ran the test |
| Device manufacturer / model | From ADB |
| Android version / API level | From ADB |
| Build variant | `release` (minified + resource-shrunk) |
| Command | Exact Gradle command |
| Result | PASS / FAIL |
| Failure details | Logs, stack trace, screenshots if relevant |
| Evidence URL | HTTPS link to retained record or CI/local test log |

Do not mark API 26/35 coverage complete unless the corresponding API levels were actually tested. If only one device is available, record the exact coverage and leave the other matrix row open.

## 5. Release decision

Before dispatching **Framework Release**:

- Confirm the tested commit matches the commit being released.
- Confirm the tested Maven version matches the release candidate version.
- Review the complete instrumentation test result, not only the build result.
- Record any untested Android API levels and OEM/device limitations.
- Store the acceptance record at a stable HTTPS location accessible to the release reviewers.
- Supply that HTTPS URL to the required `device_acceptance_evidence` input in the manual release workflow.

The workflow checks that an HTTPS URL was supplied. It does not crawl the link, authenticate the result, or independently prove the test passed. The release owner remains responsible for reviewing the evidence and authorizing publication.

## 6. Troubleshooting

- **No devices found:** check USB cable, USB debugging, device authorization and `adb devices -l`.
- **AAR metadata / desugaring failure:** verify the consumer's Core Library Desugaring version meets the minimum required by the published AAR. The published-host consumer currently uses `desugar_jdk_libs:2.1.5`.
- **Install or launch failure:** inspect the connected test output and device logcat; preserve the first causal exception.
- **Route not found after minification:** verify the published `core-router-api` AAR contains its consumer ProGuard rules and that both generated roots are registered before NavCore initialization.
- **Lifecycle assertion failure:** preserve the test report and logcat; do not mark the device check as passed based only on a successful APK build.

Never disable minification, resource shrinking, the instrumentation assertion, or the published Maven dependency path merely to make this acceptance check green.
