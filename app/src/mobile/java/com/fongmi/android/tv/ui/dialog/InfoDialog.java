package com.fongmi.android.tv.ui.dialog;
import android.app.Dialog;
import android.os.Bundle;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import android.text.TextUtils;
import android.view.View;

import androidx.fragment.app.FragmentActivity;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.DialogInfoBinding;
import com.fongmi.android.tv.utils.ResUtil;
import com.fongmi.android.tv.utils.Util;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.Map;

public class InfoDialog extends BaseAlertDialog {

    private DialogInfoBinding binding;
    private String header;
    private String title;
    private String url;

    public static InfoDialog create() {
        return new InfoDialog();
    }

    public InfoDialog title(CharSequence title) {
        this.title = TextUtils.isEmpty(title) ? "" : title.toString();
        args().putString("title", this.title);
        return this;
    }

    public InfoDialog headers(Map<String, String> header) {
        this.header = buildHeader(header);
        args().putString("header", this.header);
        return this;
    }

    public InfoDialog url(String url) {
        this.url = TextUtils.isEmpty(url) ? "" : url.startsWith("data") ? url.substring(0, Math.min(url.length(), 128)).concat("...") : url;
        args().putString("url", this.url);
        return this;
    }

    // 文案走 arguments 存一份：系统重建弹窗时实例字段会丢，arguments 能原样恢复。
    private android.os.Bundle args() {
        android.os.Bundle args = getArguments();
        if (args == null) {
            args = new android.os.Bundle();
            setArguments(args);
        }
        return args;
    }

    public void show(FragmentActivity activity) {
        show(activity.getSupportFragmentManager(), null);
    }

    @Override
    protected ViewBinding getBinding() {
        return binding = com.xingchen.tv.theme.SkinSwap.isSubai() ? DialogInfoBinding.inflate(getLayoutInflater()) : DialogInfoBinding.bind(getLayoutInflater().inflate(R.layout.dialog_info_old, null, false));
    }

    @Override
    protected MaterialAlertDialogBuilder getBuilder() {
        return new MaterialAlertDialogBuilder(requireActivity(), R.style.ThemeOverlay_WebHTV_LightDialog).setView(getBinding().getRoot());
    }

    @Override
    @NonNull
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        Dialog dialog = super.onCreateDialog(savedInstanceState);
        // 摆位在 show 之前落定（原 onStart 里 setWidth 是出框后改宽，会动一下）
        // 居中框宽写死（2026-11-24 C2 批）：宽＝原公式（横 0.62f／竖 0.92f）竖屏值
        // 0.92×360＝331dp（横屏参考＝0.62×屏宽）。高不钉：正文（header/url）是无上限
        // 多行动态文本、无既有封顶值可换算，根已是 NestedScrollView 自带内滚——
        // 高度钉值量不出，已停下报回交卷，不许自创数值。
        if (dialog.getWindow() != null) {
            android.view.WindowManager.LayoutParams params = dialog.getWindow().getAttributes();
            params.width = ResUtil.dp2px(331);
            params.gravity = android.view.Gravity.CENTER;
            dialog.getWindow().setAttributes(params);
        }
        return dialog;
    }

    public void onStart() {
        super.onStart();
    }

    @Override
    protected void initView() {
        // 弹窗框换皮（统一落码规格 §2）：内容视图就绪后对根视图调一次，根背景由 SkinSwap 接管
        com.xingchen.tv.theme.SkinSwap.dialogFrame(binding.getRoot());
        android.os.Bundle args = getArguments();
        if (args != null) {
            header = args.getString("header", header);
            title = args.getString("title", title);
            url = args.getString("url", url);
        }
        if (header == null) header = "";
        if (title == null) title = "";
        if (url == null) url = "";
        binding.url.setText(url);
        binding.title.setText(title);
        binding.header.setText(header);
        binding.title.setSingleLine(title.contains(url));
        binding.url.setVisibility(TextUtils.isEmpty(url) ? View.GONE : View.VISIBLE);
        binding.header.setVisibility(TextUtils.isEmpty(header) ? View.GONE : View.VISIBLE);
    }

    @Override
    protected void initEvent() {
        binding.url.setOnClickListener(this::onShare);
        binding.url.setOnLongClickListener(v -> onCopy(url));
        binding.header.setOnLongClickListener(v -> onCopy(header));
    }

    private void onShare(View view) {
        if (requireActivity() instanceof Listener) ((Listener) requireActivity()).onShare(title);
        dismiss();
    }

    private boolean onCopy(String text) {
        Util.copy(text);
        return true;
    }

    private String buildHeader(Map<String, String> headers) {
        if (headers == null || headers.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (String key : headers.keySet()) sb.append(key).append(" : ").append(headers.get(key)).append("\n");
        return Util.substring(sb.toString());
    }

    public interface Listener {

        void onShare(CharSequence title);
    }
}
