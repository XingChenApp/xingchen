package com.fongmi.android.tv.ui.adapter;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.bean.Epg;
import com.fongmi.android.tv.databinding.AdapterLiveProgramDateBinding;
import com.fongmi.android.tv.utils.Formatters;
import com.xingchen.tv.theme.SkinSwap;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class LiveProgramDateAdapter extends RecyclerView.Adapter<LiveProgramDateAdapter.ViewHolder> {

    private final OnClickListener listener;
    private final List<Epg> items;
    private int selected;

    public LiveProgramDateAdapter(OnClickListener listener) {
        this.listener = listener;
        this.items = new ArrayList<>();
    }

    public void setItems(List<Epg> items, String date) {
        this.items.clear();
        this.items.addAll(items);
        this.selected = Math.max(0, find(date));
        notifyDataSetChanged();
    }

    public Epg getSelected() {
        return items.isEmpty() ? new Epg() : items.get(selected);
    }

    private int find(String date) {
        for (int i = 0; i < items.size(); i++) if (items.get(i).getDate().equals(date)) return i;
        return -1;
    }

    public interface OnClickListener {

        void onDateClick(Epg epg);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        // 两套主题分离（W4b）：素白＝现行布局；磨砂＝b2fbac5e5 老布局 adapter_live_program_date_old（id／类型全等，W4 已核）。
        if (SkinSwap.isSubai()) return new ViewHolder(AdapterLiveProgramDateBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
        return new ViewHolder(AdapterLiveProgramDateBinding.bind(LayoutInflater.from(parent.getContext()).inflate(R.layout.adapter_live_program_date_old, parent, false)));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Epg item = items.get(position);
        holder.binding.text.setText(label(item.getDate()));
        holder.binding.text.setSelected(position == selected);
        holder.binding.text.setTypeface(com.xingchen.tv.theme.SkinSwap.isSubai() && position == selected ? android.graphics.Typeface.DEFAULT_BOLD : android.graphics.Typeface.DEFAULT);
        holder.binding.text.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos == RecyclerView.NO_POSITION || pos >= items.size()) return;
            int old = selected;
            selected = pos;
            notifyItemChanged(old);
            notifyItemChanged(selected);
            listener.onDateClick(items.get(pos));
        });
    }

    private String label(String date) {
        try {
            LocalDate target = LocalDate.parse(date, Formatters.DATE);
            LocalDate today = LocalDate.now();
            if (target.equals(today.minusDays(1))) return "昨天";
            if (target.equals(today)) return "今天";
            if (target.equals(today.plusDays(1))) return "明天";
            return target.getMonthValue() + "/" + target.getDayOfMonth();
        } catch (Exception e) {
            // 静默可忽略：数值/日期解析失败按既定默认值回退，调用方以默认值继续、无数据丢失（批G处置）

            return date;
        }
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {

        private final AdapterLiveProgramDateBinding binding;

        ViewHolder(@NonNull AdapterLiveProgramDateBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
