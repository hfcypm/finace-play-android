package com.finaceplay.android.feature.news;

import com.finaceplay.android.core.ui.RoutePaths;

import com.finaceplay.android.core.ui.NoticeParam;
import io.navcore.router.PageParams;

import io.navcore.router.facade.annotation.Route;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;

import androidx.activity.OnBackPressedCallback;
import androidx.core.content.FileProvider;

import com.finaceplay.android.core.model.NewsModels;
import com.finaceplay.android.core.ui.FinanceActivity;
import com.finaceplay.android.core.ui.SectionView;
import com.finaceplay.android.core.ui.Ui;
import com.finaceplay.android.feature.news.databinding.ActivityNoticeBinding;

import java.io.File;
import java.io.FileOutputStream;

/**
 * 公告页（对应 Web 公告详情）：标题 + 「在浏览器打开 PDF 原文」。
 * Android 端通过白名单校验（NoticePdfClient）下载 PDF 后用系统查看器打开；
 * 若环境不支持则降级到浏览器直开（仍受 Android 浏览器自身跳转约束）。
 * 注意：与 Web 端一致，下载需经 news.10jqka.com.cn / notice.10jqka.com.cn / static.cninfo.com.cn 白名单与 %PDF 魔数校验，
 * 非法链接直接拒绝并提示。
 */
@Route(path = RoutePaths.NOTICE, name = "公告详情")
public final class NoticeActivity extends FinanceActivity {
    private ActivityNoticeBinding binding;
    private String seq = "";
    private String pageTitle = "";
    private String pageUrl = "";
    private volatile boolean downloading = false;
    private SectionView secNoticeDetail;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityNoticeBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        NoticeParam param = PageParams.read(getIntent(), NoticeParam.class);
        String initialTitle = param != null && !param.title.isEmpty() ? param.title : extraTitle();
        setupToolbar(initialTitle.isEmpty() ? "公告" : initialTitle);

        seq = param != null && !param.seq.isEmpty() ? param.seq : getIntent().getStringExtra("seq");
        if (seq == null) seq = "";
        pageTitle = param != null && !param.title.isEmpty() ? param.title : getIntent().getStringExtra("title");
        if (pageTitle == null) pageTitle = "";
        pageUrl = param != null && !param.url.isEmpty() ? param.url : getIntent().getStringExtra("url");
        if (pageUrl == null) pageUrl = "";

        secNoticeDetail = SectionView.of(binding.cardNoticeDetail);
        binding.cardNoticeDetail.setVisibility(seq.isEmpty() ? View.GONE : View.VISIBLE);
        if (!seq.isEmpty()) loadNoticeDetail();

        if (!pageTitle.isEmpty()) binding.tvNoticeTitle.setText(pageTitle);
        binding.tvNoticeMeta.setText("公告序号 " + (seq.isEmpty() ? "--" : seq));
        binding.viewerNotice.setVisibility(pageUrl.isEmpty() ? View.GONE : View.VISIBLE);

        binding.btnNoticeOpen.setOnClickListener(v -> openOriginal());
        binding.btnNoticeDownload.setOnClickListener(v -> downloadAndOpen());
        binding.btnNoticeWeb.setOnClickListener(v -> {
            if (!pageUrl.isEmpty()) Ui.openUrl(this, pageUrl);
            else Ui.toast(this, "原文链接不可用");
        });

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                if (downloading) {
                    Ui.toast(NoticeActivity.this, "正在下载公告，请稍候");
                    return;
                }
                setEnabled(false);
                getOnBackPressedDispatcher().onBackPressed();
            }
        });
    }

    /** 公告详情与解读（/api/news/notice/detail）：结构化 summary 条目 + 月度解读，与 Web 个股页解读面板一致。 */
    private void loadNoticeDetail() {
        services().stock().noticeDetail(seq, state -> {
            NewsModels.NoticeDetail nd = state.data;
            boolean has = nd != null && (!nd.items.isEmpty() || !nd.interpretation.isEmpty() || !nd.reportPeriod.isEmpty());
            if (has && nd != null) {
                StringBuilder sb = new StringBuilder();
                if (!nd.reportPeriod.isEmpty()) sb.append("报告期 ").append(nd.reportPeriod).append("\n\n");
                for (NewsModels.NoticeItem it : nd.items) {
                    if (!it.title.isEmpty()) sb.append(it.title).append("\n");
                    if (!it.content.isEmpty()) sb.append(it.content).append("\n\n");
                }
                if (!nd.interpretation.isEmpty()) sb.append(nd.interpretation);
                binding.tvNoticeDigest.setText(sb.toString().trim());
                if (!nd.title.isEmpty() && pageTitle.isEmpty()) binding.tvNoticeTitle.setText(nd.title);
            }
            secNoticeDetail.update(state, has, binding.tvNoticeDigest);
        }, false);
    }

    private void openOriginal() {
        if (pageUrl.isEmpty()) {
            Ui.toast(this, "原文链接不可用");
            return;
        }
        Ui.openUrl(this, pageUrl);
    }

    private void downloadAndOpen() {
        if (pageUrl.isEmpty()) {
            Ui.toast(this, "原文链接不可用");
            return;
        }
        if (downloading) return;
        downloading = true;
        binding.btnNoticeDownload.setEnabled(false);
        binding.btnNoticeDownload.setText("下载中…");
        new Thread(() -> {
            try {
                byte[] pdf = services().noticePdf().fetchPdf(pageUrl);
                runOnUiThread(() -> {
                    downloading = false;
                    binding.btnNoticeDownload.setEnabled(true);
                    binding.btnNoticeDownload.setText("下载 PDF 并打开");
                    if (pdf == null) {
                        Ui.toast(this, "PDF 下载失败（链接校验未通过或网络异常），已改在浏览器打开");
                        Ui.openUrl(this, pageUrl);
                        return;
                    }
                    openPdfBytes(pdf);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    downloading = false;
                    binding.btnNoticeDownload.setEnabled(true);
                    binding.btnNoticeDownload.setText("下载 PDF 并打开");
                    Ui.toast(this, "下载异常：" + e.getMessage());
                });
            }
        }, "notice-pdf").start();
    }

    private void openPdfBytes(byte[] pdf) {
        try {
            File dir = new File(getCacheDir(), "notices");
            if (!dir.exists()) dir.mkdirs();
            String name = "notice-" + System.currentTimeMillis() + ".pdf";
            File out = new File(dir, name);
            try (FileOutputStream fos = new FileOutputStream(out)) {
                fos.write(pdf);
            }
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", out);
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, "application/pdf");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Exception e) {
            Ui.toast(this, "打开 PDF 失败，已在浏览器打开原文");
            Ui.openUrl(this, pageUrl);
        }
    }
}
