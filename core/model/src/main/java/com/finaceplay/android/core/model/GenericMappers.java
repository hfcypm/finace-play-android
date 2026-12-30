package com.finaceplay.android.core.model;

import com.finaceplay.android.core.common.Fields;
import com.finaceplay.android.core.common.Format;
import com.google.gson.JsonElement;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 通用兜底映射（对应 specials/mapper.ts 末尾「通用兜底」与 tables.tsx KVTable）：
 * 把任意上游行对象转成标题/副题/右侧值 + 有序键值字段，供长尾面板与 API 浏览器渲染。
 * 对象/数组字段不进入键值表（与 Web KVTable 一致），数值保留四位小数口径。
 
 *
 * Finance 产品领域模型层：Models 定义页面与业务层消费的数据结构，Mappers 负责把服务端 JSON 的字段差异、缺失值和兼容格式集中转换为稳定的应用内表示。调用方应优先使用归一化后的模型，不应在 Activity/View 中重复解析原始 JSON；这些类型是当前 Finance 产品契约，不自动构成通用 SDK API。
 */
public final class GenericMappers {
    private GenericMappers() {
    }

    public static List<MetaModels.GenericRow> rowsToGeneric(JsonElement raw) {
        List<MetaModels.GenericRow> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            MetaModels.GenericRow r = new MetaModels.GenericRow();
            r.raw = o;
            if (o != null && o.isJsonObject()) {
                String title = Fields.pickStr(o, new String[]{"name", "stock_name", "fund_name", "company_name", "title", "thscode"});
                r.title = title.isEmpty() ? Fields.asStr(Fields.get(o, "thscode")) : title;
                String sub = Fields.pickStr(o, new String[]{"thscode", "ticker", "code"});
                // 副题优先代码；与标题同值时留空避免重复
                r.subtitle = sub.equals(r.title) ? "" : sub;
                String right = Fields.pickStr(o, new String[]{"price_change_ratio_pct", "change_pct", "ratio_pct"});
                r.rightValue = right.isEmpty() ? "" : Format.fmtPct(Fields.numOf(parseNum(right), Double.NaN));
                for (Map.Entry<String, JsonElement> e : o.getAsJsonObject().entrySet()) {
                    JsonElement v = e.getValue();
                    if (v == null || v.isJsonNull() || v.isJsonObject() || v.isJsonArray()) continue;
                    if (v.isJsonPrimitive() && v.getAsJsonPrimitive().isNumber()) {
                        r.fields.put(e.getKey(), Format.fmtNum(v.getAsDouble(), 4));
                    } else {
                        r.fields.put(e.getKey(), Fields.asStr(v));
                    }
                }
            } else {
                r.title = Fields.asStr(o);
            }
            out.add(r);
        }
        return out;
    }

    private static JsonElement parseNum(String s) {
        try {
            return new com.google.gson.JsonPrimitive(Double.parseDouble(s));
        } catch (Exception e) {
            return null;
        }
    }
}
