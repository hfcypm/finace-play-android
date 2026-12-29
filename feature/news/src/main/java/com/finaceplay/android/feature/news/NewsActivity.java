package com.finaceplay.android.feature.news;

import com.finaceplay.android.core.ui.RoutePaths;

import com.finaceplay.android.core.ui.ArticleParam;
import com.finaceplay.android.core.ui.NoticeParam;

import io.navcore.router.facade.annotation.Route;

import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.finaceplay.android.core.common.CalendarDomain;
import com.finaceplay.android.core.common.Format;
import com.finaceplay.android.core.model.NewsMappers;
import com.finaceplay.android.core.model.NewsModels;
import com.finaceplay.android.core.data.NewsRepository;
import com.finaceplay.android.core.ui.DisplayRow;
import com.finaceplay.android.core.ui.FinanceActivity;
import com.finaceplay.android.core.ui.RowAdapter;
import com.finaceplay.android.core.ui.SectionView;
import com.finaceplay.android.core.ui.Ui;
import com.finaceplay.android.feature.news.databinding.ActivityNewsBinding;

import java.util.ArrayList;
import java.util.List;

/**
 * 资讯中心（对应 Web `/news`）：标签 chips（携带 tag_id）+ 增量快讯流（seq 游标向上刷新/向下翻页、按日分组）、
 * 专题精选、重要事件、异动日期提示、个股公告列表。点击快讯/事件进入文章页，公告进入公告页（PDF/网页）。
 */
@Route(path = RoutePaths.NEWS, name = "快讯资讯")
public final class NewsActivity extends FinanceActivity {
    private ActivityNewsBinding binding;
    private SectionView secFlash, secTopics, secEvents, secAnomalyDates, secNotices;
    private RowAdapter adFlash, adTopics, adEvents, adNotices;
    private final List<NewsModels.NewsItem> flashItems = new ArrayList<>();
    private int flashTagId = NewsRepository.FLASH_TAG_ALL;
    private boolean flashBusy = false;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityNewsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        setupToolbar("资讯中心");

        secFlash = SectionView.of(binding.cardNewsFlash);
        secTopics = SectionView.of(binding.cardNewsTopics);
        secEvents = SectionView.of(binding.cardNewsEvents);
        secAnomalyDates = SectionView.of(binding.cardNewsAnomaly);
        secNotices = SectionView.of(binding.cardNoticesList);

        adFlash = new RowAdapter((row, pos) -> {
            if (row.tag instanceof NewsModels.NewsItem n) navigator.openArticle(this, new ArticleParam(n.seq, n.url, n.title));
        });
        adTopics = new RowAdapter((row, pos) -> {
            if (row.tag instanceof NewsModels.TopicRow t) Ui.openUrl(this, t.url);
        });
        adEvents = new RowAdapter((row, pos) -> {
            if (row.tag instanceof NewsModels.EventRow e) {
                if (e.id != null && !e.id.isEmpty()) navigator.openArticle(this, new ArticleParam(e.id, e.url, e.name));
                else Ui.openUrl(this, e.url);
            }
        });
        adNotices = new RowAdapter((row, pos) -> {
            if (row.tag instanceof NewsModels.NoticeRow n) navigator.openNotice(this, new NoticeParam(n.seq, n.title, n.url));
        });

        setupList(binding.listNewsFlash, adFlash);
        setupList(binding.listNewsTopics, adTopics);
        setupList(binding.listNewsEvents, adEvents);
        setupList(binding.listNoticesList, adNotices);

        binding.chipNewsTab.setOnCheckedStateChangeListener((group, ids) -> {
            if (ids.isEmpty()) return;
            int id = ids.get(0);
            flashTagId = id == binding.chipFlashSecurities.getId() ? 21104
                : id == binding.chipFlashFund.getId() ? 21105
                : id == binding.chipFlashFutures.getId() ? 21106
                : id == binding.chipFlashHk.getId() ? 21107
                : id == binding.chipFlashUs.getId() ? 21108
                : NewsRepository.FLASH_TAG_ALL;
            flashItems.clear();
            loadFlashInitial(false);
        });

        binding.btnLoadEarlier.setOnClickListener(v -> {
            if (flashBusy) return;
            NewsMappers.FlashCursor cursor = NewsMappers.latestFlashCursor(flashItems);
            if (cursor == null) {
                Ui.toast(this, "暂无可翻页游标");
                return;
            }
            flashBusy = true;
            services().news().flashMore(flashTagId, cursor.seq, state -> {
                flashBusy = false;
                List<NewsModels.NewsItem> incoming = state.data == null ? List.of() : state.data;
                List<NewsModels.NewsItem> merged = NewsMappers.mergeFlashItems(flashItems, incoming);
                flashItems.clear();
                flashItems.addAll(merged);
                renderFlash(state);
            });
        });
        binding.btnLoadNewer.setOnClickListener(v -> {
            if (flashBusy) return;
            NewsMappers.FlashCursor cursor = NewsMappers.latestFlashCursor(flashItems);
            if (cursor == null) {
                Ui.toast(this, "暂无可刷新游标");
                return;
            }
            flashBusy = true;
            services().news().flashRefresh(flashTagId, cursor.seq, cursor.createTimeMs, state -> {
                flashBusy = false;
                List<NewsModels.NewsItem> incoming = state.data == null ? List.of() : state.data;
                List<NewsModels.NewsItem> merged = NewsMappers.mergeFlashItems(flashItems, incoming);
                flashItems.clear();
                flashItems.addAll(merged);
                renderFlash(state);
            });
        });
        binding.btnNoticesSearch.setOnClickListener(v -> loadNotices(false));

        binding.refreshLayout.setOnRefreshListener(() -> {
            flashItems.clear();
            loadFlashInitial(true);
            loadTopics(true);
            loadEvents(true);
            loadAnomalyDates(true);
            loadNotices(true);
            binding.refreshLayout.setRefreshing(false);
        });

        loadFlashInitial(false);
        loadTopics(false);
        loadEvents(false);
        loadAnomalyDates(false);
        loadNotices(false);
    }

    private void setupList(androidx.recyclerview.widget.RecyclerView rv, RowAdapter adapter) {
        rv.setLayoutManager(new LinearLayoutManager(this));
        rv.setNestedScrollingEnabled(false);
        rv.setAdapter(adapter);
    }

    private void loadFlashInitial(boolean force) {
        services().news().flash(flashTagId, state -> {
            flashBusy = false;
            List<NewsModels.NewsItem> incoming = state.data == null ? List.of() : state.data;
            flashItems.clear();
            flashItems.addAll(incoming);
            renderFlash(state);
        }, force);
    }

    private void renderFlash(com.finaceplay.android.core.common.LiveState<List<NewsModels.NewsItem>> state) {
        List<DisplayRow> rows = new ArrayList<>();
        String lastDay = "";
        for (NewsModels.NewsItem n : flashItems) {
            String day = n.time != null ? Format.fmtDate(n.time) : "";
            if (!day.isEmpty() && !day.equals(lastDay)) {
                lastDay = day;
                DisplayRow header = new DisplayRow(day, "", "", DisplayRow.Tone.ACCENT);
                rows.add(header);
            }
            String sub = (n.time != null ? Ui.timeHms(n.time) : "") + " · "
                + (n.source == null || n.source.isEmpty() ? "财经快讯" : n.source);
            DisplayRow r = new DisplayRow(n.title, sub, "", DisplayRow.Tone.FLAT);
            r.tag = n;
            if (!n.tags.isEmpty()) r.footer = String.join("、", n.tags);
            rows.add(r);
        }
        adFlash.setRows(rows);
        secFlash.update(state, !flashItems.isEmpty(), binding.listNewsFlash);
        binding.tvNewsStatus.setText(state.status == com.finaceplay.android.core.common.LiveState.Status.LIVE
            ? "快讯实时更新中 · " + flashItems.size() + " 条 · 更新 " + Ui.timeHms(state.updatedAt)
            : (state.error != null ? state.error : "加载中…"));
    }

    private void loadTopics(boolean force) {
        services().news().topics(state -> {
            List<NewsModels.TopicRow> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (NewsModels.TopicRow t : list) {
                DisplayRow r = new DisplayRow(t.title, t.summary,
                    t.time != null ? Format.fmtDate(t.time) : "", DisplayRow.Tone.FLAT);
                r.tag = t;
                String foot = "";
                if (t.source != null && !t.source.isEmpty()) foot = t.source;
                if (t.heat > 0) foot += (foot.isEmpty() ? "" : " · ") + "热度 " + Format.fmtNum(t.heat, 0);
                r.footer = foot;
                rows.add(r);
            }
            adTopics.setRows(rows);
            secTopics.update(state, !rows.isEmpty(), binding.listNewsTopics);
        }, force);
    }

    private void loadEvents(boolean force) {
        services().news().events(state -> {
            List<NewsModels.EventRow> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (NewsModels.EventRow e : list) {
                String sub = (e.time == null ? "" : e.time)
                    + (e.grading == null || e.grading.isEmpty() ? "" : " · 分级 " + e.grading);
                DisplayRow r = new DisplayRow(e.name, sub, "", DisplayRow.Tone.FLAT);
                r.tag = e;
                StringBuilder foot = new StringBuilder();
                if (e.summary != null && !e.summary.isEmpty()) foot.append(e.summary);
                if (!e.industries.isEmpty()) {
                    if (foot.length() > 0) foot.append(" · ");
                    foot.append(String.join("、", e.industries));
                }
                if (!e.concepts.isEmpty()) {
                    if (foot.length() > 0) foot.append(" · ");
                    foot.append(String.join("、", e.concepts));
                }
                r.footer = foot.toString();
                rows.add(r);
            }
            adEvents.setRows(rows);
            secEvents.update(state, !rows.isEmpty(), binding.listNewsEvents);
        }, force);
    }

    private void loadAnomalyDates(boolean force) {
        services().news().anomalyAnalysis(CalendarDomain.isoDate(-3), CalendarDomain.isoDate(0), state -> {
            List<NewsModels.AnomalyItem> list = state.data == null ? List.of() : state.data;
            java.util.LinkedHashSet<String> dates = new java.util.LinkedHashSet<>();
            for (NewsModels.AnomalyItem a : list) if (a.time != null && a.time.length() >= 10) dates.add(a.time.substring(0, 10));
            binding.tvAnomalyDates.setText(dates.isEmpty() ? "暂无异动日期"
                : "近 4 天异动日期：" + String.join("、", dates) + "（共 " + list.size() + " 条异动）");
            secAnomalyDates.update(state, !list.isEmpty(), binding.tvAnomalyDates);
        }, force);
    }

    private void loadNotices(boolean force) {
        String code = binding.etNoticeCode.getText() == null ? "" : binding.etNoticeCode.getText().toString().trim();
        if (code.isEmpty()) code = "600519.SH";
        final String useCode = code;
        services().news().notices(useCode, state -> {
            List<NewsModels.NoticeRow> list = state.data == null ? List.of() : state.data;
            List<DisplayRow> rows = new ArrayList<>();
            for (NewsModels.NoticeRow n : list) {
                DisplayRow r = new DisplayRow(n.title,
                    useCode + " · " + (n.type == null || n.type.isEmpty() ? "公告" : n.type),
                    (n.date == null ? "" : n.date) + (n.time == null || n.time.isEmpty() ? "" : " " + n.time),
                    DisplayRow.Tone.FLAT);
                r.tag = n;
                r.code = useCode;
                rows.add(r);
            }
            adNotices.setRows(rows);
            secNotices.update(state, !rows.isEmpty(), binding.listNoticesList);
        }, force);
    }
}
