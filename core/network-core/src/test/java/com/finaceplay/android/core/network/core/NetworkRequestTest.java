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

    @Test(expected = IllegalArgumentException.class)
    public void rejectsNonPositiveTimeout() {
        NetworkRequest.builder("GET", "https://example.test").timeoutMillis(0);
    }
}
