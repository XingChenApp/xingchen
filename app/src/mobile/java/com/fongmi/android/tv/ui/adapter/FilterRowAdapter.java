package com.fongmi.android.tv.ui.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.bean.Filter;
import com.fongmi.android.tv.databinding.AdapterFilterSubaiBinding;
import com.fongmi.android.tv.impl.FilterListener;

import java.util.List;

// 素白筛选行适配器（他看图定版 2026-11-25）：一组一行——组名固定左列、值签右侧单行横滑、
// 组间发丝线。与磨砂的 FilterAdapter（四列网格、组名不显）彻底分开：FilterDialog 按
// SkinSwap.isSubai() 分流，磨砂路一字未动。值签仍走 ValueAdapter（素白＝金框签），
// 点选与 setFilter 回调口径与 FilterAdapter 完全一致，只换承载布局。
public class FilterRowAdapter extends RecyclerView.Adapter<FilterRowAdapter.ViewHolder> {

    private final FilterListener listener;
    private final List<Filter> mItems;

    public FilterRowAdapter(FilterListener listener, List<Filter> items) {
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
        return new ViewHolder(AdapterFilterSubaiBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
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

        private final AdapterFilterSubaiBinding binding;

        ViewHolder(@NonNull AdapterFilterSubaiBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
