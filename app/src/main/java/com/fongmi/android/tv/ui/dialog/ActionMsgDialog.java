package com.fongmi.android.tv.ui.dialog;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.text.Html;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.DialogActionMsgBinding;
import com.fongmi.android.tv.utils.ImgUtil;
import com.fongmi.android.tv.utils.ResUtil;

/**
 * 动作协议 msgbox 的呈现面：指令形 {'action': {type:'msgbox', title, htmlMsg}}
 * 与卡片形（vod_id 即 msgbox 配置）共用。正文两形：htmlMsg 按 HTML 渲染
 * （自家形），msg 按纯文本渲染（OK影视/ys 形）；带 imageUrl 时在正文上方
 * 画图（imageHeight 为图高，单位 dp），扫码备选路靠它把码画出来。
 * 内层 py 的文字结果靠它才真的弹出来（协议 E10）。样式与点播域玻璃弹窗同一家
 * （shape_dialog_glass_white_panel 浅面毛玻璃＋深字），窗口口径照 AboutDialog。
 * 带 onConfirm 时「确定」先回派再关窗：流程中间步的 msgbox（扫码待确认等）
 * 靠它在关窗时通知蜘蛛续办；不带时确定只关窗，行为与旧版逐字相同。
 */
public final class ActionMsgDialog {

    private ActionMsgDialog() {
    }

    public static boolean show(Activity activity, String title, String body, boolean bodyIsHtml, String imageUrl, int imageHeightDp) {
        return show(activity, title, body, bodyIsHtml, imageUrl, imageHeightDp, null);
    }

    public static boolean show(Activity activity, String title, String body, boolean bodyIsHtml, String imageUrl, int imageHeightDp, Runnable onConfirm) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return false;
        DialogActionMsgBinding binding = DialogActionMsgBinding.inflate(LayoutInflater.from(activity));
        if (title == null || title.isEmpty()) binding.actionMsgTitle.setVisibility(View.GONE);
        else binding.actionMsgTitle.setText(title);
        if (imageUrl != null && !imageUrl.isEmpty()) {
            binding.actionMsgImage.setVisibility(View.VISIBLE);
            // 图高封顶 248dp（2026-11-24 换态口径＋第五轮修复件 2）：带图形态窗高
            // 同钉 447，图区不封顶时调用方给多高就撑多高、确认钮会被顶出框外；
            // 封顶后图按 fitCenter 在封顶区内让位（超高裁图），总高不溢出、确认钮
            // 恒在框内。封顶值按 447 总高账算：447－根内距 40－标题 19－图上距 12
            // －正文上距 8－钮上距 16－钮 44＝308 是图＋正文的合账；正文须留至少
            // 约 3 行可见高（14sp 行高约 17dp×3＋行距 4×2＝59，取 60），故图封顶
            // ＝308－60＝248。前批封顶 308 时正文被压到 0 高、一行都看不见且滚不动，
            // 本批下调收口。imageHeightDp<=0 的自适应高同受 setMaxHeight 封顶。
            binding.actionMsgImage.setMaxHeight(ResUtil.dp2px(248));
            if (imageHeightDp > 0) {
                ViewGroup.LayoutParams params = binding.actionMsgImage.getLayoutParams();
                params.height = ResUtil.dp2px(Math.min(imageHeightDp, 248));
                binding.actionMsgImage.setLayoutParams(params);
            }
            ImgUtil.load("", imageUrl, binding.actionMsgImage, false);
        }
        binding.actionMsgText.setText(bodyIsHtml ? fromHtml(body == null ? "" : body) : body == null ? "" : body);
        // 素白面（金框批补缺）：本框浅面毛玻璃＋深字两皮同形，素白只把框面换金线双框定式
        // （SkinSwap.dialogFrame，磨砂空转、原玻璃面一字不动）；带图形态图区在框内、框面同套。
        com.xingchen.tv.theme.SkinSwap.dialogFrame(binding.getRoot());
        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(binding.getRoot());
        binding.actionMsgConfirm.setOnClickListener(v -> {
            if (onConfirm != null) onConfirm.run();
            dialog.dismiss();
        });
        // 摆位在 show 之前落定（原 show 后才 configureWindow：首帧默认宽、随后跳到终宽）
        configureWindow(activity, dialog);
        dialog.show();
        binding.actionMsgConfirm.requestFocus();
        return true;
    }

    private static CharSequence fromHtml(String html) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) return Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY);
        return Html.fromHtml(html);
    }

    private static void configureWindow(Activity activity, Dialog dialog) {
        Window window = dialog.getWindow();
        if (window == null) return;
        WindowManager.LayoutParams params = window.getAttributes();
        // 居中框宽高写死（W3 件7）：宽 331dp＝公式换算（原式 屏宽×(横0.62/竖0.92)，360dp 竖屏
        // 0.92×360＝331.2→331）；高 447dp＝内容实测上限求和（无图形态）——根上下内距 20+20＋
        // 标题行 19（16sp）＋正文滚动区 328（上距 8＋ScrollView maxHeight 320）＋确认钮 60
        // （上距 16＋钮 44）；正文超区在 ScrollView 内滚、不裁切；标题隐/正文短时框内留空为
        // 恒高代价。带图形态图高由调用方 imageHeightDp 另给（图区在标题与滚动区间加行），
        // 窗高同钉 447、图与正文在框内让位滚动区；图高已在 show() 封顶 248dp
        // （给正文留约 3 行可见高的算账见彼处注），图再高也顶不出确认钮。
        params.width = ResUtil.dp2px(331);
        params.height = ResUtil.dp2px(447);
        params.gravity = Gravity.CENTER;
        params.dimAmount = 0.58f;
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.getDecorView().setPadding(0, 0, 0, 0);
        window.setAttributes(params);
        window.setLayout(params.width, params.height);
        window.setWindowAnimations(R.style.HkDialogFade);
    }
}
