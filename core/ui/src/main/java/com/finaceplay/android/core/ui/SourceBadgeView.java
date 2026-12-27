package com.finaceplay.android.core.ui;

import android.content.Context;
import android.util.AttributeSet;

import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatTextView;

import com.finaceplay.android.core.common.LiveState;

/** 数据状态徽章（对应 Web SourceBadge）：文本与颜色完全由 LiveState 驱动。 */
public final class SourceBadgeView extends AppCompatTextView {
    public SourceBadgeView(Context context) {
        super(context);
        init(context);
    }

    public SourceBadgeView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public SourceBadgeView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        setBackgroundResource(com.finaceplay.android.core.designsystem.R.drawable.fp_bg_badge);
        float d = getResources().getDisplayMetrics().density;
        setPadding((int) (8 * d), (int) (2 * d), (int) (8 * d), (int) (2 * d));
        setTextSize(10f);
        setText("待刷新");
    }

    public void bind(LiveState<?> state) {
        Ui.setBadge(this, state);
    }
}
