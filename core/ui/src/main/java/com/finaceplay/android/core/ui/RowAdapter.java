package com.finaceplay.android.core.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

/** 通用两栏列表适配器（对应 Web 的行列表）：左标题/副标题/脚注，右数值按涨跌着色。 */
public final class RowAdapter extends RecyclerView.Adapter<RowAdapter.Holder> {

    public interface OnRowClick {
        void onRowClick(DisplayRow row, int position);
    }

    public interface OnRowLongClick {
        boolean onRowLongClick(DisplayRow row, int position);
    }

    private final List<DisplayRow> rows = new ArrayList<>();
    private OnRowClick listener;
    private OnRowLongClick longListener;

    public RowAdapter() {
    }

    public RowAdapter(OnRowClick listener) {
        this.listener = listener;
    }

    public void setOnRowClick(OnRowClick listener) {
        this.listener = listener;
    }

    public void setOnRowLongClick(OnRowLongClick listener) {
        this.longListener = listener;
    }

    public void setRows(List<DisplayRow> newRows) {
        rows.clear();
        if (newRows != null) rows.addAll(newRows);
        notifyDataSetChanged();
    }

    public void addRows(List<DisplayRow> more) {
        if (more == null || more.isEmpty()) return;
        int start = rows.size();
        rows.addAll(more);
        notifyItemRangeInserted(start, more.size());
    }

    public List<DisplayRow> rows() {
        return rows;
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
            .inflate(com.finaceplay.android.core.ui.R.layout.item_display_row, parent, false);
        return new Holder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        DisplayRow row = rows.get(position);
        holder.title.setText(row.title.isEmpty() ? "--" : row.title);
        holder.subtitle.setText(row.subtitle);
        holder.subtitle.setVisibility(row.subtitle.isEmpty() ? View.GONE : View.VISIBLE);
        holder.footer.setText(row.footer);
        holder.footer.setVisibility(row.footer.isEmpty() ? View.GONE : View.VISIBLE);
        holder.right.setText(row.right.isEmpty() ? "--" : row.right);
        int colorRes;
        switch (row.tone) {
            case UP: colorRes = com.finaceplay.android.core.designsystem.R.color.fp_up; break;
            case DOWN: colorRes = com.finaceplay.android.core.designsystem.R.color.fp_down; break;
            case GOLD: colorRes = com.finaceplay.android.core.designsystem.R.color.fp_gold; break;
            case ACCENT: colorRes = com.finaceplay.android.core.designsystem.R.color.fp_accent; break;
            case FLAT: colorRes = com.finaceplay.android.core.designsystem.R.color.fp_text_tertiary; break;
            default: colorRes = com.finaceplay.android.core.designsystem.R.color.fp_text_secondary; break;
        }
        holder.right.setTextColor(ContextCompat.getColor(holder.itemView.getContext(), colorRes));
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onRowClick(row, holder.getBindingAdapterPosition());
        });
        holder.itemView.setOnLongClickListener(v -> longListener != null
            && longListener.onRowLongClick(row, holder.getBindingAdapterPosition()));
    }

    @Override
    public int getItemCount() {
        return rows.size();
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final TextView title;
        final TextView subtitle;
        final TextView right;
        final TextView footer;

        Holder(View itemView) {
            super(itemView);
            // item_display_row 位于 core:ui，其 R 与 designsystem R 同名冲突时以本模块 R 为准；
            // 此处使用全限定查找避免编译期歧义（id 来自 ui 的合并资源）。
            title = itemView.findViewById(com.finaceplay.android.core.ui.R.id.row_title);
            subtitle = itemView.findViewById(com.finaceplay.android.core.ui.R.id.row_subtitle);
            right = itemView.findViewById(com.finaceplay.android.core.ui.R.id.row_right);
            footer = itemView.findViewById(com.finaceplay.android.core.ui.R.id.row_footer);
        }
    }
}
