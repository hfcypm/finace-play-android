package com.finaceplay.android.core.data;

import com.finaceplay.android.core.common.Endpoints;

import com.finaceplay.android.core.common.CalendarDomain;
import com.finaceplay.android.core.common.LiveState;
import com.finaceplay.android.core.model.NewsMappers;
import com.finaceplay.android.core.model.NewsModels;
import com.finaceplay.android.core.network.FinanceApiClient;

import java.util.List;

/** news 域仓库（对应 modules/news/queries.ts + useFlashFeed.ts）。 
 *
 * Finance 产品数据层：负责本域查询参数、Finance endpoint、响应映射与 LiveState/LiveStore 的协调。该类型可依赖 Finance 产品模型和缓存策略，但不是可脱离 Finance API 的通用 Framework API；跨项目复用时应由宿主实现自己的业务 Repository。
 */
public final class NewsRepository extends BaseRepository {
    public static final int FLASH_TAG_ALL = 21103;
    public static final int FLASH_PAGE_SIZE = 20;

    public NewsRepository(FinanceApiClient client, LiveStore store, StockBoardClient board) {
        super(client, store, board);
    }

    public void flash(int tagId, LiveState.Callback<List<NewsModels.NewsItem>> cb, boolean force) {
        query(Endpoints.API_NEWS_FLASH_LIST, params("tag_id", tagId, "seq", "0"), List.of(),
            NewsMappers::normalizeNewsFlash, cb, force);
    }

    /** 增量刷新：以最新记录 seq + create_time_ms 拉取新快讯（15s 节奏由 UI 调用方控制）。 */
    public void flashRefresh(int tagId, String seq, long createTimeMs,
                             LiveState.Callback<List<NewsModels.NewsItem>> cb) {
        once(() -> {
            FinanceApiClient.ProxyResult res = client.getCheckedResult(Endpoints.API_NEWS_FLASH_REFRESH,
                params("tag_id", tagId, "seq", seq, "create_time_ms", createTimeMs));
            return NewsMappers.normalizeNewsFlash(res.raw);
        }, cb);
    }

    public void flashMore(int tagId, String cursorSeq,
                          LiveState.Callback<List<NewsModels.NewsItem>> cb) {
        once(() -> {
            FinanceApiClient.ProxyResult res = client.getCheckedResult(Endpoints.API_NEWS_FLASH_LIST,
                params("tag_id", tagId, "seq", cursorSeq));
            return NewsMappers.normalizeNewsFlash(res.raw);
        }, cb);
    }

    public void notices(String code, LiveState.Callback<List<NewsModels.NoticeRow>> cb, boolean force) {
        query(Endpoints.API_NEWS_NOTICE_LIST, params("thscode", code, "ctime", "0", "limit", 30), List.of(),
            NewsMappers::normalizeNotices, cb, force);
    }

    public void topics(LiveState.Callback<List<NewsModels.TopicRow>> cb, boolean force) {
        query(Endpoints.API_NEWS_TOPIC_HOT_LIST, params("limit", 10), List.of(),
            NewsMappers::normalizeTopics, cb, force);
    }

    public void anomalyAnalysis(String beginDate, String endDate,
                                LiveState.Callback<List<NewsModels.AnomalyItem>> cb, boolean force) {
        query(Endpoints.API_NEWS_ANOMALY_ANALYSIS,
            params("begin_date", beginDate == null || beginDate.isEmpty() ? CalendarDomain.isoDate(-3) : beginDate,
                "end_date", endDate == null || endDate.isEmpty() ? CalendarDomain.isoDate(0) : endDate),
            List.of(), NewsMappers::normalizeNewsAnomaly, cb, force);
    }

    public void events(LiveState.Callback<List<NewsModels.EventRow>> cb, boolean force) {
        query(Endpoints.API_NEWS_EVENTS_SEARCH, params("size", 20), List.of(),
            NewsMappers::normalizeEvents, cb, force);
    }

    public void article(String encodedSeq, LiveState.Callback<NewsModels.Article> cb, boolean force) {
        NewsModels.Article empty = new NewsModels.Article();
        if (encodedSeq == null || encodedSeq.isEmpty()) {
            cb.onResult(LiveState.idle(empty));
            return;
        }
        query(Endpoints.API_NEWS_ARTICLE_DETAIL,
            params("client_type", "WEB", "encoded_seq", encodedSeq), empty,
            NewsMappers::normalizeArticle, cb, force);
    }

    /** 北京时间日期键（对应 useFlashFeed dayKeyOf） */
    public static String dayKeyOf(Long ms) {
        if (ms == null) return "unknown";
        return com.finaceplay.android.core.common.Format.fmtDate(ms);
    }

    public static String dayHeaderTag(Long ms, String todayKey, String yesterdayKey) {
        if (ms == null) return "时间未知";
        String key = dayKeyOf(ms);
        String md = key.length() > 5 ? key.substring(5) : key;
        if (key.equals(todayKey)) return "今天 · " + md;
        if (key.equals(yesterdayKey)) return "昨天 · " + md;
        return md;
    }
}
