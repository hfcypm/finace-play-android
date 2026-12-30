package com.finaceplay.android.core.uikit;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Lightweight, domain-neutral View for displaying host-provided candlestick data.
 *
 * <p>Callers are responsible for converting domain quotes into the view's candle representation
 * and for defining the financial meaning, precision and formatting of the displayed values.
 */
public final class CandleChartView extends View {
    public static final class Candle {
        public final long time;
        public final double open, high, low, close, volume;

        public Candle(long time, double open, double high, double low, double close, double volume) {
            this.time = time;
            this.open = open;
            this.high = high;
            this.low = low;
            this.close = close;
            this.volume = volume;
        }
    }

    public interface OnCandleSelected {
        void onSelected(Candle candle, int index);
    }

    private final List<Candle> candles = new ArrayList<>();
    private final Paint up = new Paint(Paint.ANTI_ALIAS_FLAG), down = new Paint(Paint.ANTI_ALIAS_FLAG), grid = new Paint(Paint.ANTI_ALIAS_FLAG), cross = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int selected = -1;
    private int selectedColor = 0xff888888;
    private int upColor = 0xffd64b4b, downColor = 0xff269b67;
    private OnCandleSelected listener;

    public CandleChartView(Context c) {
        super(c);
        init();
    }

    public CandleChartView(Context c, @Nullable AttributeSet a) {
        super(c, a);
        init();
    }

    public CandleChartView(Context c, @Nullable AttributeSet a, int s) {
        super(c, a, s);
        init();
    }

    private void init() {
        up.setColor(upColor);
        down.setColor(downColor);
        grid.setColor(0xffdddddd);
        cross.setColor(selectedColor);
        cross.setStrokeWidth(1f);
    }

    public void setColors(int rising, int falling, int gridColor, int cursorColor) {
        upColor = rising;
        downColor = falling;
        up.setColor(rising);
        down.setColor(falling);
        grid.setColor(gridColor);
        cross.setColor(cursorColor);
        invalidate();
    }

    public void setOnCandleSelectedListener(OnCandleSelected value) {
        listener = value;
    }

    public void setCandles(List<Candle> input) {
        candles.clear();
        if (input != null) candles.addAll(input);
        selected = candles.isEmpty() ? -1 : candles.size() - 1;
        setContentDescription("Candlestick chart, " + candles.size() + " candles");
        invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (candles.isEmpty() || getWidth() <= 0) return super.onTouchEvent(e);
        if (e.getAction() == MotionEvent.ACTION_DOWN || e.getAction() == MotionEvent.ACTION_MOVE) {
            int i = Math.max(0, Math.min(candles.size() - 1, (int) (e.getX() / (getWidth() / (float) candles.size()))));
            if (i != selected) {
                selected = i;
                invalidate();
                if (listener != null) listener.onSelected(candles.get(i), i);
            }
            return true;
        }
        return super.onTouchEvent(e);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        if (candles.isEmpty()) {
            canvas.drawText("No candle data", w / 2 - 35, h / 2, grid);
            return;
        }
        double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY, maxVol = 0;
        for (Candle c : candles) {
            min = Math.min(min, c.low);
            max = Math.max(max, c.high);
            maxVol = Math.max(maxVol, c.volume);
        }
        if (!Double.isFinite(min) || !Double.isFinite(max)) return;
        if (max == min) {
            max += 1;
            min -= 1;
        }
        if (maxVol <= 0) maxVol = 1;
        float priceH = h * .82f, volTop = priceH + 4, volH = h - volTop, slot = w / candles.size(), half = Math.max(1, slot * .32f);
        for (int i = 0; i <= 3; i++) canvas.drawLine(0, priceH * i / 3f, w, priceH * i / 3f, grid);
        for (int i = 0; i < candles.size(); i++) {
            Candle c = candles.get(i);
            Paint p = c.close >= c.open ? up : down;
            float x = slot * i + slot / 2, yH = priceH * (1 - (float) ((c.high - min) / (max - min))), yL = priceH * (1 - (float) ((c.low - min) / (max - min))), yO = priceH * (1 - (float) ((c.open - min) / (max - min))), yC = priceH * (1 - (float) ((c.close - min) / (max - min)));
            canvas.drawLine(x, yH, x, yL, p);
            canvas.drawRect(x - half, Math.min(yO, yC), x + half, Math.max(yO, yC) + 1, p);
            float vh = (float) (c.volume / maxVol) * volH;
            canvas.drawRect(x - half, volTop + volH - vh, x + half, volTop + volH, p);
        }
        if (selected >= 0) {
            float x = slot * selected + slot / 2;
            canvas.drawLine(x, 0, x, h, cross);
        }
    }
}
