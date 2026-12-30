package com.finaceplay.android.core.uikit;

/**
 * Immutable presentation row consumed by {@link UiRowAdapter}.
 *
 * <p>This model intentionally carries display-oriented values rather than Finance domain
 * objects, keeping the UI kit reusable by independent host applications.
 * Values are already formatted by the host.
 */
public final class UiRow {
    public enum Tone {POSITIVE, NEGATIVE, NEUTRAL, ACCENT}

    /**
     * Stable identity supplied by the host; empty means the adapter uses title + subtitle.
     */
    public final String id;
    public final String title;
    public final String subtitle;
    public final String value;
    public final String description;
    public final Tone tone;
    public final Object payload;

    /**
     * Backward-compatible constructor for simple lists without a separate stable key.
     */
    public UiRow(String title, String subtitle, String value, String description, Tone tone, Object payload) {
        this("", title, subtitle, value, description, tone, payload);
    }

    public UiRow(String id, String title, String subtitle, String value,
                 String description, Tone tone, Object payload) {
        this.id = safe(id);
        this.title = safe(title);
        this.subtitle = safe(subtitle);
        this.value = safe(value);
        this.description = safe(description);
        this.tone = tone == null ? Tone.NEUTRAL : tone;
        this.payload = payload;
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }
}
