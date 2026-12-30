# Framework Public API Compatibility

## Purpose

A reusable Framework is consumed by applications outside this repository. A change that compiles inside this monorepo can still break a host application that was compiled against an earlier AAR/JAR. This check compares the actual published artifacts from the pull request's base revision with the candidate artifacts.

## What CI checks

For the ten published Framework modules, CI:

1. Checks out the PR base revision into a separate working directory.
2. Publishes the base revision and the candidate revision to separate local Maven repositories.
3. Extracts `classes.jar` from Android AARs and uses the JVM class files from JARs.
4. Uses JDK `javap` to inventory public and protected class declarations, constructors, methods, fields, JVM descriptors, generic signatures and compile-time constants.
5. Fails when an existing public/protected signature disappears or changes.
6. Reports newly added public/protected signatures as review notices. Additions are normally compatible, but still require API design review.

The comparison covers:

- `:core:config`
- `:core:kernel`
- `:core:store`
- `:core:runtime`
- `:core:uikit`
- `:core:network-core`
- `:core:network-okhttp`
- `:core:router-annotations`
- `:core:router-compiler`
- `:core:router-api`

The list is deliberately explicit. When a new module becomes a published Framework artifact, add it to the comparison script and publication checks in the same change.

## Compatibility policy

Within the current `0.x` compatibility line, treat published public/protected APIs as host contracts:

- Prefer adding overloads or new types instead of changing existing signatures.
- Deprecate an API before removing it; document the replacement and migration path.
- Do not change parameter/return types, visibility, inheritance contracts or public constants casually.
- If a breaking change is unavoidable, document the reason, affected modules, migration steps and versioning decision in the PR. A deliberate major-version migration is preferable to silently breaking existing hosts.
- Review every reported API addition for naming, ownership, nullability, threading, lifecycle, cancellation and error semantics.

## Scope and limitations

This is a JVM binary-signature compatibility gate, not a complete semantic compatibility proof.

It does not currently guarantee:

- behavioral compatibility or unchanged business semantics;
- source compatibility for every Java/Kotlin compiler edge case;
- runtime behavior of reflection, generated code or ServiceLoader;
- nullability and threading semantics expressed only through annotations or documentation;
- resource, Manifest, XML styleable or Android component compatibility;
- compatibility with a released artifact older than the PR base revision.

The comparison is against the PR base revision. A future release process should also compare against the latest published release/tag, so changes already merged into the base branch cannot silently become breaking changes for existing external consumers.

## Local usage

The script accepts two Maven repository directories:

```bash
bash scripts/verify-framework-api-compatibility.sh \
  /path/to/base/build/framework-repository \
  /path/to/candidate/build/framework-repository
```

Both repositories must first be populated by `publishFrameworkToBuildRepository`. The Android SDK platform configured in CI (currently API 35) and JDK 17 are required.

The CI job performs both publications from the exact PR base and candidate revisions. It does not rely on a checked-in generated snapshot, so the baseline cannot become stale independently of the branch being reviewed.
