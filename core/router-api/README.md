# core-router-api

```groovy
implementation("io.github.hfcypm.finaceplay:core-router-api:<version>")
```

## Purpose
Optional NavCore runtime navigation API. This module does not force every host to adopt NavCore.

## Minimal bootstrap
```java
LogisticsCenter.registerModuleRoots(
    NavCore$$Root$$navcoreapi.class,
    NavCore$$Root$$account.class);
NavCore.init(application);
NavCore.getInstance().build("/account/profile").navigation(activity);
```

## Contract
- Threading: initialization belongs in the host composition root, normally Application.onCreate(); follow API callback semantics for asynchronous interceptor paths.
- Lifecycle: host owns Application and destination Activity/Fragment lifecycle. NavCore does not own the host's process lifecycle.
- Errors: route misses/interruption are surfaced through NavigationCallback; do not infer success only from navigation() return values where interceptor execution can be asynchronous.
- Registration: register the generated navcoreapi root first, then host/module roots, before NavCore.init. Late registration is not automatically loaded.
- Security: validate externally supplied deep-link parameters in destination screens; routing is not authorization.
- Processor: configure core-router-compiler using annotationProcessor and a unique NAVCORE_MODULE_NAME.

## R8 / ProGuard
The published AAR must deliver its consumer-rules.pro transitively. The rules preserve generated root and injection entry points. The published-host release sample is minified and must verify route discovery after shrinking; do not duplicate or weaken these rules in the host.

## License
NavCore source adaptation is Apache-2.0 and retains module NOTICE/LICENSE files. This is separate from the repository owner's choice of license for original Framework modules.
