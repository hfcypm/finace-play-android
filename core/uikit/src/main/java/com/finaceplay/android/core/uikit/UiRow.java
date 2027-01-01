package com.finaceplay.android.core.uikit;

import org.jspecify.annotations.Nullable;

/**
 * 供 {@link UiRowAdapter} 使用的不可变展示行。
 *
 * <p>此模型有意承载面向展示的值，而不是 Finance 领域对象，使 UI kit 可供不同宿主应用复用。
 * 值应由宿主预先格式化。
 */
public final class UiRow {
    public enum Tone {POSITIVE, NEGATIVE, NEUTRAL, ACCENT}

    /** 由宿主提供的稳定标识；为空时适配器使用标题和副标题作为标识。 */
    public final String id;
    public final String title;
    public final String subtitle;
    public final String value;
    public final String description;
    public final Tone tone;
    public final @Nullable Object payload;

    /** 为没有独立稳定标识的简单列表提供向后兼容的构造函数。 */
    public UiRow(@Nullable String title, @Nullable String subtitle, @Nullable String value, @Nullable String description, @Nullable Tone tone, @Nullable Object payload) {
        this("", title, subtitle, value, description, tone, payload);
    }

    public UiRow(@Nullable String id, @Nullable String title, @Nullable String subtitle, @Nullable String value,
                 @Nullable String description, @Nullable Tone tone, @Nullable Object payload) {
        this.id = safe(id);
        this.title = safe(title);
        this.subtitle = safe(subtitle);
        this.value = safe(value);
        this.description = safe(description);
        this.tone = tone == null ? Tone.NEUTRAL : tone;
        this.payload = payload;
    }

    private static String safe(@Nullable String value) {
        return value == null ? "" : value;
    }
}
