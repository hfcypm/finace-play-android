package com.finaceplay.android.core.model;

import java.util.ArrayList;
import java.util.List;

/** news 域模型（对应 fiance-play src/modules/news/types.ts）。 
 *
 * Finance 产品领域模型层：Models 定义页面与业务层消费的数据结构，Mappers 负责把服务端 JSON 的字段差异、缺失值和兼容格式集中转换为稳定的应用内表示。调用方应优先使用归一化后的模型，不应在 Activity/View 中重复解析原始 JSON；这些类型是当前 Finance 产品契约，不自动构成通用 SDK API。
 */
public final class NewsModels {
    private NewsModels() {
    }

    public static class NewsItem {
        public String id = "";
        public String title = "";
        public String summary = "";
        public String source = "";
        public Long time;
        public String tag = "";
        public String url = "";
        public boolean isFlash = true;
        public String seq = "";
        public Long createTimeMs;
        public List<String> tags = new ArrayList<>();
    }

    public static class NoticeRow {
        public String seq = "";
        public String title = "";
        public String date = "";
        public String time = "";
        public String type = "";
        public String url = "";
    }

    public static class TopicRow {
        public String id = "";
        public String title = "";
        public String summary = "";
        public String source = "";
        public Long time;
        public double heat;
        public String url = "";
    }

    public static class AnomalyItem {
        public String thscode = "";
        public String name = "";
        public String tagName = "";
        public String analysis = "";
        public String time = "";
        public List<String> keywords = new ArrayList<>();
        public String linkUrl = "";
        public String domain = "";
    }

    public static class EventRow {
        public String id = "";
        public String name = "";
        public String summary = "";
        public String time = "";
        public String grading = "";
        public String url = "";
        public List<String> industries = new ArrayList<>();
        public List<String> concepts = new ArrayList<>();
    }

    public static class Article {
        public String title = "";
        public String author = "";
        public String summary = "";
        public String content = "";
        public String source = "";
        public long publishTime;
        public boolean isFlash;
    }

    public static class NoticeItem {
        public final String title;
        public final String content;

        public NoticeItem(String title, String content) {
            this.title = title;
            this.content = content;
        }
    }

    public static class NoticeDetail {
        public String seq = "";
        public String title = "";
        public String reportPeriod = "";
        public List<NoticeItem> items = new ArrayList<>();
        public String interpretation = "";
    }
}
