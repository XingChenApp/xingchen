package com.fongmi.android.tv.ui.activity;

import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.viewbinding.ViewBinding;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.ActivityCrashBinding;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.fongmi.android.tv.utils.ResUtil;

import cat.ereza.customactivityoncrash.CustomActivityOnCrash;
import cat.ereza.customactivityoncrash.config.CaocConfig;

public class CrashActivity extends BaseActivity {

    private ActivityCrashBinding mBinding;


    @Override
    protected ViewBinding getBinding() {
        return mBinding = ActivityCrashBinding.inflate(getLayoutInflater());
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
    }

    @Override
    protected void initEvent() {
        mBinding.details.setOnClickListener(v -> showError());
        mBinding.restart.setOnClickListener(v -> restart());
    }

    private void restart() {
        CaocConfig config = CustomActivityOnCrash.getConfigFromIntent(getIntent());
        if (config != null) {
            CustomActivityOnCrash.restartApplication(this, config);
            return;
        }
        // intent 没带崩溃配置时（理论窄路）不许 requireNonNull 把崩溃页
        // 自己再崩一次：退回启动器意图重启，拿不到就只关掉本页。
        Intent launch = getPackageManager().getLaunchIntentForPackage(getPackageName());
        if (launch == null) launch = getPackageManager().getLeanbackLaunchIntentForPackage(getPackageName());
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(launch);
        }
        finishAndRemoveTask();
    }


    private void showError() {
        AlertDialog dialog = new MaterialAlertDialogBuilder(this, R.style.ThemeOverlay_WebHTV_LightDialog)
                .setTitle(R.string.crash_details_title)
                .setMessage(CustomActivityOnCrash.getAllErrorDetailsFromIntent(this, getIntent()))
                .setPositiveButton(R.string.crash_details_close, null)
                .create();
        // 居中框定式（fix11 件 5，show 前落定）：两皮同钉宽 331dp（照同族先例——
        // AboutDialog/ShieldWebViewDialog 等 C1 钉死批的公版换算值，360dp 竖屏
        // 0.92×360＝331.2→331）＋显式 CENTER。素白加浅框定式：窗面换
        // xc_dlg_frame_subai、题/正文翻墨、钮翻金 #B8862E；磨砂保留 Material
        // 原面、只钉几何，不强加 dialog_glass。
        // fix12 订正：窗参数与窗面 show 前落定有效、保持原位；但 AlertDialog
        // 的标题/正文/按钮视图在 show() 触发 onCreate 时才建，show 前
        // findViewById(alertTitle/message) 与 getButton(...) 全取 null、被判空
        // 守卫静默跳过（fix11 件 5 该三处实为空操作）——照树内定式
        // （AdBlockActivity、UiSettingsActivity 同类框：钮在 show 后经
        // OnShowListener 落、标题在 show 后取）把标题/正文/「关闭」钮的着色
        // 挪进 OnShowListener，判空守卫照定式保留。着色只在素白支执行，
        // 磨砂支零着色。
        Window window = dialog.getWindow();
        if (window != null) {
            WindowManager.LayoutParams params = window.getAttributes();
            params.width = ResUtil.dp2px(331);
            params.gravity = Gravity.CENTER;
            window.setAttributes(params);
            if (com.xingchen.tv.theme.SkinSwap.isSubai()) {
                window.setBackgroundDrawableResource(R.drawable.xc_dlg_frame_subai);
                dialog.setOnShowListener(d -> {
                    TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
                    if (title != null) title.setTextColor(0xFF191A1D);
                    TextView message = dialog.findViewById(android.R.id.message);
                    if (message != null) message.setTextColor(0xFF191A1D);
                    Button positive = dialog.getButton(DialogInterface.BUTTON_POSITIVE);
                    if (positive != null) positive.setTextColor(0xFFB8862E);
                });
            }
        }
        dialog.show();
    }
}
