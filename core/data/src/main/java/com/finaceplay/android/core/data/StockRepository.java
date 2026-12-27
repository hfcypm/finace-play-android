package com.finaceplay.android.core.data;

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

/** stock 域仓库（对应 modules/stock/queries.ts）；面板级 enabled 由 UI 按激活标签控制（只在需要时取数）。 */
public final class StockRepository extends BaseRepository {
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
        query("/api/meta/tickers/search", params("q", code.split("\\.")[0], "limit", 10), "",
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
        query("/api/a-share/prices/snapshot", params("thscodes", code), emptyQuote(code), raw -> {
            List<MarketModels.Quote> list = DomainQuotes.normalizeSnapshot(raw);
            return list.isEmpty() ? emptyQuote(code) : list.get(0);
        }, cb, force);
    }

    public void kline(String code, String adjust, LiveState.Callback<List<MarketModels.Candle>> cb, boolean force) {
        query("/api/a-share/prices/historical",
            params("thscode", code, "interval", "1d", "adjust", adjust), List.of(),
            MarketMappers::normalizeKline, cb, force, 365);
    }

    public void valuation(String code, LiveState.Callback<List<StockModels.Valuation>> cb, boolean force) {
        query("/api/a-share/valuations/snapshot", params("thscodes", code), List.of(),
            StockMappers::normalizeValuations, cb, force);
    }

    public void flowIntraday(String code, LiveState.Callback<List<MarketModels.FlowPoint>> cb, boolean force) {
        query("/api/a-share/capital-flow/intraday",
            params("thscode", code, "interval", "1m"), List.of(),
            MarketMappers::normalizeFlow, cb, force, 7);
    }

    public void adjustFactors(String code, LiveState.Callback<List<StockModels.AdjustRow>> cb, boolean force) {
        query("/api/a-share/corporate-actions/adjustment-factors", params("thscode", code), List.of(),
            StockMappers::normalizeAdjust, cb, force);
    }

    public void auction(String code, LiveState.Callback<List<MarketModels.Quote>> cb, boolean force) {
        query("/api/a-share/auction/snapshot", params("thscodes", code, "stage", "final"), List.of(),
            MarketMappers::normalizeAuction, cb, force);
    }

    public void notices(String code, LiveState.Callback<List<NewsModels.NoticeRow>> cb, boolean force) {
        query("/api/news/notice/list",
            params("thscode", code, "ctime", "0", "limit", 20, "classify", "all"), List.of(),
            NewsMappers::normalizeNotices, cb, force);
    }

    public void timeline(String code, LiveState.Callback<List<NewsModels.NewsItem>> cb, boolean force) {
        query("/api/news/stock/timeline-list",
            params("thscode", code, "offset", "first", "size", 20), List.of(),
            NewsMappers::normalizeStockTimeline, cb, force);
    }

    public void abnormal(String code, LiveState.Callback<List<SpecialsModels.AbnormalRow>> cb, boolean force) {
        query("/api/a-share/special-data/anomaly-analysis-stock", params("thscodes", code), List.of(),
            SpecialsMappers::normalizeStockAnomaly, cb, force);
    }

    public void institution(String code, LiveState.Callback<List<StockModels.StockInstitutionRow>> cb, boolean force) {
        query("/api/a-share/special-data/dragon-tiger-stock-institution", params("thscode", code), List.of(),
            SpecialsMappers::normalizeStockInstitution, cb, force);
    }

    public void finIndicators(String code, String report,
                              LiveState.Callback<List<StockModels.FinIndicator>> cb, boolean force) {
        query("/api/a-share/financials/indicators", params("thscode", code, "report", report), List.of(),
            StockMappers::normalizeFinIndicators, cb, force);
    }

    public void statements(String code, String kind,
                           LiveState.Callback<List<StockModels.StatementRow>> cb, boolean force) {
        query("/api/a-share/financials/" + kind,
            params("thscode", code, "period", "quarterly", "limit", 8), List.of(),
            StockMappers::normalizeStatements, cb, force);
    }

    /** 多股财务报表对比：单次最多 10 只，所有标的共用报告期与取数模式 */
    public void statementsBatch(List<String> codes, String kind, String period, int limit,
                                LiveState.Callback<List<StockModels.StatementGroup>> cb, boolean force) {
        if (codes == null || codes.isEmpty()) { cb.onResult(LiveState.idle(List.of())); return; }
        query("/api/a-share/financials/" + kind + "-batch",
            params("thscodes", String.join(",", codes), "period", period, "limit", limit), List.of(),
            StockMappers::normalizeStatementGroups, cb, force);
    }

    public void sectorMembership(String code,
                                 LiveState.Callback<List<StockModels.StockSectorMembership>> cb, boolean force) {
        query("/api/a-share-index/constituents/ths-index-list-by-stock", params("thscode", code), List.of(),
            StockMappers::normalizeStockSectors, cb, force);
    }

    public void noticeDetail(String seq, LiveState.Callback<NewsModels.NoticeDetail> cb, boolean force) {
        NewsModels.NoticeDetail empty = new NewsModels.NoticeDetail();
        query("/api/news/notice/detail", params("seq", seq == null ? "" : seq), empty,
            NewsMappers::normalizeNoticeDetail, cb, force);
    }

    /** 资金流向实时快照（单只 A 股，AI 客户端专用权限） */
    public void capitalFlowSnapshot(String code,
                                    LiveState.Callback<StockModels.CapitalFlowSnapshot> cb, boolean force) {
        query("/api/a-share/capital-flow/snapshot", params("thscode", code), null,
            StockMappers::normalizeCapitalFlowSnapshot, cb, force);
    }

    public void capitalFlowHistorical(String code,
                                      LiveState.Callback<List<MarketModels.FlowPoint>> cb, boolean force) {
        query("/api/a-share/capital-flow/historical",
            params("thscode", code, "interval", "1d"), List.of(),
            MarketMappers::normalizeFlow, cb, force, 90);
    }

    public void highFrequencyIntraday(String code, String date,
                                      LiveState.Callback<List<MarketModels.TickPoint>> cb, boolean force) {
        query("/api/a-share/high-frequency/intraday",
            params("thscode", code, "date", date), List.of(),
            MarketMappers::normalizeIntraday, cb, force);
    }

    public void highFrequencyHistorical(String code,
                                        LiveState.Callback<List<MarketModels.Candle>> cb, boolean force) {
        query("/api/a-share/high-frequency/historical",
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
