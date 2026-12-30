package com.finaceplay.android.core.common;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

/**
 * Finance calendar-domain helpers for interpreting trading-day and market-session dates.
 *
 * <p>These rules are product-specific and should be kept out of the generic runtime scheduler.
 * Callers should use this domain layer rather than duplicating date-boundary assumptions in UI.
 */
public final class CalendarDomain {
    private static final ZoneOffset SH = ZoneOffset.ofHours(8);

    private CalendarDomain() {
    }

    public static String shanghaiDate(long now) {
        return LocalDateTimeShanghai(now).toLocalDate().toString();
    }

    public static String shanghaiDate() {
        return shanghaiDate(System.currentTimeMillis());
    }

    private static java.time.LocalDateTime LocalDateTimeShanghai(long now) {
        return java.time.LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(now), SH);
    }

    public static String isoDate(int offsetDays) {
        return LocalDateTimeShanghai(System.currentTimeMillis() + offsetDays * 86400_000L).toLocalDate().toString();
    }

    /** 最近的工作日（周末回退到周五），用于持仓等必填交易日的查询初值 */
    public static String recentWeekday() {
        return recentWeekday(0);
    }

    public static String recentWeekday(int offsetDays) {
        LocalDate d = LocalDateTimeShanghai(System.currentTimeMillis() + offsetDays * 86400_000L).toLocalDate();
        while (d.getDayOfWeek() == java.time.DayOfWeek.SUNDAY || d.getDayOfWeek() == java.time.DayOfWeek.SATURDAY) {
            d = d.minusDays(1);
        }
        return d.toString();
    }

    public static long dateToShanghaiMs(String yyyyMmDd) {
        return LocalDate.parse(yyyyMmDd).atStartOfDay().toInstant(SH).toEpochMilli();
    }

    /** 财务指标最新报告期：yyyy-1 一季报 / yyyy-2 中报 / yyyy-3 三季报 / yyyy-4 年报 */
    public static String latestReportPeriod() {
        return latestReportPeriod(0);
    }

    public static String latestReportPeriod(int offsetQuarters) {
        java.time.LocalDateTime now = LocalDateTimeShanghai(System.currentTimeMillis());
        int y = now.getYear();
        int m = now.getMonthValue();
        int q = m >= 10 ? 3 : m >= 8 ? 2 : m >= 4 ? 1 : 0;
        q += offsetQuarters;
        while (q > 4) { q -= 4; y += 1; }
        while (q < 1) { q += 4; y -= 1; }
        return y + "-" + q;
    }

    public static final class ReportOption {
        public final String value;
        public final String label;

        public ReportOption(String value, String label) {
            this.value = value;
            this.label = label;
        }
    }

    public static List<ReportOption> reportOptions() {
        return reportOptions(8);
    }

    public static List<ReportOption> reportOptions(int count) {
        String[] names = {"", "一季报", "中报", "三季报", "年报"};
        List<ReportOption> out = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            String v = latestReportPeriod(-i);
            String[] parts = v.split("-");
            int q = Integer.parseInt(parts[1]);
            out.add(new ReportOption(v, parts[0] + " " + (q < names.length ? names[q] : parts[1])));
        }
        return out;
    }

    /** 星期汉字：日一二三四五六 */
    public static String weekday(String date) {
        try {
            int dow = LocalDate.parse(date).getDayOfWeek().getValue() % 7; // Mon=1..Sun=7 -> Sun=0
            return "日一二三四五六".substring(dow, dow + 1);
        } catch (Exception e) {
            return Format.Dash;
        }
    }

    public interface TradingDayLike {
        String date();
        boolean isTrading();
    }

    public static <T extends TradingDayLike> String tradingDay(List<T> days, String today) {
        String latest = "";
        for (T day : days) {
            if (day.isTrading() && day.date().matches("\\d{4}-\\d{2}-\\d{2}") && day.date().compareTo(today) <= 0
                && day.date().compareTo(latest) > 0) {
                latest = day.date();
            }
        }
        return latest;
    }

    public enum Tone { UP, DOWN, FLAT, ACCENT }

    public static final class MarketPhase {
        public final String label;
        public final Tone tone;

        public MarketPhase(String label, Tone tone) {
            this.label = label;
            this.tone = tone;
        }
    }

    /**
     * A 股常规交易时段状态。isTradingDay 来自交易日历：true/false 已确认，null 退化为工作日估算。
     */
    public static MarketPhase marketPhase(long now, Boolean isTradingDay) {
        java.time.LocalDateTime d = LocalDateTimeShanghai(now);
        java.time.DayOfWeek dow = d.getDayOfWeek();
        if (dow == java.time.DayOfWeek.SUNDAY || dow == java.time.DayOfWeek.SATURDAY) {
            return new MarketPhase("周末休市", Tone.FLAT);
        }
        if (isTradingDay != null && !isTradingDay) return new MarketPhase("节假日休市", Tone.FLAT);
        int mins = d.getHour() * 60 + d.getMinute();
        if (mins < 9 * 60 + 15) return new MarketPhase("盘前", Tone.FLAT);
        if (mins < 9 * 60 + 25) return new MarketPhase("集合竞价", Tone.ACCENT);
        if (mins < 9 * 60 + 30) return new MarketPhase("竞价结束", Tone.FLAT);
        if (mins < 11 * 60 + 30) return new MarketPhase("早盘交易中", Tone.UP);
        if (mins < 13 * 60) return new MarketPhase("午间休市", Tone.FLAT);
        if (mins < 15 * 60) return new MarketPhase("午盘交易中", Tone.UP);
        return new MarketPhase("已收盘", Tone.FLAT);
    }
}
