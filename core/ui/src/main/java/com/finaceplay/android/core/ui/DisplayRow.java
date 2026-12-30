package com.finaceplay.android.core.ui;

import com.finaceplay.android.core.common.Format;
import com.finaceplay.android.core.model.GenericMappers;
import com.finaceplay.android.core.model.MarketModels;
import com.finaceplay.android.core.model.MetaModels;

import java.util.Map;

/** 列表行展示模型（RowAdapter 用）：标题/副标题/右侧值/脚注，右侧颜色按 Tone。 
 *
 * Finance 产品 UI 与导航层：该类型属于当前 Finance 应用的页面承载、参数传递、导航适配或兼容展示组件。Activity/导航与生命周期由宿主集成，页面参数对象应保持轻量且只表达页面输入；通用可复用图表/列表能力优先沉淀在 core:uikit。该模块依赖 Finance 产品 UI 语义，不等同于宿主无关的基础 UI Framework。
 */
public final class DisplayRow {
    public enum Tone { UP, DOWN, FLAT, NEUTRAL, GOLD, ACCENT }

    public String title = "";
    public String subtitle = "";
    public String right = "";
    public Tone tone = Tone.NEUTRAL;
    public String footer = "";
    public String code = "";
    public String assetType = "";
    public Object tag;

    public DisplayRow() {
    }

    public DisplayRow(String title, String subtitle, String right, Tone tone) {
        this.title = nz(title);
        this.subtitle = nz(subtitle);
        this.right = nz(right);
        this.tone = tone == null ? Tone.NEUTRAL : tone;
    }

    public DisplayRow withCode(String code, String assetType) {
        this.code = nz(code);
        this.assetType = nz(assetType);
        return this;
    }

    public DisplayRow withFooter(String footer) {
        this.footer = nz(footer);
        return this;
    }

    public DisplayRow withTag(Object tag) {
        this.tag = tag;
        return this;
    }

    public static String nz(String s) {
        return s == null ? "" : s;
    }

    public static Tone toneOf(Double pct) {
        if (pct == null || !Double.isFinite(pct) || pct == 0) return Tone.FLAT;
        return pct > 0 ? Tone.UP : Tone.DOWN;
    }

    public static Tone toneOfText(String right) {
        if (right == null || right.isEmpty() || right.startsWith("-")) {
            if (right != null && right.startsWith("-")) return Tone.DOWN;
            return Tone.NEUTRAL;
        }
        return right.startsWith("+") ? Tone.UP : Tone.NEUTRAL;
    }

    public static DisplayRow quote(MarketModels.Quote q) {
        String title = !q.name.isEmpty() ? q.name : (!q.ticker.isEmpty() ? q.ticker : q.thscode);
        String sub = q.thscode;
        if (!q.ticker.isEmpty() && !q.thscode.isEmpty() && !sub.contains(q.ticker)) {
            sub = sub + " · " + q.ticker;
        }
        String right = q.changePct != null ? Format.fmtPct(q.changePct) : Format.Dash;
        StringBuilder foot = new StringBuilder();
        foot.append("最新 ").append(Format.fmtPrice(q.last));
        if (q.amount != null) foot.append(" · 成交额 ").append(Format.fmtMoney(q.amount));
        if (q.turnover != null) foot.append(" · 换手 ").append(Format.fmtPct(q.turnover));
        if (q.pe != null) foot.append(" · PE ").append(Format.fmtPrice(q.pe));
        DisplayRow r = new DisplayRow(title, sub, right, toneOf(q.changePct));
        r.code = nz(q.thscode);
        r.tag = q;
        r.footer = foot.toString();
        return r;
    }

    public static DisplayRow generic(MetaModels.GenericRow g) {
        DisplayRow r = new DisplayRow(g.title, g.subtitle, g.rightValue, toneOfText(g.rightValue));
        StringBuilder foot = new StringBuilder();
        for (Map.Entry<String, String> e : g.fields.entrySet()) {
            if (foot.length() > 0) foot.append(" · ");
            foot.append(e.getKey()).append(": ").append(e.getValue());
        }
        r.footer = foot.toString();
        r.tag = g;
        r.code = nz(g.subtitle);
        return r;
    }

    public static DisplayRow fromGenericRaw(com.google.gson.JsonElement raw) {
        java.util.List<MetaModels.GenericRow> rows = GenericMappers.rowsToGeneric(raw);
        return generic(rows.isEmpty() ? new MetaModels.GenericRow() : rows.get(0));
    }
}
