package com.fongmi.android.tv.ui.hk;

import android.content.Context;
import android.util.AttributeSet;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

/**
 * 顶部小程序切换条专用列表（星辰自有页签条）。
 *
 * 为什么单独立类：规则侧通用库（hikerPop 等）按官方页面结构找文章列表——
 * 从 Activity 内容根深度优先遍历，取第一个类简名为 "RecyclerView" 的视图
 * 当文章列表，再读它的 adapter。官方文章页里第一个 RecyclerView 就是文章
 * 列表本身；咱家页签条排在文章容器之前，若也用原名 RecyclerView，会被误认
 * 成文章列表：子页级（listHost=true）页签条根本不设 adapter，规则读
 * getAdapter().getList() 当场撞 null（2026-11-20 风影案，hikerPop.js:432）。
 * 页签条换成本类（简名不同）后，规则侧查找会跳过它、落到文章列表上，
 * 与官方结构一致；页签条自身功能不变。
 */
public class HkMiniappTabsRecyclerView extends RecyclerView {

    public HkMiniappTabsRecyclerView(@NonNull Context context) {
        super(context);
    }

    public HkMiniappTabsRecyclerView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
    }

    public HkMiniappTabsRecyclerView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }
}
