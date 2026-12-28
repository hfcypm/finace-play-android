package com.finaceplay.android.core.common;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/**
 * 进程内诊断事件环形缓冲（P0 可观测性）：网络请求结果、缓存命中/失效、扫描等关键事件
 * 只记录端点路径、状态码、信封码、耗时与错误种类，绝不记录请求头与 API Key 明文。
 * 供数据导出页「运行诊断」展示与问题定位（request_id 可用于向服务端追踪）。
 */
public final class EventLogger {

    public static final class Event {
        public final long atMs;
        public final String type;
        public final String detail;

        public Event(long atMs, String type, String detail) {
            this.atMs = atMs;
            this.type = type == null ? "" : type;
            this.detail = detail == null ? "" : detail;
        }

        @Override
        public String toString() {
            return FORMATTER.format(Instant.ofEpochMilli(atMs)) + " " + type + " " + detail;
        }
    }

    private static final int MAX_EVENTS = 500;
    private static final DateTimeFormatter FORMATTER =
        DateTimeFormatter.ofPattern("MM-dd HH:mm:ss", Locale.ROOT)
            .withZone(ZoneId.of("Asia/Shanghai"));

    /** 不记录的单例：单元测试与未装配场景使用。 */
    public static final EventLogger NOOP = new EventLogger(false);

    private final boolean enabled;
    private final Deque<Event> events = new ArrayDeque<>();

    public EventLogger() {
        this(true);
    }

    private EventLogger(boolean enabled) {
        this.enabled = enabled;
    }

    public void log(String type, String detail) {
        if (!enabled) return;
        synchronized (events) {
            events.addLast(new Event(System.currentTimeMillis(), type, detail));
            while (events.size() > MAX_EVENTS) events.pollFirst();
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
