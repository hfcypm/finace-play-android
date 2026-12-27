package com.finaceplay.android.core.common;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Format 纯函数单测（与 Web format.ts 输出子集一致）。 */
public final class FormatTest {
    @Test
    public void priceDashForMissing() {
        assertEquals(Format.Dash, Format.fmtPrice(null));
        assertEquals(Format.Dash, Format.fmtPrice("abc"));
        assertEquals("12.30", Format.fmtPrice(12.3));
        assertEquals("12.30", Format.fmtPrice("12.3"));
    }

    @Test
    public void pctSigned() {
        assertEquals("+1.50%", Format.fmtPct(1.5));
        assertEquals("-2.00%", Format.fmtPct(-2));
        assertEquals("0.00%", Format.fmtPct(0));
        assertEquals(Format.Dash, Format.fmtPct(null));
    }

    @Test
    public void numGrouping() {
        assertEquals("1,234,568", Format.fmtNum(1234567.891, 0));
        assertEquals("-1,234.50", Format.fmtNum(-1234.5));
        assertEquals(Format.Dash, Format.fmtNum(null));
    }

    @Test
    public void moneyUnits() {
        assertEquals("1.50 亿", Format.fmtMoney(1.5e8));
        assertEquals("2.00 万", Format.fmtMoney(2e4));
        assertEquals("-3.00 万亿", Format.fmtMoney(-3e12));
        assertEquals("999.00", Format.fmtMoney(999));
    }

    @Test
    public void volumeUnits() {
        assertEquals("1.50 万手", Format.fmtVolume(15000));
        assertEquals("1.50 亿手", Format.fmtVolume(1.5e8));
        assertEquals("500 手", Format.fmtVolume(500));
    }
}
