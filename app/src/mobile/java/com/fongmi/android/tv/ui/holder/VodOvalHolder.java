package com.fongmi.android.tv.ui.holder;

import android.view.View;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.bumptech.glide.Glide;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.bean.Vod;
import com.fongmi.android.tv.databinding.AdapterVodOvalBinding;
import com.fongmi.android.tv.ui.adapter.VodAdapter;
import com.fongmi.android.tv.ui.base.BaseVodHolder;
import com.fongmi.android.tv.utils.ImgUtil;
import com.fongmi.android.tv.utils.ResUtil;
import com.xingchen.tv.theme.SkinSwap;

public class VodOvalHolder extends BaseVodHolder {

    private final VodAdapter.OnClickListener listener;
    private final AdapterVodOvalBinding binding;

    public VodOvalHolder(@NonNull AdapterVodOvalBinding binding, VodAdapter.OnClickListener listener) {
        super(binding.getRoot());
        this.binding = binding;
        this.listener = listener;
    }

    public VodOvalHolder size(int[] size) {
        binding.image.getLayoutParams().width = size[0];
        binding.image.getLayoutParams().height = size[1];
        return this;
    }

    /** 封面框按态落（与 VodRectHolder.applyFrameSkin 同口径）：adapter_vod_oval
     *  单布局、绑时按态落框——素白＝xc_home_twin_frame_oval（金线双框的圆形
     *  对应形）＋4dp 抬影，磨砂＝回基线 shape_vod＋无抬影。每次绑定重落，
     *  切皮重建后不残留。 */
    private void applyFrameSkin() {
        View root = binding.getRoot();
        if (SkinSwap.isSubai()) {
            root.setForeground(ContextCompat.getDrawable(root.getContext(), R.drawable.xc_home_twin_frame_oval));
            root.setElevation(ResUtil.dp2px(4));
        } else {
            root.setForeground(ContextCompat.getDrawable(root.getContext(), R.drawable.shape_vod));
            root.setElevation(0f);
        }
    }

    @Override
    public void initView(Vod item) {
        applyFrameSkin();
        binding.name.setText(item.getName());
        binding.name.setVisibility(item.getNameVisible());
        binding.getRoot().setOnClickListener(v -> listener.onItemClick(item, binding.image));
        binding.getRoot().setOnLongClickListener(v -> listener.onLongClick(item));
        ImgUtil.loadCircle(item.getName(), item.getPic(), binding.image);
    }

    @Override
    public void unbind() {
        Glide.with(binding.image).clear(binding.image);
    }
}
