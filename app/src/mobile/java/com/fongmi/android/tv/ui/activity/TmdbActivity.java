package com.fongmi.android.tv.ui.activity;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;

import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.api.TmdbApi;
import com.fongmi.android.tv.databinding.ActivityTmdbBinding;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.fongmi.android.tv.utils.Notify;

public class TmdbActivity extends BaseActivity {

    private ActivityTmdbBinding binding;

    public static void start(Activity activity) {
        activity.startActivity(new Intent(activity, TmdbActivity.class));
    }

    public static String getApiKey(Context context) {
        return TmdbApi.getApiKey(context);
    }

    public static boolean isConfigured(Context context) {
        return TmdbApi.isConfigured(context);
    }

    @Override
    protected ViewBinding getBinding() {
        binding = com.xingchen.tv.theme.SkinSwap.isSubai() ? ActivityTmdbBinding.inflate(getLayoutInflater()) : ActivityTmdbBinding.bind(getLayoutInflater().inflate(R.layout.activity_tmdb_old, null, false));
        return binding;
    }

    @Override
    protected void initView(Bundle savedInstanceState) {
        // 素白顶栏配套（照 HistoryActivity 样本）：顶栏亮面盖住状态栏区、根顶垫转给顶栏；磨砂无顶栏、不动。
        if (com.xingchen.tv.theme.SkinSwap.isSubai()) {
            setSupportActionBar(binding.toolbar);
            com.xingchen.tv.theme.SkinSwap.rootTopToBar(binding.getRoot());
            com.xingchen.tv.theme.SkinSwap.barEatsStatusArea(binding.toolbar);
        }
        applySkin();
        refreshSub();
        binding.cardTmdbKey.setOnClickListener(v -> showApiKeyInput());
    }

    /** 本页皮面按当前皮重绘：页面底走 SkinSwap 统一口径（素白暖柔白三段／磨砂清底透壁纸）。 */
    private void applySkin() {
        com.xingchen.tv.theme.SkinSwap.pageBackground(binding.getRoot());
    }

    @Override
    protected void onResume() {
        super.onResume();
        applySkin();
        refreshSub();
    }

    private void refreshSub() {
        String key = getApiKey(this);
        if (key == null || key.isEmpty()) {
            binding.tvTmdbKeySub.setText("未配置");
        } else {
            String masked = key.length() > 8 ? key.substring(0, 4) + "****" + key.substring(key.length() - 4) : "****";
            binding.tvTmdbKeySub.setText("已配置 (" + masked + ")");
        }
    }

    private void showApiKeyInput() {
        boolean subai = com.xingchen.tv.theme.SkinSwap.isSubai();
        View view = getLayoutInflater().inflate(subai ? R.layout.dialog_tmdb_api_key : R.layout.dialog_tmdb_api_key_old, null);
        // 素白：框面盖 SkinSwap 新框（磨砂老框在 dialog_tmdb_api_key_old 根背景里，不动）。
        if (subai) com.xingchen.tv.theme.SkinSwap.dialogFrame(view);
        EditText input = view.findViewById(R.id.et_api_key);
        input.setText(getApiKey(this));
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(view)
                .create();
        view.findViewById(R.id.btn_cancel).setOnClickListener(v -> dialog.dismiss());
        view.findViewById(R.id.btn_save).setOnClickListener(v -> {
            TmdbApi.putApiKey(v.getContext(), input.getText().toString());
            refreshSub();
            Notify.show("已保存");
            dialog.dismiss();
        });
        // 时序按皮拆：素白维持 show 前定版＋显式 Gravity.CENTER＋宽写死 320dp，
        // 高按终宽实测窗面后写死（题＋输入行＋钮排，内容恒定＝短框定高，
        // 2026-11-24 尺寸新口径；量法照 SearchFragment W6 定式）。
        // 磨砂（W4 件9，订正 W4b 项12 的 show 后定版）：改与素白同拍——show 前落定，
        // 透明底＋宽钉死 317dp（原 88% 屏宽在 360 基准＝0.88×360≈317，与 ApkPushMethod
        // 同值先例）＋显式 Gravity.CENTER（默认本就居中、位置不变），高维持
        // WRAP_CONTENT 自适应；磨砂框面（_old 布局）一字不动。
        if (subai) {
            Window window = dialog.getWindow();
            if (window != null) {
                window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                WindowManager.LayoutParams params = window.getAttributes();
                params.width = com.fongmi.android.tv.utils.ResUtil.dp2px(320);
                android.view.View decor = window.getDecorView();
                if (decor != null) {
                    decor.measure(android.view.View.MeasureSpec.makeMeasureSpec(params.width, android.view.View.MeasureSpec.EXACTLY),
                            android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED));
                    if (decor.getMeasuredHeight() > 0) params.height = decor.getMeasuredHeight();
                }
                params.gravity = android.view.Gravity.CENTER;
                window.setAttributes(params);
            }
            dialog.show();
        } else {
            Window window = dialog.getWindow();
            if (window != null) {
                window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                WindowManager.LayoutParams params = window.getAttributes();
                params.width = com.fongmi.android.tv.utils.ResUtil.dp2px(317);
                params.height = WindowManager.LayoutParams.WRAP_CONTENT;
                params.gravity = android.view.Gravity.CENTER;
                window.setAttributes(params);
            }
            dialog.show();
        }
    }
}
