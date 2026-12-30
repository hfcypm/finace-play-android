package com.finaceplay.android.core.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.finaceplay.android.core.common.Format;
import com.finaceplay.android.core.model.MarketModels;

import java.util.ArrayList;
import java.util.List;

/** K 线图（对应 Web CandleChart）：价格区 82% + 成交量区 18%，触摸十字光标显示 OHLC。 
 *
 * Finance 产品 UI 与导航层：该类型属于当前 Finance 应用的页面承载、参数传递、导航适配或兼容展示组件。Activity/导航与生命周期由宿主集成，页面参数对象应保持轻量且只表达页面输入；通用可复用图表/列表能力优先沉淀在 core:uikit。该模块依赖 Finance 产品 UI 语义，不等同于宿主无关的基础 UI Framework。
 */
public final class CandleChartView extends View {

    public interface OnCandleSelected {
        void onCandleSelected(MarketModels.Candle candle, int index);
    }

    private final List<MarketModels.Candle> candles = new ArrayList<>();
    private final Paint upPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint downPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint crossPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Double prevClose;
    private int selectedIndex = -1;
    private OnCandleSelected listener;

    public CandleChartView(Context context) {
        super(context);
        init();
    }

    public CandleChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public CandleChartView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        upPaint.setStyle(Paint.Style.FILL);
        upPaint.setColor(ContextCompat.getColor(getContext(),
            com.finaceplay.android.core.designsystem.R.color.fp_up));
        downPaint.setStyle(Paint.Style.FILL);
        downPaint.setColor(ContextCompat.getColor(getContext(),
            com.finaceplay.android.core.designsystem.R.color.fp_down));
        gridPaint.setColor(ContextCompat.getColor(getContext(),
            com.finaceplay.android.core.designsystem.R.color.fp_line));
        gridPaint.setStrokeWidth(1f);
        textPaint.setColor(ContextCompat.getColor(getContext(),
            com.finaceplay.android.core.designsystem.R.color.fp_text_secondary));
        textPaint.setTextSize(11f * getResources().getDisplayMetrics().density);
        crossPaint.setColor(ContextCompat.getColor(getContext(),
            com.finaceplay.android.core.designsystem.R.color.fp_text_tertiary));
        crossPaint.setStrokeWidth(1f);
    }

    public void setOnCandleSelected(OnCandleSelected listener) {
        this.listener = listener;
    }

    public void setPrevClose(Double prevClose) {
        this.prevClose = prevClose;
        invalidate();
    }

    public void setCandles(List<MarketModels.Candle> newCandles) {
        candles.clear();
        if (newCandles != null) candles.addAll(newCandles);
        selectedIndex = candles.isEmpty() ? -1 : candles.size() - 1;
        if (candles.isEmpty()) {
            setContentDescription("K线图，暂无数据");
        } else {
            double hi = Double.NEGATIVE_INFINITY;
            double lo = Double.POSITIVE_INFINITY;
            for (MarketModels.Candle c : candles) {
                hi = Math.max(hi, c.high);
                lo = Math.min(lo, c.low);
            }
            MarketModels.Candle last = candles.get(candles.size() - 1);
            setContentDescription("K线图，共" + candles.size() + "条，最新收盘" + Format.fmtPrice(last.close)
                + "，区间高" + Format.fmtPrice(hi) + "低" + Format.fmtPrice(lo));
        }
        invalidate();
    }

    public List<MarketModels.Candle> candles() {
        return candles;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (candles.isEmpty() || getWidth() <= 0) return super.onTouchEvent(event);
        if (event.getAction() == MotionEvent.ACTION_DOWN || event.getAction() == MotionEvent.ACTION_MOVE) {
            float slot = (float) getWidth() / candles.size();
            int idx = (int) (event.getX() / slot);
            idx = Math.max(0, Math.min(candles.size() - 1, idx));
            if (idx != selectedIndex) {
                selectedIndex = idx;
                invalidate();
                if (listener != null) listener.onCandleSelected(candles.get(idx), idx);
            }
            return true;
        }
        return super.onTouchEvent(event);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;
        if (candles.isEmpty()) {
            canvas.drawText("暂无 K 线数据", w / 2 - 50, h / 2, textPaint);
            return;
        }
        double min = Double.POSITIVE_INFINITY;
        double max = Double.NEGATIVE_INFINITY;
        double maxVol = 0;
        for (MarketModels.Candle c : candles) {
            min = Math.min(min, c.low);
            max = Math.max(max, c.high);
            maxVol = Math.max(maxVol, c.volume);
        }
        if (prevClose != null && Double.isFinite(prevClose)) {
            min = Math.min(min, prevClose);
            max = Math.max(max, prevClose);
        }
        if (!Double.isFinite(min) || !Double.isFinite(max)) return;
        if (max == min) { max = min + 1; min = min - 1; }
        if (maxVol <= 0) maxVol = 1;
        float priceH = h * 0.82f;
        float volTop = priceH + 4;
        float volH = h - volTop;
        for (int i = 0; i <= 3; i++) {
            float y = priceH * i / 3f;
            canvas.drawLine(0, y, w, y, gridPaint);
        }
        float slot = w / candles.size();
        float bodyHalf = Math.max(1f, slot * 0.32f);
        for (int i = 0; i < candles.size(); i++) {
            MarketModels.Candle c = candles.get(i);
            float cx = slot * i + slot / 2f;
            Paint paint = c.close >= c.open ? upPaint : downPaint;
            float yHigh = priceH * (1f - (float) ((c.high - min) / (max - min)));
            float yLow = priceH * (1f - (float) ((c.low - min) / (max - min)));
            float yOpen = priceH * (1f - (float) ((c.open - min) / (max - min)));
            float yClose = priceH * (1f - (float) ((c.close - min) / (max - min)));
            canvas.drawLine(cx, yHigh, cx, yLow, paint);
            float top = Math.min(yOpen, yClose);
            float bottom = Math.max(yOpen, yClose);
            if (bottom - top < 1f) bottom = top + 1f;
            canvas.drawRect(cx - bodyHalf, top, cx + bodyHalf, bottom, paint);
            float vh = (float) (c.volume / maxVol) * volH;
            canvas.drawRect(cx - bodyHalf, volTop + volH - vh, cx + bodyHalf, volTop + volH, paint);
        }
        if (selectedIndex >= 0 && selectedIndex < candles.size()) {
            MarketModels.Candle c = candles.get(selectedIndex);
            float cx = slot * selectedIndex + slot / 2f;
            canvas.drawLine(cx, 0, cx, h, crossPaint);
            double ref = prevClose != null && prevClose != 0 ? prevClose
                : (selectedIndex > 0 ? candles.get(selectedIndex - 1).close : c.open);
            double pct = ref != 0 ? (c.close - ref) / ref * 100 : 0;
            String info = Format.fmtDate(c.time) + " 开" + Format.fmtPrice(c.open)
                + " 高" + Format.fmtPrice(c.high) + " 低" + Format.fmtPrice(c.low)
                + " 收" + Format.fmtPrice(c.close) + " 涨跌 " + Format.fmtPct(pct);
            canvas.drawText(info, 8, 14 * getResources().getDisplayMetrics().density, textPaint);
        }
    }
}
