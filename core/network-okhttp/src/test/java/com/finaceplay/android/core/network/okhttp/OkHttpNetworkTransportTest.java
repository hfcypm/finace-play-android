package com.finaceplay.android.core.network.okhttp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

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
                    new com.finaceplay.android.core.network.core.NetworkCallback() {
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
}
