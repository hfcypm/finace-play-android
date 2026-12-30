package com.finaceplay.android.core.ui;

import android.content.Context;
import android.util.AttributeSet;

import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatTextView;

import com.finaceplay.android.core.common.LiveState;

/** 数据状态徽章（对应 Web SourceBadge）：文本与颜色完全由 LiveState 驱动。 
 *
 * Finance 产品 UI 与导航层：该类型属于当前 Finance 应用的页面承载、参数传递、导航适配或兼容展示组件。Activity/导航与生命周期由宿主集成，页面参数对象应保持轻量且只表达页面输入；通用可复用图表/列表能力优先沉淀在 core:uikit。该模块依赖 Finance 产品 UI 语义，不等同于宿主无关的基础 UI Framework。
 */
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
