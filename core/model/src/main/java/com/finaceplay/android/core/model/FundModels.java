package com.finaceplay.android.core.model;

import com.google.gson.JsonElement;

import java.util.ArrayList;
import java.util.List;

/** fund 域模型（对应 fiance-play src/modules/fund/types.ts）。 
 *
 * Finance 产品领域模型层：Models 定义页面与业务层消费的数据结构，Mappers 负责把服务端 JSON 的字段差异、缺失值和兼容格式集中转换为稳定的应用内表示。调用方应优先使用归一化后的模型，不应在 Activity/View 中重复解析原始 JSON；这些类型是当前 Finance 产品契约，不自动构成通用 SDK API。
 */
public final class FundModels {
    private FundModels() {
    }

    public static class ManagerBrief {
        public String managerId = "";
        public String name = "";
        public Double tenureReturnPct;
        public Double tenureDays;
    }

    public static class TradeRule {
        public final String title;
        public final String time;

        public TradeRule(String title, String time) {
            this.title = title;
            this.time = time;
        }
    }

    public static class RateItem {
        public String type = "";
        public String condition = "";
        public String standard = "";
        public String discounted = "";
    }

    public static class FundProfile {
        public String thscode = "";
        public String ticker = "";
        public String name = "";
        public String fundType = "";
        public String establishDate = "";
        public String custodian = "";
        public String manager = "";
        public String companyId = "";
        public String companyName = "";
        public String benchmark = "";
        public String trackingError = "";
        public String riskLevel = "";
        public String dividend = "";
        public String purchase = "";
        public Double fundScale;
        public Double unitNav;
        public List<ManagerBrief> managerList = new ArrayList<>();
        public List<TradeRule> tradeRules = new ArrayList<>();
        public List<RateItem> rates = new ArrayList<>();
        public JsonElement raw;
    }

    public static class NavPoint {
        public long time;
        public double unitNav;
        public double adjNav;
        public double changePct;
        public String thscode = "";
    }

    public static class ReturnRow {
        public String range = "";
        public String label = "";
        public double value;
        public Double rank;
        public Double total;
    }

    public static class AllocItem {
        public final String name;
        public final double value;
        public final Double change;

        public AllocItem(String name, double value, Double change) {
            this.name = name;
            this.value = value;
            this.change = change;
        }
    }

    public static class AllocHistoryPoint {
        public long time;
        public double stock;
        public double bond;
        public double deposit;
    }

    public static class HoldingRow {
        public String thscode = "";
        public String ticker = "";
        public String name = "";
        public double changePct;
        public double weight;
        public double shares;
        public double marketValue;
        public String reportDate = "";
        public JsonElement raw;
    }

    public static class ManagerInfo {
        public String managerId = "";
        public String name = "";
        public String tenure = "";
        public double tenureDays;
        public double bestReturn;
        public double totalAum;
        public double fundCount;
        public String company = "";
        public String style = "";
        public String degree = "";
        public Double annualReturnPct;
        public Double maxReturnPct;
        public String resume = "";
        public String photoUrl = "";
        public JsonElement raw;
    }

    public static class HolderRow {
        public String holderName = "";
        public String holderType = "";
        public double shares;
        public double weight;
        public String reportDate = "";
        public JsonElement raw;
    }

    public static class DivRow {
        public String date = "";
        public String type = "";
        public double value;
        public String registrationDate = "";
        public String status = "";
        public JsonElement raw;
    }

    public static class CompanyInfo {
        public String companyId = "";
        public String name = "";
        public String shortName = "";
        public String establishDate = "";
        public double totalFunds;
        public double totalAum;
        public double rank;
        public JsonElement raw;
    }

    public static class FinTablePeriod {
        public String endDate = "";
        public String report = "";
        public List<StockModels.Item> items = new ArrayList<>();
    }

    public static class BacktestTrade {
        public String date = "";
        public String type = "";
        public double price;
        public double amount;
        public double shares;
        public Double profit;
    }

    public static class BacktestData {
        public String startDate = "";
        public String endDate = "";
        public Double strategyReturn;
        public Double fundReturn;
        public Double excessReturn;
        public Double winRate;
        public Double maxDrawdown;
        public double tradeCount;
        public List<MarketModels.SeriesPoint> curve = new ArrayList<>();
        public List<BacktestTrade> trades = new ArrayList<>();
    }

    public static class DiagScore {
        public final String name;
        public final double value;

        public DiagScore(String name, double value) {
            this.name = name;
            this.value = value;
        }
    }

    public static class Resilience {
        public final String label;
        public final double maxDown;
        public final double sharpe;

        public Resilience(String label, double maxDown, double sharpe) {
            this.label = label;
            this.maxDown = maxDown;
            this.sharpe = sharpe;
        }
    }

    public static class DiagYearScore {
        public String year = "";
        public List<DiagScore> scores = new ArrayList<>();
        public List<Resilience> resilience = new ArrayList<>();
    }

    public static class HolderStructure {
        public String date = "";
        public double instPct;
        public double retailPct;
        public double holderCount;
        public double avgShare;
    }

    public static class FundVolatilityRow {
        public String thscode = "";
        /** 上游最新净值波动 RSI 原值，0~1 比例、四位小数（与历史指标 rsi_pct 相差 100 倍） */
        public Double rsi;
    }

    public static class FundReportDateOption {
        public String label = "";
        public double startMs;
        public double endMs;
        public String endDate = "";
    }

    public static class FundKlineGroup {
        public String thscode = "";
        public List<MarketModels.Candle> candles = new ArrayList<>();
    }

    public static class QuotaFund {
        public String thscode = "";
        public String fundName = "";
        public String quota = "";
        public String year = "";
        public String group = "";
    }

    public static class QuotaSummaryRow {
        public String name = "";
        public String unlimited = "";
        public String totalLimit = "";
        public String total = "";
        public String buy = "";
    }
}
