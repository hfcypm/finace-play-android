package com.finaceplay.android.core.network.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

public final class NetworkResponseTest {
    @Test public void responseCopiesHeadersAndBodyAtConstruction() {
        Map<String, String> headers = new HashMap<>();
        headers.put("Content-Type", "application/json");
        byte[] body = new byte[]{1, 2, 3};

        NetworkResponse response = new NetworkResponse(200, headers, body);

        headers.put("X-Changed", "true");
        body[0] = 9;
        assertEquals("application/json", response.headers().get("Content-Type"));
        assertFalse(response.headers().containsKey("X-Changed"));
        assertEquals(1, response.body()[0]);
    }

    @Test public void responseAccessorsDoNotExposeMutableState() {
        NetworkResponse response = new NetworkResponse(
                200, null, new byte[]{4, 5, 6});

        byte[] exposedBody = response.body();
        exposedBody[0] = 0;

        assertEquals(4, response.body()[0]);
        assertTrue(response.headers().isEmpty());
        try {
            response.headers().put("X-Illegal", "value");
            throw new AssertionError("Response headers must be immutable");
        } catch (UnsupportedOperationException expected) {
            // Expected: callers receive an immutable header snapshot.
        }
    }

    @Test public void successfulStatusCoversOnlyThe2xxRange() {
        assertFalse(new NetworkResponse(199, null, null).isSuccessful());
        assertTrue(new NetworkResponse(200, null, null).isSuccessful());
        assertTrue(new NetworkResponse(299, null, null).isSuccessful());
        assertFalse(new NetworkResponse(300, null, null).isSuccessful());
    }

    @Test public void nullHeadersAndBodyBecomeEmptySnapshots() {
        NetworkResponse response = new NetworkResponse(204, null, null);

        assertTrue(response.headers().isEmpty());
        assertEquals(0, response.body().length);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsNegativeStatusCode() {
        new NetworkResponse(-1, null, null);
    }
}
