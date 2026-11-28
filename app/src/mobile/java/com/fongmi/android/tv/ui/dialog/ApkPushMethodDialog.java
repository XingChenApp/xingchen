package com.fongmi.android.tv.ui.dialog;
import android.app.Dialog;
import android.os.Bundle;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import android.view.LayoutInflater;

import androidx.fragment.app.FragmentActivity;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.bean.Device;
import com.fongmi.android.tv.databinding.DialogApkPushMethodBinding;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

public class ApkPushMethodDialog extends BaseAlertDialog {

    private static final String TAG = "apk_push_method";

    private final Device device;
    private DialogApkPushMethodBinding binding;
    private Listener listener;

    private ApkPushMethodDialog(Device device) {
        this.device = device;
    }

    public static ApkPushMethodDialog create(Device device) {
        return new ApkPushMethodDialog(device);
    }

    public ApkPushMethodDialog listener(Listener listener) {
        this.listener = listener;
        return this;
    }

    public void show(FragmentActivity activity) {
        if (activity.getSupportFragmentManager().isStateSaved()) return;
        if (activity.getSupportFragmentManager().findFragmentByTag(TAG) == null) show(activity.getSupportFragmentManager(), TAG);
    }

    @Override
    protected ViewBinding getBinding() {
        return binding = com.xingchen.tv.theme.SkinSwap.isSubai() ? DialogApkPushMethodBinding.inflate(LayoutInflater.from(requireActivity())) : DialogApkPushMethodBinding.bind(LayoutInflater.from(requireActivity()).inflate(R.layout.dialog_apk_push_method_old, null, false));
    }

    @Override
    protected MaterialAlertDialogBuilder getBuilder() {
        return new MaterialAlertDialogBuilder(requireActivity(), R.style.ThemeOverlay_WebHTV_LightDialog).setView(getBinding().getRoot());
    }

    @Override
    protected void initView() {
        // 弹窗框换皮（统一落码规格 §2，七面工单 B-02）：内容视图就绪后对根视图调一次，根背景由 SkinSwap 接管
        com.xingchen.tv.theme.SkinSwap.dialogFrame(binding.getRoot());
        binding.target.setText(getString(R.string.apk_push_method_target, device == null ? "" : device.getName()));
    }

    @Override
    protected void initEvent() {
        binding.local.setOnClickListener(view -> select(true));
        binding.link.setOnClickListener(view -> select(false));
        binding.cancel.setOnClickListener(view -> dismiss());
    }

    @Override
    @NonNull
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        Dialog dialog = super.onCreateDialog(savedInstanceState);
        // 摆位在 show 之前落定（原 onStart 里 setWidth 是出框后改宽，会动一下）
        // 居中框宽高写死（2026-11-24 C2 批）：宽＝原 setWidth(0.88f) 在竖屏 360dp 下
        // 0.88×360＝317dp 取整；高＝内容实测上限 255dp（磨砂形态：垫18＋标题24＋目标行21＋
        // 本地钮70＋链接钮62＋取消钮46＋垫14；素白形态 238dp），两皮同钉、定长无内滚需求。
        if (dialog.getWindow() != null) {
            android.view.WindowManager.LayoutParams params = dialog.getWindow().getAttributes();
            params.width = com.fongmi.android.tv.utils.ResUtil.dp2px(317);
            params.height = com.fongmi.android.tv.utils.ResUtil.dp2px(255);
            params.gravity = android.view.Gravity.CENTER;
            dialog.getWindow().setAttributes(params);
        }
        return dialog;
    }

    public void onStart() {
        super.onStart();
    }

    private void select(boolean local) {
        Listener callback = listener;
        dismissAllowingStateLoss();
        if (callback == null || device == null) return;
        if (local) callback.onLocal(device);
        else callback.onLink(device);
    }

    @Override
    public void onDestroyView() {
        binding = null;
        super.onDestroyView();
    }

    public interface Listener {

        void onLocal(Device device);

        void onLink(Device device);
    }
}
