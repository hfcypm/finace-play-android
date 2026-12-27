package com.finaceplay.android.core.network;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.finaceplay.android.core.common.ApiError;
import com.finaceplay.android.core.common.ApiSession;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.Map;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

/**
 * FinanceApiClient 数据路径单测（MockWebServer 本地回放）：
 * 信封解析、受限错误分类、准入校验、x-api-key 头注入。
 */
public final class FinanceApiClientTest {
    private MockWebServer server;
    private FinanceApiClient client;

    @Before
    public void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        ApiSession.setBaseUrl(server.url("/").toString());
        client = new FinanceApiClient(new OkHttpTransport(), new FinanceApiClient.RequestBudget(300));
    }

    @After
    public void tearDown() throws Exception {
        ApiSession.clearApiKey();
        ApiSession.setBaseUrl(ApiSession.DEFAULT_BASE_URL);
        if (server != null) server.shutdown();
    }

    @Test
    public void permittedRules() {
        assertTrue(FinanceApiClient.permitted("/api/a-share/prices/snapshot",
            Map.of("thscodes", "600519.SH,000001.SZ")));
        assertFalse(FinanceApiClient.permitted("/api/a-share/prices/snapshot",
            Map.of("api_key", "x")));
        assertFalse(FinanceApiClient.permitted("/api/a-share/prices/snapshot",
            Map.of("limit", "1001")));
        assertFalse(FinanceApiClient.permitted("/api/not-registered",
            Map.of("q", "x")));
    }

    @Test
    public void parseEnvelopeStates() {
        FinanceApiClient.ProxyResult ok = FinanceApiClient.parseEnvelope(
            "{\"code\":0,\"message\":\"ok\",\"data\":{\"item\":[]},\"request_id\":\"r1\"}", 200, null);
        assertTrue(ok.ok);
        assertEquals(Integer.valueOf(0), ok.code);
        assertEquals("r1", ok.requestId);
        assertNotNull(ok.data);

        FinanceApiClient.ProxyResult noData = FinanceApiClient.parseEnvelope(
            "{\"code\":0,\"message\":\"ok\"}", 200, null);
        assertFalse(noData.ok);

        FinanceApiClient.ProxyResult bad = FinanceApiClient.parseEnvelope("not json", 200, "hdr-1");
        assertFalse(bad.ok);
        assertEquals("hdr-1", bad.requestId);
    }

    @Test
    public void callRawOkAndSendsApiKeyHeader() throws Exception {
        ApiSession.setApiKey("test-client-key");
        server.enqueue(new MockResponse()
            .setResponseCode(200)
            .setHeader("Content-Type", "application/json")
            .setBody("{\"code\":0,\"message\":\"ok\",\"data\":{\"item\":[{\"thscode\":\"600519.SH\"}]}}"));
        FinanceApiClient.ProxyResult res = client.callRaw("/api/a-share/prices/snapshot",
            Map.of("thscodes", "600519.SH"));
        assertTrue("expected ok, got code=" + res.code + " msg=" + res.message, res.ok);
        RecordedRequest req = server.takeRequest();
        assertEquals("test-client-key", req.getHeader("x-api-key"));
        assertTrue(req.getPath().startsWith("/api/a-share/prices/snapshot?"));
        assertTrue(req.getPath().contains("thscodes=600519.SH"));
    }

    @Test
    public void restrictedCodeMapsToRestrictedKind() throws Exception {
        server.enqueue(new MockResponse()
            .setResponseCode(200)
            .setHeader("Content-Type", "application/json")
            .setBody("{\"code\":2004,\"message\":\"no permission\",\"data\":null}"));
        try {
            client.getData("/api/a-share/capital-flow/snapshot", Map.of("thscode", "600519.SH"));
            fail("expected ApiError for restricted endpoint");
        } catch (ApiError e) {
            assertEquals(ApiError.Kind.RESTRICTED, e.kind);
        }
    }
}
