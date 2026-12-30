package com.finaceplay.android.core.data;

import com.finaceplay.android.core.common.Endpoints;

import com.finaceplay.android.core.common.CalendarDomain;
import com.finaceplay.android.core.common.Fields;
import com.finaceplay.android.core.common.LiveState;
import com.finaceplay.android.core.model.DerivativesMappers;
import com.finaceplay.android.core.model.DerivativesModels;
import com.finaceplay.android.core.model.MarketMappers;
import com.finaceplay.android.core.model.MarketModels;
import com.finaceplay.android.core.model.MetaMappers;
import com.finaceplay.android.core.model.MetaModels;
import com.finaceplay.android.core.network.FinanceApiClient;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** derivatives 域仓库（对应 modules/derivatives/queries.ts，含期货与期权）。 
 *
 * Finance 产品数据层：负责本域查询参数、Finance endpoint、响应映射与 LiveState/LiveStore 的协调。该类型可依赖 Finance 产品模型和缓存策略，但不是可脱离 Finance API 的通用 Framework API；跨项目复用时应由宿主实现自己的业务 Repository。
 */
public final class DerivativesRepository extends BaseRepository {
    public DerivativesRepository(FinanceApiClient client, LiveStore store, StockBoardClient board) {
        super(client, store, board);
    }

    public static class CompanyOption {
        public final String id;
        public final String name;

        public CompanyOption(String id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    public void futuresVarieties(LiveState.Callback<List<DerivativesModels.VarietyInfo>> cb, boolean force) {
        query(Endpoints.API_FUTURES_VARIETIES_LIST, params(), List.of(),
            DerivativesMappers::normalizeVarieties, cb, force);
    }

    /** 品种资料 + 品种日持仓（含主力收盘价与涨跌幅）合并真实行情 */
    public void futuresVarietiesWithQuote(String tradeDate,
                                          LiveState.Callback<List<DerivativesModels.VarietyInfo>> cb, boolean force) {
        combined("futures-varieties-quote:" + tradeDate, List.of(), 15_000, () -> {
            JsonElement rawV = client.getCheckedResult(Endpoints.API_FUTURES_VARIETIES_LIST, params()).raw;
            List<DerivativesModels.VarietyInfo> varieties = DerivativesMappers.normalizeVarieties(rawV);
            if (tradeDate == null || tradeDate.isEmpty()) return varieties;
            Map<String, JsonElement> pmap = new HashMap<>();
            try {
                JsonElement rawP = client.getCheckedResult(Endpoints.API_FUTURES_POSITIONS_VARIETY_DAILY,
                    params("date", tradeDate)).raw;
                JsonElement item = Fields.get(Fields.data(rawP), "item");
                for (JsonElement p : Fields.rows(item)) {
                    pmap.put(Fields.asStr(Fields.get(p, "variety_code")), p);
                }
            } catch (Exception ignored) {
                // 持仓不可用时仅展示品种资料本身（与 Web quoteError 并存展示一致）
            }
            List<DerivativesModels.VarietyInfo> out = new ArrayList<>(varieties.size());
            for (DerivativesModels.VarietyInfo item : varieties) {
                JsonElement p = pmap.get(item.code);
                if (p == null) { out.add(item); continue; }
                DerivativesModels.VarietyInfo c = item.copy();
                double close = Fields.numOf(Fields.get(p, "main_close_price"));
                double chg = Fields.numOf(Fields.get(p, "main_change_ratio"));
                if (close != 0) c.last = close;
                c.changePct = Double.isFinite(chg)
                    ? (Math.abs(chg) <= 1 && chg != 0 ? Math.round(chg * 10000.0) / 100.0 : Math.round(chg * 100.0) / 100.0)
                    : item.changePct;
                String vn = Fields.asStr(Fields.get(p, "variety_name"));
                if ((c.name == null || c.name.isEmpty()) && !vn.isEmpty()) c.name = vn;
                out.add(c);
            }
            return out;
        }, force, cb);
    }

    public enum FuturesMode { MAIN, SECONDARY, CONTINUOUS, LIST, COMMODITY }

    public void futuresContracts(FuturesMode mode, String variety,
                                 LiveState.Callback<List<DerivativesModels.ContractInfo>> cb, boolean force) {
        String path = switch (mode) {
            case MAIN -> Endpoints.API_FUTURES_CONTRACTS_MAIN_LIST;
            case SECONDARY -> Endpoints.API_FUTURES_CONTRACTS_SECONDARY_MAIN_LIST;
            case CONTINUOUS -> Endpoints.API_FUTURES_CONTRACTS_MAIN_CONTINUOUS_LIST;
            case COMMODITY -> Endpoints.API_FUTURES_CONTRACTS_COMMODITY_INDEX_LIST;
            default -> Endpoints.API_FUTURES_CONTRACTS_LIST;
        };
        Map<String, Object> p = mode == FuturesMode.LIST ? params("limit", 500, "offset", 0) : params();
        query(path, p, List.of(), raw -> {
            List<DerivativesModels.ContractInfo> list = DerivativesMappers.normalizeContracts(raw);
            if (variety == null || variety.isEmpty()) return list;
            List<DerivativesModels.ContractInfo> out = new ArrayList<>();
            for (DerivativesModels.ContractInfo c : list) if (variety.equals(c.variety)) out.add(c);
            return out;
        }, cb, force);
    }

    private static DerivativesModels.ContractInfo singleContract(JsonElement raw) {
        JsonObject wrap = new JsonObject();
        JsonObject inner = new JsonObject();
        JsonElement d = Fields.data(raw) != null ? Fields.data(raw) : new JsonObject();
        com.google.gson.JsonArray arr = new com.google.gson.JsonArray();
        arr.add(d);
        inner.add("item", arr);
        wrap.add("data", inner);
        List<DerivativesModels.ContractInfo> list = DerivativesMappers.normalizeContracts(wrap);
        return list.isEmpty() ? null : list.get(0);
    }

    public void futuresDetail(String code, LiveState.Callback<DerivativesModels.ContractInfo> cb, boolean force) {
        query(Endpoints.API_FUTURES_CONTRACTS_DETAIL, params("thscode", code), null,
            DerivativesRepository::singleContract, cb, force);
    }

    public void futuresKline(String code, LiveState.Callback<List<MarketModels.Candle>> cb, boolean force) {
        query(Endpoints.API_FUTURES_PRICES_DAILY, params("thscode", code, "time_period", "day_1"), List.of(),
            MarketMappers::normalizeKline, cb, force, 365);
    }

    public void futuresIntraday(String code, LiveState.Callback<List<MarketModels.TickPoint>> cb, boolean force) {
        query(Endpoints.API_FUTURES_PRICES_INTRADAY, params("thscode", code, "session", "intraday"), List.of(),
            MarketMappers::normalizeIntraday, cb, force);
    }

    public void futuresPositions(String date, LiveState.Callback<List<DerivativesModels.PositionRow>> cb, boolean force) {
        query(Endpoints.API_FUTURES_POSITIONS_VARIETY_DAILY,
            params("date", date == null || date.isEmpty() ? CalendarDomain.recentWeekday() : date), List.of(),
            DerivativesMappers::normalizePositions, cb, force);
    }

    public void futuresContractPositions(String code, String variety, String date,
                                         LiveState.Callback<List<DerivativesModels.PositionRow>> cb, boolean force) {
        query(Endpoints.API_FUTURES_POSITIONS_CONTRACT_DAILY,
            params("thscode", code, "variety", variety, "date", date), List.of(),
            DerivativesMappers::normalizePositions, cb, force);
    }

    public void futuresCompanies(LiveState.Callback<List<CompanyOption>> cb, boolean force) {
        query(Endpoints.API_FUTURES_POSITIONS_COMPANY_LIST, params(), List.of(), raw -> {
            List<CompanyOption> out = new ArrayList<>();
            JsonElement item = Fields.get(Fields.data(raw), "item");
            for (JsonElement x : Fields.rows(item)) {
                out.add(new CompanyOption(
                    Fields.asStr(Fields.get(x, "company_id")), Fields.asStr(Fields.get(x, "company_name"))));
            }
            return out;
        }, cb, force);
    }

    public void futuresCompanyVarietyPositions(String varieties, String date,
                                               LiveState.Callback<List<DerivativesModels.CompanyPositionRow>> cb, boolean force) {
        query(Endpoints.API_FUTURES_POSITIONS_COMPANY_VARIETY_DAILY,
            params("varieties", varieties, "date", date), List.of(),
            DerivativesMappers::normalizeCompanyPositions, cb, force);
    }

    public void futuresContractHistorical(String thscode, String variety, String company, String startDate,
                                          LiveState.Callback<DerivativesModels.ContractHistoryData> cb, boolean force) {
        DerivativesModels.ContractHistoryData empty = new DerivativesModels.ContractHistoryData();
        query(Endpoints.API_FUTURES_POSITIONS_CONTRACT_HISTORICAL,
            params("thscode", thscode, "variety", variety, "company", company, "start_date", startDate), empty,
            DerivativesMappers::normalizeContractHistory, cb, force);
    }

    public void futuresBasis(String code, LiveState.Callback<List<DerivativesModels.BasisPoint>> cb, boolean force) {
        query(Endpoints.API_FUTURES_BASIS_HISTORICAL, params("thscode", code), List.of(),
            DerivativesMappers::normalizeBasis, cb, force);
    }

    public void futuresMainBasis(LiveState.Callback<List<DerivativesModels.BasisLatest>> cb, boolean force) {
        query(Endpoints.API_FUTURES_BASIS_MAIN_CONTINUOUS_LATEST, params(), List.of(), raw -> {
            List<DerivativesModels.BasisLatest> list = DerivativesMappers.normalizeBasisLatest(raw);
            Set<String> seen = new HashSet<>();
            List<DerivativesModels.BasisLatest> out = new ArrayList<>();
            for (DerivativesModels.BasisLatest x : list) {
                if (seen.add(x.thscode)) out.add(x);
            }
            return out;
        }, cb, force);
    }

    public void futuresWarehouse(String code, String startDate, String endDate,
                                 LiveState.Callback<List<DerivativesModels.WRRow>> cb, boolean force) {
        query(Endpoints.API_FUTURES_WAREHOUSE_RECEIPTS_HISTORICAL,
            params("thscode", code,
                "start_date", startDate == null || startDate.isEmpty() ? CalendarDomain.isoDate(-45) : startDate,
                "end_date", endDate == null || endDate.isEmpty() ? CalendarDomain.isoDate(0) : endDate),
            List.of(), DerivativesMappers::normalizeWarehouse, cb, force);
    }

    public void futuresCalendar(String code, LiveState.Callback<List<MetaModels.CalendarDay>> cb, boolean force) {
        query(Endpoints.API_FUTURES_CALENDAR_TRADING_SCHEDULE,
            params("thscode", code, "start_date", CalendarDomain.isoDate(0), "end_date", CalendarDomain.isoDate(30)),
            List.of(), MetaMappers::normalizeCalendar, cb, force);
    }

    public void futuresSessionTimeline(String code,
                                       LiveState.Callback<DerivativesModels.SessionTimeline> cb, boolean force) {
        query(Endpoints.API_FUTURES_CALENDAR_SESSION_TIMELINE, params("thscode", code),
            new DerivativesModels.SessionTimeline(), DerivativesMappers::normalizeSessionTimeline, cb, force);
    }

    public void futuresF10(String indicatorIds, String startDate, String endDate,
                           LiveState.Callback<List<DerivativesModels.F10Indicator>> cb, boolean force) {
        query(Endpoints.API_FUTURES_FUNDAMENTALS_INDICATORS_HISTORICAL,
            params("indicator_ids", indicatorIds, "start_date", startDate, "end_date", endDate), List.of(),
            DerivativesMappers::normalizeF10Indicators, cb, force);
    }

    public void futuresVarietyPlates(
        LiveState.Callback<List<DerivativesMappers.VarietyPlate>> cb, boolean force) {
        query(Endpoints.API_FUTURES_VARIETY_PLATES_LIST, params(), List.of(),
            DerivativesMappers::normalizeVarietyPlates, cb, force);
    }

    public void optionsVarieties(LiveState.Callback<List<DerivativesModels.VarietyInfo>> cb, boolean force) {
        query(Endpoints.API_OPTIONS_VARIETIES_LIST, params(), List.of(),
            DerivativesMappers::normalizeVarieties, cb, force);
    }

    public void optionsContracts(LiveState.Callback<List<DerivativesModels.ContractInfo>> cb, boolean force) {
        query(Endpoints.API_OPTIONS_CONTRACTS_LIST, params("limit", 1000, "offset", 0), List.of(),
            DerivativesMappers::normalizeContracts, cb, force);
    }

    public void optionDetail(String code, LiveState.Callback<DerivativesModels.ContractInfo> cb, boolean force) {
        query(Endpoints.API_OPTIONS_CONTRACTS_DETAIL, params("thscode", code), null,
            DerivativesRepository::singleContract, cb, force);
    }

    public void optionKline(String code, LiveState.Callback<List<MarketModels.Candle>> cb, boolean force) {
        query(Endpoints.API_OPTIONS_PRICES_DAILY, params("thscode", code, "time_period", "day_1"), List.of(),
            MarketMappers::normalizeKline, cb, force, 365);
    }

    public void optionIntraday(String code, LiveState.Callback<List<MarketModels.TickPoint>> cb, boolean force) {
        query(Endpoints.API_OPTIONS_PRICES_INTRADAY, params("thscode", code, "session", "intraday"), List.of(),
            MarketMappers::normalizeIntraday, cb, force);
    }

    public void optionSessionTimeline(String code,
                                      LiveState.Callback<DerivativesModels.SessionTimeline> cb, boolean force) {
        query(Endpoints.API_OPTIONS_CALENDAR_SESSION_TIMELINE, params("thscode", code),
            new DerivativesModels.SessionTimeline(), DerivativesMappers::normalizeSessionTimeline, cb, force);
    }
}
