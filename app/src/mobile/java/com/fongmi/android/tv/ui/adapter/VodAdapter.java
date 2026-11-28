package com.fongmi.android.tv.ui.adapter;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;

import com.fongmi.android.tv.bean.Style;
import com.fongmi.android.tv.bean.Vod;
import com.fongmi.android.tv.databinding.AdapterVodListBinding;
import com.fongmi.android.tv.databinding.AdapterVodOvalBinding;
import com.fongmi.android.tv.databinding.AdapterVodRectBinding;
import com.fongmi.android.tv.ui.base.BaseVodHolder;
import com.fongmi.android.tv.ui.base.ViewType;
import com.fongmi.android.tv.ui.holder.VodListHolder;
import com.fongmi.android.tv.ui.holder.VodOvalHolder;
import com.fongmi.android.tv.ui.holder.VodRectHolder;
import com.fongmi.android.tv.utils.ShortDramaHelper;
import com.fongmi.android.tv.utils.VideoDimensionFetcher;

public class VodAdapter extends BaseDiffAdapter<Vod, BaseVodHolder> {

    private final OnClickListener listener;
    private Style style;
    private int[] size;
    /** 站点 key，用于判断是否为用户标记的短剧源（只对标记源预取视频尺寸） */
    private String siteKey;

    public VodAdapter(OnClickListener listener, Style style, int[] size) {
        this.listener = listener;
        this.style = style;
        this.size = size;
    }

    public interface OnClickListener {

        /** coverView：点击行 holder 的封面 ImageView（X-17 现算直进用；未就绪时传 null 也可）。 */
        void onItemClick(Vod item, android.view.View coverView);

        boolean onLongClick(Vod item);
    }

    public Style getStyle() {
        return style;
    }

    public void setStyle(Style style) {
        this.style = style;
    }

    /** 封面设置原地变更（大小/方向/比例）：同 adapter 换样式与规格，
     *  列表不换 adapter、不回顶、不重排（他 2026-11-16 令）。 */
    public void applyStyle(Style style, int[] size) {
        this.style = style;
        this.size = size;
    }

    public int[] getSize() {
        return size;
    }

    public void setSiteKey(String siteKey) {
        this.siteKey = siteKey;
    }

    @Override
    public int getItemViewType(int position) {
        String type = getItem(position).getStyle(style).getType();
        if ("list".equals(type)) return ViewType.LIST;
        if ("oval".equals(type)) return ViewType.OVAL;
        return ViewType.RECT;
    }

    @Override
    public void onBindViewHolder(@NonNull BaseVodHolder holder, int position) {
        Vod item = getItem(position);
        // 尺寸在绑时现套：封面规格原地变更后，已建的 holder 也能
        // 在重绑时拿到新规格（原先只在建 holder 时套一次）。
        if (holder instanceof com.fongmi.android.tv.ui.holder.VodRectHolder rect) rect.size(size);
        else if (holder instanceof com.fongmi.android.tv.ui.holder.VodOvalHolder oval) oval.size(size);
        holder.initView(item);
        // 短剧源后台预取视频尺寸：用户标记的源才预取，控制流量
        // 注意：列表项通常无直链，此处为尽力而为；有 URL 时防抖预取
        try {
            if (siteKey != null && ShortDramaHelper.isSiteShortDrama(siteKey)
                    || (siteKey != null && ShortDramaHelper.isPluginShortDramaBySite(siteKey))) {
                String playUrl = item.getPlayUrl();
                if (playUrl != null && !playUrl.isEmpty()) {
                    VideoDimensionFetcher.preFetchDebounced(playUrl);
                }
            }
        } catch (Exception ignored) {
            // 静默可忽略：高频回调内单次失败只影响本次绘制/条目，下一帧或下一次回调自愈，加日志会刷屏（批G处置）
        }
    }

    @Override
    public void onViewRecycled(@NonNull BaseVodHolder holder) {
        holder.unbind();
    }

    @NonNull
    @Override
    public BaseVodHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return switch (viewType) {
            // LIST 行两套主题分开（B3，照 HistoryAdapter 先例）：素白＝现行 adapter_vod_list
            // （B 稿 13 平铺列表式：横图 74×52＋墨字＋尾箭头）；磨砂＝adapter_vod_list_old
            // （改前卡面逐字＋chevron GONE 占位）。id/类型全等、同一 binding 通用；
            // RECT/OVAL 两支一字未动。
            case ViewType.LIST -> new VodListHolder(com.xingchen.tv.theme.SkinSwap.isSubai()
                    ? AdapterVodListBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false)
                    : AdapterVodListBinding.bind(LayoutInflater.from(parent.getContext()).inflate(com.fongmi.android.tv.R.layout.adapter_vod_list_old, parent, false)), listener);
            case ViewType.OVAL -> new VodOvalHolder(AdapterVodOvalBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false), listener).size(size);
            default -> new VodRectHolder(AdapterVodRectBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false), listener).size(size);
        };
    }
}
