package com.finaceplay.android.core.uikit;

import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import org.jspecify.annotations.Nullable;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 用于渲染通用 {@link UiRow} 展示模型列表的 RecyclerView 适配器。
 *
 * <p>宿主提供已格式化的行内容，并负责将领域数据、样式和导航操作映射到这些展示行。
 * 颜色和点击行为也由宿主负责。
 */
public final class UiRowAdapter extends ListAdapter<UiRow, UiRowAdapter.Holder> {
    public interface OnRowClick {
        void onClick(UiRow row, int position);
    }

    private @Nullable OnRowClick listener;
    private int positiveColor = Color.rgb(30, 150, 90);
    private int negativeColor = Color.rgb(210, 65, 65);
    private int neutralColor = Color.DKGRAY;
    private int accentColor = Color.BLUE;

    public UiRowAdapter() {
        super(new DiffUtil.ItemCallback<UiRow>() {
            @Override
            public boolean areItemsTheSame(@NonNull UiRow a, @NonNull UiRow b) {
                if (!a.id.isEmpty() || !b.id.isEmpty()) {
                    return !a.id.isEmpty() && a.id.equals(b.id);
                }
                return a.title.equals(b.title) && a.subtitle.equals(b.subtitle);
            }

            @Override
            public boolean areContentsTheSame(@NonNull UiRow a, @NonNull UiRow b) {
                return Objects.equals(a.tone, b.tone) && a.title.equals(b.title) && a.subtitle.equals(b.subtitle)
                        && a.value.equals(b.value) && a.description.equals(b.description);
            }
        });
    }

    public void setOnRowClickListener(@Nullable OnRowClick listener) {
        this.listener = listener;
    }

    public void setToneColors(int positive, int negative, int neutral, int accent) {
        positiveColor = positive;
        negativeColor = negative;
        neutralColor = neutral;
        accentColor = accent;
        if (getItemCount() > 0) notifyItemRangeChanged(0, getItemCount());
    }

    public void submitRows(@Nullable List<UiRow> rows) {
        submitList(rows == null ? List.of() : new ArrayList<>(rows));
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
        LinearLayout root = new LinearLayout(parent.getContext());
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setGravity(Gravity.CENTER_VERTICAL);
        int pad = (int) (12 * parent.getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);
        LinearLayout left = new LinearLayout(parent.getContext());
        left.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(parent.getContext());
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        TextView subtitle = new TextView(parent.getContext());
        TextView description = new TextView(parent.getContext());
        left.addView(title);
        left.addView(subtitle);
        left.addView(description);
        TextView value = new TextView(parent.getContext());
        value.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        root.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(value, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return new Holder(root, title, subtitle, description, value);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        UiRow row = getItem(position);
        holder.title.setText(row.title);
        holder.subtitle.setText(row.subtitle);
        holder.subtitle.setVisibility(row.subtitle.isEmpty() ? View.GONE : View.VISIBLE);
        holder.description.setText(row.description);
        holder.description.setVisibility(row.description.isEmpty() ? View.GONE : View.VISIBLE);
        holder.value.setText(row.value);
        int color = row.tone == UiRow.Tone.POSITIVE ? positiveColor
                : row.tone == UiRow.Tone.NEGATIVE ? negativeColor
                : row.tone == UiRow.Tone.ACCENT ? accentColor : neutralColor;
        holder.value.setTextColor(color);
        holder.itemView.setContentDescription(row.title + " " + row.subtitle + " " + row.value + " " + row.description);
        holder.itemView.setOnClickListener(v -> {
            int current = holder.getBindingAdapterPosition();
            if (listener != null && current != RecyclerView.NO_POSITION) {
                listener.onClick(getItem(current), current);
            }
        });
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final TextView title, subtitle, description, value;

        Holder(View root, TextView title, TextView subtitle, TextView description, TextView value) {
            super(root);
            this.title = title;
            this.subtitle = subtitle;
            this.description = description;
            this.value = value;
        }
    }
}
