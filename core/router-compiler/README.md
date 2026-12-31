# core-router-compiler

```groovy
annotationProcessor("io.github.hfcypm.finaceplay:core-router-compiler:<version>")
```

## Purpose
Javac annotation processor that generates NavCore route, provider, interceptor, and injection tables from the annotations module.

## Minimal setup
```groovy
android {
    defaultConfig {
        javaCompileOptions {
            annotationProcessorOptions {
                arguments += ["NAVCORE_MODULE_NAME": "account"]
            }
        }
    }
}
dependencies {
    annotationProcessor("io.github.hfcypm.finaceplay:core-router-compiler:<version>")
    implementation("io.github.hfcypm.finaceplay:core-router-api:<version>")
}
```

## Contract
- Threading/lifecycle: executes during compilation, not at app runtime.
- Errors: malformed or unsupported route declarations are emitted as compiler diagnostics and should fail the build when errors are reported.
- Naming: NAVCORE_MODULE_NAME must be stable and unique per processor compilation unit; generated root names must match the host's explicit registration.
- Adoption: compiler is an annotationProcessor dependency, not a runtime implementation dependency. Add router-api separately when application code uses navigation.
- Language: current supported integration is Java annotation processing. Kotlin KAPT/KSP support is not claimed by this artifact.

## Dependencies and shrinking
JVM processor artifact. Generated runtime classes require the consumer rules shipped by core-router-api; do not copy those rules into this compiler module.
