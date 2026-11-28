package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ProgressBar;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.LinearLayoutCompat;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentManager;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.utils.FileUtil;
import com.fongmi.android.tv.utils.ResUtil;
import com.google.android.material.textview.MaterialTextView;

public final class BackupProgressDialog extends DialogFragment {

    private String title = "";
    private String stage = "准备中";
    private int percent;
    private long bytes;
    private long total;
    private ProgressBar progress;
    private MaterialTextView detail;
    private MaterialTextView action;
    private boolean failed;
    private String failMessage = "";

    public static BackupProgressDialog open(FragmentManager manager, String title) {
        BackupProgressDialog dialog = new BackupProgressDialog();
        dialog.title = title == null ? "" : title;
        dialog.setCancelable(false);
        // 调用方含恢复流程的异步完成链：状态已保存时 show() 必抛
        // IllegalStateException。跳过开窗只回实例——备份/恢复照常走完，
        // update/finish 对未开窗实例都是安全空转，不为进度窗崩掉整条链。
        // （调用方都不判空，这里不许改成回 null 把崩点挪到调用方。）
        if (manager != null && !manager.isStateSaved()) dialog.show(manager, BackupProgressDialog.class.getSimpleName());
        return dialog;
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        Dialog dialog = new Dialog(requireContext());
        if (dialog.getWindow() != null) dialog.getWindow().setWindowAnimations(R.style.HkDialogFade); // 统一淡入淡出 200ms
        boolean subai = com.xingchen.tv.theme.SkinSwap.isSubai();
        LinearLayoutCompat root = new LinearLayoutCompat(requireContext());
        root.setOrientation(LinearLayoutCompat.VERTICAL);
        root.setPadding(dp(20), dp(18), dp(20), dp(18));
        // 磨砂支深灰老面原样（定案口径）：深灰底＋白字，文字与底的对比照旧看得清。
        // 素白支照 AboutDialog 已落定式：SkinSwap.dialogFrame 浅面（xc_dlg_frame_subai）
        // ＋题/正文翻墨，只换皮、不动结构与尺寸口径。
        if (subai) {
            com.xingchen.tv.theme.SkinSwap.dialogFrame(root);
        } else {
            GradientDrawable background = new GradientDrawable();
            background.setColor(Color.parseColor("#2E2E2E"));
            background.setCornerRadius(dp(14));
            root.setBackground(background);
        }

        MaterialTextView heading = text(title, 18, subai ? Color.parseColor("#191A1D") : Color.WHITE);
        heading.setGravity(Gravity.START);
        root.addView(heading, new LinearLayoutCompat.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        progress = new ProgressBar(requireContext(), null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        if (subai) {
            // 素白支进度条翻墨：浅面上默认主题色对比不稳，照素白框面件的墨口径落 tint；磨砂不落、原样。
            progress.setProgressTintList(android.content.res.ColorStateList.valueOf(Color.parseColor("#191A1D")));
            progress.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(Color.parseColor("#191A1D")));
        }
        LinearLayoutCompat.LayoutParams progressParams = new LinearLayoutCompat.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(6));
        progressParams.topMargin = dp(16);
        root.addView(progress, progressParams);

        detail = text("", 13, subai ? Color.parseColor("#5F6267") : Color.parseColor("#C8C8C8"));
        LinearLayoutCompat.LayoutParams detailParams = new LinearLayoutCompat.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        detailParams.topMargin = dp(10);
        root.addView(detail, detailParams);

        // 失败确认钮（照 PatchDialog 终局报错态）：进行中 GONE、无钮不可关（维持现行）；
        // fail() 后才现身，文案「知道了」，点之关框。字色随本框标题色，不引新色。
        action = text("知道了", 14, subai ? Color.parseColor("#191A1D") : Color.WHITE);
        action.setGravity(Gravity.CENTER);
        action.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        action.setPadding(0, dp(10), 0, dp(10));
        action.setClickable(true);
        action.setFocusable(true);
        action.setVisibility(View.GONE);
        action.setOnClickListener(v -> {
            if (isAdded()) dismissAllowingStateLoss();
        });
        LinearLayoutCompat.LayoutParams actionParams = new LinearLayoutCompat.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actionParams.topMargin = dp(14);
        root.addView(action, actionParams);
        render();
        // fail() 若赶在建框前到达，建框后在此补显报错态，不丢。
        if (failed) renderFail();

        dialog.setContentView(root);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
            // 摆位在 show 之前落定（原 onStart 里改宽是出框后再定尺寸，会动一下）。
            // 宽钉死（两皮同尺寸）：公式换算值——原式 min(屏宽−40dp, 480dp)
            // 按屏宽 360dp 换算＝320dp；高恢复 HEAD 原形 WRAP_CONTENT——内容长高窗跟着长
            // （HEAD 落在 onStart，本件现行无 onStart、落在此处 setAttributes 同段，值与语义同、仅位置异）。
            WindowManager.LayoutParams params = window.getAttributes();
            params.width = dp(320);
            params.height = WindowManager.LayoutParams.WRAP_CONTENT;
            params.gravity = Gravity.CENTER;
            window.setAttributes(params);
        }
        return dialog;
    }

    public void update(String stage, int percent, long bytes, long total) {
        this.stage = stage == null ? "" : stage;
        this.percent = Math.max(0, Math.min(100, percent));
        this.bytes = Math.max(0, bytes);
        this.total = Math.max(0, total);
        App.post(this::render);
    }

    public void finish() {
        // 失败终局态不许被 finish 关掉：报错框只能由用户点「知道了」关（PatchDialog 终局旗同义）。
        if (failed) return;
        // 未开窗（状态已保存被跳过）或已脱离宿主时无窗可关，直接收工。
        if (!isAdded()) return;
        App.post(() -> {
            if (isAdded() && !failed) dismissAllowingStateLoss();
        });
    }

    // 失败终局（照 PatchDialog 原地转报错态）：不关框，进度条摘掉，
    // detail 原地改显「恢复失败＋原因」，确认钮现身等用户点关。
    // 未开窗实例（状态已保存被跳过）安全空转，照本框既有口径。
    public void fail(String message) {
        failed = true;
        failMessage = message == null ? "" : message;
        if (!isAdded()) return;
        App.post(this::renderFail);
    }

    private void renderFail() {
        if (progress == null || detail == null || action == null) return;
        if (!failed) return;
        progress.setVisibility(View.GONE);
        boolean subai = com.xingchen.tv.theme.SkinSwap.isSubai();
        // 失败色随皮取本皮先例：素白浅面 #B3261E（PatchDialog/ModuleDialog 同值）；
        // 磨砂深面 #FF8A80（MusicPlaylistImportDialog 深面报错同值，#B3261E 在深底看不清）。
        detail.setTextColor(Color.parseColor(subai ? "#B3261E" : "#FF8A80"));
        detail.setText(failMessage.isEmpty() ? "恢复失败" : "恢复失败\n" + failMessage);
        action.setVisibility(View.VISIBLE);
    }

    private void render() {
        if (progress == null || detail == null) return;
        // 终局后迟到的进度刷新不许把报错盖回去。
        if (failed) return;
        progress.setIndeterminate(percent <= 0);
        if (percent > 0) progress.setProgress(percent);
        String size = total > 0
                ? FileUtil.byteCountToDisplaySize(bytes) + " / " + FileUtil.byteCountToDisplaySize(total)
                : bytes > 0 ? FileUtil.byteCountToDisplaySize(bytes) : "";
        String value = percent > 0 ? percent + "%" : "";
        if (!size.isEmpty()) value = value.isEmpty() ? size : value + " · " + size;
        detail.setText(value.isEmpty() ? stage : stage + "\n" + value);
    }

    private MaterialTextView text(String value, int size, int color) {
        MaterialTextView view = new MaterialTextView(requireContext());
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setLineSpacing(0, 1.1f);
        return view;
    }

    private int dp(int value) {
        return ResUtil.dp2px(value);
    }
}
