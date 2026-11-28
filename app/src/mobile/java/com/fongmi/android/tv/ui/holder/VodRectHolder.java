package com.fongmi.android.tv.ui.holder;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.bumptech.glide.Glide;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.api.TmdbApi;
import com.fongmi.android.tv.bean.Vod;
import com.fongmi.android.tv.databinding.AdapterVodRectBinding;
import com.fongmi.android.tv.ui.adapter.VodAdapter;
import com.fongmi.android.tv.ui.base.BaseVodHolder;
import com.fongmi.android.tv.utils.ImgUtil;
import com.fongmi.android.tv.utils.ResUtil;
import com.xingchen.tv.theme.SkinSwap;

import java.util.Locale;

public class VodRectHolder extends BaseVodHolder {

    private final VodAdapter.OnClickListener listener;
    private final AdapterVodRectBinding binding;
    private String boundTitle = "";
    private int[] specSize;
    private Runnable tmdbRunnable;

    public VodRectHolder(@NonNull AdapterVodRectBinding binding, VodAdapter.OnClickListener listener) {
        super(binding.getRoot());
        this.binding = binding;
        this.listener = listener;
    }

    public VodRectHolder size(int[] size) {
        this.specSize = size;
        binding.imageWrap.getLayoutParams().height = size[1];
        binding.getRoot().getLayoutParams().width = size[0];
        return this;
    }

    /** 封面框按态落（W1）：adapter_vod_rect 两版仅框/前景差（38 版 foreground=shape_vod
     *  且无 elevation；现行 foreground=xc_home_twin_frame＋elevation 4dp），结构同，
     *  故单布局、绑时按态落框——素白＝xc_home_twin_frame＋4dp 抬影，磨砂＝回基线
     *  shape_vod＋无抬影。每次 initView（即每次绑定）重落，切皮重建后不残留。 */
    private void applyFrameSkin() {
        View root = binding.getRoot();
        boolean subai = SkinSwap.isSubai();
        if (subai) {
            root.setForeground(ContextCompat.getDrawable(root.getContext(), R.drawable.xc_home_twin_frame));
            root.setElevation(ResUtil.dp2px(4));
        } else {
            root.setForeground(ContextCompat.getDrawable(root.getContext(), R.drawable.shape_vod));
            root.setElevation(0f);
        }
        applyRatingSkin(subai);
    }

    /** 评分角标按态落（2026-11-25 他挑乙款）：素白＝右上内缩 6dp 的金线双框小签
     *  （xc_rating_badge_subai 浅金底双框＋深金 #7A5410 加粗字＋11dp 金星，
     *  内边距横 7dp/竖 3dp、星字距 3dp）；磨砂＝回基线 shape_vod_year 贴角、
     *  @color/text_year 常态字、无星、内边距回底自带 4dp、边距归零。
     *  只落样式面：显隐与回填仍走 initView 原路，本法一字不碰。每次绑定重落，两态不残留。 */
    private void applyRatingSkin(boolean subai) {
        Context context = binding.rating.getContext();
        ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) binding.rating.getLayoutParams();
        if (subai) {
            binding.rating.setBackground(ContextCompat.getDrawable(context, R.drawable.xc_rating_badge_subai));
            binding.rating.setTextColor(0xFF7A5410);
            binding.rating.setTypeface(Typeface.DEFAULT_BOLD);
            Drawable star = ContextCompat.getDrawable(context, R.drawable.xc_ic_rating_star);
            if (star != null) {
                int size = ResUtil.dp2px(11);
                star.setBounds(0, 0, size, size);
            }
            binding.rating.setCompoundDrawables(star, null, null, null);
            binding.rating.setCompoundDrawablePadding(ResUtil.dp2px(3));
            binding.rating.setPadding(ResUtil.dp2px(7), ResUtil.dp2px(3), ResUtil.dp2px(7), ResUtil.dp2px(3));
            lp.topMargin = ResUtil.dp2px(6);
            lp.setMarginEnd(ResUtil.dp2px(6));
        } else {
            binding.rating.setBackground(ContextCompat.getDrawable(context, R.drawable.shape_vod_year));
            binding.rating.setTextColor(ContextCompat.getColor(context, R.color.text_year));
            binding.rating.setTypeface(Typeface.DEFAULT);
            binding.rating.setCompoundDrawables(null, null, null, null);
            binding.rating.setPadding(ResUtil.dp2px(4), ResUtil.dp2px(4), ResUtil.dp2px(4), ResUtil.dp2px(4));
            lp.topMargin = 0;
            lp.setMarginEnd(0);
        }
        binding.rating.setLayoutParams(lp);
    }

    @Override
    public void initView(Vod item) {
        applyFrameSkin();
        binding.name.setText(item.getName());
        binding.year.setText(item.getYear());
        binding.site.setText(item.getSiteName());
        binding.remark.setText(item.getRemarks());
        binding.rating.setVisibility(View.GONE);
        // 评分同步回填：缓存里已有评分就与年份同一节拍直接上屏，不等下面防抖后的异步 fetch；
        // 未命中才靠 fetch 补数、走原回调回填。同步读口只读缓存，不发起网络。
        TmdbApi.TmdbInfo cachedRating = TmdbApi.peekCached(binding.getRoot().getContext(), item.getName());
        if (cachedRating != null && cachedRating.rating > 0) {
            binding.rating.setText(String.format(Locale.US, "%.1f", cachedRating.rating));
            binding.rating.setVisibility(View.VISIBLE);
        }
        binding.site.setVisibility(item.getSiteVisible());
        binding.name.setVisibility(item.getNameVisible());
        binding.year.setVisibility(item.getYearVisible());
        binding.remark.setVisibility(item.getRemarkVisible());
        binding.getRoot().setOnClickListener(v -> listener.onItemClick(item, binding.image));
        binding.getRoot().setOnLongClickListener(v -> listener.onLongClick(item));
        if (specSize != null) ImgUtil.loadTopRounded(item.getName(), item.getPic(), binding.image, specSize[0], specSize[1]);
        else ImgUtil.loadTopRounded(item.getName(), item.getPic(), binding.image, 0, 0);
        boundTitle = item.getName();
        // TMDB 请求防抖：item 可见超过 300ms 才触发，快速滑动时不发起请求
        binding.getRoot().removeCallbacks(tmdbRunnable);
        if (!TextUtils.isEmpty(boundTitle) && TmdbApi.isConfigured(binding.getRoot().getContext())) {
            final String title = boundTitle;
            tmdbRunnable = () -> {
                if (!title.equals(boundTitle)) return;
                TmdbApi.fetch(binding.getRoot().getContext(), title, info -> {
                    if (info == null || !title.equals(boundTitle) || !title.equals(item.getName())) return;
                    if (!TextUtils.isEmpty(info.year)) {
                        binding.year.setText(info.year);
                        binding.year.setVisibility(View.VISIBLE);
                    }
                    if (info.rating > 0) {
                        binding.rating.setText(String.format(Locale.US, "%.1f", info.rating));
                        binding.rating.setVisibility(View.VISIBLE);
                    }
                });
            };
            binding.getRoot().postDelayed(tmdbRunnable, 300);
        }
    }

    @Override
    public void unbind() {
        boundTitle = "";
        binding.getRoot().removeCallbacks(tmdbRunnable);
        Glide.with(binding.image).clear(binding.image);
    }
}
