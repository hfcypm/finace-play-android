# core-network-core

```groovy
implementation("io.github.hfcypm.finaceplay:core-network-core:<version>")
```

## Purpose
HTTP request/response value objects and a transport-neutral async/cancellation contract. This module does not select OkHttp, Retrofit, authentication, serialization, retry execution, or endpoints.

## Minimal use
```java
NetworkRequest request = NetworkRequest.builder("GET", "https://api.example.com/status")
    .header("Accept", "application/json")
    .timeoutMillis(5_000L)
    .build();
NetworkCall call = transport.enqueue(request, new NetworkCallback() {
    @Override public void onResponse(NetworkResponse response) { handle(response); }
    @Override public void onFailure(Throwable failure) { handleFailure(failure); }
});
call.cancel(); // best effort; callback/cancel races remain possible
```

## Contract
- Threading: callback thread is defined by the concrete NetworkTransport; callers must not assume main-thread delivery.
- Lifecycle: the host owns transport and call lifetime. Bind cancellation to the relevant screen/request scope.
- Errors: transport failures are exceptions; HTTP non-2xx responses are NetworkResponse values interpreted by the host.
- Immutability: request headers are immutable snapshots; request and response byte arrays are defensively copied.
- Security: host owns TLS, host allowlists, credentials, redirects, redaction, and response-size policy.

## Dependencies and shrinking
JVM artifact with no Android dependency and no reflection. No consumer keep rules are required.
