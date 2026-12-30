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

/** 迷你走势 sparkline（对应 Web Sparkline）：单色折线 + 半透明填充。 
 *
 * Finance 产品 UI 与导航层：该类型属于当前 Finance 应用的页面承载、参数传递、导航适配或兼容展示组件。Activity/导航与生命周期由宿主集成，页面参数对象应保持轻量且只表达页面输入；通用可复用图表/列表能力优先沉淀在 core:uikit。该模块依赖 Finance 产品 UI 语义，不等同于宿主无关的基础 UI Framework。
 */
public final class SparklineView extends View {
    private final List<Double> values = new ArrayList<>();
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int strokeColor;

    public SparklineView(Context context) {
        super(context);
        init();
    }

    public SparklineView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public SparklineView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        strokeColor = ContextCompat.getColor(getContext(),
            com.finaceplay.android.core.designsystem.R.color.fp_accent);
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(2f * getResources().getDisplayMetrics().density);
        fillPaint.setStyle(Paint.Style.FILL);
    }

    public void setColor(int color) {
        strokeColor = color;
        invalidate();
    }

    public void setValues(List<Double> newValues) {
        values.clear();
        if (newValues != null) {
            for (Double v : newValues) {
                if (v != null && Double.isFinite(v)) values.add(v);
            }
        }
        if (values.isEmpty()) {
            setContentDescription("迷你走势图，暂无数据");
        } else {
            setContentDescription("迷你走势图，共" + values.size() + "点，首" + Format.fmtNum(values.get(0))
                + "尾" + Format.fmtNum(values.get(values.size() - 1)));
        }
        invalidate();
    }

    public void setSeriesPoints(List<MarketModels.SeriesPoint> points) {
        List<Double> vals = new ArrayList<>();
        if (points != null) for (MarketModels.SeriesPoint p : points) vals.add(p.value);
        setValues(vals);
    }

    public void setCandlesClose(List<MarketModels.Candle> candles) {
        List<Double> vals = new ArrayList<>();
        if (candles != null) for (MarketModels.Candle c : candles) vals.add(c.close);
        setValues(vals);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (values.size() < 2) return;
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;
        double min = Double.POSITIVE_INFINITY;
        double max = Double.NEGATIVE_INFINITY;
        for (Double v : values) {
            min = Math.min(min, v);
            max = Math.max(max, v);
        }
        if (!Double.isFinite(min) || !Double.isFinite(max)) return;
        if (max == min) { max = min + 1; }
        float pad = 2f * getResources().getDisplayMetrics().density;
        Path line = new Path();
        Path fill = new Path();
        for (int i = 0; i < values.size(); i++) {
            float x = pad + (w - 2 * pad) * i / (values.size() - 1);
            float y = h - pad - (float) ((values.get(i) - min) / (max - min)) * (h - 2 * pad);
            if (i == 0) {
                line.moveTo(x, y);
                fill.moveTo(x, y);
            } else {
                line.lineTo(x, y);
                fill.lineTo(x, y);
            }
        }
        fill.lineTo(w - pad, h);
        fill.lineTo(pad, h);
        fill.close();
        linePaint.setColor(strokeColor);
        fillPaint.setColor(strokeColor);
        fillPaint.setAlpha(36);
        canvas.drawPath(fill, fillPaint);
        canvas.drawPath(line, linePaint);
    }
}
