package com.finaceplay.android.core.config;

import java.util.Objects;

/** Immutable, platform-neutral configuration owned by the host application. */
public final class FrameworkConfig {
    public enum LogLevel { DEBUG, INFO, WARN, ERROR }

    /** Host-provided logging adapter. Implementations must redact secrets. */
    public interface Logger {
        void log(LogLevel level, String tag, String message, Throwable error);
    }

    /** Host-provided time source for deterministic tests and consistent timestamps. */
    public interface TimeSource {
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

    public static Builder builder() { return new Builder(); }
    public boolean isDebug() { return debug; }
    public Logger logger() { return logger; }
    public TimeSource timeSource() { return timeSource; }

    public static final class Builder {
        private boolean debug;
        private Logger logger = NO_OP_LOGGER;
        private TimeSource timeSource = SYSTEM_TIME;

        private Builder() { }

        public Builder debug(boolean value) {
            debug = value;
            return this;
        }

        public Builder logger(Logger value) {
            logger = Objects.requireNonNull(value, "logger");
            return this;
        }

        public Builder timeSource(TimeSource value) {
            timeSource = Objects.requireNonNull(value, "timeSource");
            return this;
        }

        public FrameworkConfig build() { return new FrameworkConfig(this); }
    }
}
