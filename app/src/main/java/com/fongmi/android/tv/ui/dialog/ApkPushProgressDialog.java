package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;

import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.fragment.app.FragmentManager;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.DialogApkPushProgressBinding;
import com.fongmi.android.tv.utils.FileUtil;
import com.fongmi.android.tv.utils.ResUtil;
import com.fongmi.android.tv.utils.Util;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

public final class ApkPushProgressDialog extends BaseAlertDialog {

    private static final String TAG = "apk_push_progress";

    private DialogApkPushProgressBinding binding;
    private Listener listener;
    private int progress = -1;
    private long bytes;
    private long total;
    private long speed;
    private long elapsed;

    public static ApkPushProgressDialog open(FragmentActivity activity, Listener listener) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return null;
        FragmentManager manager = activity.getSupportFragmentManager();
        if (manager.isStateSaved()) return null;
        Fragment fragment = manager.findFragmentByTag(TAG);
        ApkPushProgressDialog dialog;
        if (fragment instanceof ApkPushProgressDialog) {
            dialog = (ApkPushProgressDialog) fragment;
        } else {
            dialog = new ApkPushProgressDialog();
            dialog.show(manager, TAG);
        }
        dialog.listener = listener;
        return dialog;
    }

    public static void dismiss(FragmentActivity activity) {
        if (activity == null) return;
        Fragment fragment = activity.getSupportFragmentManager().findFragmentByTag(TAG);
        if (fragment instanceof ApkPushProgressDialog) ((ApkPushProgressDialog) fragment).dismissAllowingStateLoss();
    }

    @Override
    protected ViewBinding getBinding() {
        return binding = DialogApkPushProgressBinding.inflate(getLayoutInflater());
    }

    @Override
    protected MaterialAlertDialogBuilder getBuilder() {
        return new MaterialAlertDialogBuilder(requireActivity(), R.style.ThemeOverlay_WebHTV_LightDialog).setView(getBinding().getRoot()).setCancelable(false);
    }

    @Override
    protected void initView() {
        // 素白面：本框自有浅面板＋墨字在两皮同形，素白只把框面换 xc_dlg_frame_subai（SkinSwap.dialogFrame，磨砂空转、原面板一字不动）；字底两皮自洽，不另翻色。
        com.xingchen.tv.theme.SkinSwap.dialogFrame(binding.getRoot());
        // 素白支进度条补墨 tint（金框批，照 BackupProgressDialog 分皮落法：progress＋indeterminate 两 tint 同落；磨砂不落）。
        if (com.xingchen.tv.theme.SkinSwap.isSubai()) {
            android.content.res.ColorStateList ink = android.content.res.ColorStateList.valueOf(0xFF191A1D);
            binding.progress.setProgressTintList(ink);
            binding.progress.setIndeterminateTintList(ink);
        }
        binding.progress.setMax(100);
        render();
    }

    @Override
    protected void initEvent() {
        binding.cancel.setOnClickListener(view -> {
            binding.cancel.setEnabled(false);
            if (listener != null) listener.onCancel();
        });
    }

    @Override
    @NonNull
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        Dialog dialog = super.onCreateDialog(savedInstanceState);
        // 摆位在 show 之前落定（原 onStart 里 configureWindow 是出框后改宽高，会动一下）
        configureWindow(dialog);
        return dialog;
    }

    public void onStart() {
        super.onStart();
        setCancelable(false);
        if (getDialog() != null) getDialog().setCanceledOnTouchOutside(false);
        binding.cancel.requestFocus();
    }

    @Override
    public void onDestroyView() {
        binding = null;
        super.onDestroyView();
    }

    public void setProgress(int progress, long bytes, long total, long speed, long elapsed) {
        this.progress = progress;
        this.bytes = Math.max(0, bytes);
        this.total = total;
        this.speed = Math.max(0, speed);
        this.elapsed = Math.max(0, elapsed);
        render();
    }

    private void render() {
        if (binding == null) return;
        boolean indeterminate = progress < 0 || total <= 0;
        int value = Math.max(0, Math.min(100, progress));
        binding.progress.setIndeterminate(indeterminate);
        if (!indeterminate) binding.progress.setProgress(value);
        binding.progressText.setText(getProgressText(indeterminate, value));
        binding.cancel.setEnabled(true);
    }

    private String getProgressText(boolean indeterminate, int value) {
        String sizeText;
        if (!indeterminate) {
            sizeText = getString(R.string.apk_push_url_progress_known, value, FileUtil.byteCountToDisplaySize(bytes), FileUtil.byteCountToDisplaySize(total));
        } else {
            sizeText = getString(R.string.apk_push_url_progress_unknown, FileUtil.byteCountToDisplaySize(bytes));
        }
        if (speed <= 0 || elapsed <= 0) return sizeText;
        String speedText = FileUtil.byteCountToDisplaySize(speed);
        String elapsedText = formatDuration(elapsed);
        if (!indeterminate && total > bytes) {
            long remaining = Math.max(0, total - bytes) * 1000 / speed;
            return sizeText + "\n" + getString(R.string.apk_push_url_progress_detail_remaining, speedText, formatDuration(remaining), elapsedText);
        }
        return sizeText + "\n" + getString(R.string.apk_push_url_progress_detail, speedText, elapsedText);
    }

    private String formatDuration(long time) {
        String text = Util.timeMs(Math.max(0, time));
        return TextUtils.isEmpty(text) ? "00:00" : text;
    }

    private void configureWindow(Dialog dialog) {
        Window window = dialog == null ? null : dialog.getWindow();
        if (window == null) return;
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        WindowManager.LayoutParams params = window.getAttributes();
        // 居中框宽高写死（W3 件7）：宽 259dp＝公式换算（原式 min(720dp, 屏宽×0.72) 再与
        // 屏宽−32dp 取小，360dp 竖屏：0.72×360＝259.2→259，且 259＜328 故取 259）；
        // 高 316dp＝内容实测上限求和——根上下内距 26+24＋标题行 24（20sp）＋提示 84
        // （上距 8＋14sp 四行 76，行高 17＋行距 2；终宽 259 内容区 203dp 下英/中文案最多四行）
        // ＋进度文 66（上距 22＋15sp 两行 44，行高 18＋行距 4；已知形态恒带详情第二行）
        // ＋进度条 20（上距 12＋高 8）＋取消钮 72（上距 24＋钮 48）；显式 Gravity.CENTER
        // （原无 gravity、靠窗默认居中），show 之前已在 onCreateDialog 落定。
        params.width = ResUtil.dp2px(259);
        params.height = ResUtil.dp2px(316);
        params.gravity = Gravity.CENTER;
        window.setAttributes(params);
        window.setLayout(params.width, params.height);
    }

    public interface Listener {

        void onCancel();
    }
}
