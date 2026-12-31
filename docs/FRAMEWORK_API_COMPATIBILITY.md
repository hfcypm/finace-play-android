# Framework Public API Compatibility Policy

## Why a baseline exists

A reusable Framework is consumed by applications outside this repository. Once a public class or method is published, an unrelated host may compile against it. Removing or changing that signature can break a host even when the Finance application still builds.

The repository therefore treats published public/protected JVM signatures as a compatibility contract. The committed snapshot lives in [`api-baseline/`](../api-baseline/README.md).

## What CI checks

The CI job publishes all ten reusable modules into an isolated local Maven repository, then performs two checks:

- **PR-base comparison:** builds the PR base revision and candidate revision, then detects removals or signature changes introduced by that PR.
- **Committed-baseline comparison:** compares the candidate publication with the reviewed API inventory committed in `api-baseline/`. This is the durable guard across successive merges.

The checker fails when an existing public/protected signature disappears or changes. Additions are reported for review because a new public method can still introduce long-term maintenance obligations even when it is binary-compatible.

## Change policy

### Additive change

Before adding a public API:

1. Confirm an existing host-owned interface or adapter cannot solve the problem.
2. Document nullability, mutability, threading, lifecycle ownership, cancellation and error behavior.
3. Add unit tests and an independent consumer example when the API is intended for host adoption.
4. Review the generated API diff and update the baseline in the same PR only after approval.

### Potentially breaking change

Do not delete, rename, narrow visibility, change parameter/return descriptors, or alter a public/protected contract casually.

Prefer this sequence:

1. Add the replacement API.
2. Keep the old API as a deprecated compatibility adapter.
3. Document migration steps and a deprecation window.
4. Schedule removal for a deliberate major-version compatibility break.
5. Update the baseline only as part of that reviewed versioning decision.

### Baseline update

A baseline update is not a mechanical CI repair. The reviewer must inspect every changed signature and confirm that the change is intentional. The generated API artifact is available from the CI run as `framework-api-baseline-<commit>`.

Generate locally only after publishing the artifacts:

```bash
./gradlew publishFrameworkToBuildRepository
bash scripts/verify-framework-api-compatibility.sh \
  build/framework-repository \
  build/framework-repository \
  --check-baseline api-baseline
```

To intentionally regenerate after review:

```bash
bash scripts/verify-framework-api-compatibility.sh \
  build/framework-repository \
  build/framework-repository \
  --write-baseline api-baseline
```

## Scope and known limitations

The baseline is based on `javap -protected -s -constants` output from published JAR/AAR classes. It covers public/protected JVM declarations and JVM descriptors for the ten reusable artifacts.

It does not fully encode Kotlin metadata/nullability, annotations that are not visible in the selected dump, Android resources/manifests, consumer R8 rules, dependency graph changes, or behavioral contracts. Separate checks and documentation remain required for those areas. A passing baseline is necessary but not sufficient for a production release.
