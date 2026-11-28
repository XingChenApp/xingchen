package com.fongmi.android.tv.ui.adapter;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.bean.Filter;
import com.fongmi.android.tv.bean.Value;
import com.fongmi.android.tv.databinding.AdapterValueBinding;
import com.fongmi.android.tv.impl.FilterListener;

import java.util.List;

public class ValueAdapter extends RecyclerView.Adapter<ValueAdapter.ViewHolder> {

    private final FilterListener listener;
    private final List<Value> mItems;
    private final String mKey;

    public ValueAdapter(FilterListener listener, Filter filter) {
        this.listener = listener;
        this.mItems = filter.getValue();
        this.mKey = filter.getKey();
    }

    @Override
    public int getItemCount() {
        return mItems.size();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        // 两套主题彻底分开（切主题全量复查补）：值签按态选——素白＝现行 adapter_value
        // （金框统一批：xc_chip_twin_bg）；磨砂＝adapter_value_old（b2fbac5e5 基线：玻璃签
        // selector_filter_glass_chip＋14sp）。此前无分流，磨砂下筛选签是新样子＝串皮实锤。
        return new ViewHolder(com.xingchen.tv.theme.SkinSwap.isSubai()
                ? AdapterValueBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false)
                : AdapterValueBinding.bind(LayoutInflater.from(parent.getContext()).inflate(com.fongmi.android.tv.R.layout.adapter_value_old, parent, false)));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Value item = mItems.get(position);
        holder.binding.text.setText(item.getN());
        holder.binding.text.setSelected(item.isSelected());
        holder.binding.text.setTypeface(com.xingchen.tv.theme.SkinSwap.isSubai() && item.isSelected() ? android.graphics.Typeface.DEFAULT_BOLD : android.graphics.Typeface.DEFAULT);
        holder.binding.text.setOnClickListener(v -> onItemClick(item));
    }

    private void onItemClick(Value value) {
        for (Value item : mItems) item.setSelected(value);
        notifyItemRangeChanged(0, getItemCount());
        listener.setFilter(mKey, value);
    }

    public class ViewHolder extends RecyclerView.ViewHolder {

        private final AdapterValueBinding binding;

        ViewHolder(@NonNull AdapterValueBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}