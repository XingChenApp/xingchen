package com.fongmi.android.tv.ui.adapter;

import android.graphics.Typeface;
import android.view.LayoutInflater;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.bean.Parse;
import com.fongmi.android.tv.databinding.AdapterParseDarkBinding;
import com.fongmi.android.tv.databinding.AdapterParseLightBinding;
import com.fongmi.android.tv.databinding.AdapterParseSubaiBinding;
import com.fongmi.android.tv.ui.base.ViewType;

import java.util.List;

public class ParseAdapter extends RecyclerView.Adapter<ParseAdapter.ViewHolder> {

    private final OnClickListener listener;
    private List<Parse> mItems;
    private final int viewType;
    private boolean subai;

    public ParseAdapter(OnClickListener listener, int viewType) {
        this.mItems = VodConfig.get().getParses();
        this.listener = listener;
        this.viewType = viewType;
    }

    /** 素白显示旗（缺省关）：仅素白 ControlDialog 置真，签改走金线双框布局＋选中加粗；不影响点击与选中判定。 */
    public void setSubai(boolean subai) {
        this.subai = subai;
    }

    public void reload() {
        mItems = VodConfig.get().getParses();
        notifyDataSetChanged();
    }

    public interface OnClickListener {

        void onItemClick(Parse item);
    }

    public int getPosition() {
        for (int i = 0; i < mItems.size(); i++) if (mItems.get(i).isSelected()) return i;
        return 0;
    }

    public Parse get(int position) {
        return mItems.get(position);
    }

    public Parse first() {
        return mItems == null || mItems.isEmpty() ? null : mItems.get(0);
    }

    public boolean isEmpty() {
        return getItemCount() == 0;
    }

    @Override
    public int getItemCount() {
        return mItems.size();
    }

    @Override
    public int getItemViewType(int position) {
        return viewType;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        if (subai) return new ViewHolder(AdapterParseSubaiBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
        if (viewType == ViewType.DARK) return new ViewHolder(AdapterParseDarkBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
        return new ViewHolder(AdapterParseLightBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Parse item = mItems.get(position);
        if (holder.darkBinding != null) holder.initView(holder.darkBinding.text, item);
        if (holder.lightBinding != null) holder.initView(holder.lightBinding.text, item);
        if (holder.subaiBinding != null) holder.initView(holder.subaiBinding.text, item);
    }

    public class ViewHolder extends RecyclerView.ViewHolder {

        private AdapterParseDarkBinding darkBinding;
        private AdapterParseLightBinding lightBinding;
        private AdapterParseSubaiBinding subaiBinding;

        ViewHolder(@NonNull AdapterParseDarkBinding binding) {
            super(binding.getRoot());
            this.darkBinding = binding;
        }

        ViewHolder(@NonNull AdapterParseLightBinding binding) {
            super(binding.getRoot());
            this.lightBinding = binding;
        }

        ViewHolder(@NonNull AdapterParseSubaiBinding binding) {
            super(binding.getRoot());
            this.subaiBinding = binding;
        }

        void initView(TextView view, Parse item) {
            view.setText(item.getName());
            view.setSelected(item.isSelected());
            if (subai) view.setTypeface(item.isSelected() ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            view.setOnClickListener(v -> listener.onItemClick(item));
        }
    }
}
