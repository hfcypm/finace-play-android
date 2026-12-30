package com.finaceplay.android.core.common;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

/**
 * Canonical JSON field-name constants used when decoding Finance API payloads.
 *
 * <p>These names describe the backend contract, not user-facing labels. Mapping code should
 * use these constants to reduce spelling drift when reading response objects.
 */
public final class Fields {
    private Fields() {
    }

    /** 依次取首个非 null / 非空字符串的键值；无则返回 fallback（可为 null）。 */
    public static JsonElement pick(JsonElement o, String[] keys) {
        return pick(o, keys, null);
    }

    public static JsonElement pick(JsonElement o, String[] keys, JsonElement fallback) {
        if (o == null || !o.isJsonObject()) return fallback;
        JsonObject obj = o.getAsJsonObject();
        for (String k : keys) {
            if (obj.has(k)) {
                JsonElement v = obj.get(k);
                if (v != null && !v.isJsonNull() && !(v.isJsonPrimitive() && v.getAsJsonPrimitive().isString() && v.getAsString().isEmpty())) {
                    return v;
                }
            }
        }
        return fallback;
    }

    public static String pickStr(JsonElement o, String[] keys) {
        return pickStr(o, keys, "");
    }

    public static String pickStr(JsonElement o, String[] keys, String fallback) {
        JsonElement v = pick(o, keys);
        return v == null ? fallback : asString(v, fallback);
    }

    public static String asString(JsonElement v, String fallback) {
        if (v == null || v.isJsonNull()) return fallback;
        if (v.isJsonPrimitive()) {
            JsonElement p = v;
            if (p.getAsJsonPrimitive().isString()) return p.getAsString();
            if (p.getAsJsonPrimitive().isBoolean()) return Boolean.toString(p.getAsBoolean());
            return p.toString();
        }
        return v.toString();
    }

    public static String asStr(JsonElement v) {
        return asString(v, "");
    }

    /** data.item / data.items / data.data / 数组本身 → 元素列表 */
    public static List<JsonElement> rows(JsonElement v) {
        List<JsonElement> out = new ArrayList<>();
        if (v == null || v.isJsonNull()) return out;
        if (v.isJsonArray()) {
            for (JsonElement e : v.getAsJsonArray()) out.add(e);
            return out;
        }
        if (v.isJsonObject()) {
            JsonObject o = v.getAsJsonObject();
            for (String k : new String[]{"item", "items", "data"}) {
                if (o.has(k) && o.get(k).isJsonArray()) {
                    for (JsonElement e : o.getAsJsonArray(k)) out.add(e);
                    return out;
                }
            }
        }
        return out;
    }

    /** raw.data ?? raw */
    public static JsonElement data(JsonElement raw) {
        if (raw != null && raw.isJsonObject() && raw.getAsJsonObject().has("data")) {
            JsonElement d = raw.getAsJsonObject().get("data");
            return d == null || d.isJsonNull() ? null : d;
        }
        return raw;
    }

    /** data.item 数组首项或单对象解包（fund 域多为 item: [obj]） */
    public static JsonElement firstObj(JsonElement raw) {
        JsonElement d = data(raw);
        if (d == null) return new JsonObject();
        if (d.isJsonArray()) {
            JsonArray a = d.getAsJsonArray();
            return a.size() > 0 ? a.get(0) : new JsonObject();
        }
        if (d.isJsonObject()) {
            JsonObject o = d.getAsJsonObject();
            if (o.has("item") && o.get("item").isJsonArray()) {
                JsonArray a = o.getAsJsonArray("item");
                return a.size() > 0 ? a.get(0) : new JsonObject();
            }
            return d;
        }
        return new JsonObject();
    }

    public static double r2(JsonElement v) {
        double n = numOf(v, Double.NaN);
        return Double.isFinite(n) ? Math.round(n * 100.0) / 100.0 : 0;
    }

    public static double r2(Object v) {
        double n = Format.num(v, Double.NaN);
        return Double.isFinite(n) ? Math.round(n * 100.0) / 100.0 : 0;
    }

    public static Double nullableNum(JsonElement v) {
        double n = numOf(v, Double.NaN);
        return Double.isFinite(n) ? n : null;
    }

    public static Double nullableNum(Object v) {
        if (v == null) return null;
        double n = Format.num(v, Double.NaN);
        return Double.isFinite(n) ? n : null;
    }

    public static double numOf(JsonElement v, double fallback) {
        if (v == null || v.isJsonNull()) return fallback;
        if (v.isJsonPrimitive()) {
            try {
                if (v.getAsJsonPrimitive().isNumber()) return v.getAsDouble();
                if (v.getAsJsonPrimitive().isString()) {
                    String s = v.getAsString().trim();
                    if (!s.isEmpty()) {
                        double d = Double.parseDouble(s);
                        if (Double.isFinite(d)) return d;
                    }
                }
            } catch (Exception ignored) {
                return fallback;
            }
        }
        return fallback;
    }

    public static double numOf(JsonElement v) {
        return numOf(v, 0);
    }

    /** 支持毫秒时间戳、秒时间戳、yyyy-MM-dd、yyyyMMdd、ISO 时间（上海时区） */
    public static long toMs(JsonElement v) {
        return toMs(v == null ? null : (v.isJsonPrimitive() ? (Object) v : null));
    }

    public static long toMs(Object v) {
        if (v == null) return 0;
        double n;
        if (v instanceof JsonElement je) {
            n = numOf(je, Double.NaN);
        } else {
            n = Format.num(v, Double.NaN);
        }
        if (Double.isFinite(n) && n > 10000000000.0) return n <= 8.64e15 ? (long) n : 0;
        if (Double.isFinite(n) && n >= 1000000000.0 && n < 10000000000.0) return (long) (n * 1000);
        String s = asString(v instanceof JsonElement je2 ? je2 : null, null);
        if (s == null && v instanceof String str) s = str.trim();
        if (s == null && v instanceof Number) s = v.toString();
        if (s == null) return 0;
        s = s.trim();
        try {
            if (s.matches("\\d{4}-\\d{2}-\\d{2}T.*([Zz]|[+-]\\d{2}:?\\d{2})$")
                || s.matches("\\d{4}-\\d{2}-\\d{2}[T ]\\d{2}:\\d{2}.*")) {
                String iso = s.replace(" ", "T");
                if (!iso.endsWith("Z") && !iso.matches(".*[+-]\\d{2}:?\\d{2}$")) iso += "+08:00";
                return OffsetDateTime.parse(iso.replaceAll("([+-]\\d{2})(\\d{2})$", "$1:$2")).toInstant().toEpochMilli();
            }
            if (s.matches("\\d{4}-\\d{2}-\\d{2}.*")) {
                return LocalDateTime.parse(s.substring(0, 10) + "T00:00:00")
                    .atOffset(ZoneOffset.ofHours(8)).toInstant().toEpochMilli();
            }
            if (s.matches("\\d{8}")) {
                return LocalDateTime.parse(s.substring(0, 4) + "-" + s.substring(4, 6) + "-" + s.substring(6, 8) + "T00:00:00")
                    .atOffset(ZoneOffset.ofHours(8)).toInstant().toEpochMilli();
            }
        } catch (Exception ignored) {
            return 0;
        }
        return 0;
    }

    public static String fmtDateSafe(JsonElement v) {
        long t = toMs(v);
        return t != 0 ? Format.fmtDate(t) : Format.Dash;
    }

    public static String fmtDateSafe(Object v) {
        long t = toMs(v);
        return t != 0 ? Format.fmtDate(t) : Format.Dash;
    }

    public static String fmtDateTimeSafe(JsonElement v) {
        long t = toMs(v);
        return t != 0 ? Format.fmtDateTime(t) : Format.Dash;
    }

    public static String fmtDateTimeSafe(Object v) {
        long t = toMs(v);
        return t != 0 ? Format.fmtDateTime(t) : Format.Dash;
    }

    public static JsonObject obj(JsonElement v) {
        return v != null && v.isJsonObject() ? v.getAsJsonObject() : new JsonObject();
    }

    public static JsonArray arr(JsonElement v) {
        return v != null && v.isJsonArray() ? v.getAsJsonArray() : new JsonArray();
    }

    public static JsonElement get(JsonElement o, String key) {
        if (o == null || !o.isJsonObject()) return null;
        JsonObject obj = o.getAsJsonObject();
        return obj.has(key) ? obj.get(key) : null;
    }
}
