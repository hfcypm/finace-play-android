package com.finaceplay.android.core.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;

import com.finaceplay.android.core.common.Format;
import com.finaceplay.android.core.common.LiveState;
import com.finaceplay.android.core.model.MarketModels;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** 通用 UI 绑定工具：LiveGate/SourceBadge 语义、数值着色（红涨绿跌）、复制与外链。 
 *
 * Finance 产品 UI 与导航层：该类型属于当前 Finance 应用的页面承载、参数传递、导航适配或兼容展示组件。Activity/导航与生命周期由宿主集成，页面参数对象应保持轻量且只表达页面输入；通用可复用图表/列表能力优先沉淀在 core:uikit。该模块依赖 Finance 产品 UI 语义，不等同于宿主无关的基础 UI Framework。
 */
public final class Ui {
    private Ui() {
    }

    public static int color(Context context, int dsColorRes) {
        return ContextCompat.getColor(context, dsColorRes);
    }

    public static int upColor(Context c) { return color(c, com.finaceplay.android.core.designsystem.R.color.fp_up); }
    public static int downColor(Context c) { return color(c, com.finaceplay.android.core.designsystem.R.color.fp_down); }
    public static int accentColor(Context c) { return color(c, com.finaceplay.android.core.designsystem.R.color.fp_accent); }
    public static int accent2Color(Context c) { return color(c, com.finaceplay.android.core.designsystem.R.color.fp_accent_2); }
    public static int goldColor(Context c) { return color(c, com.finaceplay.android.core.designsystem.R.color.fp_gold); }
    public static int textPrimary(Context c) { return color(c, com.finaceplay.android.core.designsystem.R.color.fp_text_primary); }
    public static int textSecondary(Context c) { return color(c, com.finaceplay.android.core.designsystem.R.color.fp_text_secondary); }
    public static int textTertiary(Context c) { return color(c, com.finaceplay.android.core.designsystem.R.color.fp_text_tertiary); }
    public static int errorColor(Context c) { return color(c, com.finaceplay.android.core.designsystem.R.color.fp_error); }

    public static String timeHms(Long ms) {
        if (ms == null) return "";
        SimpleDateFormat f = new SimpleDateFormat("HH:mm:ss", Locale.CHINA);
        f.setTimeZone(TimeZone.getTimeZone("GMT+8"));
        return f.format(new Date(ms));
    }

    public static String timeHm(Long ms) {
        if (ms == null) return "";
        SimpleDateFormat f = new SimpleDateFormat("HH:mm", Locale.CHINA);
        f.setTimeZone(TimeZone.getTimeZone("GMT+8"));
        return f.format(new Date(ms));
    }

    /** SourceBadge：live 绿色脉冲点 + 时间；stale/restricted 金色；error 红色。 */
    public static void setBadge(TextView badge, LiveState<?> state) {
        if (badge == null || state == null) return;
        Context c = badge.getContext();
        switch (state.status) {
            case LIVE:
                badge.setText("● 已获取 · " + timeHms(state.updatedAt));
                badge.setTextColor(downColor(c));
                badge.setBackgroundResource(com.finaceplay.android.core.designsystem.R.drawable.fp_bg_badge_live);
                break;
            case LOADING:
                badge.setText("努力加载中....");
                badge.setTextColor(textTertiary(c));
                badge.setBackgroundResource(com.finaceplay.android.core.designsystem.R.drawable.fp_bg_badge);
                break;
            case STALE:
                badge.setText("刷新失败 · 上次成功 " + timeHm(state.updatedAt));
                badge.setTextColor(goldColor(c));
                badge.setBackgroundResource(com.finaceplay.android.core.designsystem.R.drawable.fp_bg_badge_gold);
                break;
            case RESTRICTED:
                badge.setText("权限受限");
                badge.setTextColor(goldColor(c));
                badge.setBackgroundResource(com.finaceplay.android.core.designsystem.R.drawable.fp_bg_badge_gold);
                break;
            case ERROR:
                badge.setText("接口不可用");
                badge.setTextColor(goldColor(c));
                badge.setBackgroundResource(com.finaceplay.android.core.designsystem.R.drawable.fp_bg_badge_gold);
                break;
            case IDLE:
            default:
                badge.setText("未查询");
                badge.setTextColor(textTertiary(c));
                badge.setBackgroundResource(com.finaceplay.android.core.designsystem.R.drawable.fp_bg_badge);
                break;
        }
    }

    /**
     * LiveGate 绑定：无数据时 loading/error/restricted/empty 互斥展示，绝不用演示数据冒充；
     * 有数据时内容常驻，刷新失败仅追加横幅（stale 说明上次数据时间，restricted 明确权限受限）。
     */
    public static void applyLive(View progress, TextView errorView, View content, TextView badge,
                                 LiveState<?> state, boolean hasData) {
        if (state == null) return;
        if (badge != null) setBadge(badge, state);
        boolean loading = state.status == LiveState.Status.LOADING;
        if (progress != null) {
            progress.setVisibility(loading && !hasData ? View.VISIBLE : View.GONE);
        }
        if (content != null) {
            content.setVisibility(hasData ? View.VISIBLE : View.GONE);
        }
        if (errorView != null) {
            String err = state.error;
            boolean showError = err != null && !err.isEmpty()
                && (state.status == LiveState.Status.ERROR
                    || state.status == LiveState.Status.RESTRICTED
                    || state.status == LiveState.Status.STALE);
            if (!hasData && loading) showError = false;
            if (!hasData && state.status == LiveState.Status.ERROR) {
                errorView.setText(err);
            } else if (state.status == LiveState.Status.RESTRICTED) {
                errorView.setText(hasData
                    ? "当前 API Key 未开通该接口权限，以下为上次成功数据"
                    : (err == null || err.isEmpty() ? "当前 API Key 未开通该接口权限" : err));
            } else if (state.status == LiveState.Status.STALE) {
                errorView.setText((err == null ? "刷新失败" : err)
                    + " · 已显示上次数据（" + timeHms(state.updatedAt) + "）");
            } else if (showError) {
                errorView.setText(err);
            }
            errorView.setVisibility(showError ? View.VISIBLE : View.GONE);
            if (showError) {
                if (hasData) {
                    // 已有数据时仅顶部金色横幅提示（对应 Web stale 横幅）
                    errorView.setBackgroundResource(com.finaceplay.android.core.designsystem.R.drawable.fp_bg_banner_gold);
                    errorView.setTextColor(goldColor(errorView.getContext()));
                } else {
                    // 无数据时为虚线框空状态（对应 Web LiveGate 空状态盒）
                    errorView.setBackgroundResource(com.finaceplay.android.core.designsystem.R.drawable.fp_bg_error_box);
                    errorView.setTextColor(state.status == LiveState.Status.RESTRICTED
                        ? goldColor(errorView.getContext()) : textSecondary(errorView.getContext()));
                }
            }
        }
    }

    public static void setChange(TextView view, Double pct) {
        if (view == null) return;
        view.setText(pct == null ? Format.Dash : Format.fmtPct(pct));
        Context c = view.getContext();
        if (pct == null || pct == 0) view.setTextColor(textTertiary(c));
        else view.setTextColor(pct > 0 ? upColor(c) : downColor(c));
    }

    public static void setPrice(TextView view, Double price) {
        if (view != null) view.setText(Format.fmtPrice(price));
    }

    public static String price(Double v) { return Format.fmtPrice(v); }
    public static String pct(Double v) { return v == null ? Format.Dash : Format.fmtPct(v); }
    public static String num(Double v) { return v == null ? Format.Dash : Format.fmtNum(v); }
    public static String money(Double v) { return v == null ? Format.Dash : Format.fmtMoney(v); }
    public static String volume(Double v) { return v == null ? Format.Dash : Format.fmtVolume(v); }
    public static String dashIfEmpty(String s) { return s == null || s.isEmpty() ? Format.Dash : s; }

    public static void toast(Context context, String msg) {
        if (context != null && msg != null && !msg.isEmpty()) {
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show();
        }
    }

    public static void copy(Context context, String text, String label) {
        if (context == null || text == null || text.isEmpty()) return;
        ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText(label == null ? "text" : label, text));
            toast(context, "已复制");
        }
    }

    public static void openUrl(Context context, String url) {
        if (context == null || url == null || url.isEmpty() || "#".equals(url)) {
            toast(context, "链接不可用");
            return;
        }
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            context.startActivity(i);
        } catch (Exception e) {
            toast(context, "无法打开链接");
        }
    }

    public static String candleInfo(MarketModels.Candle c) {
        return Format.fmtDate(c.time) + " 开" + Format.fmtPrice(c.open) + " 高" + Format.fmtPrice(c.high)
            + " 低" + Format.fmtPrice(c.low) + " 收" + Format.fmtPrice(c.close)
            + " 量" + Format.fmtVolume(c.volume);
    }

    public static float dp(Context context, float value) {
        return value * context.getResources().getDisplayMetrics().density;
    }
}
