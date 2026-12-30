package com.finaceplay.android.core.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 通用两栏列表适配器（对应 Web 的行列表）：左标题/副标题/脚注，右数值按涨跌着色。
 * P2：改用 ListAdapter + DiffUtil 增量刷新（此前 setRows 全量 notifyDataSetChanged，
 * 15 秒轮询时整表重绑闪烁）。同一标的以 code+title 认定同一行，展示字段全等才算内容未变；
 * tag 不参与内容比较（点击载荷由绑定时捕获的最新行提供）。
 
 *
 * Finance 产品 UI 与导航层：该类型属于当前 Finance 应用的页面承载、参数传递、导航适配或兼容展示组件。Activity/导航与生命周期由宿主集成，页面参数对象应保持轻量且只表达页面输入；通用可复用图表/列表能力优先沉淀在 core:uikit。该模块依赖 Finance 产品 UI 语义，不等同于宿主无关的基础 UI Framework。
 */
public final class RowAdapter extends ListAdapter<DisplayRow, RowAdapter.Holder> {

    public interface OnRowClick {
        void onRowClick(DisplayRow row, int position);
    }

    public interface OnRowLongClick {
        boolean onRowLongClick(DisplayRow row, int position);
    }

    private static final DiffUtil.ItemCallback<DisplayRow> DIFF_CALLBACK =
        new DiffUtil.ItemCallback<DisplayRow>() {
            @Override
            public boolean areItemsTheSame(@NonNull DisplayRow oldItem, @NonNull DisplayRow newItem) {
                if (!oldItem.code.isEmpty() && !newItem.code.isEmpty()) {
                    return oldItem.code.equals(newItem.code) && oldItem.title.equals(newItem.title);
                }
                return oldItem.title.equals(newItem.title)
                    && oldItem.subtitle.equals(newItem.subtitle);
            }

            @Override
            public boolean areContentsTheSame(@NonNull DisplayRow oldItem, @NonNull DisplayRow newItem) {
                return oldItem.tone == newItem.tone
                    && Objects.equals(oldItem.title, newItem.title)
                    && Objects.equals(oldItem.subtitle, newItem.subtitle)
                    && Objects.equals(oldItem.right, newItem.right)
                    && Objects.equals(oldItem.footer, newItem.footer)
                    && Objects.equals(oldItem.code, newItem.code)
                    && Objects.equals(oldItem.assetType, newItem.assetType)
                    && tagTypeEquals(oldItem.tag, newItem.tag);
            }

            private boolean tagTypeEquals(Object a, Object b) {
                if (a == null || b == null) return a == b;
                return a.getClass() == b.getClass();
            }
        };

    private OnRowClick listener;
    private OnRowLongClick longListener;

    public RowAdapter() {
        super(DIFF_CALLBACK);
    }

    public RowAdapter(OnRowClick listener) {
        super(DIFF_CALLBACK);
        this.listener = listener;
    }

    public void setOnRowClick(OnRowClick listener) {
        this.listener = listener;
    }

    public void setOnRowLongClick(OnRowLongClick longListener) {
        this.longListener = longListener;
    }

    /** 增量提交新行表（拷贝后提交，调用方后续修改原列表不影响适配器）。 */
    public void setRows(List<DisplayRow> newRows) {
        submitList(newRows == null ? List.of() : new ArrayList<>(newRows));
    }

    public void addRows(List<DisplayRow> more) {
        if (more == null || more.isEmpty()) return;
        List<DisplayRow> merged = new ArrayList<>(getCurrentList());
        merged.addAll(more);
        submitList(merged);
    }

    /** 当前行表（只读视图，与原 rows() 语义一致）。 */
    public List<DisplayRow> rows() {
        return getCurrentList();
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
        DisplayRow row = getItem(position);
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
        // TalkBack：一行读完整（颜色之外还有数值文本，色弱用户不依赖红绿也能读懂涨跌）。
        StringBuilder desc = new StringBuilder();
        appendDesc(desc, row.title);
        appendDesc(desc, row.subtitle);
        appendDesc(desc, row.right);
        appendDesc(desc, row.footer);
        holder.itemView.setContentDescription(desc.length() == 0 ? null : desc.toString());
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onRowClick(row, holder.getBindingAdapterPosition());
        });
        holder.itemView.setOnLongClickListener(v -> longListener != null
            && longListener.onRowLongClick(row, holder.getBindingAdapterPosition()));
    }

    private static void appendDesc(StringBuilder sb, String text) {
        if (text == null || text.isEmpty()) return;
        if (sb.length() > 0) sb.append("，");
        sb.append(text);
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
