package com.finaceplay.android.core.model;

import com.finaceplay.android.core.common.Format;
import com.finaceplay.android.core.common.Fields;
import com.google.gson.JsonElement;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** news 域 mapper（1:1 移植自 fiance-play src/modules/news/mapper.ts），含快讯增量游标与去重合并。 
 *
 * Finance 产品领域模型层：Models 定义页面与业务层消费的数据结构，Mappers 负责把服务端 JSON 的字段差异、缺失值和兼容格式集中转换为稳定的应用内表示。调用方应优先使用归一化后的模型，不应在 Activity/View 中重复解析原始 JSON；这些类型是当前 Finance 产品契约，不自动构成通用 SDK API。
 */
public final class NewsMappers {
    private NewsMappers() {
    }

    public static List<NewsModels.NewsItem> normalizeNewsFlash(JsonElement raw) {
        JsonElement d = Fields.data(raw);
        JsonElement src = d;
        if (d != null && d.isJsonObject() && d.getAsJsonObject().has("items")) {
            src = d.getAsJsonObject().get("items");
        }
        List<NewsModels.NewsItem> out = new ArrayList<>();
        List<JsonElement> items = Fields.rows(src);
        for (int i = 0; i < items.size(); i++) {
            JsonElement o = items.get(i);
            String url = Fields.pickStr(o, new String[]{"encoded_url", "url", "pc_url", "jump_url"});
            String hash = "";
            if (!url.isEmpty()) {
                String last = url.substring(url.lastIndexOf('/') + 1);
                hash = last.replaceAll("(?i)\\.shtml$", "");
            }
            long t = Fields.toMs(Fields.pick(o, new String[]{"create_time_ms", "publish_time_ms", "time", "timestamp"}));
            NewsModels.NewsItem n = new NewsModels.NewsItem();
            // 资讯详情接口 encoded_seq 需要 URL 末段哈希
            JsonElement seqEl = Fields.pick(o, new String[]{"seq", "id"});
            n.id = !hash.isEmpty() ? hash : (seqEl == null || seqEl.isJsonNull()
                ? "n" + i : Fields.asStr(seqEl));
            n.seq = Fields.asStr(Fields.get(o, "seq"));
            n.createTimeMs = t != 0 ? t : null;
            n.title = Fields.pickStr(o, new String[]{"title", "headline"});
            n.summary = Fields.pickStr(o, new String[]{"summary", "digest"});
            String source = Fields.pickStr(o, new String[]{"source", "media_name", "author"});
            n.source = source.isEmpty() ? "财经快讯" : source;
            n.time = t != 0 ? t : null;
            List<String> tags = new ArrayList<>();
            for (JsonElement x : Fields.rows(Fields.get(o, "tags"))) {
                String s = x.isJsonPrimitive() && x.getAsJsonPrimitive().isString()
                    ? x.getAsString() : Fields.pickStr(x, new String[]{"name"});
                if (!s.isEmpty()) tags.add(s);
            }
            n.tags = tags;
            String tag = tags.isEmpty() ? "" : tags.get(0);
            if (tag.isEmpty()) {
                String t2 = Fields.pickStr(o, new String[]{"tag", "tag_name"});
                tag = t2.isEmpty() ? "快讯" : t2;
            }
            n.tag = tag;
            n.url = url.isEmpty() ? "#" : url;
            n.isFlash = true;
            out.add(n);
        }
        return out;
    }

    public static List<NewsModels.NewsItem> normalizeStockTimeline(JsonElement raw) {
        List<NewsModels.NewsItem> out = new ArrayList<>();
        List<JsonElement> items = Fields.rows(Fields.data(raw));
        for (int i = 0; i < items.size(); i++) {
            JsonElement o = items.get(i);
            NewsModels.NewsItem n = new NewsModels.NewsItem();
            String id = Fields.asStr(Fields.get(o, "id"));
            n.id = id.isEmpty() ? "t" + i : id;
            n.title = Fields.asStr(Fields.get(o, "title"));
            n.summary = Fields.asStr(Fields.get(o, "summary"));
            String src = Fields.pickStr(o, new String[]{"source", "author"});
            n.source = src.isEmpty() ? "市场资讯" : src;
            long t = Fields.toMs(Fields.get(o, "publish_time_ms"));
            n.time = t != 0 ? t : null;
            n.tag = "个股资讯";
            String url = Fields.pickStr(o, new String[]{"jump_url", "url"});
            n.url = url.isEmpty() ? "#" : url;
            n.isFlash = false;
            out.add(n);
        }
        return out;
    }

    public static List<NewsModels.NoticeRow> normalizeNotices(JsonElement raw) {
        List<NewsModels.NoticeRow> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            NewsModels.NoticeRow r = new NewsModels.NoticeRow();
            r.seq = Fields.pickStr(o, new String[]{"seq", "id"});
            r.title = Fields.asStr(Fields.get(o, "title"));
            String date = Fields.asStr(Fields.get(o, "date"));
            r.date = !date.isEmpty() ? date : Fields.fmtDateSafe(Fields.pick(o, new String[]{"time", "publish_time_ms"}));
            r.time = Fields.asStr(Fields.get(o, "time"));
            String type = Fields.pickStr(o, new String[]{"type", "note_type"});
            r.type = type.isEmpty() ? "公告" : type;
            String url = Fields.asStr(Fields.get(o, "pc_url"));
            r.url = url.isEmpty() ? "#" : url;
            out.add(r);
        }
        return out;
    }

    /** 去除月度解读 HTML 标签，保留段落换行（仅用于纯文本展示） */
    public static String htmlToText(String html) {
        if (html == null) return "";
        return html
            .replaceAll("(?is)<(script|style).*?</\\1>", " ")
            .replaceAll("(?i)<br\\s*/?>|</(p|div|li|h[1-6]|tr|section)>", "\n")
            .replaceAll("<[^>]+>", "")
            .replace("&nbsp;", " ")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replaceAll("[ \\t]+\\n", "\n")
            .replaceAll("\\n{2,}", "\n")
            .trim();
    }

    /** 月度公告解读（monthly_report_interpretation）：转为可读纯文本，避免直接展示 JSON */
    private static String formatMonthlyInterpretation(JsonElement v) {
        if (v == null || v.isJsonNull()) return "";
        if (v.isJsonPrimitive() && v.getAsJsonPrimitive().isString()) return v.getAsString().trim();
        if (!v.isJsonObject()) return "";
        List<String> parts = new ArrayList<>();
        String summary = htmlToText(Fields.asStr(Fields.get(v, "summary_html")));
        if (!summary.isEmpty()) parts.add(summary);
        for (JsonElement f : Fields.rows(Fields.get(v, "findings"))) {
            String title = Fields.asStr(Fields.get(f, "title")).trim();
            List<String> blocks = new ArrayList<>();
            for (JsonElement b : Fields.rows(Fields.get(f, "blocks"))) {
                String sub = Fields.asStr(Fields.get(b, "sub_title")).trim();
                String content = htmlToText(Fields.asStr(Fields.get(b, "content_html")));
                String block = !sub.isEmpty()
                    ? (!content.isEmpty() ? sub + "：" + content : sub) : content;
                if (!block.isEmpty()) blocks.add(block);
            }
            if (!title.isEmpty() || !blocks.isEmpty()) {
                List<String> joined = new ArrayList<>(blocks);
                if (!title.isEmpty()) joined.add(0, title);
                parts.add(String.join("\n", joined));
            }
        }
        return String.join("\n\n", parts);
    }

    /**
     * 公告详情：上游仅财报类公告提供 summary 解读，其余类型 summary / report_period 为 null，
     * 此时 items 为空、interpretation 为空（绝不编造解读）。
     */
    public static NewsModels.NoticeDetail normalizeNoticeDetail(JsonElement raw) {
        JsonElement d = Fields.data(raw);
        NewsModels.NoticeDetail nd = new NewsModels.NoticeDetail();
        if (d == null || !d.isJsonObject()) return nd;
        JsonElement summary = Fields.get(d, "summary");
        nd.seq = Fields.asStr(Fields.get(d, "seq"));
        nd.title = Fields.asStr(Fields.get(d, "title"));
        nd.reportPeriod = Fields.asStr(Fields.get(d, "report_period"));
        if (summary != null && summary.isJsonObject()) {
            for (JsonElement x : Fields.rows(Fields.get(summary, "items"))) {
                nd.items.add(new NewsModels.NoticeItem(
                    Fields.asStr(Fields.get(x, "title")), Fields.asStr(Fields.get(x, "content"))));
            }
        }
        nd.interpretation = formatMonthlyInterpretation(Fields.get(d, "monthly_report_interpretation"));
        return nd;
    }

    public static List<NewsModels.TopicRow> normalizeTopics(JsonElement raw) {
        List<NewsModels.TopicRow> out = new ArrayList<>();
        List<JsonElement> items = Fields.rows(Fields.data(raw));
        for (int i = 0; i < items.size(); i++) {
            JsonElement o = items.get(i);
            NewsModels.TopicRow t = new NewsModels.TopicRow();
            String id = Fields.asStr(Fields.get(o, "id"));
            t.id = id.isEmpty() ? "t" + i : id;
            t.title = Fields.asStr(Fields.get(o, "title"));
            t.summary = Fields.pickStr(o, new String[]{"summary", "digest", "seo_key", "propagation_chain"});
            t.source = "深度专题";
            long tm = Fields.toMs(Fields.pick(o,
                new String[]{"publish_time_ms", "create_time_ms", "update_time_ms", "time", "source_created_at", "source_updated_at"}));
            t.time = tm != 0 ? tm : null;
            t.heat = Fields.numOf(Fields.pick(o, new String[]{"heat", "important_flag"}));
            String url = Fields.pickStr(o, new String[]{"url", "pc_url"});
            t.url = url.isEmpty() ? "#" : url;
            out.add(t);
        }
        return out;
    }

    /** 日期范围异动解读（news/anomaly/analysis） */
    public static List<NewsModels.AnomalyItem> normalizeNewsAnomaly(JsonElement raw) {
        JsonElement d = Fields.data(raw);
        JsonElement src = d;
        if (d != null && d.isJsonObject() && d.getAsJsonObject().has("items")) {
            src = d.getAsJsonObject().get("items");
        }
        List<NewsModels.AnomalyItem> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(src)) {
            NewsModels.AnomalyItem a = new NewsModels.AnomalyItem();
            a.thscode = "";
            List<String> kw = new ArrayList<>();
            JsonElement kwArr = Fields.get(o, "key_word_list");
            if (kwArr != null && kwArr.isJsonArray()) {
                for (JsonElement e : kwArr.getAsJsonArray()) kw.add(Fields.asStr(e));
            }
            a.keywords = kw;
            a.name = !kw.isEmpty() ? kw.get(0) : (Fields.asStr(Fields.get(o, "domain")).isEmpty() ? "市场异动" : Fields.asStr(Fields.get(o, "domain")));
            String tag = Fields.pickStr(o, new String[]{"tag_name", "tag_code"});
            a.tagName = tag.isEmpty() ? "异动" : tag;
            a.analysis = Fields.asStr(Fields.get(o, "analysis_content"));
            String time = Fields.fmtDateTimeSafe(
                Fields.pick(o, new String[]{"last_anomaly_time", "first_publish_time", "create_time"}));
            a.time = "--".equals(time) ? Fields.asStr(Fields.get(o, "create_time")) : time;
            a.linkUrl = Fields.asStr(Fields.get(o, "link_url"));
            a.domain = Fields.asStr(Fields.get(o, "domain"));
            out.add(a);
        }
        return out;
    }

    public static List<NewsModels.AnomalyItem> normalizeAnomalyAnalysis(JsonElement raw) {
        return normalizeNewsAnomaly(raw);
    }

    public static List<NewsModels.AnomalyItem> normalizeAnomaly(JsonElement raw) {
        return normalizeNewsAnomaly(raw);
    }

    public static List<NewsModels.EventRow> normalizeEvents(JsonElement raw) {
        List<NewsModels.EventRow> out = new ArrayList<>();
        for (JsonElement o : Fields.rows(Fields.data(raw))) {
            NewsModels.EventRow e = new NewsModels.EventRow();
            String id = Fields.pickStr(o, new String[]{"event_id", "id"});
            e.id = id;
            e.name = Fields.pickStr(o, new String[]{"event_name", "name"});
            e.summary = Fields.pickStr(o, new String[]{"event_summary", "summary"});
            e.time = Fields.pickStr(o, new String[]{"standard_time", "time"});
            e.grading = Fields.pickStr(o, new String[]{"event_grading_score", "grading"});
            String url = Fields.asStr(Fields.get(o, "url"));
            e.url = url.isEmpty() ? "#" : url;
            for (JsonElement x : Fields.rows(Fields.get(o, "related_industries"))) {
                e.industries.add(Fields.asStr(Fields.pick(x, new String[]{"name"}, x)));
            }
            for (JsonElement x : Fields.rows(Fields.get(o, "related_concepts"))) {
                e.concepts.add(Fields.asStr(Fields.pick(x, new String[]{"name"}, x)));
            }
            out.add(e);
        }
        return out;
    }

    public static NewsModels.Article normalizeArticle(JsonElement raw) {
        JsonElement d = Fields.data(raw);
        NewsModels.Article a = new NewsModels.Article();
        if (d == null || !d.isJsonObject()) return a;
        a.title = Fields.asStr(Fields.get(d, "title"));
        a.author = Fields.asStr(Fields.get(d, "author"));
        a.summary = Fields.asStr(Fields.get(d, "summary"));
        a.content = Fields.asStr(Fields.get(d, "content"));
        String src = Fields.asStr(Fields.get(d, "source"));
        a.source = src.isEmpty() ? "财经快讯" : src;
        a.publishTime = Fields.toMs(Fields.pick(d, new String[]{"publish_time_ms", "publish_time"}));
        JsonElement flash = Fields.get(d, "is_kuaixun");
        a.isFlash = flash != null && flash.isJsonPrimitive() && flash.getAsJsonPrimitive().isBoolean()
            ? flash.getAsBoolean() : Format.num(flash, 0) != 0;
        return a;
    }

    /** 十进制序号字符串比较（避免超出安全整数精度） */
    public static int compareSeq(String a, String b) {
        if (a.length() != b.length()) return a.length() - b.length();
        return a.compareTo(b);
    }

    /**
     * 增量刷新游标：seq 与 create_time_ms 必须取自同一条最新已知记录，
     * 且 create_time_ms 必须能被 1000 整除（上游约束），否则不发起刷新（返回 null）。
     */
    public static final class FlashCursor {
        public final String seq;
        public final long createTimeMs;

        public FlashCursor(String seq, long createTimeMs) {
            this.seq = seq;
            this.createTimeMs = createTimeMs;
        }
    }

    public static FlashCursor latestFlashCursor(List<NewsModels.NewsItem> items) {
        FlashCursor best = null;
        for (NewsModels.NewsItem item : items) {
            String seq = item.seq == null ? "" : item.seq;
            Long ct = item.createTimeMs;
            if (seq.isEmpty() || !seq.matches("\\d+") || ct == null || ct <= 0 || ct % 1000 != 0) continue;
            if (best == null || ct > best.createTimeMs
                || (ct == best.createTimeMs && compareSeq(seq, best.seq) > 0)) {
                best = new FlashCursor(seq, ct);
            }
        }
        return best;
    }

    /** 合并快讯并去重（按 seq，缺省用 id），按时间倒序 */
    @SafeVarargs
    public static List<NewsModels.NewsItem> mergeFlashItems(List<NewsModels.NewsItem>... groups) {
        Map<String, NewsModels.NewsItem> map = new LinkedHashMap<>();
        for (List<NewsModels.NewsItem> g : groups) {
            if (g == null) continue;
            for (NewsModels.NewsItem n : g) {
                map.put(n.seq != null && !n.seq.isEmpty() ? n.seq : n.id, n);
            }
        }
        List<NewsModels.NewsItem> out = new ArrayList<>(map.values());
        out.sort(Comparator.comparingLong((NewsModels.NewsItem n) -> n.time == null ? 0 : n.time).reversed());
        return out;
    }
}
