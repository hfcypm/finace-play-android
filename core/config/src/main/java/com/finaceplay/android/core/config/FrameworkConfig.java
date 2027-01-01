package com.finaceplay.android.core.config;

import org.jspecify.annotations.Nullable;

import java.util.Objects;

/**
 * 供可复用 Framework 组件共享的不可变、平台无关配置。
 *
 * <p>实例由宿主应用持有，并提供日志和时间访问等横切能力。此类型有意不依赖 Android
 * {@code Context}、应用单例、网络客户端或产品专属配置。
 *
 * <p>在宿主的组合根中使用 {@link #builder()}，然后将生成的实例传递给需要这些策略的组件。
 * 默认日志记录器不执行任何操作，默认时钟使用系统墙上时钟，因此宿主可以逐步接入此配置。
 */
public final class FrameworkConfig {
    /** 传递给宿主日志适配器的严重级别。 */
    public enum LogLevel { DEBUG, INFO, WARN, ERROR }

    /**
     * 由宿主提供的日志适配器。
     *
     * <p>实现类在将消息转发到 Logcat 或外部日志服务之前，必须对凭据和个人数据进行脱敏。
     */
    public interface Logger {
        /** 以指定严重级别写入诊断事件。 */
        void log(LogLevel level, String tag, String message, @Nullable Throwable error);
    }

    /**
     * 由宿主提供的墙上时钟来源。
     *
     * <p>注入此契约可使测试中的时间相关行为具有确定性，并允许宿主集中管理时间戳策略。
     */
    public interface TimeSource {
        /** 返回自 Unix 纪元以来的当前毫秒数。 */
        long nowMillis();
    }

    private static final Logger NO_OP_LOGGER = (level, tag, message, error) -> { };
    private static final TimeSource SYSTEM_TIME = System::currentTimeMillis;

    private final boolean debug;
    private final Logger logger;
    private final TimeSource timeSource;

    private FrameworkConfig(Builder builder) {
        debug = builder.debug;
        logger = Objects.requireNonNull(builder.logger, "logger");
        timeSource = Objects.requireNonNull(builder.timeSource, "timeSource");
    }

    /** 创建一个采用安全默认值的构建器。 */
    public static Builder builder() { return new Builder(); }

    /** 返回宿主是否启用了调试诊断。 */
    public boolean isDebug() { return debug; }

    /** 返回宿主配置的日志记录器；不会返回 {@code null}。 */
    public Logger logger() { return logger; }

    /** 返回宿主配置的时钟；不会返回 {@code null}。 */
    public TimeSource timeSource() { return timeSource; }

    /**
     * 用于构建 {@link FrameworkConfig} 的链式构建器。
     *
     * <p>未设置的选项保留默认值：关闭调试、丢弃日志，并通过
     * {@link System#currentTimeMillis()} 获取时间。
     */
    public static final class Builder {
        private boolean debug;
        private Logger logger = NO_OP_LOGGER;
        private TimeSource timeSource = SYSTEM_TIME;

        private Builder() { }

        /** 启用或禁用调试诊断。 */
        public Builder debug(boolean value) {
            debug = value;
            return this;
        }

        /**
         * 设置宿主日志记录器。
         *
         * @param value 非 null 的日志记录器实现
         * @throws NullPointerException 当 {@code value} 为 null 时抛出
         */
        public Builder logger(Logger value) {
            logger = Objects.requireNonNull(value, "logger");
            return this;
        }

        /**
         * 设置宿主时钟。
         *
         * @param value 非 null 的时间来源
         * @throws NullPointerException 当 {@code value} 为 null 时抛出
         */
        public Builder timeSource(TimeSource value) {
            timeSource = Objects.requireNonNull(value, "timeSource");
            return this;
        }

        /** 根据构建器当前的值生成不可变快照。 */
        public FrameworkConfig build() { return new FrameworkConfig(this); }
    }
}
