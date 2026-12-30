package com.finaceplay.android.core.uikit;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Compact View for rendering a small trend line without full chart axes or domain semantics.
 *
 * <p>The host prepares the ordered values and supplies styling; this component is intended for
 * inline summaries such as cards and list rows rather than interactive chart analysis.
 */
public final class SparklineView extends View {
    private final List<Double> values = new ArrayList<>();
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int color = 0xff3978c6;

    public SparklineView(Context context) {
        super(context);
        init();
    }

    public SparklineView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public SparklineView(Context context, @Nullable AttributeSet attrs, int style) {
        super(context, attrs, style);
        init();
    }

    private void init() {
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(2f * getResources().getDisplayMetrics().density);
        fill.setStyle(Paint.Style.FILL);
    }

    public void setColor(int color) {
        this.color = color;
        invalidate();
    }

    public void setValues(List<Double> source) {
        values.clear();
        if (source != null) for (Double value : source)
            if (value != null && Double.isFinite(value)) values.add(value);
        setContentDescription(values.isEmpty() ? "Sparkline, no data" : "Sparkline, " + values.size() + " points");
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (values.size() < 2 || getWidth() <= 0 || getHeight() <= 0) return;
        double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY;
        for (double value : values) {
            min = Math.min(min, value);
            max = Math.max(max, value);
        }
        if (max == min) max = min + 1;
        float pad = 2f * getResources().getDisplayMetrics().density;
        Path path = new Path(), area = new Path();
        for (int i = 0; i < values.size(); i++) {
            float x = pad + (getWidth() - 2 * pad) * i / (values.size() - 1);
            float y = getHeight() - pad - (float) ((values.get(i) - min) / (max - min)) * (getHeight() - 2 * pad);
            if (i == 0) {
                path.moveTo(x, y);
                area.moveTo(x, y);
            } else {
                path.lineTo(x, y);
                area.lineTo(x, y);
            }
        }
        area.lineTo(getWidth() - pad, getHeight());
        area.lineTo(pad, getHeight());
        area.close();
        line.setColor(color);
        fill.setColor(color);
        fill.setAlpha(36);
        canvas.drawPath(area, fill);
        canvas.drawPath(path, line);
    }
}
