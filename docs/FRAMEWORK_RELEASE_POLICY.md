# Framework Release and Versioning Policy

## Version format

Use Semantic Versioning: MAJOR.MINOR.PATCH, with optional pre-release/build metadata.

- MAJOR: incompatible public API or behavioral contract change; publish migration notes and a deprecation/removal plan.
- MINOR: backward-compatible public capability or API addition.
- PATCH: backward-compatible bug fix or documentation/build correction.
- Pre-release identifiers (for example 1.1.0-rc.1) are allowed for validation. Do not publish a SNAPSHOT as a stable release.

The default local development version remains 0.1.0-SNAPSHOT. Release builds pass an explicit version:
`./gradlew publishFrameworkToBuildRepository -PframeworkVersion=1.0.0`.
Standalone Maven consumers accept the same frameworkVersion property so the release candidate can be tested before remote publication.

## Release gates

A release must be created from a green main commit and pass:
1. Architecture/source isolation and resolved dependency graph checks.
2. Ten Maven publication/POM checks and committed public API baseline comparison.
3. JVM tests, Android lint, strict Kotlin/JSpecify consumer compilation, and independent Maven consumer builds.
4. JMH hot-path benchmark report review from the exact published artifact version; the report is evidence, not a noisy absolute CI threshold.
5. Minified Release consumer build and R8 rule checks in GitHub CI; run the published consumer instrumentation smoke test on a physical Android device and attach the completed [device acceptance record](ANDROID_DEVICE_ACCEPTANCE.md).
6. Review of transitive dependency graph, consumer R8 rules, license inventory, SBOM and vulnerability status.
7. Release notes, checksums, source artifacts and immutable artifact version.

## Remote Maven publication

Remote publication is opt-in. Configure repository secrets in GitHub Actions:
- FRAMEWORK_MAVEN_URL
- FRAMEWORK_MAVEN_USERNAME
- FRAMEWORK_MAVEN_PASSWORD

Also configure repository variables matching the root LICENSE:
- FRAMEWORK_LICENSE_NAME
- FRAMEWORK_LICENSE_URL

The manual Framework Release workflow requires a non-SNAPSHOT semantic version, a main-branch run, and an HTTPS link to the physical-device acceptance record. It runs the release gates, publishes the ten artifacts to the configured authenticated Maven repository, generates a CycloneDX SBOM and checksums, and creates a GitHub release with generated notes. The workflow validates that the evidence link is supplied; the release owner must review the linked record and confirm it covers the exact candidate commit/version.

No repository URL or credential is committed to source. Maven Central publication is not implied: Central additionally requires its current namespace, signing, metadata and portal requirements to be configured and verified.

## License gate

The original Framework code license is not selected by this repository. NavCore's retained Apache-2.0 notices apply to the derived router modules only. The release workflow intentionally refuses remote publication until a repository-level LICENSE file and matching FRAMEWORK_LICENSE_NAME / FRAMEWORK_LICENSE_URL variables are present. The owner-selected license is written into all ten Maven POMs; router POMs additionally retain Apache-2.0 metadata for NavCore-derived source.

## Performance evidence

The JMH project consumes the generated Maven repository and records configuration creation, DataState creation, NetworkRequest construction and DataStore cache-hit measurements. Run it with `./gradlew -p benchmarks jmh -PframeworkVersion=<candidate>`. Review results from a comparable runner; no fixed absolute timing threshold is enforced. Device startup, memory and UI profiling remain part of physical-device validation.

## Dependency security

- Dependabot checks Gradle and GitHub Actions dependencies weekly.
- The OSV Scanner workflow builds the ten published Maven POM manifests and scans their direct/transitive dependency trees on pull requests, main updates and a weekly schedule. A known vulnerability fails the scan.
- Dependabot proposes weekly Gradle and GitHub Actions updates.
- GitHub's native Dependency Review and Gradle dependency submission are also configured, but are gated until repository Dependency Graph support is enabled. Enable Dependency graph and Dependabot alerts in repository settings, then set the repository Actions variable `ENABLE_GITHUB_DEPENDENCY_GRAPH=true` to activate those two workflows.
- The OSV scan is independent of GitHub Dependency Graph and remains active when that repository feature is disabled.
- Review every Dependabot PR, especially Android Gradle Plugin, Gradle Wrapper, AndroidX and router compiler updates; do not auto-merge major toolchain changes.

## Release notes and migration

Each release should state:
- version and source commit;
- added/changed/deprecated/removed public APIs;
- minimum Android/toolchain compatibility;
- dependency and R8/consumer-rule changes;
- migration steps and known limitations;
- SBOM and checksum artifact references.

Use the GitHub-generated PR notes as a starting point, then edit the release description to include compatibility and migration details.


## Physical-device acceptance

GitHub-hosted CI intentionally does not boot an Android Emulator for this repository. The main CI verifies build-time contracts, Maven consumers, R8/minified Release packaging, API compatibility, JVM tests and Android Lint. Before a public release, the release owner must run the published-host instrumentation smoke test on a physical device and retain the result.

Use [ANDROID_DEVICE_ACCEPTANCE.md](ANDROID_DEVICE_ACCEPTANCE.md) for the reproducible procedure and evidence fields. The manual release workflow requires an HTTPS evidence URL; this is an accountability gate, not automated verification of the linked record.
