package com.fongmi.android.tv.ui.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.bean.Filter;
import com.fongmi.android.tv.databinding.AdapterFilterOldBinding;
import com.fongmi.android.tv.impl.FilterListener;

import java.util.List;

// 磨砂筛选行适配器（与素白同排版，他点名 2026-11-25）：一组一行——组名固定左列、值签右侧
// 单行横滑、组间发丝线，结构与素白 FilterRowAdapter 逐项同；样式全用磨砂自己的（adapter_filter_old
// 的组名色与分隔线色、值签走 ValueAdapter 的磨砂支 adapter_value_old 老玻璃签），不沾素白金框。
// FilterDialog 按 SkinSwap.isSubai() 分流两路，点选与 setFilter 回调口径完全一致，只换承载布局。
public class FilterRowAdapterOld extends RecyclerView.Adapter<FilterRowAdapterOld.ViewHolder> {

    private final FilterListener listener;
    private final List<Filter> mItems;

    public FilterRowAdapterOld(FilterListener listener, List<Filter> items) {
        this.listener = listener;
        this.mItems = items;
    }

    @Override
    public int getItemCount() {
        return mItems.size();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(AdapterFilterOldBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Filter item = mItems.get(position);
        holder.binding.name.setText(item.getName());
        holder.binding.recycler.setHasFixedSize(true);
        holder.binding.recycler.setItemAnimator(null);
        holder.binding.recycler.setAdapter(new ValueAdapter(listener, item));
        holder.binding.divider.setVisibility(position == mItems.size() - 1 ? View.GONE : View.VISIBLE);
    }

    public class ViewHolder extends RecyclerView.ViewHolder {

        private final AdapterFilterOldBinding binding;

        ViewHolder(@NonNull AdapterFilterOldBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
