package com.finaceplay.android.core.model;

import com.google.gson.JsonElement;

import java.util.ArrayList;
import java.util.List;

/** specials 域模型（对应 fiance-play src/modules/specials/types.ts）。 
 *
 * Finance 产品领域模型层：Models 定义页面与业务层消费的数据结构，Mappers 负责把服务端 JSON 的字段差异、缺失值和兼容格式集中转换为稳定的应用内表示。调用方应优先使用归一化后的模型，不应在 Activity/View 中重复解析原始 JSON；这些类型是当前 Finance 产品契约，不自动构成通用 SDK API。
 */
public final class SpecialsModels {
    private SpecialsModels() {
    }

    public static class PoolRow {
        public String thscode = "";
        public String ticker = "";
        public String name = "";
        public double last;
        public double changePct;
        public String limitTime = "";
        public double continueDays = 1;
        public String continueText = "";
        public double sealMoney;
        public double openTimes;
        public double turnover;
        public double amount;
        public String industry = "";
        public String tradeDate = "";
        public JsonElement raw;
    }

    public static class LevelCount {
        public final String level;
        public final double count;

        public LevelCount(String level, double count) {
            this.level = level;
            this.count = count;
        }
    }

    public static class ExactBoard {
        public final double boards;
        public final double count;

        public ExactBoard(double boards, double count) {
            this.boards = boards;
            this.count = count;
        }
    }

    public static class LimitStats {
        public String date = "";
        public double limitUpCount;
        public double openCount;
        public double touchedCount;
        public double sealRate;
        public List<LevelCount> levels = new ArrayList<>();
        public List<ExactBoard> exactBoards = new ArrayList<>();
    }

    public static class DragonTigerRow {
        public String thscode = "";
        public String ticker = "";
        public String name = "";
        public String tradeDate = "";
        public double changePct;
        public double netBuy;
        public double buy;
        public double sell;
        public double amount;
        public double turnover;
        public String limitReason = "";
        public double rangeDays = 1;
        public double orgBuyNum;
        public double orgSellNum;
        public double hotRank;
        public String boardType = "";
        public List<String> conceptList = new ArrayList<>();
        public Double orgNet;
        public Double hotMoneyNet;
        public String rankType = "";
    }

    public static class HotRow {
        public String thscode = "";
        public String ticker = "";
        public String name = "";
        public double rank;
        public String heat = "";
        public String rankTrend = "flat"; // up / down / flat / unknown
        public Double changePct;
        public Double last;
        public Double rankChange;

        public HotRow copy() {
            HotRow h = new HotRow();
            h.thscode = thscode; h.ticker = ticker; h.name = name; h.rank = rank;
            h.heat = heat; h.rankTrend = rankTrend; h.changePct = changePct;
            h.last = last; h.rankChange = rankChange;
            return h;
        }
    }

    public static class AbnormalRow {
        public String thscode = "";
        public String ticker = "";
        public String name = "";
        public String startTime = "";
        public double monitorType;
        public String monitorLabel = "";
        public String reason = "";
        public double changePct;
        public double last;
        public List<String> keywords = new ArrayList<>();
        public String endTime = "";
    }

    public static class AuctionOppRow {
        public String thscode = "";
        public String ticker = "";
        public String name = "";
        public String warnType = "";
        public String warnName = "";
        public double warnTime;
        public double bidPrice;
        public double bidChangeRatio;
        public double bidAmount;
        public String explain = "";
        public String grade = "";
        public String relatedBlock = "";
    }

    public static class DeptClassicInfo {
        public String departmentId = "";
        public String departmentName = "";
        public String thscode = "";
        public String stockName = "";
        public String boardPattern = "";
    }

    public static class TurnoverPredictionPoint {
        public long time;
        public double actual;
        public double predicted;
        public double upper;
        public double lower;
    }

    public static class HotRankPoint {
        public long time;
        public String date = "";
        public double rank;
    }
}
