package com.finaceplay.android.core.common;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import java.util.Locale;
import java.util.TimeZone;

/**
 * Finance-domain formatting helpers for values shown by the Android product UI.
 *
 * <p>Formatting policy belongs to the product layer because units, precision, placeholders and
 * financial display conventions are domain decisions rather than generic UI-kit behavior.
 */
public final class Format {
    public static final String Dash = "--";

    private Format() {
    }

    public static boolean isNum(Object v) {
        if (v instanceof Number) return Double.isFinite(((Number) v).doubleValue());
        if (v instanceof JsonElement je && je.isJsonPrimitive()) {
            JsonPrimitive prim = je.getAsJsonPrimitive();
            if (prim.isNumber()) return Double.isFinite(prim.getAsDouble());
            if (prim.isString()) {
                String t = prim.getAsString().trim();
                if (t.isEmpty()) return false;
                try {
                    return Double.isFinite(Double.parseDouble(t));
                } catch (NumberFormatException ignored) {
                    return false;
                }
            }
        }
        return false;
    }

    public static double num(Object v, double fallback) {
        if (isNum(v)) {
            if (v instanceof Number) return ((Number) v).doubleValue();
            JsonPrimitive prim = ((JsonElement) v).getAsJsonPrimitive();
            return prim.isNumber() ? prim.getAsDouble() : Double.parseDouble(prim.getAsString().trim());
        }
        if (v instanceof String s && !s.trim().isEmpty()) {
            try {
                double d = Double.parseDouble(s.trim());
                if (Double.isFinite(d)) return d;
            } catch (NumberFormatException ignored) {
                // fall through
            }
        }
        return fallback;
    }

    public static double num(Object v) {
        return num(v, 0);
    }

    /** 价格，保留 2 位 */
    public static String fmtPrice(Object v) {
        return fmtPrice(v, 2);
    }

    public static String fmtPrice(Object v, int digits) {
        if (!isNum(v) && !(v instanceof String)) return Dash;
        double n = num(v, Double.NaN);
        if (!Double.isFinite(n)) return Dash;
        return String.format(Locale.US, "%." + digits + "f", n);
    }

    /** 带符号百分比 */
    public static String fmtPct(Object v) {
        return fmtPct(v, 2, true);
    }

    public static String fmtPct(Object v, int digits, boolean signed) {
        if (!isNum(v) && !(v instanceof String)) return Dash;
        double n = num(v, Double.NaN);
        if (!Double.isFinite(n)) return Dash;
        return (signed && n > 0 ? "+" : "") + String.format(Locale.US, "%." + digits + "f", n) + "%";
    }

    /** 数值（默认 2 位小数，带千分位；不带语言区域差异保证确定性输出与 Web zh-CN 子集一致） */
    public static String fmtNum(Object v) {
        return fmtNum(v, 2);
    }

    public static String fmtNum(Object v, int digits) {
        double n = num(v, Double.NaN);
        if (!Double.isFinite(n)) return Dash;
        String raw = String.format(Locale.US, "%." + digits + "f", n);
        // 千分位分组
        boolean neg = raw.startsWith("-");
        String body = neg ? raw.substring(1) : raw;
        int dot = body.indexOf('.');
        String intPart = dot >= 0 ? body.substring(0, dot) : body;
        String frac = dot >= 0 ? body.substring(dot) : "";
        StringBuilder grouped = new StringBuilder();
        for (int i = 0; i < intPart.length(); i++) {
            if (i > 0 && (intPart.length() - i) % 3 == 0) grouped.append(',');
            grouped.append(intPart.charAt(i));
        }
        return (neg ? "-" : "") + grouped + frac;
    }

    /** 中文金额：万 / 亿 / 万亿 */
    public static String fmtMoney(Object v) {
        return fmtMoney(v, 2);
    }

    public static String fmtMoney(Object v, int digits) {
        double n = num(v, Double.NaN);
        if (!Double.isFinite(n)) return Dash;
        double abs = Math.abs(n);
        String sign = n < 0 ? "-" : "";
        if (abs >= 1e12) return sign + String.format(Locale.US, "%." + digits + "f", abs / 1e12) + " 万亿";
        if (abs >= 1e8) return sign + String.format(Locale.US, "%." + digits + "f", abs / 1e8) + " 亿";
        if (abs >= 1e4) return sign + String.format(Locale.US, "%." + digits + "f", abs / 1e4) + " 万";
        return sign + String.format(Locale.US, "%." + digits + "f", abs);
    }

    /** 成交量（手）→ 万手 / 亿手 */
    public static String fmtVolume(Object v) {
        double n = num(v, Double.NaN);
        if (!Double.isFinite(n)) return Dash;
        double abs = Math.abs(n);
        if (abs >= 1e8) return String.format(Locale.US, "%.2f", n / 1e8) + " 亿手";
        if (abs >= 1e4) return String.format(Locale.US, "%.2f", n / 1e4) + " 万手";
        return fmtNum(n, 0) + " 手";
    }

    public static String fmtPctRaw(Object v) {
        return fmtPctRaw(v, 2);
    }

    public static String fmtPctRaw(Object v, int digits) {
        double n = num(v, Double.NaN);
        if (!Double.isFinite(n)) return Dash;
        return String.format(Locale.US, "%." + digits + "f", n) + "%";
    }

    private static final long TZ8 = 8L * 3600_000L;

    private static java.util.Date shifted(Object ms) {
        double n = num(ms, Double.NaN);
        if (!Double.isFinite(n)) return null;
        java.util.Date d = new java.util.Date((long) n + TZ8);
        return d;
    }

    private static String pad2(int n) {
        return n < 10 ? "0" + n : Integer.toString(n);
    }

    /** 毫秒 → YYYY-MM-DD（北京时间） */
    public static String fmtDate(Object ms) {
        java.util.Date d = shifted(ms);
        if (d == null) return Dash;
        java.util.Calendar c = java.util.Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        c.setTime(d);
        return c.get(java.util.Calendar.YEAR) + "-" + pad2(c.get(java.util.Calendar.MONTH) + 1)
            + "-" + pad2(c.get(java.util.Calendar.DAY_OF_MONTH));
    }

    /** 毫秒 → YYYY-MM-DD HH:mm（北京时间） */
    public static String fmtDateTime(Object ms) {
        java.util.Date d = shifted(ms);
        if (d == null) return Dash;
        java.util.Calendar c = java.util.Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        c.setTime(d);
        return c.get(java.util.Calendar.YEAR) + "-" + pad2(c.get(java.util.Calendar.MONTH) + 1)
            + "-" + pad2(c.get(java.util.Calendar.DAY_OF_MONTH)) + " "
            + pad2(c.get(java.util.Calendar.HOUR_OF_DAY)) + ":" + pad2(c.get(java.util.Calendar.MINUTE));
    }

    /** 毫秒 → HH:mm（北京时间） */
    public static String fmtTime(Object ms) {
        java.util.Date d = shifted(ms);
        if (d == null) return Dash;
        java.util.Calendar c = java.util.Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        c.setTime(d);
        return pad2(c.get(java.util.Calendar.HOUR_OF_DAY)) + ":" + pad2(c.get(java.util.Calendar.MINUTE));
    }

    /** 相对时间 */
    public static String fmtAgo(Object ms) {
        double n = num(ms, Double.NaN);
        if (!Double.isFinite(n)) return Dash;
        long diff = System.currentTimeMillis() - (long) n;
        if (diff < 0) return "刚刚";
        long m = diff / 60000L;
        if (m < 1) return "刚刚";
        if (m < 60) return m + " 分钟前";
        long h = m / 60;
        if (h < 24) return h + " 小时前";
        long d = h / 24;
        return d + " 天前";
    }

    public enum Trend { UP, DOWN, FLAT }

    public static Trend trendOf(Object v) {
        double n = num(v, Double.NaN);
        if (!Double.isFinite(n) || n == 0) return Trend.FLAT;
        return n > 0 ? Trend.UP : Trend.DOWN;
    }

    public static String sign(double n) {
        return n > 0 ? "+" : "";
    }

    /** 生成指定日期（上海时区当日 00:00）的毫秒时间戳 */
    public static long dayMs(int y, int m, int d) {
        java.util.Calendar c = java.util.Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        c.clear();
        c.set(y, m - 1, d);
        return c.getTimeInMillis() - TZ8;
    }

    public static long todayMs() {
        return System.currentTimeMillis();
    }

    public static long daysAgoMs(int n) {
        return System.currentTimeMillis() - n * 86400_000L;
    }

    public static String pad2Str(int n) {
        return pad2(n);
    }

    public static String uid() {
        return Long.toHexString(System.nanoTime());
    }
}
