package com.finaceplay.android.core.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.List;

/** 快讯游标与合并单测（对应 Web flash seq 增量语义）。 */
public final class NewsMappersTest {
    private static NewsModels.NewsItem item(String seq, long time, Long createTimeMs) {
        NewsModels.NewsItem n = new NewsModels.NewsItem();
        n.seq = seq;
        n.id = "id-" + seq;
        n.time = time;
        n.createTimeMs = createTimeMs;
        return n;
    }

    @Test
    public void cursorPicksLatestValidCreateTime() {
        List<NewsModels.NewsItem> items = List.of(
            item("10", 1_000L, 5_000L),
            item("11", 2_000L, 9_000L),
            item("12", 3_000L, 9_001L)); // create_time_ms % 1000 != 0 不可作游标
        NewsMappers.FlashCursor cursor = NewsMappers.latestFlashCursor(items);
        assertNotNull(cursor);
        assertEquals("11", cursor.seq);
        assertEquals(9_000L, cursor.createTimeMs);
    }

    @Test
    public void cursorNullWhenNoValidItems() {
        assertNull(NewsMappers.latestFlashCursor(List.of(item("x", 1L, null))));
    }

    @Test
    public void mergeDedupsBySeqAndSortsDesc() {
        List<NewsModels.NewsItem> a = List.of(item("3", 300L, 3_000L), item("1", 100L, 1_000L));
        List<NewsModels.NewsItem> b = List.of(item("2", 200L, 2_000L), item("3", 300L, 3_000L));
        List<NewsModels.NewsItem> merged = NewsMappers.mergeFlashItems(a, b);
        assertEquals(3, merged.size());
        assertEquals("3", merged.get(0).seq);
        assertEquals("2", merged.get(1).seq);
        assertEquals("1", merged.get(2).seq);
    }
}
