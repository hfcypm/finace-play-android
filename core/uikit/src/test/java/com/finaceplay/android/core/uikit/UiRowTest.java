package com.finaceplay.android.core.uikit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

import org.junit.Test;

public final class UiRowTest {
    @Test public void nullTextIsNormalizedAndNullToneDefaultsToNeutral() {
        UiRow row = new UiRow(null, null, null, null, null, null);
        assertEquals("", row.id);
        assertEquals("", row.title);
        assertEquals("", row.subtitle);
        assertEquals("", row.value);
        assertEquals("", row.description);
        assertSame(UiRow.Tone.NEUTRAL, row.tone);
    }

    @Test public void hostPayloadAndToneArePreserved() {
        Object payload = new Object();
        UiRow row = new UiRow("stable-1", "title", "subtitle", "42", "detail", UiRow.Tone.ACCENT, payload);
        assertEquals("stable-1", row.id);
        assertEquals("title", row.title);
        assertEquals("42", row.value);
        assertSame(UiRow.Tone.ACCENT, row.tone);
        assertSame(payload, row.payload);
    }
}
