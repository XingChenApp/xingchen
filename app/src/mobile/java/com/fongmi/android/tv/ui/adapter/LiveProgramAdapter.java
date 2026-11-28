package com.fongmi.android.tv.ui.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.bean.Epg;
import com.fongmi.android.tv.bean.EpgData;
import com.fongmi.android.tv.databinding.AdapterLiveProgramItemBinding;
import com.xingchen.tv.theme.SkinSwap;

import java.util.ArrayList;
import java.util.List;

public class LiveProgramAdapter extends RecyclerView.Adapter<LiveProgramAdapter.ViewHolder> {

    private final OnClickListener listener;
    private final List<EpgData> items;

    public LiveProgramAdapter(OnClickListener listener) {
        this.listener = listener;
        this.items = new ArrayList<>();
    }

    public interface OnClickListener {

        void onProgramClick(EpgData item);
    }

    public void setEpg(Epg epg) {
        items.clear();
        items.addAll(epg.getList());
        notifyDataSetChanged();
    }

    public int getSelected() {
        for (int i = 0; i < items.size(); i++) if (items.get(i).isSelected()) return i;
        return -1;
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        // 两套主题分离（W4b）：素白＝现行布局（保留工作区小修）；磨砂＝b2fbac5e5 老布局 adapter_live_program_item_old（id／类型全等，W4 已核）。
        if (SkinSwap.isSubai()) return new ViewHolder(AdapterLiveProgramItemBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
        return new ViewHolder(AdapterLiveProgramItemBinding.bind(LayoutInflater.from(parent.getContext()).inflate(R.layout.adapter_live_program_item_old, parent, false)));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        EpgData item = items.get(position);
        holder.binding.time.setText(item.getTime());
        holder.binding.title.setText(item.getTitle());
        holder.binding.status.setVisibility(item.isSelected() ? View.VISIBLE : View.GONE);
        holder.binding.status.setText(holder.itemView.getContext().getString(R.string.live_program_current));
        holder.binding.getRoot().setSelected(item.isSelected());
        holder.binding.getRoot().setOnClickListener(view -> {
            if (!item.isFuture()) listener.onProgramClick(item);
        });
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {

        private final AdapterLiveProgramItemBinding binding;

        ViewHolder(@NonNull AdapterLiveProgramItemBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
