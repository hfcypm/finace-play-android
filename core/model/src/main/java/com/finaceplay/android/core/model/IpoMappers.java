package com.finaceplay.android.core.model;

import com.finaceplay.android.core.common.Fields;
import com.finaceplay.android.core.common.Format;
import com.google.gson.JsonElement;

import java.util.ArrayList;
import java.util.List;

/** ipo 域 mapper（1:1 移植自 fiance-play src/modules/ipo/mapper.ts）。 
 *
 * Finance 产品领域模型层：Models 定义页面与业务层消费的数据结构，Mappers 负责把服务端 JSON 的字段差异、缺失值和兼容格式集中转换为稳定的应用内表示。调用方应优先使用归一化后的模型，不应在 Activity/View 中重复解析原始 JSON；这些类型是当前 Finance 产品契约，不自动构成通用 SDK API。
 */
public final class IpoMappers {
    private IpoMappers() {
    }

    public static List<MetaModels.OfferingRow> normalizeAshareIpo(JsonElement raw) {
        List<MetaModels.OfferingRow> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            String subDate = Fields.pickStr(o, new String[]{"subscription_date"});
            if (subDate.isEmpty()) subDate = "--";
            String listRaw = Fields.pickStr(o, new String[]{"listing_date"});
            String listDate = listRaw.isEmpty() ? "待定" : listRaw;
            MetaModels.OfferingRow r = new MetaModels.OfferingRow();
            r.thscode = Fields.asStr(Fields.get(o, "thscode"));
            r.ticker = Fields.asStr(Fields.get(o, "ticker"));
            r.name = Fields.asStr(Fields.get(o, "name"));
            r.fundType = "A股新股";
            JsonElement price = Fields.get(o, "issue_price");
            r.raiseTarget = price != null && !price.isJsonNull() ? "发行价 " + Format.fmtNum(price) + " 元" : "发行价待定";
            r.startDate = subDate;
            r.endDate = listDate;
            r.subscriptionDate = subDate;
            r.listingDate = listDate;
            r.subscriptionCode = Fields.asStr(Fields.get(o, "subscription_code"));
            r.issuePrice = Fields.nullableNum(price);
            r.manager = "";
            r.raw = o;
            out.add(r);
        }
        return out;
    }

    public static List<MetaModels.HkIpoRow> normalizeHkIpo(JsonElement raw) {
        List<MetaModels.HkIpoRow> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            MetaModels.HkIpoRow r = new MetaModels.HkIpoRow();
            r.issueCode = Fields.pickStr(o, new String[]{"issue_code", "issue_id"});
            r.ticker = Fields.pickStr(o, new String[]{"ticker", "stock_code"});
            r.name = Fields.pickStr(o, new String[]{"name", "stock_name", "company_name"});
            r.status = Fields.asStr(Fields.get(o, "status"));
            String st = Fields.pickStr(o, new String[]{"status_text", "status_name"});
            r.statusText = st.isEmpty() ? r.status : st;
            JsonElement range = Fields.get(o, "issue_price_range");
            JsonElement lo = Fields.pick(o, new String[]{"price_low", "issue_price_low"});
            if (lo == null && range != null) lo = Fields.get(range, "lower");
            JsonElement hi = Fields.pick(o, new String[]{"price_high", "issue_price_high"});
            if (hi == null && range != null) hi = Fields.get(range, "upper");
            r.priceLow = Fields.numOf(lo);
            r.priceHigh = Fields.numOf(hi);
            r.lots = Fields.numOf(Fields.pick(o, new String[]{"lots", "lot_size"}));
            String ld = Fields.asStr(Fields.get(o, "listing_date"));
            r.listingDate = !ld.isEmpty() ? ld : Fields.fmtDateSafe(Fields.get(o, "listing_date_ms"));
            String se = Fields.asStr(Fields.get(o, "subscribe_end"));
            r.subscribeEnd = !se.isEmpty() ? se : Fields.fmtDateSafe(Fields.get(o, "subscribe_end_ms"));
            r.raw = o;
            out.add(r);
        }
        return out;
    }

    public static List<MetaModels.HkAppRow> normalizeHkApplication(JsonElement raw) {
        List<MetaModels.HkAppRow> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            MetaModels.HkAppRow r = new MetaModels.HkAppRow();
            r.companyName = Fields.asStr(Fields.get(o, "company_name"));
            r.applicationDate = Fields.asStr(Fields.get(o, "application_date"));
            out.add(r);
        }
        return out;
    }
}
