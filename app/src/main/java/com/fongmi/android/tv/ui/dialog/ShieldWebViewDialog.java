package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.databinding.DialogShieldWebviewBinding;
import com.fongmi.android.tv.subtitle.ShieldBypass;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.ResUtil;
import com.fongmi.android.tv.utils.WebViewUtil;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/**
 * 字幕站过盾：毛玻璃居中弹窗，内嵌 WebView 让人完成人机验证。
 * 点「完成验证」后从 CookieManager 取 Cookie 存入 ShieldBypass，回调用 onVerified()。
 */
public class ShieldWebViewDialog extends BaseAlertDialog {

    private DialogShieldWebviewBinding binding;
    private String providerId;
    private String verifyUrl;
    private OnVerifiedListener listener;

    public static ShieldWebViewDialog create() {
        return new ShieldWebViewDialog();
    }

    public ShieldWebViewDialog provider(String providerId) {
        this.providerId = providerId;
        this.verifyUrl = ShieldBypass.verifyUrl(providerId);
        return this;
    }

    public ShieldWebViewDialog listener(OnVerifiedListener listener) {
        this.listener = listener;
        return this;
    }

    public void show(FragmentActivity activity) {
        if (TextUtils.isEmpty(verifyUrl)) return;
        for (Fragment f : activity.getSupportFragmentManager().getFragments()) if (f instanceof ShieldWebViewDialog) return;
        show(activity.getSupportFragmentManager(), null);
    }

    @Override
    protected ViewBinding getBinding() {
        return binding = DialogShieldWebviewBinding.inflate(getLayoutInflater());
    }

    @Override
    protected MaterialAlertDialogBuilder getBuilder() {
        return builder().setView(getBinding().getRoot());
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
    }

    private void configureWindow(Dialog dialog) {
        if (dialog == null || dialog.getWindow() == null) return;
        Window window = dialog.getWindow();
        WindowManager.LayoutParams params = window.getAttributes();
        // 宽写死 331dp（C1 钉死批：原公式 min(屏宽×0.92, 620dp) 下限 320dp，在 360dp 竖屏下 =331.2→331）
        params.width = ResUtil.dp2px(331);
        // 高：原屏高×0.85 百分比无 dp 换算基线，改既有「屏高−留白」定式（屏高−96dp），WebView 区随余高伸缩不裁切
        params.height = ResUtil.getScreenHeight(requireContext()) - ResUtil.dp2px(96);
        params.gravity = Gravity.CENTER;
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.getDecorView().setPadding(0, 0, 0, 0);
        window.setAttributes(params);
        window.setLayout(params.width, params.height);
    }

    /** 素白支（照 PanLoginDialog 素白支定式）：框走 SkinSwap 素白框、标题墨／提示次灰、
     *  幽灵钮浅底墨字、完成钮墨底白字、关闭叉翻墨。磨砂支不进本法、深框原样一字不动；
     *  只换皮，验证流程／回调／窗口尺寸不变。 */
    private void applySubaiSkin() {
        if (!com.xingchen.tv.theme.SkinSwap.isSubai()) return;
        com.xingchen.tv.theme.SkinSwap.dialogFrame(binding.getRoot());
        binding.tvTitle.setTextColor(0xFF191A1D);
        binding.tvHint.setTextColor(0xFF5F6267);
        binding.btnReload.setBackgroundResource(com.fongmi.android.tv.R.drawable.xc_dlg_btn_idle);
        binding.btnReload.setTextColor(0xFF191A1D);
        binding.btnDone.setBackgroundResource(com.fongmi.android.tv.R.drawable.xc_dlg_btn_primary);
        binding.btnDone.setTextColor(0xFFFFFFFF);
        binding.ivClose.setImageTintList(android.content.res.ColorStateList.valueOf(0xFF191A1D));
    }

    @Override
    protected void initView() {
        applySubaiSkin();
        binding.tvTitle.setText(ShieldBypass.providerName(providerId) + " 需要验证");
        setupWebView();
        binding.webview.loadUrl(verifyUrl);
    }

    @Override
    protected void initEvent() {
        binding.ivClose.setOnClickListener(v -> dismissAllowingStateLoss());
        binding.btnReload.setOnClickListener(v -> binding.webview.reload());
        binding.btnDone.setOnClickListener(v -> onDone());
    }

    private void setupWebView() {
        WebView webView = binding.webview;
        WebViewUtil.configureBase(webView, "shield");
        WebSettingsHolder.apply(webView);
        // UA 必须与 provider 请求头一致，否则 Cloudflare 的 cf_clearance 不认
        webView.getSettings().setUserAgentString(ShieldBypass.userAgent(providerId));
        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            cm.setAcceptThirdPartyCookies(webView, true);
        }
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                binding.progress.setVisibility(View.VISIBLE);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                binding.progress.setVisibility(View.GONE);
            }
        });
        webView.setWebChromeClient(new WebChromeClient());
    }

    private void onDone() {
        CookieManager cm = CookieManager.getInstance();
        try {
            cm.flush();
        } catch (Throwable ignored) {
            // 可忽略：flush 是落盘加速动作，失败后紧接着的 getCookie 仍照常读
            // 内存罐，拿不到 Cookie 有其自己的提示出口，不在此处重复留痕。
        }
        // 用 WebView 实际 URL（可能发生跳转），为空才回退 verifyUrl
        String actualUrl = binding.webview != null && !TextUtils.isEmpty(binding.webview.getUrl())
                ? binding.webview.getUrl() : verifyUrl;
        String host = ShieldBypass.hostOf(actualUrl);
        String cookie = "";
        try {
            cookie = cm.getCookie(actualUrl);
        } catch (Throwable ignored) {
            Notify.show("Cookie 读取失败，请重试");
            return;
        }
        if (TextUtils.isEmpty(cookie)) {
            Notify.show("还没拿到 Cookie，请先完成页面上的验证");
            return;
        }
        ShieldBypass.saveCookie(host, cookie);
        Notify.show("验证完成，已保存，下次自动带上");
        if (listener != null) listener.onVerified();
        dismissAllowingStateLoss();
    }

    @Override
    public void onDestroyView() {
        try {
            if (binding != null && binding.webview != null) {
                binding.webview.stopLoading();
                binding.webview.setWebViewClient(null);
                binding.webview.setWebChromeClient(null);
                binding.webview.destroy();
            }
        } catch (Throwable ignored) {
            // 可忽略：销毁期拆 WebView 的拆除动作，失败无后续使用者。
        }
        super.onDestroyView();
    }

    /** 小封装：移动端 UA + 视口，避免被识别为爬虫 UA */
    private static class WebSettingsHolder {
        static void apply(WebView webView) {
            android.webkit.WebSettings s = webView.getSettings();
            s.setUseWideViewPort(true);
            s.setLoadWithOverviewMode(true);
            s.setSupportZoom(true);
            s.setBuiltInZoomControls(true);
            s.setDisplayZoomControls(false);
            s.setCacheMode(android.webkit.WebSettings.LOAD_DEFAULT);
        }
    }

    public interface OnVerifiedListener {
        void onVerified();
    }
}
