package com.fongmi.android.tv.ui.custom;

import android.content.Context;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.RelativeLayout;
import android.widget.TextView;

import com.fongmi.android.tv.databinding.ViewEmptyBinding;
import com.fongmi.android.tv.databinding.ViewProgressBinding;
import com.fongmi.android.tv.utils.XcFadeTransition;

import java.util.ArrayList;
import java.util.List;

public class ProgressLayout extends RelativeLayout {

    private static final String TAG_PROGRESS = "ProgressLayout.TAG_PROGRESS";

    /** 空态副文案槽的 tag（只素白 view_empty 有此槽；磨砂 view_empty_old 无，查找恒落空）。 */
    public static final String TAG_EMPTY_SUB = "empty_subtext";

    public enum State {
        CONTENT, PROGRESS, EMPTY
    }

    private List<View> mContentViews;
    private View mProgressView;
    private View mEmptyView;
    private TextView mEmptySubView;
    private CharSequence mEmptySubText;
    private State mState;

    public ProgressLayout(Context context) {
        super(context);
        init();
    }

    public ProgressLayout(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public ProgressLayout(Context context, AttributeSet attrs, int defStyle) {
        super(context, attrs, defStyle);
        init();
    }

    private void init() {
        mState = State.CONTENT;
        mContentViews = new ArrayList<>();
    }

    private void ensureEmptyView() {
        if (mEmptyView != null) return;
        // 空态件双布局分流（照树内双布局选法）：素白＝view_empty（新样子），
        // 磨砂＝view_empty_old（原整件）；两份根类型与 @id/text 全等，行为不动。
        mEmptyView = com.xingchen.tv.theme.SkinSwap.isSubai()
                ? ViewEmptyBinding.inflate(LayoutInflater.from(getContext())).getRoot()
                : LayoutInflater.from(getContext()).inflate(com.fongmi.android.tv.R.layout.view_empty_old, null);
        mEmptyView.setTag(TAG_PROGRESS);
        mEmptyView.setVisibility(GONE);
        addView(mEmptyView, centerParams());
        View sub = mEmptyView.findViewWithTag(TAG_EMPTY_SUB);
        mEmptySubView = sub instanceof TextView ? (TextView) sub : null;
        if (mEmptySubView != null && mEmptySubText != null) mEmptySubView.setText(mEmptySubText);
    }

    /** 空态副文案供值：先存后套（空态件未建时存着、建时套上）；磨砂件无此槽，调用无副作用。 */
    public void setEmptySubText(CharSequence text) {
        mEmptySubText = text;
        if (mEmptySubView != null) mEmptySubView.setText(text);
    }

    private void ensureProgressView() {
        if (mProgressView != null) return;
        // 加载圈双布局分流（照空态件同法）：素白＝view_progress_subai（浅面金线圆底＋金圈），
        // 磨砂＝view_progress 原形（黑60圆底＋白圈）逐值不动。
        mProgressView = com.xingchen.tv.theme.SkinSwap.isSubai()
                ? LayoutInflater.from(getContext()).inflate(com.fongmi.android.tv.R.layout.view_progress_subai, null)
                : ViewProgressBinding.inflate(LayoutInflater.from(getContext())).getRoot();
        mProgressView.setTag(TAG_PROGRESS);
        mProgressView.setVisibility(GONE);
        addView(mProgressView, centerParams());
    }

    private LayoutParams centerParams() {
        LayoutParams params = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.addRule(CENTER_IN_PARENT);
        return params;
    }

    @Override
    public void addView(View child, int index, ViewGroup.LayoutParams params) {
        super.addView(child, index, params);
        if (child.getTag() == null || !child.getTag().equals(TAG_PROGRESS)) {
            mContentViews.add(child);
        }
    }

    public void showProgress() {
        switchState(State.PROGRESS);
    }

    public void showEmpty() {
        switchState(State.EMPTY);
    }

    public void showContent() {
        switchState(State.CONTENT);
    }

    public void showContent(boolean flag, int size) {
        if (flag && size == 0) showEmpty();
        else showContent();
    }

    public boolean isProgress() {
        return mState == State.PROGRESS;
    }

    public boolean isContent() {
        return mState == State.CONTENT;
    }

    public boolean isEmpty() {
        return mState == State.EMPTY;
    }

    public void switchState(State state) {
        if (mState == state) return;
        mState = state;
        switch (state) {
            case CONTENT:
                if (mEmptyView != null) XcFadeTransition.fadeOutThenGone(mEmptyView);
                if (mProgressView != null) XcFadeTransition.fadeOutThenGone(mProgressView);
                setContentVisibility(true);
                break;
            case PROGRESS:
                ensureProgressView();
                if (mEmptyView != null) XcFadeTransition.fadeOutThenGone(mEmptyView);
                XcFadeTransition.fadeIn(mProgressView);
                setContentVisibility(false);
                break;
            case EMPTY:
                ensureEmptyView();
                XcFadeTransition.fadeIn(mEmptyView);
                if (mProgressView != null) XcFadeTransition.fadeOutThenGone(mProgressView);
                // 空态保持内容可见（空列表仍可接收下拉手势触发 SwipeRefreshLayout），
                // 之前 GONE/INVISIBLE 导致无数据时下拉无反应。
                setContentVisibility(true);
                break;
        }
    }

    private void setContentVisibility(boolean visible) {
        for (View view : mContentViews) {
            if (visible) showView(view);
            else hideView(view);
        }
    }

    private void showView(View view) {
        // 内容出现统一走 XcFadeTransition 淡入 200ms 全应用口径（原自设 100ms 对齐过来）。
        XcFadeTransition.fadeIn(view);
    }

    private void hideView(View view) {
        view.setVisibility(INVISIBLE);
    }
}
