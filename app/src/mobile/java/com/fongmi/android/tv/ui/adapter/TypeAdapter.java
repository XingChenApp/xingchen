package com.fongmi.android.tv.ui.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.bean.Class;
import com.fongmi.android.tv.bean.Result;
import com.fongmi.android.tv.databinding.AdapterTypeBinding;
import com.fongmi.android.tv.utils.ResUtil;
import com.xingchen.tv.theme.SkinSwap;

import java.util.ArrayList;
import java.util.List;

public class TypeAdapter extends RecyclerView.Adapter<TypeAdapter.ViewHolder> {

    private final OnClickListener listener;
    private final List<Class> mItems;

    public TypeAdapter(OnClickListener listener) {
        this.listener = listener;
        this.mItems = new ArrayList<>();
    }

    public interface OnClickListener {

        void onItemClick(int position, Class item);

        default boolean onItemLongClick(int position, Class item) {
            return false;
        }
    }

    private Class home() {
        Class type = new Class();
        type.setTypeName(ResUtil.getString(R.string.vod_home));
        type.setTypeId("home");
        return type;
    }

    public void clear() {
        mItems.clear();
        notifyDataSetChanged();
    }

    public void addAll(Result result) {
        mItems.addAll(result.getTypes());
        if (!result.getList().isEmpty()) mItems.add(0, home());
        if (!mItems.isEmpty()) mItems.get(0).setSelected(true);
        notifyDataSetChanged();
    }

    public void setSelected(int position) {
        if (position < 0 || position >= mItems.size()) return;
        for (Class item : mItems) item.setSelected(false);
        mItems.get(position).setSelected(true);
        notifyItemRangeChanged(0, mItems.size());
    }

    public Class get(int position) {
        return mItems.get(position);
    }

    public List<Class> getItems() {
        return mItems;
    }

    @Override
    public int getItemCount() {
        return mItems.size();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        // 两套主题彻底分开（W1）：素白＝现行 adapter_type（纯文字排＋xc_home_cat_text）；
        // 磨砂＝adapter_type_old（38bbe1cab 版：shape_item_round 底＋selector_text 色，
        // 老本自带值、不引用新专属色表 xc_home_cat_text）。两布局根同为同名同类型
        // MaterialTextView（id=text），bind 兼容。皮切换时宿主整页重建、适配器重创，
        // 不存在同池混皮行。
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (SkinSwap.isSubai()) {
            return new ViewHolder(AdapterTypeBinding.inflate(inflater, parent, false));
        }
        View root = inflater.inflate(R.layout.adapter_type_old, parent, false);
        return new ViewHolder(AdapterTypeBinding.bind(root));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Class item = mItems.get(position);
        holder.binding.text.setText(item.getTypeName());
        holder.binding.text.setSelected(item.isSelected());
        // 乙款双线框签（2026-11-23）：选中加粗只归素白（同 CollectAdapter 家法）；磨砂恒常规。
        holder.binding.text.setTypeface(SkinSwap.isSubai() && item.isSelected() ? android.graphics.Typeface.DEFAULT_BOLD : android.graphics.Typeface.DEFAULT);
        holder.binding.text.setOnClickListener(v -> listener.onItemClick(position, item));
        holder.binding.text.setOnLongClickListener(v -> listener.onItemLongClick(position, item));
    }

    public class ViewHolder extends RecyclerView.ViewHolder {

        private final AdapterTypeBinding binding;

        ViewHolder(@NonNull AdapterTypeBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
