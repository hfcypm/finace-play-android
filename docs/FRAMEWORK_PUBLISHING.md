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

This PR intentionally creates local/CI publications only. It does not configure credentials or upload artifacts externally.


## Isolated consumer verification

The separate Gradle build at `sample/published-host` resolves only Maven coordinates from the generated local repository. CI builds and lints it after publishing. This catches missing AAR/JAR files, invalid POM dependency metadata, and consumer compile failures that an in-repository project dependency would hide.
