package com.finaceplay.android.core.data;

import com.finaceplay.android.core.common.Endpoints;

import com.finaceplay.android.core.common.ApiError;
import com.finaceplay.android.core.common.ApiSession;
import com.finaceplay.android.core.common.CalendarDomain;
import com.finaceplay.android.core.common.Fields;
import com.finaceplay.android.core.common.LiveState;
import com.finaceplay.android.core.model.IpoMappers;
import com.finaceplay.android.core.model.MetaMappers;
import com.finaceplay.android.core.model.MetaModels;
import com.finaceplay.android.core.network.FinanceApiClient;
import com.google.gson.JsonElement;

import java.util.List;
import java.util.Map;

/** meta / ipo / hk / dump / api 浏览器仓库（对应 modules/meta、modules/ipo queries.ts 与工具页）。 
 *
 * Finance 产品数据层：负责本域查询参数、Finance endpoint、响应映射与 LiveState/LiveStore 的协调。该类型可依赖 Finance 产品模型和缓存策略，但不是可脱离 Finance API 的通用 Framework API；跨项目复用时应由宿主实现自己的业务 Repository。
 */
public class MetaRepository extends BaseRepository {
    public MetaRepository(FinanceApiClient client, LiveStore store, StockBoardClient board) {
        super(client, store, board);
    }

    public static class DumpLink {
        public String url = "";
        public Long expiresInSeconds;
        public String expiresAt = "";
        public String path = "";
        public String dumpId = "";
    }

    public static class ConnResult {
        public boolean ok;
        public long elapsedMs;
        public String message = "";
    }

    public void tickerSearch(String q, LiveState.Callback<List<MetaModels.Ticker>> cb, boolean force) {
        if (q == null || q.trim().isEmpty()) {
            cb.onResult(LiveState.idle(List.of()));
            return;
        }
        query(Endpoints.API_META_TICKERS_SEARCH, params("q", q.trim(), "limit", 20), List.of(),
            MetaMappers::normalizeTickers, cb, force);
    }

    public void tickerList(String assetType, int limit, int offset,
                           LiveState.Callback<List<MetaModels.Ticker>> cb, boolean force) {
        query(Endpoints.API_META_TICKERS_LIST,
            params("asset_type", assetType, "limit", limit, "offset", offset), List.of(),
            MetaMappers::normalizeTickers, cb, force);
    }

    public void tradingCalendar(LiveState.Callback<List<MetaModels.CalendarDay>> cb, boolean force) {
        query(Endpoints.API_A_SHARE_CALENDAR_TRADING_DAYS,
            params("start_date", CalendarDomain.isoDate(-15).replace("-", ""),
                "end_date", CalendarDomain.isoDate(45).replace("-", "")),
            List.of(), MetaMappers::normalizeCalendar, cb, force);
    }

    /** 最新已确认交易日；无日历数据时回退最近工作日（对应 Web useLatestTradingDay）。 */
    public String latestTradingDay(List<MetaModels.CalendarDay> days) {
        String today = CalendarDomain.isoDate(0);
        String v = CalendarDomain.tradingDay(days, today);
        return v.isEmpty() ? CalendarDomain.recentWeekday() : v;
    }

    public void ashareIpo(String market, String status,
                          LiveState.Callback<List<MetaModels.OfferingRow>> cb, boolean force) {
        query(Endpoints.API_A_SHARE_IPO_CALENDAR_LIST, params("market", market, "status", status), List.of(),
            IpoMappers::normalizeAshareIpo, cb, force);
    }

    public void hkIpo(String status, LiveState.Callback<List<MetaModels.HkIpoRow>> cb, boolean force) {
        query(Endpoints.API_HK_SHARE_IPO_CALENDAR_LIST, params("status", status), List.of(),
            IpoMappers::normalizeHkIpo, cb, force);
    }

    public void hkApplications(int page, LiveState.Callback<List<MetaModels.HkAppRow>> cb, boolean force) {
        query(Endpoints.API_HK_SHARE_IPO_APPLICATION_LIST, params("page", page), List.of(),
            IpoMappers::normalizeHkApplication, cb, force);
    }

    public void hkIssueDetail(String issueCode,
                              LiveState.Callback<MetaModels.HkIpoRow> cb, boolean force) {
        MetaModels.HkIpoRow empty = new MetaModels.HkIpoRow();
        if (issueCode == null || issueCode.isEmpty()) {
            cb.onResult(LiveState.idle(empty));
            return;
        }
        query(Endpoints.API_HK_SHARE_IPO_ISSUE_DETAIL, params("issue_code", issueCode), empty, raw -> {
            JsonElement d = Fields.data(raw);
            MetaModels.HkIpoRow r = new MetaModels.HkIpoRow();
            r.issueCode = Fields.asStr(Fields.get(d, "issue_code"));
            if (r.issueCode.isEmpty()) r.issueCode = issueCode;
            r.ticker = r.issueCode;
            JsonElement range = Fields.get(d, "issue_price_range");
            r.priceLow = Fields.numOf(Fields.get(range, "lower"));
            r.priceHigh = Fields.numOf(Fields.get(range, "upper"));
            r.lots = Fields.numOf(Fields.get(d, "lot_size"));
            String currency = Fields.asStr(Fields.get(d, "currency"));
            r.statusText = currency.isEmpty() ? "HKD" : currency;
            r.name = Fields.pickStr(d, new String[]{"name", "stock_name", "company_name"});
            return r;
        }, cb, force);
    }

    /** 数据导出：获取一次性预签名下载链接（约 5 分钟有效，不缓存）。 */
    public void dumpLink(String path, String dumpId, LiveState.Callback<DumpLink> cb) {
        once(() -> {
            FinanceApiClient.ProxyResult res = client.getCheckedResult(path, params());
            DumpLink out = new DumpLink();
            out.path = path;
            out.dumpId = dumpId;
            JsonElement d = res.data;
            out.url = Fields.asStr(Fields.get(d, "presigned_url"));
            if (out.url.isEmpty()) throw new ApiError(ApiError.Kind.CONTRACT, "接口未返回预签名下载链接");
            JsonElement exp = Fields.get(d, "expires_in_seconds");
            out.expiresInSeconds = exp != null && !exp.isJsonNull() ? (long) Fields.numOf(exp) : null;
            out.expiresAt = Fields.asStr(Fields.get(d, "presigned_url_expires_at"));
            return out;
        }, cb);
    }

    /** 连通性实测（设置页）：以轻量检索请求验证地址与凭据。 */
    public void testConnection(LiveState.Callback<ConnResult> cb) {
        once(() -> {
            long start = System.currentTimeMillis();
            ConnResult out = new ConnResult();
            try {
                FinanceApiClient.ProxyResult res = client.callRaw(Endpoints.API_META_TICKERS_SEARCH,
                    params("q", "平安", "limit", 1));
                out.elapsedMs = System.currentTimeMillis() - start;
                if (res.ok) {
                    out.ok = true;
                    out.message = "连接成功";
                } else {
                    out.ok = false;
                    out.message = ApiError.classify(res.code, res.message, res.status, res.requestId).getMessage();
                }
            } catch (ApiError e) {
                out.elapsedMs = System.currentTimeMillis() - start;
                out.ok = false;
                out.message = e.getMessage();
            }
            return out;
        }, cb);
    }

    /** API 浏览器原始调用：返回 ProxyResult 信封（不抛业务错误、网络错误除外）。 */
    public void apiCall(String path, Map<String, Object> params,
                        LiveState.Callback<FinanceApiClient.ProxyResult> cb) {
        once(() -> client.callRaw(path, params == null ? params() : params), cb);
    }

    public String currentBaseUrl() {
        return ApiSession.getBaseUrl();
    }
}
