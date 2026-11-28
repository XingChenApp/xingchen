package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.Window;
import android.view.WindowManager;
import android.view.ViewGroup;

import androidx.fragment.app.FragmentActivity;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.DialogAboutBinding;
import com.fongmi.android.tv.utils.ResUtil;

public final class AboutDialog {

    private AboutDialog() {
    }

    public static void show(FragmentActivity activity) {
        // 唯一调用方是设置页版本卡的点击监听：点击投递到时宿主必在前台存活，
        // 旧形的 isFinishing/isDestroyed 判活在该路不可达，2026-11-21 批6 摘除。
        DialogAboutBinding binding = DialogAboutBinding.inflate(LayoutInflater.from(activity));
        applySubaiSkin(binding);
        configureContentHeight(activity, binding);

        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(binding.getRoot());
        binding.confirm.setOnClickListener(v -> dialog.dismiss());
        dialog.setCanceledOnTouchOutside(false);
        // 摆位在 show 之前落定（原 show 后才 configureWindow：首帧默认宽、随后跳到终宽）
        configureWindow(activity, dialog);
        dialog.show();
        binding.confirm.requestFocus();
    }

    /** 素白支（W5 项18）：框走 SkinSwap 素白框、题/正文翻墨、确认钮墨底白字（xc_dlg_btn_primary）、
     *  渠道徽标保留黄底但字翻墨保对比。磨砂不进本法、深框原样。分隔线无 id、深灰线在浅面上
     *  自洽可见，留置不动。只换皮，尺寸/文案/点击不变。 */
    private static void applySubaiSkin(DialogAboutBinding binding) {
        if (!com.xingchen.tv.theme.SkinSwap.isSubai()) return;
        com.xingchen.tv.theme.SkinSwap.dialogFrame(binding.getRoot());
        binding.title.setTextColor(0xFF191A1D);
        binding.disclaimer.setTextColor(0xFF191A1D);
        binding.channel.setTextColor(0xFF191A1D);
        binding.confirm.setBackgroundResource(R.drawable.xc_dlg_btn_primary);
        binding.confirm.setTextColor(0xFFFFFFFF);
    }

    private static void configureContentHeight(FragmentActivity activity, DialogAboutBinding binding) {
        // 正文滚动区高写死 420dp（C1 钉死批：原公式 max(220, min(屏高×(横0.42/竖0.38), 420)) 的硬顶即 420，取上限钉死，正文在区内滚不裁切）
        ViewGroup.LayoutParams params = binding.contentScroll.getLayoutParams();
        params.height = ResUtil.dp2px(420);
        binding.contentScroll.setLayoutParams(params);
    }

    private static boolean configureWindow(FragmentActivity activity, Dialog dialog) {
        Window window = dialog.getWindow();
        if (window == null) return false;
        WindowManager.LayoutParams params = window.getAttributes();
        // 宽写死 331dp（原公式 屏宽×(横0.62/竖0.92)，360dp 竖屏 =331.2→331）；高写死 582dp
        // （内容实测：内距 22+18＋标题行 29＋分隔 16+1+14＋正文滚动区 420＋钮行 18+44）
        params.width = ResUtil.dp2px(331);
        params.height = ResUtil.dp2px(582);
        params.gravity = Gravity.CENTER;
        params.dimAmount = 0.58f;
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.getDecorView().setPadding(0, 0, 0, 0);
        window.setAttributes(params);
        window.setLayout(params.width, params.height);
        // 进出统一口径：淡入淡出 200ms（与 BaseAlertDialog 基类同一套 HkDialogFade）
        window.setWindowAnimations(R.style.HkDialogFade);
        return true;
    }
}
