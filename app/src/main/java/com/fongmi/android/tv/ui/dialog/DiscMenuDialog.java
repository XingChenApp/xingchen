package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentActivity;
import androidx.media3.mpvplayer.MpvPlayer;
import androidx.coordinatorlayout.widget.CoordinatorLayout;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.databinding.DialogDiscMenuBinding;
import com.fongmi.android.tv.utils.ResUtil;
import com.fongmi.android.tv.utils.Util;
import com.google.android.material.bottomsheet.BottomSheetDialog;

public final class DiscMenuDialog extends BaseBottomSheetDialog {

    private static final String TAG = "disc-menu-controls";

    private DialogDiscMenuBinding binding;
    private MpvPlayer player;

    public static void show(FragmentActivity activity, MpvPlayer player) {
        // isStateSaved 旧判活已摘：唯一调用路是播放页长按触摸事件，触摸投递
        // 只在 resumed 发生、状态保存窗口内不可达（2026-11-21 批6）。
        if (activity.getSupportFragmentManager().findFragmentByTag(TAG) != null) return;
        DiscMenuDialog dialog = new DiscMenuDialog();
        dialog.player = player;
        dialog.show(activity.getSupportFragmentManager(), TAG);
    }

    @Override
    protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
        return binding = DialogDiscMenuBinding.inflate(inflater, container, false);
    }

    @Override
    protected void initView() {
        if (player == null || !player.isDiscMenuAvailable()) {
            dismiss();
            return;
        }
        applySkin();
        binding.up.setOnClickListener(view -> player.sendDiscNav("up"));
        binding.down.setOnClickListener(view -> player.sendDiscNav("down"));
        binding.left.setOnClickListener(view -> player.sendDiscNav("left"));
        binding.right.setOnClickListener(view -> player.sendDiscNav("right"));
        binding.select.setOnClickListener(view -> activate("select"));
        binding.rootMenu.setOnClickListener(view -> activate("menu"));
        binding.popup.setOnClickListener(view -> activate("popup"));
        binding.previous.setOnClickListener(view -> activate("prev"));
        binding.close.setOnClickListener(view -> dismiss());
    }

    private void activate(String action) {
        if (player.sendDiscNav(action)) dismiss();
    }

    /**
     * 素白皮（第六轮修复件 5）：现行深面（shape_disc_menu_panel＋白字＋DiscMenuButton
     * 深钮）即磨砂形态、逐值不动；素白支换浅色实底框面（SkinSwap.dialogFrame 定式，
     * 与字幕/选集面板同口径）＋深字：标题墨 #191A1D、提示行次墨 #5F6267、关钮白矢量
     * 染墨、八个菜单钮改素白平钮面 rgba(25,26,29,.05)＋墨字（稿 .dbtns 同值）。
     * 菜单项构成与行为一字不动。
     */
    private void applySkin() {
        if (!com.xingchen.tv.theme.SkinSwap.isSubai()) return;
        com.xingchen.tv.theme.SkinSwap.dialogFrame(binding.getRoot());
        binding.title.setTextColor(0xFF191A1D);
        binding.hint.setTextColor(0xFF5F6267);
        binding.close.setImageTintList(android.content.res.ColorStateList.valueOf(0xFF191A1D));
        android.content.res.ColorStateList face = android.content.res.ColorStateList.valueOf(0x0D191A1D);
        android.content.res.ColorStateList ripple = android.content.res.ColorStateList.valueOf(0x1A191A1D);
        for (com.google.android.material.button.MaterialButton button : new com.google.android.material.button.MaterialButton[]{
                binding.up, binding.down, binding.left, binding.right,
                binding.select, binding.rootMenu, binding.popup, binding.previous}) {
            button.setBackgroundTintList(face);
            button.setTextColor(0xFF191A1D);
            button.setRippleColor(ripple);
        }
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(Bundle savedInstanceState) {
        Dialog dialog = super.onCreateDialog(savedInstanceState);
        Window window = dialog.getWindow();
        if (window != null) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setDimAmount(0f);
        }
        return dialog;
    }

    @Override
    protected void setBehavior(BottomSheetDialog dialog) {
        super.setBehavior(dialog);
        FrameLayout sheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
        if (sheet != null) {
            sheet.setBackgroundColor(android.graphics.Color.TRANSPARENT);
            ViewGroup.LayoutParams params = sheet.getLayoutParams();
            params.width = Math.min(ResUtil.dp2px(384),
                    getResources().getDisplayMetrics().widthPixels - ResUtil.dp2px(24));
            if (params instanceof CoordinatorLayout.LayoutParams layout) {
                layout.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
                layout.bottomMargin = ResUtil.dp2px(8);
            }
            sheet.setLayoutParams(params);
        }
        Window window = dialog.getWindow();
        if (window != null && getActivity() != null && Util.isFullscreen(getActivity()))
            Util.hideSystemUI(window);
    }
}
