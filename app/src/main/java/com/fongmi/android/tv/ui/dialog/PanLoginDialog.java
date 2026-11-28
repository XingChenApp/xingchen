package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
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

import com.fongmi.android.tv.databinding.DialogPanLoginBinding;
import com.fongmi.android.tv.login.LoginGlassDrawable;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.ResUtil;
import com.fongmi.android.tv.utils.WebViewUtil;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

public class PanLoginDialog extends BaseAlertDialog {

    public interface OnLoginListener {
        void onLogin(String cookie);
    }

    public interface OnLogoutListener {
        void onLogout();
    }

    public interface CookieValidator {
        boolean isValid(String cookie);
    }

    private static final String MOBILE_UA = "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36";
    public static final String DESKTOP_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";
    // 谷歌专用 UA：谷歌登录对嵌入 WebView 的桌面 UA（平台与真实环境对不上）会直接回
    // 「此浏览器或应用可能不安全」拦截，必须用与真实环境一致的 Chrome 移动端 UA
    // （无 ; wv、无应用标识）。与 DESKTOP_UA/MOBILE_UA 分开维护：快手/QQ/网盘各家
    // 登录页适配的 UA 口径不同，谷歌的版本号迭代只动这一条，不连坐别家。
    public static final String GOOGLE_UA = "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Mobile Safari/537.36";

    private DialogPanLoginBinding binding;
    private String title;
    private String loginUrl;
    private String cookieDomain;
    private String hint;
    private String userAgent = MOBILE_UA;
    private OnLoginListener loginListener;
    private OnLogoutListener logoutListener;
    private CookieValidator cookieValidator;
    private boolean optionsMode;

    public static PanLoginDialog create() {
        return new PanLoginDialog();
    }

    public PanLoginDialog title(String title) {
        this.title = title;
        return this;
    }

    public PanLoginDialog loginUrl(String url) {
        this.loginUrl = url;
        return this;
    }

    public PanLoginDialog cookieDomain(String domain) {
        this.cookieDomain = domain;
        return this;
    }

    public PanLoginDialog hint(String hint) {
        this.hint = hint;
        return this;
    }

    public PanLoginDialog onLogin(OnLoginListener listener) {
        this.loginListener = listener;
        return this;
    }

    public PanLoginDialog logoutAction(OnLogoutListener listener) {
        this.logoutListener = listener;
        return this;
    }

    public PanLoginDialog cookieValidator(CookieValidator validator) {
        this.cookieValidator = validator;
        return this;
    }

    public PanLoginDialog userAgent(String ua) {
        this.userAgent = ua;
        return this;
    }

    public void showLogin(FragmentActivity activity) {
        this.optionsMode = false;
        if (TextUtils.isEmpty(loginUrl)) return;
        for (Fragment f : activity.getSupportFragmentManager().getFragments()) if (f instanceof PanLoginDialog) return;
        show(activity.getSupportFragmentManager(), null);
    }

    public void showOptions(FragmentActivity activity) {
        this.optionsMode = true;
        for (Fragment f : activity.getSupportFragmentManager().getFragments()) if (f instanceof PanLoginDialog) return;
        show(activity.getSupportFragmentManager(), null);
    }

    @Override
    protected ViewBinding getBinding() {
        return binding = DialogPanLoginBinding.inflate(getLayoutInflater());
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
        // 输入法修复：弹窗显示后确保 WebView 持有焦点，点击页面 input 框可调起输入法
        if (binding != null && binding.webview != null && binding.webview.getVisibility() == View.VISIBLE) {
            binding.webview.requestFocus(View.FOCUS_DOWN);
        }
    }

    private void configureWindow(Dialog dialog) {
        if (dialog == null || dialog.getWindow() == null) return;
        Window window = dialog.getWindow();
        WindowManager.LayoutParams params = window.getAttributes();
        // 居中框宽高写死（W3 件7）：宽 331dp＝公式换算（原式 max(min(屏宽×0.92, 620dp), 320dp)，
        // 360dp 竖屏 min(331.2, 620)＝331.2→331、高于下限 320 故取 331）。
        // 高按内容实测求和钉字面值（不用屏高百分比/留白式）：登录态 569dp＝根上下内距 20+20＋
        // 头行 37（标题 16sp 行 19＋提示上距 4＋12sp 行 14，关闭钮 36 在行内不另计）＋网页框 432
        // （上距 12＋布局写死 420）＋钮行 60（上距 16＋钮 44）；选项态网页框 GONE，高 137dp＝
        // 内距 40＋头行 37＋钮行 60。WebView 自带滚动承接网页长内容。
        params.width = ResUtil.dp2px(331);
        params.height = ResUtil.dp2px(optionsMode ? 137 : 569);
        params.gravity = Gravity.CENTER;
        // 输入法修复：清除 FLAG_ALT_FOCUSABLE_IM，否则对话框窗口连不上输入法，
        // WebView 里点 input 框键盘弹不出来（RemoteTrustDialog 同样处理）
        window.clearFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        // 输入法修复：弹窗内 WebView 需要可调起输入法
        params.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.getDecorView().setPadding(0, 0, 0, 0);
        window.setAttributes(params);
        window.setLayout(params.width, params.height);
    }

    /**
     * 玻璃皮（登录域共享壳 LoginGlassDrawable）：面板换玻璃、标题/提示翻白系、
     * 幽灵钮换玻璃面＋白字；黄钮是定案强调面＋深字配对、原样保留。
     * 只换皮：登录流程、回调、窗口尺寸一字不动。关闭图标本就是白矢量，
     * 在旧白面板上几乎看不见，上玻璃后自然显形。
     */
    private void applyGlassSkin() {
        if (com.xingchen.tv.theme.SkinSwap.isSubai()) {
            // 素白支（B 稿 21：网页登录是壳子统一登录面，整页 WebView 形态）：框走 SkinSwap 素白框、
            // 标题墨/提示次灰、幽灵钮浅底墨字、完成钮墨底白字（稿 .dbtns）、关闭叉白矢量在浅面须翻墨。
            // 磨砂支与三家共用逻辑一字不动；本支只换皮，登录流程/回调/窗口尺寸不变。
            com.xingchen.tv.theme.SkinSwap.dialogFrame(binding.getRoot());
            binding.tvTitle.setTextColor(0xFF191A1D);
            binding.tvHint.setTextColor(0xFF5F6267);
            binding.btnReload.setBackgroundResource(com.fongmi.android.tv.R.drawable.xc_dlg_btn_idle);
            binding.btnReload.setTextColor(0xFF191A1D);
            binding.btnDone.setBackgroundResource(com.fongmi.android.tv.R.drawable.xc_dlg_btn_primary);
            binding.btnDone.setTextColor(0xFFFFFFFF);
            binding.ivClose.setImageTintList(android.content.res.ColorStateList.valueOf(0xFF191A1D));
            return;
        }
        binding.getRoot().setBackground(new LoginGlassDrawable(requireContext(), 22f));
        binding.tvTitle.setTextColor(0xFFF1F4F5);
        binding.tvHint.setTextColor(0x99FFFFFF);
        GradientDrawable ghost = new GradientDrawable();
        ghost.setColor(0x14FFFFFF);
        ghost.setCornerRadius(ResUtil.dp2px(12));
        ghost.setStroke(ResUtil.dp2px(1), 0x40FFFFFF);
        binding.btnReload.setBackground(ghost);
        binding.btnReload.setTextColor(0xFFF1F4F5);
    }

    @Override
    protected void initView() {
        applyGlassSkin();
        binding.tvTitle.setText(title + (optionsMode ? "已登录" : "登录"));
        if (!TextUtils.isEmpty(hint)) binding.tvHint.setText(hint);
        if (optionsMode) {
            binding.webview.setVisibility(View.GONE);
            ((View) binding.webview.getParent()).setVisibility(View.GONE);
            binding.progress.setVisibility(View.GONE);
            binding.tvHint.setText("当前已登录，可重新登录或退出");
            binding.btnReload.setText("重新登录");
            binding.btnDone.setText("退出登录");
        } else {
            setupWebView();
            binding.webview.loadUrl(loginUrl);
        }
    }

    @Override
    protected void initEvent() {
        binding.ivClose.setOnClickListener(v -> dismissAllowingStateLoss());
        binding.btnReload.setOnClickListener(v -> {
            if (optionsMode) {
                switchToLoginMode();
            } else {
                binding.webview.reload();
            }
        });
        binding.btnDone.setOnClickListener(v -> {
            if (optionsMode) {
                if (logoutListener != null) logoutListener.onLogout();
                dismissAllowingStateLoss();
            } else {
                onDone();
            }
        });
    }

    /**
     * 已登录态点"重新登录"：复用当前弹窗直接切到登录模式，
     * 避免 dismiss+重建的竞态导致新弹窗被去重 guard 拦掉。
     */
    private void switchToLoginMode() {
        if (TextUtils.isEmpty(loginUrl)) return;
        optionsMode = false;
        binding.tvTitle.setText(title + "登录");
        binding.tvHint.setText(TextUtils.isEmpty(hint) ? "请在下方页面完成登录，然后点「完成登录」" : hint);
        ((View) binding.webview.getParent()).setVisibility(View.VISIBLE);
        binding.webview.setVisibility(View.VISIBLE);
        binding.progress.setVisibility(View.VISIBLE);
        binding.btnReload.setText("刷新");
        binding.btnDone.setText("完成登录");
        setupWebView();
        binding.webview.loadUrl(loginUrl);
        // 模式切换（已登录→重新登录）时高度口径随 optionsMode 变，同值重落一次；
        // 这是用户点按驱动的框内切换，不是出框摆位（出框摆位已在 onCreateDialog 落定）
        configureWindow(getDialog());
    }

    private void setupWebView() {
        WebView webView = binding.webview;
        WebViewUtil.configureBase(webView, "panlogin");
        WebSettingsHolder.apply(webView);
        webView.getSettings().setUserAgentString(userAgent);
        // 输入法修复：WebView 必须可在触摸模式下获取焦点，否则点击页面内 input 框时输入法弹不出
        webView.setFocusable(true);
        webView.setFocusableInTouchMode(true);
        webView.requestFocus(View.FOCUS_DOWN);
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
        String cookie = "";
        boolean readFailed = false;
        try {
            CookieManager cm = CookieManager.getInstance();
            String c1 = cm.getCookie("https://" + cookieDomain + "/");
            String c2 = cm.getCookie("." + cookieDomain);
            cookie = !TextUtils.isEmpty(c1) ? c1 : (!TextUtils.isEmpty(c2) ? c2 : "");
        } catch (Throwable ignored) {
            readFailed = true;
        }
        if (readFailed) {
            Notify.show("登录 Cookie 读取失败，请重试");
            return;
        }
        if (TextUtils.isEmpty(cookie)) {
            Notify.show("未检测到登录 Cookie，请先在页面内完成登录");
            return;
        }
        if (cookieValidator != null && !cookieValidator.isValid(cookie)) {
            Notify.show("未检测到有效登录，请确认已在页面内完成登录");
            return;
        }
        if (loginListener != null) loginListener.onLogin(cookie);
        dismissAllowingStateLoss();
    }

    @Override
    public void onDestroyView() {
        // 与 ShieldWebViewDialog 同口径：WebView 必须显式收尾，
        // 只靠 GC 会把页面与宿主引用一直拖住。
        try {
            if (binding != null && binding.webview != null) {
                binding.webview.stopLoading();
                binding.webview.setWebViewClient(null);
                binding.webview.setWebChromeClient(null);
                binding.webview.destroy();
            }
        } catch (Throwable ignored) {
            // 可忽略：销毁期拆 WebView 的拆除动作，其后 binding 置 null，
            // 失败无后续使用者。
        }
        binding = null;
        super.onDestroyView();
    }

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
}
