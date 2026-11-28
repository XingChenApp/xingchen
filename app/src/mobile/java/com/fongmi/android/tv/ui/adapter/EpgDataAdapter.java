package com.fongmi.android.tv.ui.adapter;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.bean.EpgData;
import com.fongmi.android.tv.databinding.AdapterEpgDataBinding;
import com.fongmi.android.tv.setting.LiveSetting;
import com.xingchen.tv.theme.SkinSwap;

import java.util.ArrayList;
import java.util.List;

public class EpgDataAdapter extends RecyclerView.Adapter<EpgDataAdapter.ViewHolder> {

    private final OnClickListener listener;
    private final List<EpgData> mItems;

    public EpgDataAdapter(OnClickListener listener) {
        this.listener = listener;
        this.mItems = new ArrayList<>();
    }

    public interface OnClickListener {

        void onItemClick(EpgData item);
    }

    public void clear() {
        mItems.clear();
        notifyDataSetChanged();
    }

    public void addAll(List<EpgData> items) {
        mItems.clear();
        mItems.addAll(items);
        notifyDataSetChanged();
    }

    public void setSelected(EpgData item) {
        setSelected(mItems.indexOf(item));
    }

    public void setSelected(int position) {
        for (int i = 0; i < mItems.size(); i++) mItems.get(i).setSelected(i == position);
        notifyItemRangeChanged(0, getItemCount());
    }

    @Override
    public int getItemCount() {
        return mItems.size();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        // 两套主题分离（W4）：素白＝现行布局（横排 time→title）；磨砂＝b2fbac5e5 老布局 adapter_epg_data_old（竖排 title→time，结构差走双布局；id／类型全等核过）。
        if (SkinSwap.isSubai()) return new ViewHolder(AdapterEpgDataBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
        return new ViewHolder(AdapterEpgDataBinding.bind(LayoutInflater.from(parent.getContext()).inflate(R.layout.adapter_epg_data_old, parent, false)));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        EpgData item = mItems.get(position);
        holder.binding.time.setText(item.getTime());
        holder.binding.title.setText(item.getTitle());
        setListStyle(holder);
        holder.binding.getRoot().setSelected(item.isSelected());
        holder.binding.title.setTypeface(item.isSelected() ? android.graphics.Typeface.DEFAULT_BOLD : android.graphics.Typeface.DEFAULT);
        holder.binding.getRoot().setOnClickListener(view -> {
            if (!item.isFuture()) listener.onItemClick(item);
        });
    }

    private void setListStyle(ViewHolder holder) {
        if (!SkinSwap.isSubai()) {
            // 磨砂（C-01 恢复）：照 b2fbac5e5 基线——列表样式两档真实生效。
            boolean classic = LiveSetting.isListStyleClassic();
            holder.binding.getRoot().setBackgroundResource(classic ? R.drawable.shape_live_classic : R.drawable.shape_live);
            holder.binding.title.setTextColor(ContextCompat.getColorStateList(holder.binding.title.getContext(), classic ? R.color.selector_live_text_classic : R.color.selector_live_text));
            holder.binding.time.setTextColor(ContextCompat.getColorStateList(holder.binding.time.getContext(), classic ? R.color.selector_live_text_classic : R.color.selector_live_text));
            return;
        }
        // 新样子口径（统一落码）：classic/glass 两档合一，根背景清为透明（EPG 列底由 LiveActivity.applySkin 随皮给）；title/time 字色改由布局新 selector（xc_live_epg_title_text / xc_live_epg_time_text）接管，此处不再覆盖。当前行标记仍走根 setSelected（onBindViewHolder），与新 selector 的 state_selected 对齐。
        holder.binding.getRoot().setBackgroundResource(0);
    }

    public class ViewHolder extends RecyclerView.ViewHolder {

        private final AdapterEpgDataBinding binding;

        ViewHolder(@NonNull AdapterEpgDataBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
