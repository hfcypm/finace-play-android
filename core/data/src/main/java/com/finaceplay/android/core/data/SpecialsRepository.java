package com.finaceplay.android.core.data;

import com.finaceplay.android.core.common.Endpoints;

import com.finaceplay.android.core.common.CalendarDomain;
import com.finaceplay.android.core.common.LiveState;
import com.finaceplay.android.core.model.DomainQuotes;
import com.finaceplay.android.core.model.MarketMappers;
import com.finaceplay.android.core.model.MarketModels;
import com.finaceplay.android.core.model.SpecialsMappers;
import com.finaceplay.android.core.model.SpecialsModels;
import com.finaceplay.android.core.network.FinanceApiClient;
import com.google.gson.JsonElement;

import java.util.ArrayList;
import java.util.List;

/** specials 域仓库（对应 modules/specials/queries.ts）。 
 *
 * Finance 产品数据层：负责本域查询参数、Finance endpoint、响应映射与 LiveState/LiveStore 的协调。该类型可依赖 Finance 产品模型和缓存策略，但不是可脱离 Finance API 的通用 Framework API；跨项目复用时应由宿主实现自己的业务 Repository。
 */
public final class SpecialsRepository extends BaseRepository {
    public SpecialsRepository(FinanceApiClient client, LiveStore store, StockBoardClient board) {
        super(client, store, board);
    }

    public void limitStats(String date, LiveState.Callback<SpecialsModels.LimitStats> cb, boolean force) {
        SpecialsModels.LimitStats empty = new SpecialsModels.LimitStats();
        query(Endpoints.API_A_SHARE_SPECIAL_DATA_LIMIT_UP_STATISTICS,
            date == null || date.isEmpty() ? params() : params("date", date), empty,
            SpecialsMappers::normalizeLimitStats, cb, force);
    }

    private void pool(String path, String sortField, Long dateMs, String kind,
                      LiveState.Callback<List<SpecialsModels.PoolRow>> cb, boolean force) {
        java.util.Map<String, Object> p = params("page", 1, "size", 100, "sort_field", sortField, "sort_dir", "desc");
        if (dateMs != null && dateMs != 0) p.put("date_ms", dateMs);
        query(path, p, List.of(), raw -> SpecialsMappers.normalizePool(raw, kind), cb, force);
    }

    public void limitUpPool(Long dateMs, LiveState.Callback<List<SpecialsModels.PoolRow>> cb, boolean force) {
        pool(Endpoints.API_A_SHARE_SPECIAL_DATA_LIMIT_UP_POOL, "continue_day_cnt", dateMs, "up", cb, force);
    }

    public void limitDownPool(Long dateMs, LiveState.Callback<List<SpecialsModels.PoolRow>> cb, boolean force) {
        pool(Endpoints.API_A_SHARE_SPECIAL_DATA_LIMIT_DOWN_POOL, "last_limit_time", dateMs, "down", cb, force);
    }

    public void limitBreakPool(Long dateMs, LiveState.Callback<List<SpecialsModels.PoolRow>> cb, boolean force) {
        pool(Endpoints.API_A_SHARE_SPECIAL_DATA_LIMIT_BREAK_POOL, "open_times", dateMs, "break", cb, force);
    }

    public void limitLadder(LiveState.Callback<List<SpecialsModels.PoolRow>> cb, boolean force) {
        query(Endpoints.API_A_SHARE_SPECIAL_DATA_LIMIT_UP_LADDER, params(), List.of(),
            SpecialsMappers::normalizeLadder, cb, force);
    }

    public void dragonTiger(String boardType, LiveState.Callback<List<SpecialsModels.DragonTigerRow>> cb, boolean force) {
        query(Endpoints.API_A_SHARE_SPECIAL_DATA_DRAGON_TIGER_LIST,
            params("board_type", boardType == null || boardType.isEmpty() ? "all" : boardType), List.of(),
            SpecialsMappers::normalizeDragonTiger, cb, force);
    }

    public void deptHistory(String departmentId, LiveState.Callback<List<SpecialsModels.DragonTigerRow>> cb, boolean force) {
        query(Endpoints.API_A_SHARE_SPECIAL_DATA_DRAGON_TIGER_DEPARTMENT_HISTORY,
            params("department_id", departmentId, "page", 1, "size", 30), List.of(),
            SpecialsMappers::normalizeDeptHistory, cb, force);
    }

    public void deptClassic(String departmentId, LiveState.Callback<SpecialsModels.DeptClassicInfo> cb, boolean force) {
        query(Endpoints.API_A_SHARE_SPECIAL_DATA_DRAGON_TIGER_DEPARTMENT_CLASSIC_RECORD,
            params("department_id", departmentId), new SpecialsModels.DeptClassicInfo(),
            SpecialsMappers::normalizeDeptClassic, cb, force);
    }

    public void hotList(String period, LiveState.Callback<List<SpecialsModels.HotRow>> cb, boolean force) {
        query(Endpoints.API_A_SHARE_SPECIAL_DATA_HOT_STOCK_LIST,
            params("period", period == null || period.isEmpty() ? "day" : period, "limit", 50), List.of(),
            SpecialsMappers::normalizeHot, cb, force);
    }

    public void hotListHistory(String date, LiveState.Callback<List<SpecialsModels.HotRow>> cb, boolean force) {
        query(Endpoints.API_A_SHARE_SPECIAL_DATA_HOT_STOCK_LIST_HISTORY, params("date", date), List.of(),
            SpecialsMappers::normalizeHot, cb, force);
    }

    public void hotRankTrend(String thscode, String startDate, String endDate,
                             LiveState.Callback<List<SpecialsModels.HotRankPoint>> cb, boolean force) {
        query(Endpoints.API_A_SHARE_SPECIAL_DATA_HOT_STOCK_RANK_TREND,
            params("thscode", thscode,
                "start_date", startDate == null || startDate.isEmpty() ? CalendarDomain.isoDate(-14) : startDate,
                "end_date", endDate == null || endDate.isEmpty() ? CalendarDomain.isoDate(0) : endDate),
            List.of(), SpecialsMappers::normalizeHotRankTrend, cb, force);
    }

    public void skyrocket(String period, LiveState.Callback<List<SpecialsModels.HotRow>> cb, boolean force) {
        query(Endpoints.API_A_SHARE_SPECIAL_DATA_SKYROCKET_LIST,
            params("period", period == null || period.isEmpty() ? "hour" : period, "limit", 50), List.of(),
            SpecialsMappers::normalizeHot, cb, force);
    }

    public void abnormalMonitor(String state, LiveState.Callback<List<SpecialsModels.AbnormalRow>> cb, boolean force) {
        query(Endpoints.API_A_SHARE_SPECIAL_DATA_ABNORMAL_MONITOR_LIST,
            params("state", state == null || state.isEmpty() ? "current" : state, "page", 1, "size", 30), List.of(),
            SpecialsMappers::normalizeAbnormal, cb, force);
    }

    public void anomalyList(String tagCodes, LiveState.Callback<List<SpecialsModels.AbnormalRow>> cb, boolean force) {
        query(Endpoints.API_A_SHARE_SPECIAL_DATA_ANOMALY_ANALYSIS_LIST,
            tagCodes == null || tagCodes.isEmpty() ? params() : params("tag_codes", tagCodes), List.of(),
            SpecialsMappers::normalizeStockAnomaly, cb, force);
    }

    public void auctionSnapshot(List<String> codes, LiveState.Callback<List<MarketModels.Quote>> cb, boolean force) {
        if (codes == null || codes.isEmpty()) { cb.onResult(LiveState.idle(List.of())); return; }
        query(Endpoints.API_A_SHARE_AUCTION_SNAPSHOT,
            params("thscodes", String.join(",", codes), "stage", "final"), List.of(),
            MarketMappers::normalizeAuction, cb, force);
    }

    public void auctionBenchmark(LiveState.Callback<List<SpecialsModels.HotRow>> cb, boolean force) {
        query(Endpoints.API_A_SHARE_AUCTION_SHORT_TERM_BENCHMARK,
            params("date", CalendarDomain.recentWeekday()), List.of(),
            SpecialsMappers::normalizeAuctionBenchmark, cb, force);
    }

    public void auctionOpportunityDates(LiveState.Callback<List<String>> cb, boolean force) {
        query(Endpoints.API_A_SHARE_SPECIAL_DATA_AUCTION_OPPORTUNITY_DATES, params(), List.of(),
            SpecialsMappers::normalizeAuctionDates, cb, force);
    }

    public void auctionOpportunities(String date, LiveState.Callback<List<SpecialsModels.AuctionOppRow>> cb, boolean force) {
        java.util.Map<String, Object> p = params("page", 1, "size", 20, "market", "a_share");
        if (date != null && !date.isEmpty()) p.put("date", date);
        query(Endpoints.API_A_SHARE_SPECIAL_DATA_AUCTION_STOCK_OPPORTUNITIES, p, List.of(),
            SpecialsMappers::normalizeAuctionOpportunities, cb, force);
    }

    /** chip-shape-dates 为 AI 客户端专用权限，日期默认由上游决定，不传 date（与 Web 一致）。 */
    public void chipShape(String shape, String date, LiveState.Callback<List<SpecialsModels.AbnormalRow>> cb, boolean force) {
        java.util.Map<String, Object> p = params("shape", shape == null || shape.isEmpty() ? "double_peak" : shape,
            "page", 1, "size", 20);
        if (date != null && !date.isEmpty()) p.put("date", date);
        query(Endpoints.API_A_SHARE_SPECIAL_DATA_CHIP_SHAPE_STOCKS, p, List.of(),
            SpecialsMappers::normalizeAbnormal, cb, force);
    }

    public void turnoverPrediction(LiveState.Callback<List<SpecialsModels.TurnoverPredictionPoint>> cb, boolean force) {
        query(Endpoints.API_A_SHARE_SPECIAL_DATA_TURNOVER_PREDICTION_SNAPSHOT, params(), List.of(),
            SpecialsMappers::normalizeTurnoverPrediction, cb, force);
    }

    /** 热股榜 + 行情快照补齐价格（工作台/特色页组合查询）。 */
    public void hotListWithQuotes(String period, LiveState.Callback<List<SpecialsModels.HotRow>> cb, boolean force) {
        combined("hot-quotes:" + period, List.of(), 15_000, () -> {
            JsonElement raw = client.getCheckedResult(Endpoints.API_A_SHARE_SPECIAL_DATA_HOT_STOCK_LIST,
                params("period", period == null || period.isEmpty() ? "day" : period, "limit", 50)).raw;
            List<SpecialsModels.HotRow> hot = SpecialsMappers.normalizeHot(raw);
            if (hot.isEmpty()) return hot;
            List<String> codes = new ArrayList<>();
            for (SpecialsModels.HotRow h : hot) if (!h.thscode.isEmpty()) codes.add(h.thscode);
            try {
                JsonElement rawQ = client.getCheckedResult(Endpoints.API_A_SHARE_PRICES_SNAPSHOT,
                    params("thscodes", String.join(",", codes))).raw;
                return SpecialsMappers.mergeHotQuotes(hot, DomainQuotes.normalizeSnapshot(rawQ));
            } catch (Exception e) {
                return hot;
            }
        }, force, cb);
    }
}
