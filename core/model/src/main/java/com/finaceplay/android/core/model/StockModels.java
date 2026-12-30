package com.finaceplay.android.core.model;

import com.google.gson.JsonElement;

import java.util.ArrayList;
import java.util.List;

/** stock 域模型（对应 fiance-play src/modules/stock/types.ts）。 
 *
 * Finance 产品领域模型层：Models 定义页面与业务层消费的数据结构，Mappers 负责把服务端 JSON 的字段差异、缺失值和兼容格式集中转换为稳定的应用内表示。调用方应优先使用归一化后的模型，不应在 Activity/View 中重复解析原始 JSON；这些类型是当前 Finance 产品契约，不自动构成通用 SDK API。
 */
public final class StockModels {
    private StockModels() {
    }

    public static class Valuation {
        public String thscode = "";
        public String ticker = "";
        public String name = "";
        public Double pe;
        public Double peTtm;
        public Double pb;
        public Double ps;
        public Double pcf;
        public Double dividendYield;
        public Double marketCap;
        public Double circCap;
        public Double totalShare;
        public JsonElement raw;
    }

    public static class FinIndicator {
        public String report = "";
        public String name = "";
        public Double value;
        public String unit = "";
        public Double yoy;
    }

    public static class Item {
        public final String name;
        public final Double value;

        public Item(String name, Double value) {
            this.name = name;
            this.value = value;
        }
    }

    public static class StatementRow {
        public String report = "";
        public double fiscalYear;
        public String fiscalPeriod = "";
        public List<Item> items = new ArrayList<>();
    }

    public static class AdjustRow {
        public String thscode = "";
        public String date = "";
        public String type = "";
        public double factor = 1;
        public JsonElement raw;
    }

    public static class Dept {
        public final String name;
        public final String id;

        public Dept(String name, String id) {
            this.name = name;
            this.id = id;
        }
    }

    public static class StockInstitutionRow {
        public String startDate = "";
        public String endDate = "";
        public double rangeDays;
        public double orgBuy;
        public double orgSell;
        public double orgNet;
        public double orgBuyNum;
        public double orgSellNum;
        public double orgNetRate;
        public List<Dept> buyDepts = new ArrayList<>();
        public List<Dept> sellDepts = new ArrayList<>();
    }

    public static class SectorItem {
        public String thscode = "";
        public String name = "";
        public String type = "";
    }

    public static class StockSectorMembership {
        public String thscode = "";
        public List<SectorItem> list = new ArrayList<>();
    }

    public static class StatementGroup {
        public String thscode = "";
        public List<StatementRow> rows = new ArrayList<>();
    }

    public static class CapitalFlowLevel {
        public Double inflow;
        public Double outflow;
        public Double net;
    }

    public static class CapitalFlowSnapshot {
        public Long time;
        public CapitalFlowLevel superLarge = new CapitalFlowLevel();
        public CapitalFlowLevel large = new CapitalFlowLevel();
        public CapitalFlowLevel medium = new CapitalFlowLevel();
        public CapitalFlowLevel small = new CapitalFlowLevel();
    }
}
