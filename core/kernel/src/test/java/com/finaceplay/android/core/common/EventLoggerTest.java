package com.finaceplay.android.core.common;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicLong;

public class EventLoggerTest {

    @Test
    public void hostCanConfigureRetentionTimezoneAndClock() {
        AtomicLong clock = new AtomicLong(0L);
        EventLogger logger = new EventLogger(2, ZoneId.of("UTC"), clock::get);

        logger.log("one", "first");
        clock.set(1_000L);
        logger.log("two", "second");
        clock.set(2_000L);
        logger.log("three", "third");

        assertEquals(2, logger.size());
        assertEquals("two", logger.recent(1).get(0).type);
        assertEquals("01-01 00:00:02 three third", logger.recent(1).get(0).toString());
    }

    @Test
    public void noopLoggerNeverRetainsEvents() {
        EventLogger.NOOP.log("ignored", "detail");
        assertEquals(0, EventLogger.NOOP.size());
    }
}
