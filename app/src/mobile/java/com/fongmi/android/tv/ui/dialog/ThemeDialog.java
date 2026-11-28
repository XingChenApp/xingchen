package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.os.Bundle;
import android.view.Gravity;
import android.view.WindowManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.DialogThemeBinding;
import com.fongmi.android.tv.setting.Setting;
import com.fongmi.android.tv.ui.adapter.ThemeAdapter;
import com.fongmi.android.tv.utils.ResUtil;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

public class ThemeDialog extends BaseAlertDialog implements ThemeAdapter.OnClickListener {

    private static final int[] COLORS = {-1, 0, 0xFF6750A4, 0xFF3949AB, 0xFF1E88E5, 0xFF00ACC1, 0xFF00897B, 0xFF43A047, 0xFF7CB342, 0xFFFB8C00, 0xFFE53935, 0xFFD81B60, 0xFF8E24AA, 0xFF6D4C41,};
    private DialogThemeBinding binding;

    public static void show(Fragment fragment) {
        new ThemeDialog().show(fragment.getChildFragmentManager(), null);
    }

    @Override
    protected ViewBinding getBinding() {
        return binding = DialogThemeBinding.inflate(getLayoutInflater());
    }

    @Override
    protected MaterialAlertDialogBuilder getBuilder() {
        return new MaterialAlertDialogBuilder(requireActivity(), R.style.ThemeOverlay_WebHTV_LightDialog).setTitle(R.string.setting_theme_color).setView(getBinding().getRoot());
    }

    @Override
    @NonNull
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        Dialog dialog = super.onCreateDialog(savedInstanceState);
        // 居中框宽高写死（W3 件6，两皮同尺寸、框面不动）：宽 320dp 钉死（全 App 居中框定值）；
        // 高 138dp＝内容实测求和——Material3 框体（material-1.14.0 的 m3_alert_dialog 原文量得）
        // 标题区 50（面板上距 18＋标题行高 32）＋自家内容区 88（dialog_theme 根上下内距 16+16＋
        // 列表单行 56＝adapter_theme 项内距 8+8＋色圆 40）；本框无钮行。显式 Gravity.CENTER，
        // show 之前对本地 dialog 落定。
        if (dialog.getWindow() != null) {
            WindowManager.LayoutParams params = dialog.getWindow().getAttributes();
            params.width = ResUtil.dp2px(320);
            params.height = ResUtil.dp2px(138);
            params.gravity = Gravity.CENTER;
            dialog.getWindow().setAttributes(params);
        }
        return dialog;
    }

    @Override
    protected void initView() {
        // 弹窗框换皮：素白＝xc_dlg_frame_subai（SkinSwap.dialogFrame）；磨砂空转，Material 面板原样。
        com.xingchen.tv.theme.SkinSwap.dialogFrame(binding.getRoot());
        binding.recycler.setAdapter(new ThemeAdapter(this, COLORS, Setting.getThemeColor()));
    }

    @Override
    public void onItemClick(int color) {
        if (requireParentFragment() instanceof Listener listener) listener.setTheme(color);
        dismiss();
    }

    public interface Listener {

        void setTheme(int color);
    }
}

