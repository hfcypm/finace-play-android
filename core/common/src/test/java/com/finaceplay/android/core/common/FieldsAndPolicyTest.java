package com.finaceplay.android.core.common;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonParser;

import org.junit.Test;

/** Fields JSON 容错读取、EndpointCatalog 清单与 CachePolicy 策略单测。 */
public final class FieldsAndPolicyTest {
    @Test
    public void pickPrefersFirstPresentKey() {
        var obj = JsonParser.parseString("{\"a\":\"\",\"b\":\"B\"}").getAsJsonObject();
        assertEquals("B", Fields.pickStr(obj, new String[]{"a", "b"}));
        assertEquals("FB", Fields.pickStr(obj, new String[]{"zzz"}, "FB"));
    }

    @Test
    public void envelopeDataUnwrap() {
        var raw = JsonParser.parseString("{\"code\":0,\"data\":{\"x\":1}}");
        assertEquals(1.0, Fields.numOf(Fields.get(Fields.data(raw), "x")), 0.0);
        var arr = JsonParser.parseString("{\"code\":0,\"data\":[1,2,3]}");
        assertEquals(3, Fields.rows(Fields.data(arr)).size());
    }

    @Test
    public void nullableNumKeepsNull() {
        assertNull(Fields.nullableNum(JsonParser.parseString("null")));
        assertEquals(Double.valueOf(2.5), Fields.nullableNum(JsonParser.parseString("2.5")));
    }

    @Test
    public void catalogCountsMatchWeb() {
        assertEquals(130, EndpointCatalog.ENDPOINTS.size());
        assertEquals(8, EndpointCatalog.DOMAINS.size());
        long restricted = EndpointCatalog.ENDPOINTS.stream().filter(e -> e.restricted).count();
        assertEquals(13, restricted);
        assertTrue(EndpointCatalog.BY_PATH.containsKey("/api/a-share/prices/snapshot"));
    }

    @Test
    public void cachePolicyTiers() {
        assertEquals(12L * 3600_000L, CachePolicy.cacheMs("/api/a-share/calendar/trading-days"));
        assertEquals(3600_000L, CachePolicy.cacheMs("/api/fund/profile/detail"));
        assertEquals(300_000L, CachePolicy.cacheMs("/api/fund/performance/nav"));
        assertEquals(15_000L, CachePolicy.cacheMs("/api/a-share/prices/snapshot"));
    }

    @Test
    public void catalogCacheTierMetadataAndFallback() {
        // 登记端点可查到类型化档位（查表路径）
        assertEquals(EndpointCatalog.CacheTier.LONG_12H, EndpointCatalog.tierOf("/api/meta/tickers/list"));
        assertEquals(EndpointCatalog.CacheTier.HOUR_1H, EndpointCatalog.tierOf("/api/fund/profile/detail"));
        assertEquals(EndpointCatalog.CacheTier.FIVE_MIN, EndpointCatalog.tierOf("/api/a-share/prices/historical"));
        assertEquals(EndpointCatalog.CacheTier.REALTIME_15S, EndpointCatalog.tierOf("/api/a-share/prices/snapshot"));
        // 130 条登记逐条：档位非空且 cacheMs 与档位 TTL 一致
        assertEquals(130, EndpointCatalog.ENDPOINTS.size());
        for (EndpointCatalog.EndpointInfo e : EndpointCatalog.ENDPOINTS) {
            assertTrue(e.path, e.cacheTier != null);
            assertEquals(e.path, e.cacheTier.ttlMs, CachePolicy.cacheMs(e.path));
        }
        // 未登记路径 tierOf 为 null，cacheMs 仍走旧版路径分类回退（行为与拆分前等价）
        assertNull(EndpointCatalog.tierOf("/api/a-share/financials/some-new-report"));
        assertEquals(3600_000L, CachePolicy.cacheMs("/api/a-share/financials/some-new-report"));
        assertEquals(12L * 3600_000L, CachePolicy.cacheMs("/api/meta/calendar/whatever"));
        assertEquals(15_000L, CachePolicy.cacheMs("/api/totally/unknown/path"));
    }

    @Test
    public void refreshIntervalOutsideMarketIsThrottled() {
        // 2026-12-27 04:00 (GMT+8) 周日凌晨：A 股轮询应降频且不超过 15 分钟上限
        long sunday4am = CalendarDomain.dateToShanghaiMs("2026-12-27") + 4L * 3600_000L;
        long interval = CachePolicy.refreshInterval("/api/a-share/prices/snapshot", 15_000, sunday4am);
        assertTrue(interval >= 15_000);
        assertTrue(interval <= 15 * 60_000L);
        // 非 A 股路径直通
        assertEquals(15_000L, CachePolicy.refreshInterval("/api/news/flash/list", 15_000, sunday4am));
        assertEquals(-1L, CachePolicy.refreshInterval("/api/news/flash/list", 0, sunday4am));
    }

    @Test
    public void classifyMapsLiveCodes() {
        // 线上实测：com.finaceplay 部署对缺失 X-api-key 返回 code 2003
        assertEquals(ApiError.Kind.CREDENTIALS, ApiError.classify(2003, "Missing X-api-key", 200, null).kind);
        assertEquals(ApiError.Kind.RESTRICTED, ApiError.classify(2004, "no permission", 200, null).kind);
        assertEquals(ApiError.Kind.CREDENTIALS, ApiError.classify(2001, "invalid key", 200, null).kind);
        // 新版文档错误码（overview 错误码表）：2003 权限不足（非缺密钥消息时）、3002/3004/5001-5003
        assertEquals(ApiError.Kind.RESTRICTED, ApiError.classify(2003, "Forbidden capability", 200, null).kind);
        assertTrue(ApiError.classify(3002, "", 200, null).getMessage().contains("未就绪"));
        assertTrue(ApiError.classify(3004, "", 200, null).getMessage().contains("不支持"));
        assertEquals(ApiError.Kind.TIMEOUT, ApiError.classify(5002, "", 200, null).kind);
        assertEquals(ApiError.Kind.NETWORK, ApiError.classify(5003, "", 200, null).kind);
    }

    @Test
    public void baseUrlDefaultsAndPlaceholderMigration() {
        // 未配置本地地址时内置官方公开基地址（旧占位符 your-api-host.example.com 视为未配置）
        assertEquals("https://fuyao.aicubes.cn", ApiSession.DEFAULT_BASE_URL);
        ApiSession.setBaseUrl("https://your-api-host.example.com");
        assertEquals("https://fuyao.aicubes.cn", ApiSession.getBaseUrl());
        ApiSession.setBaseUrl("https://fuyao.aicubes.cn/");
        assertEquals("https://fuyao.aicubes.cn", ApiSession.getBaseUrl());
        ApiSession.setBaseUrl(ApiSession.DEFAULT_BASE_URL);
    }

    @Test
    public void calendarBasics() {
        assertTrue(CalendarDomain.isoDate(0).matches("\\d{4}-\\d{2}-\\d{2}"));
        assertTrue(CalendarDomain.isoDate(-1).compareTo(CalendarDomain.isoDate(0)) < 0);
        String weekday = CalendarDomain.weekday(CalendarDomain.recentWeekday());
        assertTrue(!"日".equals(weekday) && !"六".equals(weekday));
        assertEquals(8, CalendarDomain.reportOptions(8).size());
    }
}
