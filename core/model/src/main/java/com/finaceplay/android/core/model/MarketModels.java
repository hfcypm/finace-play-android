package com.finaceplay.android.core.model;

import com.google.gson.JsonElement;

/** market 域模型（对应 fiance-play src/modules/market/types.ts）。缺失值用 null，不用 0 代替。 */
public final class MarketModels {
    private MarketModels() {
    }

    public static class Quote {
        public String thscode = "";
        public String ticker = "";
        public String name = "";
        public Double last;
        public Double prevClose;
        public Double open;
        public Double high;
        public Double low;
        public Double change;
        public Double changePct;
        public Double volume;
        public Double amount;
        public Double turnover;
        public Double amplitude;
        public Double pe;
        public Double pb;
        public Double marketCap;
        public Double circCap;
        public Double limitUp;
        public Double limitDown;
        public Double high52w;
        public Double low52w;
        public Double sourceTime;
        public JsonElement raw;

        public Quote copy() {
            Quote q = new Quote();
            q.thscode = thscode; q.ticker = ticker; q.name = name;
            q.last = last; q.prevClose = prevClose; q.open = open; q.high = high; q.low = low;
            q.change = change; q.changePct = changePct; q.volume = volume; q.amount = amount;
            q.turnover = turnover; q.amplitude = amplitude; q.pe = pe; q.pb = pb;
            q.marketCap = marketCap; q.circCap = circCap; q.limitUp = limitUp; q.limitDown = limitDown;
            q.high52w = high52w; q.low52w = low52w; q.sourceTime = sourceTime; q.raw = raw;
            return q;
        }
    }

    public static class Candle {
        public long time;
        public double open;
        public double high;
        public double low;
        public double close;
        public double volume;
        public double amount;
    }

    public static class FlowPoint {
        public long time;
        public double price;
        public double main;
        public double mainPct;
        public double superLarge;
        public double large;
        public double medium;
        public double small;
    }

    public static class TickPoint {
        public long time;
        public double price;
        public double avgPrice;
        public double volume;
        public double openInterest;
    }

    /** 归一化多股对比序列点（起点 100） */
    public static class SeriesPoint {
        public final long time;
        public final double value;

        public SeriesPoint(long time, double value) {
            this.time = time;
            this.value = value;
        }
    }
}
