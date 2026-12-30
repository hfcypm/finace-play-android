package com.finaceplay.android.core.data;

import com.finaceplay.android.core.common.Endpoints;

import com.finaceplay.android.core.common.ApiError;
import com.finaceplay.android.core.common.Fields;
import com.finaceplay.android.core.common.LiveState;
import com.finaceplay.android.core.model.DomainQuotes;
import com.finaceplay.android.core.model.MarketMappers;
import com.finaceplay.android.core.model.MarketModels;
import com.finaceplay.android.core.model.MetaModels;
import com.finaceplay.android.core.model.NewsMappers;
import com.finaceplay.android.core.model.NewsModels;
import com.finaceplay.android.core.model.SpecialsMappers;
import com.finaceplay.android.core.model.SpecialsModels;
import com.finaceplay.android.core.model.StockMappers;
import com.finaceplay.android.core.model.StockModels;
import com.finaceplay.android.core.network.FinanceApiClient;
import com.google.gson.JsonElement;

import java.util.List;

/** stock 域仓库（对应 modules/stock/queries.ts）；面板级 enabled 由 UI 按激活标签控制（只在需要时取数）。 
 *
 * Finance 产品数据层：负责本域查询参数、Finance endpoint、响应映射与 LiveState/LiveStore 的协调。该类型可依赖 Finance 产品模型和缓存策略，但不是可脱离 Finance API 的通用 Framework API；跨项目复用时应由宿主实现自己的业务 Repository。
 */
public class StockRepository extends BaseRepository {
    public StockRepository(FinanceApiClient client, LiveStore store, StockBoardClient board) {
        super(client, store, board);
    }

    private static MarketModels.Quote emptyQuote(String code) {
        MarketModels.Quote q = new MarketModels.Quote();
        q.thscode = code;
        q.ticker = code.split("\\.")[0];
        return q;
    }

    public void nameLookup(String code, LiveState.Callback<String> cb) {
        if (code == null || code.isEmpty()) { cb.onResult(LiveState.idle("")); return; }
        query(Endpoints.API_META_TICKERS_SEARCH, params("q", code.split("\\.")[0], "limit", 10), "",
            raw -> {
                JsonElement item = Fields.get(Fields.data(raw), "item");
                for (JsonElement x : Fields.rows(item)) {
                    String tc = Fields.asStr(Fields.get(x, "thscode"));
                    if (tc.toUpperCase().equals(code.toUpperCase())) return Fields.asStr(Fields.get(x, "name"));
                }
                return "";
            }, cb, false);
    }

    public void quote(String code, LiveState.Callback<MarketModels.Quote> cb, boolean force) {
        query(Endpoints.API_A_SHARE_PRICES_SNAPSHOT, params("thscodes", code), emptyQuote(code), raw -> {
            List<MarketModels.Quote> list = DomainQuotes.normalizeSnapshot(raw);
            return list.isEmpty() ? emptyQuote(code) : list.get(0);
        }, cb, force);
    }

    public void kline(String code, String adjust, LiveState.Callback<List<MarketModels.Candle>> cb, boolean force) {
        query(Endpoints.API_A_SHARE_PRICES_HISTORICAL,
            params("thscode", code, "interval", "1d", "adjust", adjust), List.of(),
            MarketMappers::normalizeKline, cb, force, 365);
    }

    public void valuation(String code, LiveState.Callback<List<StockModels.Valuation>> cb, boolean force) {
        query(Endpoints.API_A_SHARE_VALUATIONS_SNAPSHOT, params("thscodes", code), List.of(),
            StockMappers::normalizeValuations, cb, force);
    }

    public void flowIntraday(String code, LiveState.Callback<List<MarketModels.FlowPoint>> cb, boolean force) {
        query(Endpoints.API_A_SHARE_CAPITAL_FLOW_INTRADAY,
            params("thscode", code, "interval", "1m"), List.of(),
            MarketMappers::normalizeFlow, cb, force, 7);
    }

    public void adjustFactors(String code, LiveState.Callback<List<StockModels.AdjustRow>> cb, boolean force) {
        query(Endpoints.API_A_SHARE_CORPORATE_ACTIONS_ADJUSTMENT_FACTORS, params("thscode", code), List.of(),
            StockMappers::normalizeAdjust, cb, force);
    }

    public void auction(String code, LiveState.Callback<List<MarketModels.Quote>> cb, boolean force) {
        query(Endpoints.API_A_SHARE_AUCTION_SNAPSHOT, params("thscodes", code, "stage", "final"), List.of(),
            MarketMappers::normalizeAuction, cb, force);
    }

    public void notices(String code, LiveState.Callback<List<NewsModels.NoticeRow>> cb, boolean force) {
        query(Endpoints.API_NEWS_NOTICE_LIST,
            params("thscode", code, "ctime", "0", "limit", 20, "classify", "all"), List.of(),
            NewsMappers::normalizeNotices, cb, force);
    }

    public void timeline(String code, LiveState.Callback<List<NewsModels.NewsItem>> cb, boolean force) {
        query(Endpoints.API_NEWS_STOCK_TIMELINE_LIST,
            params("thscode", code, "offset", "first", "size", 20), List.of(),
            NewsMappers::normalizeStockTimeline, cb, force);
    }

    public void abnormal(String code, LiveState.Callback<List<SpecialsModels.AbnormalRow>> cb, boolean force) {
        query(Endpoints.API_A_SHARE_SPECIAL_DATA_ANOMALY_ANALYSIS_STOCK, params("thscodes", code), List.of(),
            SpecialsMappers::normalizeStockAnomaly, cb, force);
    }

    public void institution(String code, LiveState.Callback<List<StockModels.StockInstitutionRow>> cb, boolean force) {
        query(Endpoints.API_A_SHARE_SPECIAL_DATA_DRAGON_TIGER_STOCK_INSTITUTION, params("thscode", code), List.of(),
            SpecialsMappers::normalizeStockInstitution, cb, force);
    }

    public void finIndicators(String code, String report,
                              LiveState.Callback<List<StockModels.FinIndicator>> cb, boolean force) {
        query(Endpoints.API_A_SHARE_FINANCIALS_INDICATORS, params("thscode", code, "report", report), List.of(),
            StockMappers::normalizeFinIndicators, cb, force);
    }

    /** 报表类型白名单映射到端点常量（kind 为调用方字符串，未知类型直接以 REQUEST 错误回调，不发请求）。 */
    private static String statementPath(String kind, boolean batch) {
        if (kind == null) return null;
        switch (kind) {
            case "income-statements":
                return batch ? Endpoints.API_A_SHARE_FINANCIALS_INCOME_STATEMENTS_BATCH
                    : Endpoints.API_A_SHARE_FINANCIALS_INCOME_STATEMENTS;
            case "balance-sheets":
                return batch ? Endpoints.API_A_SHARE_FINANCIALS_BALANCE_SHEETS_BATCH
                    : Endpoints.API_A_SHARE_FINANCIALS_BALANCE_SHEETS;
            case "cash-flow-statements":
                return batch ? Endpoints.API_A_SHARE_FINANCIALS_CASH_FLOW_STATEMENTS_BATCH
                    : Endpoints.API_A_SHARE_FINANCIALS_CASH_FLOW_STATEMENTS;
            default:
                return null;
        }
    }

    public void statements(String code, String kind,
                           LiveState.Callback<List<StockModels.StatementRow>> cb, boolean force) {
        String path = statementPath(kind, false);
        if (path == null) {
            cb.onResult(LiveState.error(List.of(),
                new ApiError(ApiError.Kind.REQUEST, "不支持的报表类型：" + kind)));
            return;
        }
        query(path,
            params("thscode", code, "period", "quarterly", "limit", 8), List.of(),
            StockMappers::normalizeStatements, cb, force);
    }

    /** 多股财务报表对比：单次最多 10 只，所有标的共用报告期与取数模式 */
    public void statementsBatch(List<String> codes, String kind, String period, int limit,
                                LiveState.Callback<List<StockModels.StatementGroup>> cb, boolean force) {
        if (codes == null || codes.isEmpty()) { cb.onResult(LiveState.idle(List.of())); return; }
        String path = statementPath(kind, true);
        if (path == null) {
            cb.onResult(LiveState.error(List.of(),
                new ApiError(ApiError.Kind.REQUEST, "不支持的报表类型：" + kind)));
            return;
        }
        query(path,
            params("thscodes", String.join(",", codes), "period", period, "limit", limit), List.of(),
            StockMappers::normalizeStatementGroups, cb, force);
    }

    public void sectorMembership(String code,
                                 LiveState.Callback<List<StockModels.StockSectorMembership>> cb, boolean force) {
        query(Endpoints.API_A_SHARE_INDEX_CONSTITUENTS_THS_INDEX_LIST_BY_STOCK, params("thscode", code), List.of(),
            StockMappers::normalizeStockSectors, cb, force);
    }

    public void noticeDetail(String seq, LiveState.Callback<NewsModels.NoticeDetail> cb, boolean force) {
        NewsModels.NoticeDetail empty = new NewsModels.NoticeDetail();
        query(Endpoints.API_NEWS_NOTICE_DETAIL, params("seq", seq == null ? "" : seq), empty,
            NewsMappers::normalizeNoticeDetail, cb, force);
    }

    /** 资金流向实时快照（单只 A 股，AI 客户端专用权限） */
    public void capitalFlowSnapshot(String code,
                                    LiveState.Callback<StockModels.CapitalFlowSnapshot> cb, boolean force) {
        query(Endpoints.API_A_SHARE_CAPITAL_FLOW_SNAPSHOT, params("thscode", code), null,
            StockMappers::normalizeCapitalFlowSnapshot, cb, force);
    }

    public void capitalFlowHistorical(String code,
                                      LiveState.Callback<List<MarketModels.FlowPoint>> cb, boolean force) {
        query(Endpoints.API_A_SHARE_CAPITAL_FLOW_HISTORICAL,
            params("thscode", code, "interval", "1d"), List.of(),
            MarketMappers::normalizeFlow, cb, force, 90);
    }

    public void highFrequencyIntraday(String code, String date,
                                      LiveState.Callback<List<MarketModels.TickPoint>> cb, boolean force) {
        query(Endpoints.API_A_SHARE_HIGH_FREQUENCY_INTRADAY,
            params("thscode", code, "date", date), List.of(),
            MarketMappers::normalizeIntraday, cb, force);
    }

    public void highFrequencyHistorical(String code,
                                        LiveState.Callback<List<MarketModels.Candle>> cb, boolean force) {
        query(Endpoints.API_A_SHARE_HIGH_FREQUENCY_HISTORICAL,
            params("thscode", code, "interval", "1d"), List.of(),
            MarketMappers::normalizeKline, cb, force, 30);
    }

    /** 指数成分行情批量取数（板块对比用）也供 indices 域复用时调用 MarketRepository。 */
    public void constituents(List<MetaModels.Ticker> raw,
                             LiveState.Callback<List<MarketModels.Quote>> cb, boolean force) {
        // 仅占位兼容：具体实现见 IndicesRepository.constituentQuotes
        cb.onResult(LiveState.idle(List.of()));
    }
}
