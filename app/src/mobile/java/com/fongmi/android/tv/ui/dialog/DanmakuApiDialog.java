package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.DialogUaBinding;
import com.fongmi.android.tv.impl.DanmakuListener;
import com.fongmi.android.tv.setting.DanmakuSetting;
import com.fongmi.android.tv.utils.ResUtil;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

public class DanmakuApiDialog extends BaseAlertDialog {

    private DialogUaBinding binding;

    public static void show(Fragment fragment) {
        new DanmakuApiDialog().show(fragment.getChildFragmentManager(), null);
    }

    @Override
    protected ViewBinding getBinding() {
        return binding = DialogUaBinding.inflate(getLayoutInflater());
    }

    @Override
    protected MaterialAlertDialogBuilder getBuilder() {
        return new MaterialAlertDialogBuilder(requireActivity(), R.style.ThemeOverlay_WebHTV_LightDialog).setTitle(R.string.danmaku_api).setView(getBinding().getRoot()).setPositiveButton(R.string.dialog_positive, this::onPositive).setNegativeButton(R.string.dialog_negative, null);
    }

    @Override
    @NonNull
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        Dialog dialog = super.onCreateDialog(savedInstanceState);
        // 居中框宽高写死（W3 件6，两皮同尺寸、框面不动）：宽 320dp 钉死（全 App 居中框定值）；
        // 高 190dp＝内容实测求和——Material3 框体（material-1.14.0 的 m3_alert_dialog 原文量得）
        // 标题区 50（面板上距 18＋标题行高 32）＋自家内容区 72（dialog_ua 根上距 16＋
        // TextInputLayout 标准高 56）＋钮行区 68（面板上距 14＋钮高 40＋下距 14）；
        // 显式 Gravity.CENTER，show 之前对本地 dialog 落定。
        if (dialog.getWindow() != null) {
            WindowManager.LayoutParams params = dialog.getWindow().getAttributes();
            params.width = ResUtil.dp2px(320);
            params.height = ResUtil.dp2px(190);
            params.gravity = Gravity.CENTER;
            dialog.getWindow().setAttributes(params);
        }
        return dialog;
    }

    @Override
    protected void initView() {
        // 弹窗框换皮：素白＝xc_dlg_frame_subai（SkinSwap.dialogFrame）；磨砂空转。与 UaDialog 共用 dialog_ua 内容面，输入框墨字两皮自洽，不另翻色。
        com.xingchen.tv.theme.SkinSwap.dialogFrame(binding.getRoot());
        String text;
        binding.text.setText(text = DanmakuSetting.getEffectiveApiUrl());
        binding.text.setSelection(TextUtils.isEmpty(text) ? 0 : text.length());
    }

    @Override
    protected void initEvent() {
        binding.text.setOnEditorActionListener((textView, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) onPositive(null, 0);
            return true;
        });
    }

    private void onPositive(DialogInterface dialog, int which) {
        if (requireParentFragment() instanceof DanmakuListener listener) listener.setDanmakuApi(binding.text.getText().toString().trim());
        dismiss();
    }
}