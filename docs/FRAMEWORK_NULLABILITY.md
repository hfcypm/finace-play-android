# Framework Java nullability contract

## Policy

The published artifacts expose JSpecify 1.0.0 annotations as an API dependency. New host-neutral Java API packages use package-level `@NullMarked`; values that are intentionally optional use explicit `@Nullable` type-use annotations. This gives Kotlin consumers machine-readable nullability rather than relying on Javadoc alone.

The following package families are null-marked:

- `:core:config`
- `:core:kernel` neutral packages: diagnostics, request network limiter, and state
- `:core:store` neutral DataStore package
- `:core:runtime`
- `:core:uikit`
- `:core:network-core`
- `:core:network-okhttp`

## Deliberate legacy exceptions

The following packages are explicitly `@NullUnmarked` rather than making an unsafe claim about a legacy surface that accepts or returns null in compatibility paths:

- Finance compatibility packages retained inside `:core:kernel` and `:core:store`
- NavCore-derived `:core:router-annotations`, `:core:router-compiler`, and `:core:router-api` packages

Existing AndroidX nullability annotations in NavCore are retained. New/modified nullable boundary methods such as `PageParams.read/write` and the navigation result are additionally annotated with JSpecify. A future migration of the vendored router must audit each method and its generated/reflection-driven contracts before changing those packages to `@NullMarked`.

## Important nullable values

- `DataState.data`, `failure`, and `updatedAt` can be null; idle/loading states can carry a null fallback and DataStore intentionally supports successful null values.
- `NetworkRequest.body()` can return null; request builder body and header-map inputs accept null as documented.
- `NetworkResponse` normalizes null headers/body to empty values. `RetryPolicy` permits a null response on transport failure and a null throwable when a response is available.
- UI Kit normalizes nullable row text and chart labels; optional chart datasets, text, callbacks and payloads are explicitly nullable.
- `PollingController` treats optional policies, callback/action inputs, keys and legacy TextView input as nullable; invalid task inputs return a cancelled handle or are ignored as documented.
- `UiRow.payload` is an opaque optional host-owned object.
- `PageParams.read` can return null when extras are missing, mismatched or unsupported.

## Verification

CI runs `scripts/verify-framework-nullability.py` after publishing all ten Maven artifacts. It verifies every Java package has an explicit nullness policy, checks the intended marked/unmarked package inventory, checks key nullable API declarations, and confirms every published POM exposes JSpecify.

CI also compiles `sample/kotlin-host` with Kotlin's strict JSpecify mode against the generated local Maven repository. This is a consumer compile check, not a claim that the legacy `@NullUnmarked` modules have complete Kotlin nullability.

The binary API baseline remains complementary: it tracks JVM signatures, while nullability annotations and package defaults are source/metadata contracts. Review nullability changes independently and do not regenerate the binary baseline merely to silence a failure.
