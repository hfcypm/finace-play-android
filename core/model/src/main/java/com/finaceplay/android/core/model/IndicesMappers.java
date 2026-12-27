package com.finaceplay.android.core.model;

import com.finaceplay.android.core.common.Fields;
import com.google.gson.JsonElement;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** indices 域 mapper（1:1 移植自 fiance-play src/modules/indices/mapper.ts）。 */
public final class IndicesMappers {
    private IndicesMappers() {
    }

    public static List<MetaModels.IndexInfo> normalizeIndexCatalog(JsonElement raw) {
        List<MetaModels.IndexInfo> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            MetaModels.IndexInfo info = new MetaModels.IndexInfo();
            info.thscode = Fields.pickStr(o, new String[]{"thscode"});
            String ticker = Fields.pickStr(o, new String[]{"ticker"});
            info.ticker = ticker.isEmpty() ? info.thscode.split("\\.")[0] : ticker;
            info.name = Fields.pickStr(o, new String[]{"name", "index_name"});
            info.tag = Fields.pickStr(o, new String[]{"tag"});
            info.last = Fields.nullableNum(Fields.pick(o, new String[]{"last_price", "last"}));
            info.change = Fields.nullableNum(Fields.pick(o, new String[]{"price_change", "change"}));
            info.changePct = Fields.nullableNum(Fields.pick(o, new String[]{"price_change_ratio_pct", "change_pct"}));
            info.volume = Fields.nullableNum(Fields.pick(o, new String[]{"volume"}));
            info.amount = Fields.nullableNum(Fields.pick(o, new String[]{"turnover"}));
            info.raw = o;
            out.add(info);
        }
        return out;
    }

    public static List<MetaModels.IndexInfo> mergeIndexQuotes(
        List<MetaModels.IndexInfo> cat, List<MarketModels.Quote> quotes) {
        Map<String, MarketModels.Quote> m = new HashMap<>();
        for (MarketModels.Quote q : quotes) m.put(q.thscode, q);
        List<MetaModels.IndexInfo> out = new ArrayList<>(cat.size());
        for (MetaModels.IndexInfo c : cat) {
            MarketModels.Quote q = m.get(c.thscode);
            if (q == null) {
                out.add(c);
            } else {
                MetaModels.IndexInfo merged = c.copy();
                merged.last = q.last;
                merged.change = q.change;
                merged.changePct = q.changePct;
                merged.volume = q.volume;
                merged.amount = q.amount;
                out.add(merged);
            }
        }
        return out;
    }
}
