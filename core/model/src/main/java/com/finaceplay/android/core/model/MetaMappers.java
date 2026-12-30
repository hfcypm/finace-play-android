package com.finaceplay.android.core.model;

import com.finaceplay.android.core.common.Fields;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** meta 域 mapper（1:1 移植自 fiance-play src/modules/meta/mapper.ts）。 
 *
 * Finance 产品领域模型层：Models 定义页面与业务层消费的数据结构，Mappers 负责把服务端 JSON 的字段差异、缺失值和兼容格式集中转换为稳定的应用内表示。调用方应优先使用归一化后的模型，不应在 Activity/View 中重复解析原始 JSON；这些类型是当前 Finance 产品契约，不自动构成通用 SDK API。
 */
public final class MetaMappers {
    private MetaMappers() {
    }

    public static List<MetaModels.CalendarDay> normalizeCalendar(JsonElement raw) {
        JsonElement d = Fields.data(raw);
        List<MetaModels.CalendarDay> out = new ArrayList<>();
        // 期货交易日程：trade_dates 字符串数组
        if (d != null && d.isJsonObject() && d.getAsJsonObject().has("trade_dates")
            && d.getAsJsonObject().get("trade_dates").isJsonArray()) {
            List<String> dates = new ArrayList<>();
            for (JsonElement e : d.getAsJsonObject().getAsJsonArray("trade_dates")) {
                String s = Fields.fmtDateSafe(e);
                if (!"--".equals(s)) dates.add(s);
            }
            dates.sort(Comparator.naturalOrder());
            for (String date : dates) {
                MetaModels.CalendarDay day = new MetaModels.CalendarDay();
                day.date = date;
                day.isTrading = true;
                day.session = "交易日";
                day.note = "";
                out.add(day);
            }
            return out;
        }
        JsonElement source = d;
        if (d != null && d.isJsonObject()) {
            if (d.getAsJsonObject().has("item")) source = d.getAsJsonObject().get("item");
            else if (d.getAsJsonObject().has("days")) source = d.getAsJsonObject().get("days");
        }
        List<JsonElement> items = new ArrayList<>();
        for (JsonElement e : Fields.rows(source)) {
            if (e != null && !e.isJsonNull()) items.add(e);
        }
        for (JsonElement o : items) {
            MetaModels.CalendarDay day = new MetaModels.CalendarDay();
            JsonElement dateVal = o.isJsonObject()
                ? Fields.pick(o, new String[]{"date_ms", "date"}) : o;
            day.date = Fields.fmtDateSafe(dateVal);
            boolean trading = true;
            if (o.isJsonObject()) {
                JsonElement t = Fields.get(o, "is_trading");
                if (t != null && !t.isJsonNull()) {
                    String s = Fields.asStr(t);
                    trading = !("false".equals(s) || "0".equals(s));
                    if (t.isJsonPrimitive() && t.getAsJsonPrimitive().isBoolean()) trading = t.getAsBoolean();
                    if (t.isJsonPrimitive() && t.getAsJsonPrimitive().isNumber()) trading = t.getAsDouble() != 0;
                }
            }
            day.isTrading = trading;
            day.session = trading ? "09:30-11:30 / 13:00-15:00" : "休市";
            day.note = Fields.pickStr(o, new String[]{"note"});
            if (!"--".equals(day.date)) out.add(day);
        }
        out.sort(Comparator.comparing(dy -> dy.date));
        return out;
    }

    public static JsonObject normalizeAny(JsonElement raw) {
        JsonElement d = Fields.data(raw);
        if (d != null && d.isJsonObject()) return d.getAsJsonObject();
        JsonObject o = new JsonObject();
        o.add("value", d);
        return o;
    }

    public static List<MetaModels.Ticker> normalizeTickers(JsonElement raw) {
        List<MetaModels.Ticker> out = new ArrayList<>();
        JsonElement d = Fields.data(raw);
        JsonElement item = d != null && d.isJsonObject() ? Fields.get(d, "item") : null;
        for (JsonElement o : Fields.rows(item != null ? item : d)) {
            MetaModels.Ticker t = new MetaModels.Ticker();
            t.thscode = Fields.asStr(Fields.get(o, "thscode"));
            t.ticker = Fields.asStr(Fields.get(o, "ticker"));
            t.name = Fields.asStr(Fields.get(o, "name"));
            t.assetType = Fields.asStr(Fields.get(o, "asset_type"));
            JsonElement ex = Fields.get(o, "exchange");
            t.exchange = ex == null || ex.isJsonNull() ? "" : Fields.asStr(ex);
            out.add(t);
        }
        return out;
    }
}
