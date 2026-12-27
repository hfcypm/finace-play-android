package com.finaceplay.android.core.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.finaceplay.android.core.common.ApiError;
import com.google.gson.JsonParser;

import org.junit.Test;

import java.util.List;

/** 行情映射器单测: 严格数值校验、结构异常抛 contract 错误、市场宽度聚合。 */
public final class MarketMappersTest {
    @Test
    public void snapshotMapsQuoteAndDerivesChange() throws Exception {
        var raw = JsonParser.parseString(
            "{\"code\":0,\"data\":[{\"thscode\":\"600519.SH\",\"name\":\"贵州茅台\","
                + "\"last_price\":1700.5,\"pre_close\":1680.0,\"volume\":123456}]}");
        List<MarketModels.Quote> quotes = DomainQuotes.normalizeSnapshot(raw);
        assertEquals(1, quotes.size());
        MarketModels.Quote q = quotes.get(0);
        assertEquals("600519.SH", q.thscode);
        assertEquals(Double.valueOf(1700.5), q.last);
        assertEquals(1.22, q.changePct, 0.01);
    }

    @Test
    public void snapshotBadShapeThrowsContract() {
        var raw = JsonParser.parseString("{\"code\":0,\"data\":{\"x\":1}}");
        try {
            DomainQuotes.normalizeSnapshot(raw);
            fail("expected ApiError");
        } catch (ApiError e) {
            assertEquals(ApiError.Kind.CONTRACT, e.kind);
        }
    }

    @Test
    public void klineDropsInvalidRowsAndSorts() {
        var raw = JsonParser.parseString("{\"code\":0,\"data\":["
            + "{\"date_ms\":1700000002000,\"open_price\":11,\"high_price\":12,\"low_price\":10,\"close_price\":11.5},"
            + "{\"date_ms\":1700000001000,\"open_price\":10,\"high_price\":11,\"low_price\":9,\"close_price\":10.5},"
            + "{\"date_ms\":1700000003000,\"open_price\":12,\"high_price\":13,\"low_price\":11}]}");
        List<MarketModels.Candle> candles = MarketMappers.normalizeKline(raw);
        assertEquals(2, candles.size());
        assertEquals(1700000001000L, candles.get(0).time);
        assertEquals(1700000002000L, candles.get(1).time);
    }

    @Test
    public void breadthCountsNullishAsUnavailable() {
        MarketModels.Quote up = new MarketModels.Quote();
        up.last = 10.0;
        up.changePct = 1.5;
        MarketModels.Quote down = new MarketModels.Quote();
        down.last = 9.0;
        down.changePct = -0.5;
        MarketModels.Quote flat = new MarketModels.Quote();
        flat.last = 5.0;
        flat.changePct = 0.0;
        MarketModels.Quote unknown = new MarketModels.Quote();
        DomainQuotes.Breadth b = DomainQuotes.marketBreadth(List.of(up, down, flat, unknown));
        assertEquals(1, b.up);
        assertEquals(1, b.down);
        assertEquals(1, b.flat);
        assertEquals(1, b.unavailable);
        assertEquals(4, b.total);
        assertTrue(b.up + b.down + b.flat + b.unavailable == b.total);
    }
}
