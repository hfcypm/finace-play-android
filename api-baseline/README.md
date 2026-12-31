# Framework API Baseline

This directory stores the reviewed public/protected binary API inventory for the ten published reusable Framework artifacts.

## Baseline scope

The baseline is generated from the Maven-published artifacts, not directly from source files:

- `core-config`
- `core-kernel`
- `core-store`
- `core-runtime`
- `core-uikit`
- `core-network-core`
- `core-network-okhttp`
- `core-router-annotations`
- `core-router-compiler`
- `core-router-api`

Each `<artifact>.api` file contains normalized `javap -protected -s -constants` declarations for public and protected classes and members. JVM descriptors are included so changes to erased method/field signatures are visible.

The initial snapshot was generated from the published Framework artifacts by CI run [#52869294909](https://github.com/hfcypm/finace-play-android/actions/runs/52869294909), using PR head commit `ad7a15201a2f5948903bf3daf69fff69bd01da48` (the PR was subsequently merged as main commit `19f08cdf4eee74d585df311395b5d2f560223bc9`). The downloaded artifact contained all ten expected module inventories (79,976 bytes total). Its artifact SHA-256 is `c157b80dad76472839f3768e0e878cc45ac784e666452995930acd1121d3cf56`. The baseline does not authorize a breaking change; it records the current compatibility line.

## CI behavior

CI performs two complementary checks:

1. On pull requests, compare the target branch's published API with the candidate. This detects changes introduced relative to the immediate PR base.
2. Compare the candidate API against the committed files in this directory. This prevents an accidental API removal from becoming silently accepted just because it was merged into main.

New public/protected signatures are reported as notices for review. Removed or changed signatures fail the baseline check. A breaking change requires an explicit versioning/migration decision; do not regenerate the baseline merely to make CI green.

CI also uploads a `framework-api-baseline-<commit>` artifact containing a freshly generated snapshot for review when an intentional API evolution is proposed.

## Regenerating the baseline

After reviewing an intentional API change and its compatibility/versioning decision, generate the files from the published Maven repository:

```bash
bash scripts/verify-framework-api-compatibility.sh \
  build/framework-repository \
  build/framework-repository \
  --write-baseline api-baseline
```

Review the complete diff in every `.api` file before committing. The command must run after `publishFrameworkToBuildRepository`.

## Limitations

This is a JVM-visible signature baseline, not a complete semantic compatibility proof. It does not fully capture:

- Kotlin metadata and source-level nullability contracts;
- runtime behavior, threading, lifecycle ownership or cancellation semantics;
- Android manifest/resource compatibility and consumer R8 rules;
- reflective/service-loaded entry points and generated runtime registrations;
- dependency graph or transitive dependency compatibility.

Those surfaces remain covered by dedicated tests, publication checks, consumer builds and code review. Do not treat a passing API baseline as proof that every integration behavior is backward compatible.
