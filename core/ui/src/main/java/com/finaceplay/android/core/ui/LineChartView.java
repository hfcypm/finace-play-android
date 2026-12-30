package com.finaceplay.android.core.ui;

import com.finaceplay.android.core.common.Format;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.finaceplay.android.core.model.MarketModels;

import java.util.ArrayList;
import java.util.List;

/** 多序列折线图（对应 Web LineChart）：统一纵轴、网格、末点标记。 
 *
 * Finance 产品 UI 与导航层：该类型属于当前 Finance 应用的页面承载、参数传递、导航适配或兼容展示组件。Activity/导航与生命周期由宿主集成，页面参数对象应保持轻量且只表达页面输入；通用可复用图表/列表能力优先沉淀在 core:uikit。该模块依赖 Finance 产品 UI 语义，不等同于宿主无关的基础 UI Framework。
 */
public final class LineChartView extends View {

    public static final class Series {
        public final List<MarketModels.SeriesPoint> points;
        public final int color;
        public final String label;

        public Series(List<MarketModels.SeriesPoint> points, int color, String label) {
            this.points = points == null ? new ArrayList<>() : points;
            this.color = color;
            this.label = label == null ? "" : label;
        }
    }

    private final List<Series> seriesList = new ArrayList<>();
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private String emptyText = "暂无数据";

    public LineChartView(Context context) {
        super(context);
        init();
    }

    public LineChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public LineChartView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        gridPaint.setColor(ContextCompat.getColor(getContext(),
            com.finaceplay.android.core.designsystem.R.color.fp_line));
        gridPaint.setStrokeWidth(1f);
        textPaint.setColor(ContextCompat.getColor(getContext(),
            com.finaceplay.android.core.designsystem.R.color.fp_text_tertiary));
        textPaint.setTextSize(11f * getResources().getDisplayMetrics().density);
    }

    public void setEmptyText(String text) {
        emptyText = text == null ? "" : text;
        invalidate();
    }

    public void setSeries(List<Series> series) {
        seriesList.clear();
        if (series != null) seriesList.addAll(series);
        // TalkBack 摘要：逐序列给出点数与首尾值（custom view 默认对读屏不可见）。
        StringBuilder desc = new StringBuilder("折线图");
        for (Series s : seriesList) {
            if (desc.length() > 3) desc.append("；");
            desc.append(" ").append(s.label == null ? "" : s.label).append(" ");
            desc.append(s.points == null ? 0 : s.points.size()).append("点");
            if (s.points != null && !s.points.isEmpty()) {
                desc.append("，首 ").append(Format.fmtNum(s.points.get(0).value));
                desc.append(" 尾 ").append(Format.fmtNum(s.points.get(s.points.size() - 1).value));
            }
        }
        setContentDescription(desc.toString());
        invalidate();
    }

    public List<Series> series() {
        return seriesList;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;
        double min = Double.POSITIVE_INFINITY;
        double max = Double.NEGATIVE_INFINITY;
        long minT = Long.MAX_VALUE;
        long maxT = Long.MIN_VALUE;
        boolean any = false;
        for (Series s : seriesList) {
            for (MarketModels.SeriesPoint p : s.points) {
                if (!Double.isFinite(p.value)) continue;
                any = true;
                min = Math.min(min, p.value);
                max = Math.max(max, p.value);
                minT = Math.min(minT, p.time);
                maxT = Math.max(maxT, p.time);
            }
        }
        if (!any) {
            if (!emptyText.isEmpty()) canvas.drawText(emptyText, w / 2 - 40, h / 2, textPaint);
            return;
        }
        if (max == min) { max = min + 1; min = min - 1; }
        if (maxT == minT) maxT = minT + 1;
        float padL = 8f * getResources().getDisplayMetrics().density;
        float padR = padL;
        float padT = 10f * getResources().getDisplayMetrics().density;
        float padB = padT;
        for (int i = 0; i <= 3; i++) {
            float y = padT + (h - padT - padB) * i / 3f;
            canvas.drawLine(padL, y, w - padR, y, gridPaint);
        }
        for (Series s : seriesList) {
            if (s.points.size() < 2) continue;
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2f * getResources().getDisplayMetrics().density);
            paint.setColor(s.color);
            Path path = new Path();
            boolean started = false;
            float lastX = 0;
            float lastY = 0;
            for (MarketModels.SeriesPoint p : s.points) {
                float x = padL + (w - padL - padR) * (float) (p.time - minT) / (float) (maxT - minT);
                float y = padT + (h - padT - padB) * (1f - (float) ((p.value - min) / (max - min)));
                if (!started) {
                    path.moveTo(x, y);
                    started = true;
                } else {
                    path.lineTo(x, y);
                }
                lastX = x;
                lastY = y;
            }
            canvas.drawPath(path, paint);
            Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
            dot.setColor(s.color);
            dot.setStyle(Paint.Style.FILL);
            canvas.drawCircle(lastX, lastY, 3.5f * getResources().getDisplayMetrics().density, dot);
        }
    }
}
