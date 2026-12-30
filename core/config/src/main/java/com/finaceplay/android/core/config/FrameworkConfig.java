package com.finaceplay.android.core.config;

import java.util.Objects;

/**
 * Immutable, platform-neutral configuration shared by reusable Framework components.
 *
 * <p>The host application owns the instance and supplies cross-cutting capabilities such as
 * logging and time access. This type deliberately has no Android {@code Context}, application
 * singleton, network client, or product-specific configuration.
 *
 * <p>Use {@link #builder()} at the host composition root, then pass the resulting instance to
 * components that need these policies. The default logger is a no-op and the default clock
 * delegates to the system wall clock, so a host can adopt the configuration incrementally.
 */
public final class FrameworkConfig {
    /** Severity supplied to the host logging adapter. */
    public enum LogLevel { DEBUG, INFO, WARN, ERROR }

    /**
     * Host-provided logging adapter.
     *
     * <p>Implementations must redact credentials and personal data before forwarding messages
     * to Logcat or an external logging service.
     */
    public interface Logger {
        /** Writes a diagnostic event at the requested severity. */
        void log(LogLevel level, String tag, String message, Throwable error);
    }

    /**
     * Host-provided wall-clock source.
     *
     * <p>Injecting this contract makes time-dependent behavior deterministic in tests and
     * allows a host to centralize timestamp policy.
     */
    public interface TimeSource {
        /** Returns the current time in milliseconds since the Unix epoch. */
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

    /** Creates a builder initialized with safe defaults. */
    public static Builder builder() { return new Builder(); }

    /** Returns whether host-enabled debug diagnostics are active. */
    public boolean isDebug() { return debug; }

    /** Returns the logger configured by the host; never returns {@code null}. */
    public Logger logger() { return logger; }

    /** Returns the clock configured by the host; never returns {@code null}. */
    public TimeSource timeSource() { return timeSource; }

    /**
     * Fluent builder for a {@link FrameworkConfig}.
     *
     * <p>Unset options retain their defaults: debug is disabled, logging is discarded, and
     * time is read from {@link System#currentTimeMillis()}.
     */
    public static final class Builder {
        private boolean debug;
        private Logger logger = NO_OP_LOGGER;
        private TimeSource timeSource = SYSTEM_TIME;

        private Builder() { }

        /** Enables or disables debug diagnostics. */
        public Builder debug(boolean value) {
            debug = value;
            return this;
        }

        /**
         * Sets the host logger.
         *
         * @param value non-null logger implementation
         * @throws NullPointerException if {@code value} is null
         */
        public Builder logger(Logger value) {
            logger = Objects.requireNonNull(value, "logger");
            return this;
        }

        /**
         * Sets the host clock.
         *
         * @param value non-null time source
         * @throws NullPointerException if {@code value} is null
         */
        public Builder timeSource(TimeSource value) {
            timeSource = Objects.requireNonNull(value, "timeSource");
            return this;
        }

        /** Builds an immutable snapshot of the builder's current values. */
        public FrameworkConfig build() { return new FrameworkConfig(this); }
    }
}
