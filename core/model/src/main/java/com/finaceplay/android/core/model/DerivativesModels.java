package com.finaceplay.android.core.model;

import com.google.gson.JsonElement;

import java.util.ArrayList;
import java.util.List;

/** derivatives 域模型（对应 fiance-play src/modules/derivatives/types.ts）。 
 *
 * Finance 产品领域模型层：Models 定义页面与业务层消费的数据结构，Mappers 负责把服务端 JSON 的字段差异、缺失值和兼容格式集中转换为稳定的应用内表示。调用方应优先使用归一化后的模型，不应在 Activity/View 中重复解析原始 JSON；这些类型是当前 Finance 产品契约，不自动构成通用 SDK API。
 */
public final class DerivativesModels {
    private DerivativesModels() {
    }

    public static class VarietyInfo {
        public String thscode = "";
        public String code = "";
        public String name = "";
        public String exchange = "";
        public String plate = "";
        public double last;
        public double changePct;
        public JsonElement raw;

        public VarietyInfo copy() {
            VarietyInfo v = new VarietyInfo();
            v.thscode = thscode; v.code = code; v.name = name; v.exchange = exchange;
            v.plate = plate; v.last = last; v.changePct = changePct; v.raw = raw;
            return v;
        }
    }

    public static class ContractInfo {
        public String thscode = "";
        public String ticker = "";
        public String name = "";
        public String variety = "";
        public String exchange = "";
        public double last;
        public double changePct;
        public double volume;
        public double openInterest;
        public String expireDate = "";
        public String varietyName = "";
        public String listDate = "";
        public String lastTradeDate = "";
        public String lastDeliveryDate = "";
        public Double strikePrice;
        public String underlyingCode = "";
        public String optionType = "";
        public Double contractMultiplier;
        public Double marginRate;
        public Double transactionFee;
        public JsonElement raw;
    }

    public static class PositionRow {
        public String date = "";
        public String thscode = "";
        public String name = "";
        public double rank;
        public String member = "";
        public double buy;
        public double buyChange;
        public double sell;
        public double sellChange;
        public double net;
        public JsonElement raw;
    }

    public static class BasisPoint {
        public long time;
        public double basis;
        public double basisPct;
        public double futuresPrice;
        public double spotPrice;
        public JsonElement raw;
    }

    public static class BasisLatest {
        public String thscode = "";
        public String name = "";
        public double basis;
        public double basisPct;
        public double spot;
        public double close;
        public String variety = "";
    }

    public static class WRRow {
        public String date = "";
        public String thscode = "";
        public String name = "";
        public double receipt;
        public double change;
        public JsonElement raw;
    }

    public static class SessionSlot {
        public final String label;
        public final String start;
        public final String end;
        public final String kind;

        public SessionSlot(String label, String start, String end, String kind) {
            this.label = label;
            this.start = start;
            this.end = end;
            this.kind = kind;
        }
    }

    public static class SessionTimeline {
        public String thscode = "";
        public String name = "";
        public List<SessionSlot> sessions = new ArrayList<>();
    }

    public static class CompanyPositionRow {
        public String date = "";
        public String thscode = "";
        public String varietyCode = "";
        public String companyName = "";
        public double volume;
        public double volumeChange;
        public double longPosition;
        public double longPositionChange;
        public double shortPosition;
        public double shortPositionChange;
        public double netPosition;
        public double netPositionChange;
        public Double dayProfit;
        public Double yearProfit;
        public Double weekWinRate;
        public Double maxFunds;
        public Double yearProfitDays;
        public JsonElement raw;
    }

    public static class AvgPoint {
        public final String date;
        public final Double longAvg;
        public final Double shortAvg;

        public AvgPoint(String date, Double longAvg, Double shortAvg) {
            this.date = date;
            this.longAvg = longAvg;
            this.shortAvg = shortAvg;
        }
    }

    public static class ContractHistoryData {
        public String startDate = "";
        public String endDate = "";
        public List<CompanyPositionRow> positions = new ArrayList<>();
        public List<AvgPoint> averages = new ArrayList<>();
    }

    public static class F10Observation {
        public final String date;
        public final Double value;

        public F10Observation(String date, Double value) {
            this.date = date;
            this.value = value;
        }
    }

    public static class F10Indicator {
        public String indicatorId = "";
        public List<F10Observation> observations = new ArrayList<>();
    }
}
