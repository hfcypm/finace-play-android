# core-router-annotations

```groovy
implementation("io.github.hfcypm.finaceplay:core-router-annotations:<version>")
```

## Purpose
Compile-time route metadata annotations and model types for optional NavCore adoption. This artifact declares routes; it does not generate route tables or perform navigation.

## Minimal use
```java
@Route(path = "/account/profile", name = "Profile")
public final class ProfileActivity extends Activity { }
```

## Contract
- Threading/lifecycle: annotations are compile-time metadata; they do not run in the application process.
- Errors: invalid route declarations are reported by the compiler module, not this annotations artifact.
- Adoption: add this only when using NavCore. The compiler must process annotated sources and the runtime must register generated roots.
- Compatibility: annotation element names and defaults are part of the source/binary contract; review API baseline changes carefully.

## Dependencies and shrinking
JVM artifact. No runtime reflection or consumer keep rules are required.
