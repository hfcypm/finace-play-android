package com.finaceplay.android.core.common;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.LongSupplier;

import com.finaceplay.android.core.kernel.diagnostics.DiagnosticLogger;

/**
 * Configurable in-memory diagnostic logger retained for Finance compatibility.
 *
 * <p>New hosts may implement the neutral DiagnosticLogger contract or create
 * this logger with their own retention limit, timezone and clock. The no-arg
 * constructor intentionally preserves the historical Finance defaults.
 */
public final class EventLogger {

    public static final class Event {
        public final long atMs;
        public final String type;
        public final String detail;
        private final DateTimeFormatter formatter;

        public Event(long atMs, String type, String detail) {
            this(atMs, type, detail, DEFAULT_FORMATTER);
        }

        private Event(long atMs, String type, String detail, DateTimeFormatter formatter) {
            this.atMs = atMs;
            this.type = type == null ? "" : type;
            this.detail = detail == null ? "" : detail;
            this.formatter = formatter;
        }

        @Override
        public String toString() {
            return formatter.format(Instant.ofEpochMilli(atMs)) + " " + type + " " + detail;
        }
    }

    private static final int DEFAULT_MAX_EVENTS = 500;
    private static final DateTimeFormatter DEFAULT_FORMATTER =
        DateTimeFormatter.ofPattern("MM-dd HH:mm:ss", Locale.ROOT)
            .withZone(ZoneId.of("Asia/Shanghai"));

    /** 不记录的单例：单元测试与未装配场景使用。 */
    public static final EventLogger NOOP = new EventLogger(false);

    private final boolean enabled;
    private final int maxEvents;
    private final LongSupplier clock;
    private final DateTimeFormatter formatter;
    private final Deque<Event> events = new ArrayDeque<>();

    /** Preserves the historical Finance defaults for existing callers. */
    public EventLogger() {
        this(DEFAULT_MAX_EVENTS, ZoneId.of("Asia/Shanghai"), System::currentTimeMillis);
    }

    /**
     * Creates a configurable in-memory logger suitable for independent hosts.
     *
     * @param maxEvents maximum retained events; must be positive
     * @param zoneId timezone used only when formatting event timestamps
     * @param clock host-provided wall clock
     */
    public EventLogger(int maxEvents, ZoneId zoneId, LongSupplier clock) {
        if (maxEvents <= 0) throw new IllegalArgumentException("maxEvents must be positive");
        this.maxEvents = maxEvents;
        this.clock = Objects.requireNonNull(clock, "clock");
        this.formatter = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss", Locale.ROOT)
                .withZone(Objects.requireNonNull(zoneId, "zoneId"));
        this.enabled = true;
    }

    private EventLogger(boolean enabled) {
        this.maxEvents = DEFAULT_MAX_EVENTS;
        this.clock = System::currentTimeMillis;
        this.formatter = DEFAULT_FORMATTER;
        this.enabled = enabled;
    }

    /** Returns a neutral logging adapter without changing this legacy class signature. */
    public DiagnosticLogger asDiagnosticLogger() {
        return this::log;
    }

    public void log(String type, String detail) {
        if (!enabled) return;
        synchronized (events) {
            events.addLast(new Event(clock.getAsLong(), type, detail, formatter));
            while (events.size() > maxEvents) events.pollFirst();
        }
    }

    /** 最近事件（时间升序，最新在末尾）。 */
    public List<Event> recent(int limit) {
        synchronized (events) {
            List<Event> all = new ArrayList<>(events);
            if (limit <= 0 || limit >= all.size()) return all;
            return new ArrayList<>(all.subList(all.size() - limit, all.size()));
        }
    }

    public int size() {
        synchronized (events) {
            return events.size();
        }
    }

    public void clear() {
        synchronized (events) {
            events.clear();
        }
    }

    /** 对缓存键/查询串做短哈希，避免诊断日志意外写出用户输入的明文查询。 */
    public static String shortHash(String value) {
        if (value == null) return "-";
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(8);
            for (int i = 0; i < 4; i++) sb.append(String.format(Locale.ROOT, "%02x", digest[i]));
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(value.hashCode());
        }
    }
}
