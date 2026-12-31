# core-runtime

```groovy
implementation("io.github.hfcypm.finaceplay:core-runtime:<version>")
```

## Purpose
Lifecycle-aware scheduling for lightweight visible-page work.

## Minimal use
```java
PollingController controller = new PollingController(
    viewLifecycleOwner,
    new Handler(Looper.getMainLooper()));
PollingController.TaskHandle handle = controller.schedule(
    () -> viewModel.refresh(), 15_000L, "visible-refresh");
// When the feature no longer needs this task:
handle.cancel();
```

## Contract
- Threading: all public controller methods must be called on the main thread. Task actions execute on the injected Scheduler context; the default Handler scheduler uses the main looper.
- Lifecycle: STOP pauses scheduled work; START resumes it; DESTROY cancels tasks. Prefer Fragment viewLifecycleOwner for view-bound work.
- Cancellation: retain and cancel TaskHandle when a task is no longer needed. Cancellation cannot undo an action that has already started.
- Errors: task exceptions are not converted into a domain result by the controller; the host action must handle its own failures.
- Scope: this is not persistent background work. Use WorkManager for work that must survive process death.

## Dependencies and shrinking
Android library with AndroidX Lifecycle as a public dependency. No reflection-based entry point or consumer keep rules are required. Test behavior with injected Scheduler and TimeSource; device smoke tests should cover real Activity/Fragment transitions.
