package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.content.DialogInterface;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.DialogSpeedBinding;
import com.fongmi.android.tv.impl.SpeedListener;
import com.fongmi.android.tv.setting.PlayerSetting;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

public class SpeedDialog extends BaseAlertDialog {

    private DialogSpeedBinding binding;
    private float value;

    public static void show(Fragment fragment) {
        new SpeedDialog().show(fragment.getChildFragmentManager(), null);
    }

    @Override
    @NonNull
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        Dialog dialog = LightDialog.create(requireContext(), getString(R.string.player_speed), getBinding().getRoot(), getString(R.string.dialog_positive), view -> {
            onPositive(null, 0);
            dismiss();
        }, getString(R.string.dialog_negative), view -> {
            onNegative(null, 0);
            dismiss();
        });
        initView();
        return dialog;
    }

    @Override
    protected ViewBinding getBinding() {
        binding = com.xingchen.tv.theme.SkinSwap.isSubai() ? DialogSpeedBinding.inflate(getLayoutInflater()) : DialogSpeedBinding.bind(getLayoutInflater().inflate(R.layout.dialog_speed_old, null, false));
        // 弹窗框换皮（统一落码规格 §2）：膨胀后、显示前对根视图调一次
        com.xingchen.tv.theme.SkinSwap.dialogFrame(binding.getRoot());
        return binding;
    }

    @Override
    protected MaterialAlertDialogBuilder getBuilder() {
        return new MaterialAlertDialogBuilder(requireActivity(), R.style.ThemeOverlay_WebHTV_LightDialog).setTitle(R.string.player_speed).setView(getBinding().getRoot()).setPositiveButton(R.string.dialog_positive, this::onPositive).setNegativeButton(R.string.dialog_negative, this::onNegative);
    }

    @Override
    protected void initView() {
        binding.slider.setValue(value = PlayerSetting.getSpeed());
    }

    private void onPositive(DialogInterface dialog, int which) {
        if (requireParentFragment() instanceof SpeedListener listener) listener.setSpeed(binding.slider.getValue());
    }

    private void onNegative(DialogInterface dialog, int which) {
        if (requireParentFragment() instanceof SpeedListener listener) listener.setSpeed(value);
    }
}
