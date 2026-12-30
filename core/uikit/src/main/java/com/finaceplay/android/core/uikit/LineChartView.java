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
 * Lightweight View for rendering a line series supplied by the host application.
 *
 * <p>The view is a presentation primitive: data preparation, units, labels, colors and the
 * meaning of each point belong to the caller. It does not fetch data or interpret a domain model.
 */
public final class LineChartView extends View {
    public static final class Point {
        public final long x;
        public final double y;

        public Point(long x, double y) {
            this.x = x;
            this.y = y;
        }
    }

    public static final class Series {
        public final String label;
        public final int color;
        public final List<Point> points;

        public Series(String label, int color, List<Point> points) {
            this.label = label == null ? "" : label;
            this.color = color;
            this.points = points == null ? List.of() : new ArrayList<>(points);
        }
    }

    private final List<Series> series = new ArrayList<>();
    private final Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private String emptyText = "No data";
    private int gridColor = 0xffdddddd;

    public LineChartView(Context c) {
        super(c);
        init();
    }

    public LineChartView(Context c, @Nullable AttributeSet a) {
        super(c, a);
        init();
    }

    public LineChartView(Context c, @Nullable AttributeSet a, int s) {
        super(c, a, s);
        init();
    }

    private void init() {
        grid.setColor(gridColor);
        grid.setStrokeWidth(1f);
    }

    public void setGridColor(int color) {
        gridColor = color;
        grid.setColor(color);
        invalidate();
    }

    public void setEmptyText(String text) {
        emptyText = text == null ? "" : text;
        invalidate();
    }

    public void setSeries(List<Series> input) {
        series.clear();
        if (input != null) series.addAll(input);
        setContentDescription("Line chart, " + series.size() + " series");
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY;
        long minX = Long.MAX_VALUE, maxX = Long.MIN_VALUE;
        for (Series s : series)
            for (Point p : s.points)
                if (Double.isFinite(p.y)) {
                    min = Math.min(min, p.y);
                    max = Math.max(max, p.y);
                    minX = Math.min(minX, p.x);
                    maxX = Math.max(maxX, p.x);
                }
        if (!Double.isFinite(min)) {
            if (!emptyText.isEmpty()) canvas.drawText(emptyText, w / 2f - 30, h / 2f, grid);
            return;
        }
        if (max == min) {
            max = min + 1;
            min = min - 1;
        }
        if (maxX == minX) maxX = minX + 1;
        float pad = 8f * getResources().getDisplayMetrics().density;
        for (int i = 0; i <= 3; i++) {
            float y = pad + (h - 2 * pad) * i / 3f;
            canvas.drawLine(pad, y, w - pad, y, grid);
        }
        for (Series s : series) {
            if (s.points.size() < 2) continue;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(s.color);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2f * getResources().getDisplayMetrics().density);
            Path path = new Path();
            boolean started = false;
            for (Point point : s.points) {
                if (!Double.isFinite(point.y)) continue;
                float x = pad + (w - 2 * pad) * (float) (((double) point.x - (double) minX) / ((double) maxX - (double) minX));
                float y = pad + (h - 2 * pad) * (1f - (float) ((point.y - min) / (max - min)));
                if (!started) {
                    path.moveTo(x, y);
                    started = true;
                } else path.lineTo(x, y);
            }
            if (started) canvas.drawPath(path, p);
        }
    }
}
