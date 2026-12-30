package com.finaceplay.android.core.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.finaceplay.android.core.common.Format;

import java.util.ArrayList;
import java.util.List;

/** 环形占比图（对应 Web Donut）：分段圆环 + 中心总数。 
 *
 * Finance 产品 UI 与导航层：该类型属于当前 Finance 应用的页面承载、参数传递、导航适配或兼容展示组件。Activity/导航与生命周期由宿主集成，页面参数对象应保持轻量且只表达页面输入；通用可复用图表/列表能力优先沉淀在 core:uikit。该模块依赖 Finance 产品 UI 语义，不等同于宿主无关的基础 UI Framework。
 */
public final class DonutChartView extends View {

    public static final class Segment {
        public final String label;
        public final double value;
        public final int color;

        public Segment(String label, double value, int color) {
            this.label = label == null ? "" : label;
            this.value = value;
            this.color = color;
        }
    }

    private final List<Segment> segments = new ArrayList<>();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private String centerText = "";

    public DonutChartView(Context context) {
        super(context);
        init();
    }

    public DonutChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public DonutChartView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(22f * getResources().getDisplayMetrics().density);
        textPaint.setColor(ContextCompat.getColor(getContext(),
            com.finaceplay.android.core.designsystem.R.color.fp_text_primary));
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(15f * getResources().getDisplayMetrics().density);
        textPaint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
    }

    public void setCenterText(String text) {
        centerText = text == null ? "" : text;
        invalidate();
    }

    public void setSegments(List<Segment> newSegments) {
        segments.clear();
        if (newSegments != null) segments.addAll(newSegments);
        StringBuilder desc = new StringBuilder("环形占比图");
        int shown = 0;
        for (Segment seg : segments) {
            if (shown++ >= 6) break;
            desc.append("，").append(seg.label).append(" ").append(Format.fmtNum(seg.value));
        }
        setContentDescription(desc.toString());
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;
        double total = 0;
        for (Segment s : segments) if (s.value > 0) total += s.value;
        float cx = w / 2f;
        float cy = h / 2f;
        float radius = Math.min(w, h) / 2f - paint.getStrokeWidth();
        if (total <= 0 || radius <= 0) {
            canvas.drawText(centerText.isEmpty() ? Format.Dash : centerText, cx, cy, textPaint);
            return;
        }
        RectF rect = new RectF(cx - radius, cy - radius, cx + radius, cy + radius);
        float start = -90f;
        for (Segment s : segments) {
            if (s.value <= 0) continue;
            float sweep = (float) (s.value / total * 360.0);
            paint.setColor(s.color);
            canvas.drawArc(rect, start, sweep, false, paint);
            start += sweep;
        }
        canvas.drawText(centerText.isEmpty() ? Format.fmtNum(total, 0) : centerText, cx, cy + 5, textPaint);
    }
}
