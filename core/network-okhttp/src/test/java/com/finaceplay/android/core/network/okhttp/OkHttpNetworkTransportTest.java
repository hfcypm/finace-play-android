package com.finaceplay.android.core.network.okhttp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.finaceplay.android.core.network.core.NetworkCall;
import com.finaceplay.android.core.network.core.NetworkCallback;
import com.finaceplay.android.core.network.core.NetworkRequest;
import com.finaceplay.android.core.network.core.NetworkResponse;

import org.junit.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;

public final class OkHttpNetworkTransportTest {
    @Test public void executesRequestAndMapsResponse() throws Exception {
        MockWebServer server = new MockWebServer();
        server.enqueue(new MockResponse().setResponseCode(201).setBody("created"));
        server.start();
        try {
            CountDownLatch done = new CountDownLatch(1);
            AtomicReference<NetworkResponse> response = new AtomicReference<>();
            new OkHttpNetworkTransport().enqueue(
                    NetworkRequest.builder("GET", server.url("/items").toString()).build(),
                    new NetworkCallback() {
                        @Override public void onResponse(NetworkResponse value) {
                            response.set(value);
                            done.countDown();
                        }
                        @Override public void onFailure(Throwable failure) {
                            done.countDown();
                        }
                    });
            assertTrue(done.await(5, TimeUnit.SECONDS));
            assertEquals(201, response.get().statusCode());
            assertTrue(response.get().isSuccessful());
            assertEquals("created", new String(response.get().body(), java.nio.charset.StandardCharsets.UTF_8));
        } finally {
            server.shutdown();
        }
    }

    @Test public void cancelStopsAnInFlightCallAndReportsFailure() throws Exception {
        MockWebServer server = new MockWebServer();
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setBody("delayed response")
                .setBodyDelay(5, TimeUnit.SECONDS));
        server.start();
        try {
            CountDownLatch completed = new CountDownLatch(1);
            AtomicReference<NetworkResponse> response = new AtomicReference<>();
            AtomicReference<Throwable> failure = new AtomicReference<>();

            NetworkCall call = new OkHttpNetworkTransport().enqueue(
                    NetworkRequest.builder("GET", server.url("/slow").toString()).build(),
                    new NetworkCallback() {
                        @Override public void onResponse(NetworkResponse value) {
                            response.set(value);
                            completed.countDown();
                        }

                        @Override public void onFailure(Throwable value) {
                            failure.set(value);
                            completed.countDown();
                        }
                    });

            assertNotNull("The request should reach the test server",
                    server.takeRequest(5, TimeUnit.SECONDS));
            assertTrue("The call should start in a non-cancelled state", !call.isCancelled());

            call.cancel();

            assertTrue("Cancellation should complete the callback", completed.await(5, TimeUnit.SECONDS));
            assertTrue("The returned handle should expose cancellation", call.isCancelled());
            assertNotNull("OkHttp should report cancellation through the failure path", failure.get());
            assertNull("A cancelled call must not deliver a successful response", response.get());

            // Repeated cancellation is safe for the adapter's underlying OkHttp Call.
            call.cancel();
            assertTrue(call.isCancelled());
        } finally {
            server.shutdown();
        }
    }
}
