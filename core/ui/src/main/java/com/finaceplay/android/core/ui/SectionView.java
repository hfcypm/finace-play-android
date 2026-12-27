package com.finaceplay.android.core.ui;

import android.view.View;
import android.widget.TextView;

import com.finaceplay.android.core.common.Format;
import com.finaceplay.android.core.common.LiveState;

/**
 * 面板容器绑定（对应 Web Card + SourceBadge + LiveGate 组合）：
 * 在面板根视图内按共享 id 查找标题/徽章/进度/错误横幅，重复 id 仅在各自面板子树内查找。
 */
public final class SectionView {
    private final View root;
    private final TextView title;
    private final TextView badge;
    private final View progress;
    private final TextView error;

    public SectionView(View root) {
        this.root = root;
        // Section internals are located by tag (not id): layouts repeat the same
        // closed set of markers per card, and duplicate ids are rejected by the
        // view-binding compiler. Scoping by subtree keeps each card independent.
        title = root.findViewWithTag("fp_section_title");
        badge = root.findViewWithTag("fp_section_badge");
        progress = root.findViewWithTag("fp_section_progress");
        error = root.findViewWithTag("fp_section_error");
    }

    public View root() { return root; }
    public TextView titleView() { return title; }
    public TextView badgeView() { return badge; }

    public SectionView setTitle(String text) {
        if (title != null) title.setText(text == null ? "" : text);
        return this;
    }

    public SectionView update(LiveState<?> state, boolean hasData, View content) {
        Ui.applyLive(progress, error, content, badge, state, hasData);
        return this;
    }

    /** 无专用内容视图时以面板根的可见性代替（内容即面板其余部分，由调用方自行控制）。 */
    public SectionView update(LiveState<?> state, boolean hasData) {
        if (badge != null) Ui.setBadge(badge, state);
        if (progress != null) {
            progress.setVisibility(state != null
                && state.status == LiveState.Status.LOADING && !hasData ? View.VISIBLE : View.GONE);
        }
        if (error != null) {
            Ui.applyLive(null, error, null, null, state, hasData);
        }
        return this;
    }

    public SectionView setSimpleBadge(String text) {
        if (badge != null) {
            badge.setText(text == null || text.isEmpty() ? Format.Dash : text);
            badge.setBackgroundResource(com.finaceplay.android.core.designsystem.R.drawable.fp_bg_badge);
            badge.setTextColor(badge.getContext().getColor(
                com.finaceplay.android.core.designsystem.R.color.fp_text_secondary));
        }
        return this;
    }

    public static SectionView of(View root) {
        return new SectionView(root);
    }
}
