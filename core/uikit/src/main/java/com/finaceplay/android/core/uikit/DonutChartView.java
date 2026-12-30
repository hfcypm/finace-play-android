package com.finaceplay.android.core.uikit;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Lightweight View for visualizing proportional segments as a donut chart.
 *
 * <p>The host determines segment meaning, labels, colors and value formatting. The component
 * only renders the presentation data and does not calculate business-level allocations.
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
    private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private String centerText = "";

    public DonutChartView(Context c) {
        super(c);
        init();
    }

    public DonutChartView(Context c, @Nullable AttributeSet a) {
        super(c, a);
        init();
    }

    public DonutChartView(Context c, @Nullable AttributeSet a, int s) {
        super(c, a, s);
        init();
    }

    private void init() {
        arc.setStyle(Paint.Style.STROKE);
        arc.setStrokeWidth(22f * getResources().getDisplayMetrics().density);
        text.setColor(0xff333333);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(15f * getResources().getDisplayMetrics().density);
        text.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
    }

    public void setCenterText(String value) {
        centerText = value == null ? "" : value;
        invalidate();
    }

    public void setSegments(List<Segment> values) {
        segments.clear();
        if (values != null) segments.addAll(values);
        setContentDescription("Donut chart, " + segments.size() + " segments");
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        double total = 0;
        for (Segment s : segments) if (Double.isFinite(s.value) && s.value > 0) total += s.value;
        float cx = w / 2, cy = h / 2, r = Math.min(w, h) / 2 - arc.getStrokeWidth();
        if (total <= 0 || r <= 0) {
            canvas.drawText(centerText, cx, cy, text);
            return;
        }
        RectF rect = new RectF(cx - r, cy - r, cx + r, cy + r);
        float start = -90;
        for (Segment s : segments) {
            if (!Double.isFinite(s.value) || s.value <= 0) continue;
            float sweep = (float) (s.value / total * 360);
            arc.setColor(s.color);
            canvas.drawArc(rect, start, sweep, false, arc);
            start += sweep;
        }
        canvas.drawText(centerText, cx, cy + 5, text);
    }
}
