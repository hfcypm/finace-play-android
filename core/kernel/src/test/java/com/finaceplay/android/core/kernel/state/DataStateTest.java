package com.finaceplay.android.core.kernel.state;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Verifies the neutral state contract using an error type owned by the test host. */
public class DataStateTest {

    private static final class HostFailure {
        final String reason;

        HostFailure(String reason) {
            this.reason = reason;
        }
    }

    @Test
    public void successCarriesDataAndFreshnessWithoutHostError() {
        DataState<String, HostFailure> state = DataState.success("value", 1234L);

        assertEquals(DataState.Status.SUCCESS, state.status);
        assertEquals("value", state.data);
        assertEquals(Long.valueOf(1234L), state.updatedAt);
        assertTrue(state.fresh);
        assertFalse(state.loading);
        assertNull(state.failure);
    }

    @Test
    public void errorPreservesHostDefinedFailureWithoutInterpretingIt() {
        HostFailure failure = new HostFailure("host-specific");
        DataState<String, HostFailure> state = DataState.error("fallback", failure);

        assertEquals(DataState.Status.ERROR, state.status);
        assertEquals("fallback", state.data);
        assertSame(failure, state.failure);
        assertFalse(state.fresh);
    }

    @Test
    public void staleStateRetainsDataAndFailureAfterRefreshFailure() {
        HostFailure failure = new HostFailure("refresh failed");
        DataState<String, HostFailure> state = DataState.stale("last-good", failure, 1000L);

        assertEquals(DataState.Status.STALE, state.status);
        assertEquals("last-good", state.data);
        assertSame(failure, state.failure);
        assertEquals(Long.valueOf(1000L), state.updatedAt);
        assertFalse(state.fresh);
    }

    @Test
    public void loadingCopyPreservesDataAndFailure() {
        HostFailure failure = new HostFailure("offline");
        DataState<String, HostFailure> stale = DataState.stale("cached", failure, 1000L);
        DataState<String, HostFailure> refreshing = stale.withLoading(true);

        assertEquals(DataState.Status.STALE, refreshing.status);
        assertEquals("cached", refreshing.data);
        assertSame(failure, refreshing.failure);
        assertTrue(refreshing.loading);
        assertFalse(stale.loading);
    }

    @Test
    public void idleAndLoadingAcceptNullFallback() {
        DataState<String, HostFailure> idle = DataState.idle(null);
        DataState<String, HostFailure> loading = DataState.loading(null);

        assertEquals(DataState.Status.IDLE, idle.status);
        assertNull(idle.data);
        assertEquals(DataState.Status.LOADING, loading.status);
        assertTrue(loading.loading);
    }
}
