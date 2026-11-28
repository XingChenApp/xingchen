package com.fongmi.android.tv.ui.dialog;

import static android.view.View.GONE;
import static android.view.View.VISIBLE;

import android.app.Dialog;
import android.content.DialogInterface;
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
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.media3.common.C;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.player.PlayerManager;
import com.fongmi.android.tv.setting.SubtitleSetting;
import com.fongmi.android.tv.subtitle.ShieldBypass;
import com.fongmi.android.tv.subtitle.ShooterProvider;
import com.fongmi.android.tv.subtitle.SubtitleInfo;
import com.fongmi.android.tv.subtitle.SubtitleManager;
import com.fongmi.android.tv.ui.custom.CustomRecyclerView;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.ResUtil;
import com.fongmi.android.tv.utils.Util;
import com.google.android.material.progressindicator.CircularProgressIndicator;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textview.MaterialTextView;

import java.util.ArrayList;
import java.util.List;

/**
 * 字幕搜索：输入片名 -> 四字幕源搜索 -> 选结果下载并加载到播放器。
 * 框体与内体走统一落码新皮（SkinSwap.dialogFrame＋墨/金口径，七面工单 B-03）。
 */
public final class SubtitleSearchDialog extends DialogFragment {

    private final ResultAdapter adapter;
    private TextInputEditText keywordView;
    private MaterialTextView searchView;
    private LinearLayout searchRow;
    private CustomRecyclerView recycler;
    private CircularProgressIndicator progress;
    private TextView empty;
    private LinearLayout statusRow;
    private PlayerManager player;
    private CharSequence keyword;
    private boolean restoreParent;
    private List<SubtitleInfo> results = new ArrayList<>();

    public static SubtitleSearchDialog create() {
        return new SubtitleSearchDialog();
    }

    public SubtitleSearchDialog() {
        this.adapter = new ResultAdapter(this::onItemClick);
    }

    public SubtitleSearchDialog player(PlayerManager player) {
        this.player = player;
        return this;
    }

    public SubtitleSearchDialog restoreParent(boolean restoreParent) {
        this.restoreParent = restoreParent;
        return this;
    }

    public SubtitleSearchDialog keyword(CharSequence keyword) {
        this.keyword = keyword;
        return this;
    }

    public void show(FragmentActivity activity) {
        for (Fragment f : activity.getSupportFragmentManager().getFragments()) if (f instanceof SubtitleSearchDialog) return;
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
            Util.showKeyboard(keywordView);
        });
        // 摆位在 show 之前落定（原 onStart 里改宽是出框后再定，会动一下）；本体高已按 C1 钉死批写死 410dp（见 applyWindow）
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
        params.width = landscape ? Math.min((int) (metrics.widthPixels * 0.76f), dp(920)) : Math.min(metrics.widthPixels - dp(32), dp(560));
        // 本体高写死 410dp（C1 钉死批，只钉高、宽不动：内距 22+24＋标题 28＋搜索行 16+44＋结果区 16＋列表 maxHeight 260，列表内滚；空态恒高为已知代价）
        params.height = dp(410);
        // 居中显式落（W4b 项15）：原先只设宽高、居中靠窗默认重力——明写 CENTER，位置不变。
        params.gravity = Gravity.CENTER;
        window.setAttributes(params);
    }

    @Override
    public void onDismiss(@NonNull DialogInterface dialog) {
        super.onDismiss(dialog);
        FragmentActivity activity = getActivity();
        if (!restoreParent || activity == null || activity.isFinishing()) return;
        TrackDialog.create().player(player).type(C.TRACK_TYPE_TEXT).show(activity);
    }

    private LinearLayout createContentView() {
        LinearLayout root = new LinearLayout(requireContext());
        root.setOrientation(LinearLayout.VERTICAL);
        // 内距按 §3 取 12/14/14；根底原深色自绘已摘除、由 onCreateDialog 的 SkinSwap.dialogFrame 接管
        if (com.xingchen.tv.theme.SkinSwap.isSubai()) root.setPadding(dp(14), dp(12), dp(14), dp(14));
        else { root.setPadding(dp(24), dp(22), dp(24), dp(24)); root.setBackground(round(Color.parseColor("#F226282C"), 10, Color.TRANSPARENT)); } // 磨砂＝b2fbac5e5 基线内距＋深底自绘（dialogFrame 磨砂空转）
        MaterialTextView title = new MaterialTextView(requireContext());
        title.setText(getString(R.string.play_track_text) + getString(R.string.play_search));
        title.setTextColor(com.xingchen.tv.theme.SkinSwap.isSubai() ? Color.parseColor("#191A1D") : Color.WHITE);
        title.setTextSize(com.xingchen.tv.theme.SkinSwap.isSubai() ? 14 : 18);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(title, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(28)));
        root.addView(createSearchRow(), createTopParams(16));
        root.addView(createResultFrame(), createTopParams(16));
        return root;
    }

    private LinearLayout createSearchRow() {
        searchView = new MaterialTextView(requireContext());
        searchView.setText(R.string.play_search);
        searchView.setTextColor(Color.WHITE);
        searchView.setTextSize(com.xingchen.tv.theme.SkinSwap.isSubai() ? 13 : 14);
        searchView.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        searchView.setGravity(Gravity.CENTER);
        searchView.setClickable(true);
        searchView.setFocusable(true);
        searchView.setBackground(com.xingchen.tv.theme.SkinSwap.isSubai() ? round(Color.parseColor("#191A1D"), 10, Color.TRANSPARENT) : round(Color.parseColor("#CC1A73E8"), 7, Color.TRANSPARENT));
        keywordView.setId(View.generateViewId());

        LinearLayout row = new LinearLayout(requireContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams keywordParams = new LinearLayout.LayoutParams(0, dp(44), 1);
        row.addView(keywordView, keywordParams);
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(dp(92), dp(44));
        actionParams.setMarginStart(dp(10));
        row.addView(searchView, actionParams);
        return searchRow = row;
    }

    private TextInputEditText createKeywordView() {
        TextInputEditText edit = new TextInputEditText(requireContext());
        edit.setSingleLine(true);
        edit.setMaxLines(1);
        edit.setInputType(InputType.TYPE_CLASS_TEXT);
        edit.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        edit.setTextColor(com.xingchen.tv.theme.SkinSwap.isSubai() ? Color.parseColor("#191A1D") : Color.WHITE);
        edit.setHintTextColor(Color.parseColor(com.xingchen.tv.theme.SkinSwap.isSubai() ? "#8B8E94" : "#99FFFFFF"));
        edit.setTextSize(com.xingchen.tv.theme.SkinSwap.isSubai() ? 13 : 14);
        edit.setHint(R.string.search_keyword);
        edit.setPadding(dp(com.xingchen.tv.theme.SkinSwap.isSubai() ? 12 : 14), 0, dp(com.xingchen.tv.theme.SkinSwap.isSubai() ? 12 : 14), 0);
        if (com.xingchen.tv.theme.SkinSwap.isSubai()) { edit.setBackgroundResource(R.drawable.xc_dlg_input_bg); edit.setForeground(androidx.core.content.ContextCompat.getDrawable(requireContext(), R.drawable.xc_search_rings_r9)); } else edit.setBackground(round(Color.parseColor("#263A3C41"), 9, Color.parseColor("#33FFFFFF")));
        return edit;
    }

    private FrameLayout createResultFrame() {
        FrameLayout frame = new FrameLayout(requireContext());

        progress = new CircularProgressIndicator(requireContext());
        progress.setIndeterminate(true);
        progress.setIndicatorColor(Color.parseColor(com.xingchen.tv.theme.SkinSwap.isSubai() ? "#B8862E" : "#E6FFFFFF"));
        progress.setIndicatorSize(dp(32));
        progress.setTrackThickness(dp(2));
        progress.setVisibility(GONE);
        FrameLayout.LayoutParams progressParams = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        progressParams.setMargins(0, dp(24), 0, dp(24));
        frame.addView(progress, progressParams);

        empty = new TextView(requireContext());
        empty.setGravity(Gravity.CENTER);
        empty.setText(R.string.error_empty);
        empty.setTextColor(Color.parseColor(com.xingchen.tv.theme.SkinSwap.isSubai() ? "#8B8E94" : "#99FFFFFF"));
        empty.setTextSize(com.xingchen.tv.theme.SkinSwap.isSubai() ? 12.5f : 14);
        empty.setVisibility(GONE);
        frame.addView(empty, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, dp(72), Gravity.CENTER));

        statusRow = new LinearLayout(requireContext());
        statusRow.setOrientation(LinearLayout.HORIZONTAL);
        statusRow.setGravity(Gravity.CENTER);
        statusRow.setVisibility(GONE);
        FrameLayout.LayoutParams statusParams = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        statusParams.setMargins(0, dp(16), 0, dp(16));
        frame.addView(statusRow, statusParams);

        recycler = new CustomRecyclerView(requireContext());
        recycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        recycler.setItemAnimator(null);
        recycler.setHasFixedSize(false);
        recycler.setMaxHeight(dp(260));
        recycler.setAdapter(adapter);
        recycler.setVisibility(GONE);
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
        searchView.setOnClickListener(view -> {
            if (!getKeywordText().isEmpty()) search();
        });
    }

    private void onItemClick(int position) {
        if (position < 0 || position >= results.size()) return;
        SubtitleInfo info = results.get(position);
        showProgress();
        SubtitleManager.downloadAndApply(info, player, file -> {
            if (file != null) {
                restoreParent = false;
                Notify.show("字幕已加载");
                dismissAllowingStateLoss();
            } else {
                hideProgress(false);
                Notify.show("下载失败，换一个试试");
            }
        });
    }

    private void showProgress() {
        adapter.clear();
        empty.setVisibility(GONE);
        empty.setOnClickListener(null);
        statusRow.setVisibility(GONE);
        recycler.setVisibility(GONE);
        progress.setVisibility(VISIBLE);
    }

    private void hideProgress(boolean emptyResult) {
        progress.setVisibility(GONE);
        recycler.setVisibility(emptyResult ? GONE : VISIBLE);
        statusRow.setVisibility(GONE);
        empty.setVisibility(emptyResult ? VISIBLE : GONE);
        if (emptyResult) {
            empty.setText(R.string.error_empty);
            empty.setOnClickListener(null);
        }
    }

    private void search() {
        showProgress();
        Util.hideKeyboard(keywordView);
        SubtitleManager.search(getKeywordText(), items -> {
            results = items == null ? new ArrayList<>() : items;
            adapter.setItems(results);
            if (results.isEmpty()) showSourceStatus();
            else hideProgress(false);
        });
    }

    /** 空态：四个字幕源横排显示，每行独立可点击（过验证 / 填 Token / 填 Key） */
    private void showSourceStatus() {
        progress.setVisibility(GONE);
        recycler.setVisibility(GONE);
        empty.setVisibility(GONE);
        statusRow.setVisibility(VISIBLE);
        statusRow.removeAllViews();
        List<String> blocked = ShieldBypass.getBlocked();
        String[] ids = {"subhd", "shooter", "zimuku", "opensubtitles"};
        for (String id : ids) {
            statusRow.addView(createSourceItem(id, blocked));
        }
    }

    private View createSourceItem(String id, List<String> blocked) {
        LinearLayout item = new LinearLayout(requireContext());
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER);
        item.setPadding(dp(8), dp(10), dp(8), dp(10));
        item.setBackground(com.xingchen.tv.theme.SkinSwap.isSubai() ? round(Color.parseColor("#0D191A1D"), 8, Color.parseColor("#17191A1D")) : round(Color.parseColor("#18FFFFFF"), 8, Color.parseColor("#24FFFFFF")));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        params.setMarginStart(dp(4));
        params.setMarginEnd(dp(4));
        item.setLayoutParams(params);

        MaterialTextView nameView = new MaterialTextView(requireContext());
        nameView.setText(ShieldBypass.providerName(id));
        nameView.setTextColor(com.xingchen.tv.theme.SkinSwap.isSubai() ? Color.parseColor("#191A1D") : Color.WHITE);
        nameView.setTextSize(13);
        nameView.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        nameView.setGravity(Gravity.CENTER);
        item.addView(nameView);

        MaterialTextView statusView = new MaterialTextView(requireContext());
        statusView.setText(statusOf(id, blocked));
        statusView.setTextColor(Color.parseColor(com.xingchen.tv.theme.SkinSwap.isSubai() ? "#5F6267" : "#99FFFFFF"));
        statusView.setTextSize(11);
        statusView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        statusParams.topMargin = dp(4);
        item.addView(statusView, statusParams);

        Runnable action = actionOf(id, blocked);
        if (action != null) {
            item.setClickable(true);
            item.setFocusable(true);
            item.setOnClickListener(v -> action.run());
        }
        return item;
    }

    /** 每行独立的点击动作，无动作返回 null（不可点） */
    private Runnable actionOf(String id, List<String> blocked) {
        if (blocked.contains(id)) return () -> openShieldVerify(id);
        if (!SubtitleSetting.isSrcEnabled(id)) return null;
        if ("shooter".equals(id) && ShooterProvider.needsToken()) return this::showAssrtTokenInput;
        if ("opensubtitles".equals(id) && TextUtils.isEmpty(SubtitleSetting.getOpenSubtitlesKey())) return this::showOpenSubtitlesKeyInput;
        return null;
    }

    private String statusOf(String id, List<String> blocked) {
        if (blocked.contains(id)) return "需要过验证（点击验证）";
        if (!SubtitleSetting.isSrcEnabled(id)) return "已关闭";
        if ("shooter".equals(id) && ShooterProvider.needsToken()) return "未填写 Token（点击填写）";
        if ("opensubtitles".equals(id) && TextUtils.isEmpty(SubtitleSetting.getOpenSubtitlesKey())) return "未填写 Key（点击填写）";
        return "无结果";
    }

    /** 射手网 Token 输入：毛玻璃弹窗 + 黄色保存按钮，保存后自动重试 */
    private void showAssrtTokenInput() {
        FragmentActivity activity = getActivity();
        if (activity == null) return;
        android.view.View view = android.view.LayoutInflater.from(activity).inflate(R.layout.dialog_assrt_token, null);
        android.widget.EditText input = view.findViewById(R.id.et_token);
        input.setText(SubtitleSetting.getAssrtToken());
        android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(activity).setView(view).create();
        view.findViewById(R.id.btn_cancel).setOnClickListener(v -> dialog.dismiss());
        view.findViewById(R.id.btn_save).setOnClickListener(v -> {
            SubtitleSetting.putAssrtToken(input.getText().toString());
            Notify.show("已保存");
            dialog.dismiss();
            search();
        });
        // 定版在 show 之前（W4b 项14/15）：原 show 后才改宽——首帧系统宽出框再缩。
        // 现 show 前一次落定：宽维持基线 88% 屏宽（两皮同值、形态不动），高按终宽
        // 实测窗面后写死（题＋输入行＋钮排，内容恒定＝短框定高），居中显式落。
        Window window = dialog.getWindow();
        if (window != null) {
            window.setWindowAnimations(R.style.HkDialogFade); // 统一淡入淡出 200ms
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            WindowManager.LayoutParams params = window.getAttributes();
            params.width = (int) (getResources().getDisplayMetrics().widthPixels * 0.88f);
            android.view.View decor = window.getDecorView();
            if (decor != null) {
                decor.measure(android.view.View.MeasureSpec.makeMeasureSpec(params.width, android.view.View.MeasureSpec.EXACTLY),
                        android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED));
                if (decor.getMeasuredHeight() > 0) params.height = decor.getMeasuredHeight();
            }
            params.gravity = Gravity.CENTER;
            window.setAttributes(params);
        }
        dialog.show();
    }

    /** OpenSubtitles Key 输入：仿照射手 Token 弹窗，保存后自动重试 */
    private void showOpenSubtitlesKeyInput() {
        FragmentActivity activity = getActivity();
        if (activity == null) return;
        android.view.View view = android.view.LayoutInflater.from(activity).inflate(R.layout.dialog_opensubtitles_key, null);
        android.widget.EditText input = view.findViewById(R.id.et_token);
        input.setText(SubtitleSetting.getOpenSubtitlesKey());
        android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(activity).setView(view).create();
        view.findViewById(R.id.btn_cancel).setOnClickListener(v -> dialog.dismiss());
        view.findViewById(R.id.btn_save).setOnClickListener(v -> {
            SubtitleSetting.putOpenSubtitlesKey(input.getText().toString());
            Notify.show("已保存");
            dialog.dismiss();
            search();
        });
        // 定版在 show 之前（W4b 项14/15）：原 show 后才改宽——首帧系统宽出框再缩。
        // 现 show 前一次落定：宽维持基线 88% 屏宽（两皮同值、形态不动），高按终宽
        // 实测窗面后写死（题＋输入行＋钮排，内容恒定＝短框定高），居中显式落。
        Window window = dialog.getWindow();
        if (window != null) {
            window.setWindowAnimations(R.style.HkDialogFade); // 统一淡入淡出 200ms
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            WindowManager.LayoutParams params = window.getAttributes();
            params.width = (int) (getResources().getDisplayMetrics().widthPixels * 0.88f);
            android.view.View decor = window.getDecorView();
            if (decor != null) {
                decor.measure(android.view.View.MeasureSpec.makeMeasureSpec(params.width, android.view.View.MeasureSpec.EXACTLY),
                        android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED));
                if (decor.getMeasuredHeight() > 0) params.height = decor.getMeasuredHeight();
            }
            params.gravity = Gravity.CENTER;
            window.setAttributes(params);
        }
        dialog.show();
    }

    private void openShieldVerify(String providerId) {
        FragmentActivity activity = getActivity();
        if (activity == null) return;
        ShieldWebViewDialog.create().provider(providerId).listener(this::search).show(activity);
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

    private Drawable round(int color, int radius, int stroke) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        if (stroke != Color.TRANSPARENT) drawable.setStroke(dp(1), stroke);
        return drawable;
    }

    private int dp(int value) {
        return ResUtil.dp2px(value);
    }

    private static final class ResultAdapter extends RecyclerView.Adapter<ResultAdapter.ViewHolder> {

        private final OnClickListener listener;
        private final List<SubtitleInfo> items = new ArrayList<>();

        private interface OnClickListener {
            void onItemClick(int position);
        }

        private ResultAdapter(OnClickListener listener) {
            this.listener = listener;
        }

        private void clear() {
            int size = items.size();
            items.clear();
            if (size > 0) notifyItemRangeRemoved(0, size);
        }

        private void setItems(List<SubtitleInfo> values) {
            clear();
            if (values == null) return;
            items.addAll(values);
            notifyItemRangeInserted(0, items.size());
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            MaterialTextView view = new MaterialTextView(parent.getContext());
            float density = parent.getContext().getResources().getDisplayMetrics().density;
            RecyclerView.LayoutParams params = new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.round(48 * density));
            params.setMargins(0, 0, 0, Math.round(10 * density));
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
                float density = text.getContext().getResources().getDisplayMetrics().density;
                this.text.setGravity(Gravity.CENTER_VERTICAL);
                this.text.setPadding(Math.round(12 * density), 0, Math.round(12 * density), 0);
                this.text.setSingleLine(true);
                this.text.setEllipsize(TextUtils.TruncateAt.END);
                this.text.setTextSize(14);
                this.text.setTextColor(Color.parseColor(com.xingchen.tv.theme.SkinSwap.isSubai() ? "#191A1D" : "#E6FFFFFF"));
                this.text.setBackground(rowBackground());
                this.text.setOnClickListener(this);
            }

            private void bind(SubtitleInfo info) {
                text.setText(info.getName() + " [" + info.getLang() + "]");
            }

            @Override
            public void onClick(View view) {
                int position = getBindingAdapterPosition();
                if (position == RecyclerView.NO_POSITION) return;
                listener.onItemClick(position);
            }

            private Drawable rowBackground() {
                float density = text.getContext().getResources().getDisplayMetrics().density;
                GradientDrawable normal = new GradientDrawable();
                normal.setColor(Color.parseColor(com.xingchen.tv.theme.SkinSwap.isSubai() ? "#0D191A1D" : "#18FFFFFF"));
                normal.setCornerRadius(Math.round((com.xingchen.tv.theme.SkinSwap.isSubai() ? 8 : 7) * density));
                normal.setStroke(Math.round(1 * density), Color.parseColor(com.xingchen.tv.theme.SkinSwap.isSubai() ? "#17191A1D" : "#24FFFFFF"));
                return normal;
            }
        }
    }
}
