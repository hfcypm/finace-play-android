package com.finaceplay.android.core.model;

import com.finaceplay.android.core.common.CalendarDomain;
import com.google.gson.JsonElement;

import java.util.LinkedHashMap;
import java.util.Map;

/** meta / index / ipo 域模型（对应 fiance-play meta、indices、ipo 的 types.ts）。 */
public final class MetaModels {
    private MetaModels() {
    }

    public static class CalendarDay implements CalendarDomain.TradingDayLike {
        public String date = "";
        public boolean isTrading;
        public String session = "";
        public String note = "";

        @Override public String date() { return date; }
        @Override public boolean isTrading() { return isTrading; }
    }

    public static class Ticker {
        public String thscode = "";
        public String ticker = "";
        public String name = "";
        public String assetType = "";
        public String exchange = "";
    }

    public static class IndexInfo {
        public String thscode = "";
        public String ticker = "";
        public String name = "";
        public String tag = "";
        public Double last;
        public Double change;
        public Double changePct;
        public Double volume;
        public Double amount;
        public JsonElement raw;

        public IndexInfo copy() {
            IndexInfo c = new IndexInfo();
            c.thscode = thscode; c.ticker = ticker; c.name = name; c.tag = tag;
            c.last = last; c.change = change; c.changePct = changePct;
            c.volume = volume; c.amount = amount; c.raw = raw;
            return c;
        }
    }

    public static class OfferingRow {
        public String thscode = "";
        public String ticker = "";
        public String name = "";
        public String fundType = "";
        public String raiseTarget = "";
        public String startDate = "";
        public String endDate = "";
        public String manager = "";
        public String subscriptionDate = "";
        public String listingDate = "";
        public String subscriptionCode = "";
        public Double issuePrice;
        public JsonElement raw;
    }

    public static class HkIpoRow {
        public String issueCode = "";
        public String ticker = "";
        public String name = "";
        public String status = "";
        public String statusText = "";
        public double priceLow;
        public double priceHigh;
        public double lots;
        public String listingDate = "";
        public String subscribeEnd = "";
        public JsonElement raw;
    }

    public static class HkAppRow {
        public String companyName = "";
        public String applicationDate = "";
    }

    /** 通用 JSON 行：API 浏览器 / 长尾面板的键值兜底渲染（对应 Web KVTable）。 */
    public static class GenericRow {
        public String title = "";
        public String subtitle = "";
        public String rightValue = "";
        public Map<String, String> fields = new LinkedHashMap<>();
        public JsonElement raw;
    }
}
