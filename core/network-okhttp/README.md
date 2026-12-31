# core-network-okhttp

```groovy
implementation("io.github.hfcypm.finaceplay:core-network-okhttp:<version>")
```

## Purpose
Optional OkHttp implementation of NetworkTransport. Hosts that use another HTTP stack should depend only on core-network-core and implement the interface themselves.

## Minimal use
```java
OkHttpClient client = new OkHttpClient.Builder()
    .connectTimeout(10, TimeUnit.SECONDS)
    .build();
NetworkTransport transport = new OkHttpNetworkTransport(client);
NetworkCall call = transport.enqueue(request, callback);
call.cancel();
```

## Contract
- Threading: OkHttp asynchronous callbacks run on OkHttp dispatcher threads, not the Android main thread.
- Lifecycle: the host owns the OkHttpClient and request scope. Reuse a configured client rather than creating unrelated pools per request.
- Cancellation: NetworkCall delegates to OkHttp Call.cancel(); callback/cancel races remain possible.
- Errors: IO failures reach onFailure; HTTP status codes are delivered in NetworkResponse and are not automatically treated as transport exceptions.
- Policy: host configures TLS, interceptors, authentication, DNS, proxy, redirects, retry behavior, and logging redaction.

## Dependencies and shrinking
The adapter exposes core-network-core and keeps OkHttp as an implementation/runtime dependency. No reflective entry points or consumer keep rules are required.
