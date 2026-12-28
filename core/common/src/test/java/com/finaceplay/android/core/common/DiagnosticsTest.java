package com.finaceplay.android.core.common;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

/** P0 可观测性与安全配置单测：诊断缓冲、LiveState 结构化错误、基址校验。 */
public class DiagnosticsTest {

    @Test
    public void eventLoggerKeepsLatestInOrderAndBounds() {
        EventLogger logger = new EventLogger();
        for (int i = 0; i < 620; i++) logger.log("http", "evt-" + i);
        List<EventLogger.Event> recent = logger.recent(3);
        assertEquals(3, recent.size());
        assertEquals("evt-617", recent.get(0).detail);
        assertEquals("evt-619", recent.get(2).detail);
        assertTrue(logger.size() <= 500);
        logger.clear();
        assertEquals(0, logger.size());
        EventLogger.NOOP.log("http", "ignored");
        assertEquals(0, EventLogger.NOOP.size());
        // 短哈希不得泄漏原文
        String hash = EventLogger.shortHash("user-search-query-secret");
        assertFalse(hash.contains("secret"));
        assertEquals(8, hash.length());
    }

    @Test
    public void liveStateRetainsStructuredError() {
        ApiError err = new ApiError(ApiError.Kind.RESTRICTED, "权限受限", 2004, "rid-1");
        LiveState<String> error = LiveState.error("fallback", err);
        assertSame(err, error.apiError);
        assertEquals("权限受限", error.error);
        assertEquals(LiveState.Status.RESTRICTED, error.status);

        LiveState<String> stale = LiveState.stale("old", err, 1000L);
        assertSame(err, stale.apiError);
        assertSame(err, stale.withLoading(false).apiError);

        assertNull(LiveState.live("x", 1000L).apiError);
        assertNull(LiveState.loading("x").apiError);
    }

    @Test
    public void baseUrlValidationAcceptsHttpsAndLoopbackOnly() {
        assertEquals(ApiSession.DEFAULT_BASE_URL, ApiSession.normalizeBaseUrl(ApiSession.DEFAULT_BASE_URL));
        assertEquals("https://example.com/api",
            ApiSession.normalizeBaseUrl("https://example.com/api/"));
        assertEquals("http://127.0.0.1:8080",
            ApiSession.normalizeBaseUrl("http://127.0.0.1:8080/"));
        assertTrue(ApiSession.isValidBaseUrl("https://fuyao.aicubes.cn"));

        assertNull(ApiSession.normalizeBaseUrl("http://example.com"));
        assertNull(ApiSession.normalizeBaseUrl("https://user:pw@example.com"));
        assertNull(ApiSession.normalizeBaseUrl("https://example.com/?key=1"));
        assertNull(ApiSession.normalizeBaseUrl("not a url"));
        assertNull(ApiSession.normalizeBaseUrl(""));
        assertNull(ApiSession.normalizeBaseUrl(null));
        assertFalse(ApiSession.isValidBaseUrl("ftp://example.com"));
    }
}
