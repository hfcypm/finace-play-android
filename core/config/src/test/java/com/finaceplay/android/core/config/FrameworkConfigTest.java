package com.finaceplay.android.core.config;

import org.junit.Test;
import static org.junit.Assert.*;

public class FrameworkConfigTest {
    @Test public void builderUsesSafeDefaults() {
        FrameworkConfig config = FrameworkConfig.builder().build();
        assertFalse(config.isDebug());
        assertNotNull(config.logger());
        assertNotNull(config.timeSource());
        assertTrue(config.timeSource().nowMillis() > 0L);
    }

    @Test public void builderKeepsHostProvidedDependencies() {
        FrameworkConfig.Logger logger = (level, tag, message, error) -> { };
        FrameworkConfig.TimeSource clock = () -> 1234L;
        FrameworkConfig config = FrameworkConfig.builder()
                .debug(true).logger(logger).timeSource(clock).build();
        assertTrue(config.isDebug());
        assertSame(logger, config.logger());
        assertSame(clock, config.timeSource());
        assertEquals(1234L, config.timeSource().nowMillis());
    }
}
