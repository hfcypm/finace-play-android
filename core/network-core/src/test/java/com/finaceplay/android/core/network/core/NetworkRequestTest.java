package com.finaceplay.android.core.network.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

public final class NetworkRequestTest {
    @Test public void requestIsImmutableAndNormalizesMethod() {
        byte[] body = new byte[]{1, 2, 3};
        Map<String, String> headers = new HashMap<>();
        headers.put("Accept", "application/json");
        NetworkRequest request = NetworkRequest.builder("post", "https://example.test/items")
                .headers(headers).body(body).timeoutMillis(5000).build();

        body[0] = 9;
        headers.put("X-Changed", "true");
        assertEquals("POST", request.method());
        assertEquals(1, request.body()[0]);
        assertTrue(!request.headers().containsKey("X-Changed"));
        assertEquals(5000L, request.timeoutMillis());
        assertNotSame(body, request.body());
    }

    @Test public void accessorReturnsDefensiveBodyCopyAndImmutableHeaders() {
        NetworkRequest request = NetworkRequest.builder("GET", "https://example.test/items")
                .header("Accept", "application/json")
                .body(new byte[]{1, 2, 3})
                .build();

        byte[] exposedBody = request.body();
        exposedBody[0] = 9;

        assertEquals(1, request.body()[0]);
        try {
            request.headers().put("X-Illegal", "value");
            throw new AssertionError("Request headers must be immutable");
        } catch (UnsupportedOperationException expected) {
            // Expected: callers receive an immutable header snapshot.
        }
    }

    @Test public void builderChangesAfterBuildDoNotMutateExistingRequest() {
        NetworkRequest.Builder builder = NetworkRequest.builder("GET", "https://example.test/items")
                .header("X-Version", "one")
                .body(new byte[]{1});

        NetworkRequest first = builder.build();
        builder.header("X-Version", "two").body(new byte[]{2});
        NetworkRequest second = builder.build();

        assertEquals("one", first.headers().get("X-Version"));
        assertEquals(1, first.body()[0]);
        assertEquals("two", second.headers().get("X-Version"));
        assertEquals(2, second.body()[0]);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsNonPositiveTimeout() {
        NetworkRequest.builder("GET", "https://example.test").timeoutMillis(0);
    }
}
