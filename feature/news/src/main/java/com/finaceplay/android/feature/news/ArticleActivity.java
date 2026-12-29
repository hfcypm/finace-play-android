package com.finaceplay.android.feature.news;

import com.finaceplay.android.core.ui.RoutePaths;

import com.finaceplay.android.core.ui.ArticleParam;
import io.navcore.router.PageParams;

import io.navcore.router.facade.annotation.Route;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.text.Html;
import android.view.View;

import androidx.annotation.Nullable;

import com.finaceplay.android.core.common.Format;
import com.finaceplay.android.core.ui.FinanceActivity;
import com.finaceplay.android.core.ui.Ui;
import com.finaceplay.android.feature.news.databinding.ActivityArticleBinding;

/**
 * 资讯文章（对应 Web `/news/article?seq=`）：标题/来源/发布时间/摘要/正文（HTML 清洗后展示），
 * 「浏览器查看原文」「复制链接」在审计受限（seq 非法）时降级为仅原文链接。
 */
@Route(path = RoutePaths.ARTICLE, name = "文章详情")
public final class ArticleActivity extends FinanceActivity {
    private ActivityArticleBinding binding;
    private String encodedSeq = "";
    private String pageUrl = "";
    private String pageTitle = "";

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityArticleBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        ArticleParam param = PageParams.read(getIntent(), ArticleParam.class);
        String initialTitle = param != null && !param.title.isEmpty() ? param.title : extraTitle();
        setupToolbar(initialTitle.isEmpty() ? "资讯文章" : initialTitle);

        encodedSeq = param != null && !param.id.isEmpty() ? param.id
                : getIntent().getStringExtra(com.finaceplay.android.core.common.RouteKeys.EXTRA_ID);
        if (encodedSeq == null) encodedSeq = "";
        pageUrl = param != null && !param.url.isEmpty() ? param.url : getIntent().getStringExtra("url");
        if (pageUrl == null) pageUrl = "";
        pageTitle = param != null && !param.title.isEmpty() ? param.title : getIntent().getStringExtra("title");
        if (pageTitle == null) pageTitle = "";

        binding.btnArticleOpen.setOnClickListener(v -> {
            if (!pageUrl.isEmpty()) Ui.openUrl(this, pageUrl);
            else Ui.toast(this, "原文链接不可用");
        });
        binding.btnArticleCopy.setOnClickListener(v -> {
            String link = !pageUrl.isEmpty() ? pageUrl : encodedSeq;
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("article", link));
            Ui.toast(this, "已复制链接");
        });
        binding.refreshLayout.setOnRefreshListener(() -> {
            loadArticle(true);
            binding.refreshLayout.setRefreshing(false);
        });

        if (!pageTitle.isEmpty()) binding.tvArticleTitle.setText(pageTitle);
        binding.viewerArticle.setVisibility(pageUrl.isEmpty() ? View.GONE : View.VISIBLE);
        loadArticle(false);
    }

    private void loadArticle(boolean force) {
        if (encodedSeq.isEmpty()) {
            binding.tvArticleBody.setText("未提供文章标识，请从资讯列表进入。");
            return;
        }
        binding.articleProgress.setVisibility(View.VISIBLE);
        services().news().article(encodedSeq, state -> {
            binding.articleProgress.setVisibility(View.GONE);
            binding.refreshLayout.setRefreshing(false);
            if (state.data != null) {
                com.finaceplay.android.core.model.NewsModels.Article a = state.data;
                if (!a.title.isEmpty()) binding.tvArticleTitle.setText(a.title);
                StringBuilder meta = new StringBuilder();
                if (!a.source.isEmpty()) meta.append(a.source);
                if (a.publishTime > 0) {
                    if (meta.length() > 0) meta.append(" · ");
                    meta.append(Format.fmtDateTime(a.publishTime));
                }
                if (!a.author.isEmpty()) {
                    if (meta.length() > 0) meta.append(" · ");
                    meta.append(a.author);
                }
                binding.tvArticleMeta.setText(meta.toString());
                if (!a.summary.isEmpty()) binding.tvArticleSummary.setText(a.summary);
                CharSequence body = a.content == null ? "" : Html.fromHtml(a.content, Html.FROM_HTML_MODE_COMPACT);
                binding.tvArticleBody.setText(body);
                if (state.status == com.finaceplay.android.core.common.LiveState.Status.LIVE) {
                    binding.tvArticleBody.setVisibility(View.VISIBLE);
                }
            } else if (state.error != null) {
                binding.tvArticleBody.setText(state.error);
                binding.tvArticleBody.setVisibility(View.VISIBLE);
            }
        }, force);
    }
}
