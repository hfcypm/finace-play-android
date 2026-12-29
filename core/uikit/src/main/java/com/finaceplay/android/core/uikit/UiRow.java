package com.finaceplay.android.core.uikit;

/** Immutable, domain-neutral row presentation model. Values are already formatted by the host. */
public final class UiRow {
    public enum Tone { POSITIVE, NEGATIVE, NEUTRAL, ACCENT }

    public final String title;
    public final String subtitle;
    public final String value;
    public final String description;
    public final Tone tone;
    public final Object payload;

    public UiRow(String title, String subtitle, String value, String description, Tone tone, Object payload) {
        this.title = safe(title);
        this.subtitle = safe(subtitle);
        this.value = safe(value);
        this.description = safe(description);
        this.tone = tone == null ? Tone.NEUTRAL : tone;
        this.payload = payload;
    }

    private static String safe(String value) { return value == null ? "" : value; }
}
