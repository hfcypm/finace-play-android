# Framework performance baseline

## Purpose

The benchmark project measures repeatable JVM hot paths from the published Maven artifacts rather than project dependencies. It is intended to establish a comparable baseline and expose large regressions; it is not a substitute for Android startup, rendering, memory, or device profiling.

## Benchmarked operations

- Constructing an immutable `FrameworkConfig`.
- Creating a successful immutable `DataState`.
- Building a defensive-copy `NetworkRequest`.
- A fresh `DataStore` cache hit with direct host executors.

The JMH harness records throughput and average time in JSON. CI uploads the result for the exact commit. It deliberately does not enforce a hard numeric threshold: GitHub-hosted runner CPU contention and JVM/host variation make a single absolute threshold noisy and prone to false failures.

## Run locally

From the repository root:

```bash
./gradlew publishFrameworkToBuildRepository
./gradlew -p benchmarks jmh
```

For a release candidate:

```bash
./gradlew publishFrameworkToBuildRepository -PframeworkVersion=1.0.0-rc.1
./gradlew -p benchmarks jmh -PframeworkVersion=1.0.0-rc.1
```

The benchmark project resolves only the generated Maven coordinates under `build/framework-repository`. It does not depend on Framework Gradle project paths.

Results are written to `benchmarks/build/reports/jmh/results.json`. Compare results only across the same JDK, benchmark parameters, runner class and artifact version. Keep the JSON artifact with the commit and note the environment when interpreting changes.

## Limits and next evidence

This first baseline covers JVM hot paths. It does not claim Android cold-start, retained heap, allocation rate under UI load, battery impact, or API 26/35 OEM behavior. Those require Android Studio Profiler / Macrobenchmark and physical devices. The release process continues to require the separate physical-device acceptance record.
