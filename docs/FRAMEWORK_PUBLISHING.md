# Framework Maven publication

## Current local publication contract

- Group: `io.github.hfcypm.finaceplay`
- Default version: `0.1.0-SNAPSHOT`
- Override: `./gradlew publishFrameworkToBuildRepository -PframeworkVersion=0.1.0-alpha01`
- Destination: `build/framework-repository` (generated locally and in CI)
- Android libraries publish the `release` AAR plus sources JAR.
- JVM modules publish the Java component plus sources JAR.
- POM metadata includes artifact name, description and SCM coordinates.
- NavCore artifacts declare Apache-2.0. Original framework modules do not declare a license until the repository owner selects one.

## Consumer examples after a repository is configured

```groovy
implementation("io.github.hfcypm.finaceplay:core-config:0.1.0")
implementation("io.github.hfcypm.finaceplay:core-runtime:0.1.0")
implementation("io.github.hfcypm.finaceplay:core-uikit:0.1.0")
implementation("io.github.hfcypm.finaceplay:core-network-core:0.1.0")
implementation("io.github.hfcypm.finaceplay:core-network-okhttp:0.1.0")
```

NavCore consumers add the compiler to the annotation processor configuration as well as the runtime API:

```groovy
implementation("io.github.hfcypm.finaceplay:core-router-api:0.1.0")
annotationProcessor("io.github.hfcypm.finaceplay:core-router-compiler:0.1.0")
```

## Public release gate

Do not publish to Maven Central / a public Maven repository until all of these are true:

1. The repository owner chooses and adds a license for original finace-play-android code. NavCore's Apache-2.0 license does not cover unrelated modules.
2. At least one independent host outside this repository consumes the published coordinates from a repository, not project dependencies.
3. A binary API baseline is reviewed and checked in; breaking changes increment the major version, compatible additions increment the minor version, fixes increment the patch version.
4. POM dependency scopes, Android minSdk/AGP/Gradle compatibility and consumer ProGuard rules are checked from a clean consumer build.
5. Release notes, sources, licenses, NOTICE files and checksums are attached to the release.

Local/CI publications remain credential-free. The manual .github/workflows/framework-release.yml workflow accepts a SemVer version, reruns release gates, verifies the minified consumer on an Android emulator, generates a CycloneDX SBOM and SHA-256 checksums, and publishes all ten modules to the configured authenticated remote Maven repository. Remote publication requires FRAMEWORK_MAVEN_URL, FRAMEWORK_MAVEN_USERNAME and FRAMEWORK_MAVEN_PASSWORD GitHub Actions secrets, plus FRAMEWORK_LICENSE_NAME and FRAMEWORK_LICENSE_URL repository variables matching the root LICENSE. The owner-selected license is included in all ten POMs; NavCore-derived router POMs retain their additional Apache-2.0 entry. It is restricted to main and rejects SNAPSHOT versions.


## Isolated consumer verification

The separate Gradle build at `sample/published-host` resolves only Maven coordinates from the generated local repository. CI builds and lints it after publishing. This catches missing AAR/JAR files, invalid POM dependency metadata, and consumer compile failures that an in-repository project dependency would hide.

## Release and security governance

See [Framework Release and Versioning Policy](FRAMEWORK_RELEASE_POLICY.md) for SemVer, migration/deprecation windows, release gates, remote repository configuration, SBOM and vulnerability workflow.

The following repository automation is included:
- .github/dependabot.yml — weekly Gradle and GitHub Actions update proposals.
- .github/workflows/osv-scanner.yml — scans generated POM manifests and their Maven dependency trees on PRs, main updates and weekly.
- .github/workflows/dependency-review.yml — optional native GitHub PR dependency review, activated by ENABLE_GITHUB_DEPENDENCY_GRAPH after enabling the repository Dependency Graph.
- .github/workflows/dependency-submission.yml — optional Gradle dependency graph submission to GitHub, activated by the same repository variable.
- .github/workflows/framework-release.yml — manual controlled release workflow.

The OSV scan does not require GitHub Dependency Graph. For GitHub-native dependency review/Dependabot alerts, enable Dependency Graph and Dependabot alerts in repository settings, then set ENABLE_GITHUB_DEPENDENCY_GRAPH=true. The original Framework license remains an owner decision. The release workflow deliberately blocks remote publication until a root LICENSE file and matching license metadata variables exist.
