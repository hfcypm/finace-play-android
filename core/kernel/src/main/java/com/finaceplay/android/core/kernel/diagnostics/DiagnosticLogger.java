package com.finaceplay.android.core.kernel.diagnostics;

/**
 * Minimal host-neutral diagnostic logging contract.
 *
 * <p>The framework emits structured categories and details only. Formatting,
 * retention, persistence, redaction and destination are host responsibilities.
 */
public interface DiagnosticLogger {
    void log(String type, String detail);

    static DiagnosticLogger noop() {
        return (type, detail) -> { };
    }
}
