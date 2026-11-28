package com.fongmi.android.tv.ui.dialog;

import static android.view.View.GONE;
import static android.view.View.VISIBLE;

import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.api.DanmakuApi;
import com.fongmi.android.tv.bean.Danmaku;
import com.fongmi.android.tv.player.PlayerManager;
import com.fongmi.android.tv.ui.custom.CustomRecyclerView;
import com.fongmi.android.tv.utils.KeyUtil;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.ResUtil;
import com.fongmi.android.tv.utils.Util;
import com.github.catvod.crawler.SpiderDebug;
import com.google.android.material.progressindicator.CircularProgressIndicator;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textview.MaterialTextView;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.Response;

public final class DanmakuSearchDialog extends DialogFragment implements Callback {

    private final ResultAdapter adapter;
    private final Map<String, List<Danmaku>> groups;
    private final List<MaterialTextView> sourceViews;
    private TextInputEditText keywordView;
    private MaterialTextView searchView;
    private HorizontalScrollView sourceScroller;
    private LinearLayout searchRow;
    private LinearLayout sourceTabs;
    private CustomRecyclerView recycler;
    private CircularProgressIndicator progress;
    private TextView empty;
    private CharSequence keyword;
    private PlayerManager player;
    private volatile Call activeCall;
    private boolean autoSearch;
    private boolean hideKeyword;
    private boolean restoreParent;
    private String selectedSource;

    public static DanmakuSearchDialog create() {
        return new DanmakuSearchDialog();
    }

    public DanmakuSearchDialog() {
        this.adapter = new ResultAdapter(this::onItemClick);
        this.groups = new LinkedHashMap<>();
        this.sourceViews = new ArrayList<>();
    }

    public DanmakuSearchDialog player(PlayerManager player) {
        this.player = player;
        return this;
    }

    public DanmakuSearchDialog restoreParent(boolean restoreParent) {
        this.restoreParent = restoreParent;
        return this;
    }

    public DanmakuSearchDialog keyword(CharSequence keyword) {
        this.keyword = keyword;
        return this;
    }

    public DanmakuSearchDialog autoSearch(boolean autoSearch) {
        this.autoSearch = autoSearch;
        return this;
    }

    public DanmakuSearchDialog hideKeyword(boolean hideKeyword) {
        this.hideKeyword = hideKeyword;
        return this;
    }

    public void show(FragmentActivity activity) {
        for (Fragment f : activity.getSupportFragmentManager().getFragments()) if (f instanceof DanmakuSearchDialog) return;
        show(activity.getSupportFragmentManager(), null);
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        keywordView = createKeywordView();
        Dialog dialog = new Dialog(requireContext());
        if (dialog.getWindow() != null) dialog.getWindow().setWindowAnimations(R.style.HkDialogFade); // 统一淡入淡出 200ms
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout content = createContentView();
        dialog.setContentView(content);
        // 弹窗框换皮（统一落码规格 §2）：内容视图就绪后对根视图调一次（本框为代码自建面，无 binding 膨胀点）
        com.xingchen.tv.theme.SkinSwap.dialogFrame(content);
        dialog.setCanceledOnTouchOutside(true);
        dialog.setOnShowListener(d -> {
            bindEvents();
            setKeyword(keyword == null ? getTitle() : keyword);
            if (hideKeyword) searchRow.setVisibility(GONE);
            if (autoSearch) keywordView.post(this::search);
            else Util.showKeyboard(keywordView);
        });
        // 摆位在 show 之前落定（原 onStart 里改宽是出框后再定，会动一下）；本体高已按 C1 钉死批写死 460dp（见 applyWindow）
        applyWindow(dialog);
        return dialog;
    }

    private void applyWindow(Dialog dialog) {
        Window window = dialog == null ? null : dialog.getWindow();
        if (window == null) return;
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        if (Util.isFullscreen(getActivity())) Util.hideSystemUI(window);
        DisplayMetrics metrics = getResources().getDisplayMetrics();
        boolean landscape = metrics.widthPixels > metrics.heightPixels;
        WindowManager.LayoutParams params = new WindowManager.LayoutParams();
        params.copyFrom(window.getAttributes());
        params.width = landscape || Util.isLeanback() ? Math.min((int) (metrics.widthPixels * 0.76f), dp(920)) : Math.min(metrics.widthPixels - dp(32), dp(560));
        // 本体高写死 460dp（C1 钉死批，只钉高、宽不动：内容实测取两皮较大值——内距 22+24＋标题 28＋搜索行 16+44＋源签行 14+36＋结果区 16＋列表 maxHeight 260，列表内滚；空态恒高为已知代价）
        params.height = dp(460);
        // 居中显式落（W4b 项15）：原先只设宽高、居中靠窗默认重力——明写 CENTER，位置不变。
        params.gravity = Gravity.CENTER;
        window.setAttributes(params);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        activeCall = null;
        DanmakuApi.cancel();
    }

    @Override
    public void onDismiss(@NonNull DialogInterface dialog) {
        super.onDismiss(dialog);
        FragmentActivity activity = getActivity();
        if (!restoreParent || activity == null || activity.isFinishing()) return;
        DanmakuDialog.create().player(player).show(activity);
    }

    private LinearLayout createContentView() {
        LinearLayout root = new LinearLayout(requireContext());
        root.setOrientation(LinearLayout.VERTICAL);
        // 内体换皮（七面工单 B-01，与 DanmakuSearchInputDialog 同口径）：内距按 §3 取 12/14/14，
        // 根底原深色自绘已摘除、由 onCreateDialog 的 SkinSwap.dialogFrame 接管。
        if (com.xingchen.tv.theme.SkinSwap.isSubai()) root.setPadding(dp(14), dp(12), dp(14), dp(14));
        else { root.setPadding(dp(24), dp(22), dp(24), dp(24)); root.setBackground(round(Color.parseColor("#F226282C"), 10, Color.TRANSPARENT)); } // 磨砂＝b2fbac5e5 基线
        root.setClipChildren(false);
        root.setClipToPadding(false);
        root.addView(createTitleView(), new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(28)));
        root.addView(createSearchRow(), createTopParams(16));
        root.addView(createSourceScroller(), createTopParams(14));
        root.addView(createResultFrame(), createTopParams(16));
        return root;
    }

    private MaterialTextView createTitleView() {
        MaterialTextView title = new MaterialTextView(requireContext());
        title.setText(getString(R.string.danmaku) + getString(R.string.play_search));
        title.setTextColor(com.xingchen.tv.theme.SkinSwap.isSubai() ? Color.parseColor("#191A1D") : Color.WHITE);
        title.setTextSize(com.xingchen.tv.theme.SkinSwap.isSubai() ? (Util.isLeanback() ? 16 : 14) : (Util.isLeanback() ? 20 : 18));
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setGravity(Gravity.CENTER_VERTICAL);
        return title;
    }

    private LinearLayout createSearchRow() {
        searchView = createSearchButton();
        keywordView.setId(View.generateViewId());
        searchView.setId(View.generateViewId());
        keywordView.setNextFocusRightId(searchView.getId());
        searchView.setNextFocusLeftId(keywordView.getId());

        LinearLayout row = new LinearLayout(requireContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams keywordParams = new LinearLayout.LayoutParams(0, dp(Util.isLeanback() ? 48 : 44), 1);
        row.addView(keywordView, keywordParams);
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(dp(Util.isLeanback() ? 112 : 92), dp(Util.isLeanback() ? 48 : 44));
        actionParams.setMarginStart(dp(Util.isLeanback() ? 14 : 10));
        row.addView(searchView, actionParams);
        return searchRow = row;
    }

    private TextInputEditText createKeywordView() {
        TextInputEditText edit = new TextInputEditText(requireContext());
        edit.setSingleLine(true);
        edit.setMaxLines(1);
        edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS | InputType.TYPE_TEXT_FLAG_AUTO_CORRECT | InputType.TYPE_TEXT_FLAG_AUTO_COMPLETE);
        edit.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        edit.setTextColor(com.xingchen.tv.theme.SkinSwap.isSubai() ? Color.parseColor("#191A1D") : Color.WHITE);
        edit.setHintTextColor(Color.parseColor(com.xingchen.tv.theme.SkinSwap.isSubai() ? "#8B8E94" : "#99FFFFFF"));
        edit.setTextSize(com.xingchen.tv.theme.SkinSwap.isSubai() ? (Util.isLeanback() ? 15 : 13) : (Util.isLeanback() ? 16 : 14));
        edit.setHint(R.string.search_keyword);
        edit.setPadding(dp(com.xingchen.tv.theme.SkinSwap.isSubai() ? 12 : 14), 0, dp(com.xingchen.tv.theme.SkinSwap.isSubai() ? 12 : 14), 0);
        if (com.xingchen.tv.theme.SkinSwap.isSubai()) edit.setBackgroundResource(R.drawable.xc_dlg_input_bg); else edit.setBackground(round(Color.parseColor("#263A3C41"), 9, Color.parseColor("#33FFFFFF")));
        return edit;
    }

    private MaterialTextView createSearchButton() {
        MaterialTextView view = new MaterialTextView(requireContext());
        view.setText(R.string.play_search);
        view.setTextColor(Color.WHITE);
        view.setTextSize(com.xingchen.tv.theme.SkinSwap.isSubai() ? (Util.isLeanback() ? 15 : 13) : (Util.isLeanback() ? 16 : 14));
        view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        view.setGravity(Gravity.CENTER);
        view.setClickable(true);
        view.setFocusable(true);
        view.setBackground(com.xingchen.tv.theme.SkinSwap.isSubai() ? buttonBackground("#191A1D", "#191A1D", 10) : buttonBackground("#FF1A73E8", "#CC1A73E8", 7));
        return view;
    }

    private HorizontalScrollView createSourceScroller() {
        sourceTabs = new LinearLayout(requireContext());
        sourceTabs.setOrientation(LinearLayout.HORIZONTAL);
        sourceTabs.setGravity(Gravity.CENTER_VERTICAL);
        sourceTabs.setClipChildren(false);
        sourceTabs.setClipToPadding(false);

        sourceScroller = new HorizontalScrollView(requireContext());
        sourceScroller.setHorizontalScrollBarEnabled(false);
        sourceScroller.setFillViewport(true);
        sourceScroller.setOverScrollMode(HorizontalScrollView.OVER_SCROLL_NEVER);
        sourceScroller.setClipChildren(false);
        sourceScroller.setClipToPadding(false);
        sourceScroller.setVisibility(GONE);
        sourceScroller.addView(sourceTabs, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        return sourceScroller;
    }

    private FrameLayout createResultFrame() {
        FrameLayout frame = new FrameLayout(requireContext());
        frame.setClipChildren(false);
        frame.setClipToPadding(false);

        progress = new CircularProgressIndicator(requireContext());
        progress.setIndeterminate(true);
        progress.setIndicatorColor(Color.parseColor(com.xingchen.tv.theme.SkinSwap.isSubai() ? "#B8862E" : "#E6FFFFFF"));
        progress.setIndicatorSize(dp(Util.isLeanback() ? 36 : 32));
        progress.setTrackThickness(dp(Util.isLeanback() ? 3 : 2));
        progress.setVisibility(GONE);
        FrameLayout.LayoutParams progressParams = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        progressParams.setMargins(0, dp(24), 0, dp(24));
        frame.addView(progress, progressParams);

        empty = new TextView(requireContext());
        empty.setGravity(Gravity.CENTER);
        empty.setText(R.string.error_empty);
        empty.setTextColor(Color.parseColor(com.xingchen.tv.theme.SkinSwap.isSubai() ? "#8B8E94" : "#99FFFFFF"));
        empty.setTextSize(com.xingchen.tv.theme.SkinSwap.isSubai() ? (Util.isLeanback() ? 14.5f : 12.5f) : (Util.isLeanback() ? 16 : 14));
        empty.setVisibility(GONE);
        frame.addView(empty, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, dp(Util.isLeanback() ? 96 : 72), Gravity.CENTER));

        recycler = new CustomRecyclerView(requireContext());
        recycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        recycler.setItemAnimator(null);
        recycler.setHasFixedSize(false);
        recycler.setMaxHeight(dp(Util.isLeanback() ? 312 : 260));
        recycler.setAdapter(adapter);
        recycler.setVisibility(GONE);
        recycler.setClipChildren(false);
        recycler.setClipToPadding(false);
        recycler.setId(View.generateViewId());
        keywordView.setNextFocusDownId(recycler.getId());
        searchView.setNextFocusDownId(recycler.getId());
        frame.addView(recycler, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        return frame;
    }

    private LinearLayout.LayoutParams createTopParams(int topMargin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(topMargin);
        return params;
    }

    private void bindEvents() {
        keywordView.setOnEditorActionListener((textView, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH && !getKeywordText().isEmpty()) search();
            return true;
        });
        keywordView.setOnKeyListener((view, keyCode, event) -> {
            if (KeyUtil.isActionDown(event) && KeyUtil.isDownKey(event) && recycler.getVisibility() == VISIBLE) return focusResultGroup();
            return false;
        });
        searchView.setOnKeyListener((view, keyCode, event) -> {
            if (KeyUtil.isActionDown(event) && KeyUtil.isDownKey(event) && recycler.getVisibility() == VISIBLE) return focusResultGroup();
            return false;
        });
        searchView.setOnClickListener(view -> {
            if (!getKeywordText().isEmpty()) search();
        });
    }

    private void onItemClick(Danmaku item) {
        restoreParent = false;
        if (SpiderDebug.isEnabled()) SpiderDebug.log("danmaku", "search item click selected=%s name=%s url=%s", item.isSelected(), item.getName(), item.getUrl());
        if (player != null) player.setDanmaku(item.isSelected() ? Danmaku.empty() : item);
        dismiss();
    }

    private void setKeyword(CharSequence text) {
        CharSequence value = text == null ? "" : text;
        keywordView.setText(value);
        keywordView.setSelection(value.length());
    }

    private String getKeywordText() {
        return keywordView == null || keywordView.getText() == null ? "" : keywordView.getText().toString().trim();
    }

    private CharSequence getTitle() {
        return player == null || player.getMetadata() == null || player.getMetadata().title == null ? "" : player.getMetadata().title;
    }

    private CharSequence getEpisode() {
        return player == null || player.getMetadata() == null || player.getMetadata().artist == null ? "" : player.getMetadata().artist;
    }

    private void showProgress() {
        selectedSource = null;
        groups.clear();
        adapter.clear();
        renderSourceTabs();
        empty.setVisibility(GONE);
        recycler.setVisibility(GONE);
        sourceScroller.setVisibility(GONE);
        progress.setVisibility(VISIBLE);
    }

    private void hideProgress(boolean emptyResult) {
        progress.setVisibility(GONE);
        recycler.setVisibility(emptyResult ? GONE : VISIBLE);
        sourceScroller.setVisibility(!emptyResult && !groups.isEmpty() ? VISIBLE : GONE);
        empty.setVisibility(emptyResult ? VISIBLE : GONE);
    }

    private void search() {
        showProgress();
        activeCall = null;
        Util.hideKeyboard(keywordView);
        Call call = DanmakuApi.newCall(getKeywordText(), getEpisode().toString().trim());
        if (call == null) {
            hideProgress(true);
            Notify.show(R.string.danmaku_api_invalid);
            return;
        }
        activeCall = call;
        call.enqueue(this);
    }

    private void onSuccess(List<Danmaku> items) {
        if (!isAdded()) return;
        syncCurrentState(items);
        buildGroups(items);
        renderSourceTabs();
        showSourceItems();
        hideProgress(groups.isEmpty());
        focusResultGroup();
    }

    private void syncCurrentState(List<Danmaku> items) {
        String selectedUrl = getSelectedDanmakuUrl();
        for (Danmaku item : items) item.setSelected(!TextUtils.isEmpty(selectedUrl) && selectedUrl.equals(item.getUrl()));
    }

    private String getSelectedDanmakuUrl() {
        if (player == null || player.getDanmakus() == null) return "";
        for (Danmaku item : player.getDanmakus()) if (item != null && item.isSelected()) return item.getUrl();
        return "";
    }

    private void buildGroups(List<Danmaku> items) {
        groups.clear();
        for (Danmaku item : items) {
            String source = normalizeSource(item.getSourceName());
            if (!groups.containsKey(source)) groups.put(source, new ArrayList<>());
            groups.get(source).add(item);
        }
        selectedSource = chooseInitialSource();
    }

    private String chooseInitialSource() {
        for (Map.Entry<String, List<Danmaku>> entry : groups.entrySet()) {
            for (Danmaku item : entry.getValue()) if (item.isSelected()) return entry.getKey();
        }
        if (!groups.isEmpty()) return groups.keySet().iterator().next();
        return "";
    }

    private void renderSourceTabs() {
        sourceViews.clear();
        sourceTabs.removeAllViews();
        sourceScroller.setVisibility(groups.isEmpty() ? GONE : VISIBLE);
        int index = 0;
        for (String source : groups.keySet()) {
            MaterialTextView view = createSourceView(source);
            LinearLayout.LayoutParams params = createSourceParams(groups.size(), index++);
            sourceTabs.addView(view, params);
            sourceViews.add(view);
        }
        updateSourceTabs();
    }

    private LinearLayout.LayoutParams createSourceParams(int count, int index) {
        int height = dp(Util.isLeanback() ? 42 : 36);
        LinearLayout.LayoutParams params = count <= 3 ? new LinearLayout.LayoutParams(0, height, 1) : new LinearLayout.LayoutParams(dp(Util.isLeanback() ? 150 : 112), height);
        if (index > 0) params.setMarginStart(dp(Util.isLeanback() ? 10 : 8));
        return params;
    }

    private MaterialTextView createSourceView(String source) {
        MaterialTextView view = new MaterialTextView(requireContext());
        view.setText(displaySource(source));
        view.setTag(source);
        view.setGravity(Gravity.CENTER);
        view.setSingleLine(true);
        view.setEllipsize(TextUtils.TruncateAt.END);
        view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        view.setTextSize(com.xingchen.tv.theme.SkinSwap.isSubai() ? (Util.isLeanback() ? 13.5f : 11.5f) : (Util.isLeanback() ? 15 : 13));
        view.setTextColor(sourceTextColor());
        view.setBackground(sourceBackground());
        view.setClickable(true);
        view.setFocusable(true);
        view.setOnClickListener(this::onSourceClick);
        return view;
    }

    private void onSourceClick(View view) {
        Object tag = view.getTag();
        if (!(tag instanceof String source)) return;
        selectedSource = source;
        updateSourceTabs();
        showSourceItems();
        recycler.scrollToPosition(0);
        if (Util.isLeanback()) view.requestFocus();
    }

    private void updateSourceTabs() {
        for (MaterialTextView view : sourceViews) view.setSelected(TextUtils.equals(selectedSource, String.valueOf(view.getTag())));
    }

    private void showSourceItems() {
        adapter.clear();
        adapter.addAll(groups.get(selectedSource));
        recycler.setVisibility(adapter.getItemCount() == 0 ? GONE : VISIBLE);
    }

    private boolean focusResultGroup() {
        if (Util.isLeanback() && sourceScroller.getVisibility() == VISIBLE && !sourceViews.isEmpty()) {
            for (MaterialTextView view : sourceViews) if (view.isSelected()) return view.requestFocus();
            return sourceViews.get(0).requestFocus();
        }
        return recycler.requestFocus();
    }

    private void onError(Exception e) {
        if (!isAdded()) return;
        // 给用户看的只留本地化文案：底层网络异常原文多为英文技术串，
        // 换成统一的失败文案；原文只进调试日志，不直弹。
        String raw = e == null ? null : e.getMessage();
        String emptyText = getString(R.string.error_empty);
        String message = TextUtils.isEmpty(raw) || emptyText.equals(raw) ? emptyText : getString(R.string.danmaku_search_failed);
        if (SpiderDebug.isEnabled()) SpiderDebug.log("danmaku", "search dialog failed error=%s", String.valueOf(raw));
        empty.setText(message);
        hideProgress(true);
        Notify.show(message);
        if (hideKeyword) dismissAllowingStateLoss();
    }

    private String normalizeSource(String source) {
        if (TextUtils.isEmpty(source)) return "";
        return source.matches("[A-Za-z0-9_\\-]+") ? source.toUpperCase() : source;
    }

    private String displaySource(String source) {
        return TextUtils.isEmpty(source) || "默认".equals(source) ? getString(R.string.danmaku) : source;
    }

    private Drawable round(int color, int radius, int stroke) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        if (stroke != Color.TRANSPARENT) drawable.setStroke(dp(1), stroke);
        return drawable;
    }

    private Drawable buttonBackground(String focused, String normal, int radius) {
        GradientDrawable focusedDrawable = new GradientDrawable();
        focusedDrawable.setColor(Color.parseColor(focused));
        focusedDrawable.setCornerRadius(dp(radius));
        focusedDrawable.setStroke(dp(2), com.xingchen.tv.theme.SkinSwap.isSubai() ? Color.parseColor("#191A1D") : Color.WHITE);

        GradientDrawable normalDrawable = new GradientDrawable();
        normalDrawable.setColor(Color.parseColor(normal));
        normalDrawable.setCornerRadius(dp(radius));
        return new android.graphics.drawable.StateListDrawable() {{
            addState(new int[]{android.R.attr.state_focused}, focusedDrawable);
            addState(new int[]{}, normalDrawable);
        }};
    }

    private Drawable sourceBackground() {
        if (!com.xingchen.tv.theme.SkinSwap.isSubai()) {
            GradientDrawable selected = new GradientDrawable();
            selected.setColor(Color.parseColor("#FF1A73E8"));
            selected.setCornerRadius(dp(7));
            selected.setStroke(dp(1), Color.parseColor("#806FA8FF"));
            GradientDrawable focused = new GradientDrawable();
            focused.setColor(Color.parseColor("#663A7AFE"));
            focused.setCornerRadius(dp(7));
            focused.setStroke(dp(2), Color.WHITE);
            GradientDrawable normal = new GradientDrawable();
            normal.setColor(Color.parseColor("#2EFFFFFF"));
            normal.setCornerRadius(dp(7));
            normal.setStroke(dp(1), Color.parseColor("#24FFFFFF"));
            return new android.graphics.drawable.StateListDrawable() {{
                addState(new int[]{android.R.attr.state_focused, android.R.attr.state_selected}, focused);
                addState(new int[]{android.R.attr.state_selected}, selected);
                addState(new int[]{android.R.attr.state_focused}, focused);
                addState(new int[]{}, normal);
            }};
        }
        // 来源签换皮（B-01，与 DanmakuSearchInputDialog 签同口径）：选中/聚焦＝墨底，闲置＝闲置衬底＋发丝边
        GradientDrawable selected = new GradientDrawable();
        selected.setColor(Color.parseColor("#191A1D"));
        selected.setCornerRadius(dp(8));
        selected.setStroke(dp(1), Color.parseColor("#191A1D"));

        GradientDrawable focused = new GradientDrawable();
        focused.setColor(Color.parseColor("#191A1D"));
        focused.setCornerRadius(dp(8));
        focused.setStroke(dp(2), Color.parseColor("#191A1D"));

        GradientDrawable normal = new GradientDrawable();
        normal.setColor(Color.parseColor("#0D191A1D"));
        normal.setCornerRadius(dp(8));
        normal.setStroke(dp(1), Color.parseColor("#17191A1D"));

        return new android.graphics.drawable.StateListDrawable() {{
            addState(new int[]{android.R.attr.state_focused, android.R.attr.state_selected}, focused);
            addState(new int[]{android.R.attr.state_selected}, selected);
            addState(new int[]{android.R.attr.state_focused}, focused);
            addState(new int[]{}, normal);
        }};
    }

    private ColorStateList sourceTextColor() {
        return new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_selected}, new int[]{android.R.attr.state_focused}, new int[]{}},
                new int[]{Color.WHITE, Color.WHITE, Color.parseColor(com.xingchen.tv.theme.SkinSwap.isSubai() ? "#5F6267" : "#E6FFFFFF")});
    }

    @Override
    public void onResponse(@NonNull Call call, @NonNull Response response) {
        if (call != activeCall) return;
        try {
            String body = response.body() == null ? "" : response.body().string();
            List<Danmaku> items = DanmakuApi.arrayFrom(body);
            if (items.isEmpty()) throw new Exception(ResUtil.getString(R.string.error_empty));
            App.post(() -> onSuccess(items));
        } catch (Exception e) {
            App.post(() -> onError(e));
        }
    }

    @Override
    public void onFailure(@NonNull Call call, @NonNull IOException e) {
        if (call != activeCall) return;
        App.post(() -> onError(e));
    }

    private int dp(int value) {
        return ResUtil.dp2px(value);
    }

    private static final class ResultAdapter extends RecyclerView.Adapter<ResultAdapter.ViewHolder> {

        private final OnClickListener listener;
        private final List<Danmaku> items;

        private interface OnClickListener {

            void onItemClick(Danmaku item);
        }

        private ResultAdapter(OnClickListener listener) {
            this.listener = listener;
            this.items = new ArrayList<>();
        }

        private void clear() {
            int size = items.size();
            items.clear();
            if (size > 0) notifyItemRangeRemoved(0, size);
        }

        private void addAll(List<Danmaku> values) {
            if (values == null) return;
            int start = items.size();
            items.addAll(values);
            notifyItemRangeInserted(start, values.size());
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            MaterialTextView view = new MaterialTextView(parent.getContext());
            RecyclerView.LayoutParams params = new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(parent.getContext(), Util.isLeanback() ? 52 : 48));
            params.setMargins(0, 0, 0, dp(parent.getContext(), Util.isLeanback() ? 12 : 10));
            view.setLayoutParams(params);
            return new ViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            holder.bind(items.get(position));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        private final class ViewHolder extends RecyclerView.ViewHolder implements View.OnClickListener {

            private final MaterialTextView text;

            private ViewHolder(@NonNull MaterialTextView text) {
                super(text);
                this.text = text;
                this.text.setGravity(Gravity.CENTER_VERTICAL);
                this.text.setPadding(dp(text.getContext(), Util.isLeanback() ? 18 : 12), 0, dp(text.getContext(), Util.isLeanback() ? 18 : 12), 0);
                this.text.setSingleLine(true);
                this.text.setEllipsize(TextUtils.TruncateAt.MARQUEE);
                this.text.setTextSize(Util.isLeanback() ? 16 : 14);
                if (com.xingchen.tv.theme.SkinSwap.isSubai()) this.text.setTextColor(rowTextColor()); else this.text.setTextColor(Color.parseColor("#E6FFFFFF"));
                this.text.setClickable(true);
                this.text.setFocusable(true);
                this.text.setOnClickListener(this);
            }

            private void bind(Danmaku item) {
                text.setText(item.getName());
                text.setSelected(item.isSelected());
                text.setBackground(rowBackground(text.getContext(), item.isSelected()));
            }

            @Override
            public void onClick(View view) {
                int position = getBindingAdapterPosition();
                if (position == RecyclerView.NO_POSITION) return;
                listener.onItemClick(items.get(position));
            }
        }

        private static Drawable rowBackground(Context context, boolean selected) {
            if (com.xingchen.tv.theme.SkinSwap.isSubai()) {
                // 素白：结果行只换底衬——金线双框 xc_chip_twin_bg（state_selected 出两态，bind 已 setSelected）；
                // 行内字色 rowTextColor 一字不动（照节目单条目换双框的前例：只换底衬）。
                return androidx.core.content.ContextCompat.getDrawable(context, R.drawable.xc_chip_twin_bg);
            }
            GradientDrawable selectedDrawable = rowOld(Color.parseColor("#2E1A73E8"), Color.parseColor("#801A73E8"), context);
            GradientDrawable focusedDrawable = rowOld(Color.parseColor("#333A7AFE"), Color.WHITE, context);
            GradientDrawable normalDrawable = rowOld(Color.parseColor("#18FFFFFF"), Color.parseColor("#24FFFFFF"), context);
            return new android.graphics.drawable.StateListDrawable() {{
                addState(new int[]{android.R.attr.state_focused}, focusedDrawable);
                addState(new int[]{android.R.attr.state_selected}, selectedDrawable);
                addState(new int[]{}, normalDrawable);
            }};
        }

        private static ColorStateList rowTextColor() {
            return new ColorStateList(
                    new int[][]{new int[]{android.R.attr.state_focused}, new int[]{android.R.attr.state_selected}, new int[]{}},
                    new int[]{Color.WHITE, Color.parseColor("#191A1D"), Color.parseColor("#191A1D")});
        }

        private static GradientDrawable rowOld(int color, int stroke, Context context) {
            GradientDrawable drawable = new GradientDrawable();
            drawable.setColor(color);
            drawable.setCornerRadius(dp(context, 7));
            drawable.setStroke(dp(context, stroke == Color.WHITE ? 2 : 1), stroke);
            return drawable;
        }

        private static int dp(Context context, int value) {
            return Math.round(value * context.getResources().getDisplayMetrics().density);
        }
    }
}
