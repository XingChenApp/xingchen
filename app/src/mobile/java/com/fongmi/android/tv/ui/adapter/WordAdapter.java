package com.fongmi.android.tv.ui.adapter;

import android.view.LayoutInflater;
import com.fongmi.android.tv.R;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.bean.Word;
import com.fongmi.android.tv.databinding.AdapterSearchWordBinding;

public class WordAdapter extends BaseDiffAdapter<Word.Data, WordAdapter.ViewHolder> {

    private final OnClickListener listener;

    public WordAdapter(OnClickListener listener) {
        this.listener = listener;
    }

    public interface OnClickListener {

        void onItemClick(String text);
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        // 两套主题根类型不同：素白新版根是横行容器（Binding 生成类按新版根强转），
        // 磨砂老版根就是 MaterialTextView 本体（id 挂根上）——老版不许走新版 Binding.bind，
        // 否则 root 强转 ClassCastException（176 编前普查 T2）。故 Holder 只收根 View＋text 本人。
        if (com.xingchen.tv.theme.SkinSwap.isSubai()) {
            AdapterSearchWordBinding binding = AdapterSearchWordBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false);
            return new ViewHolder(binding.getRoot(), binding.text);
        }
        android.view.View root = LayoutInflater.from(parent.getContext()).inflate(R.layout.adapter_search_word_old, parent, false);
        return new ViewHolder(root, (android.widget.TextView) root);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Word.Data item = getItem(position);
        holder.text.setText(item.getTitle());
        // 点击挂整行根（统一落码搜索批订正）：条目重排为图标+文字+箭头横行后，若仍挂 text 本人，图标/箭头/行距区不可点，命中面比改前收窄；回调与传参不变。
        if (com.xingchen.tv.theme.SkinSwap.isSubai()) holder.itemView.setOnClickListener(v -> listener.onItemClick(item.getTitle()));
        else holder.text.setOnClickListener(v -> listener.onItemClick(item.getTitle()));
    }

    public class ViewHolder extends RecyclerView.ViewHolder {

        private final android.widget.TextView text;

        public ViewHolder(@NonNull android.view.View root, @NonNull android.widget.TextView text) {
            super(root);
            this.text = text;
        }
    }
}
