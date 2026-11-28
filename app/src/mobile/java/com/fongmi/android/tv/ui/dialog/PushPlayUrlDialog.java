package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.inputmethod.EditorInfo;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.Constant;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.bean.Device;
import com.fongmi.android.tv.databinding.DialogPushTextCommandBinding;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.Sniffer;
import com.fongmi.android.tv.utils.Util;
import com.github.catvod.net.OkHttp;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.IOException;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.FormBody;
import okhttp3.Response;

public class PushPlayUrlDialog extends BaseAlertDialog {

    private Device device;
    private final okhttp3.OkHttpClient client = OkHttp.client(Constant.TIMEOUT_SYNC);
    private DialogPushTextCommandBinding binding;
    private Call call;

    private PushPlayUrlDialog(Device device) {
        this.device = device;
    }

    public static PushPlayUrlDialog create(Device device) {
        return new PushPlayUrlDialog(device);
    }

    public void show(androidx.fragment.app.FragmentActivity activity) {
        if (activity.getSupportFragmentManager().isStateSaved()) return;
        if (activity.getSupportFragmentManager().findFragmentByTag("push_play_url") == null) show(activity.getSupportFragmentManager(), "push_play_url");
    }

    @Override
    protected ViewBinding getBinding() {
        return binding = com.xingchen.tv.theme.SkinSwap.isSubai() ? DialogPushTextCommandBinding.inflate(LayoutInflater.from(requireActivity())) : DialogPushTextCommandBinding.bind(LayoutInflater.from(requireActivity()).inflate(R.layout.dialog_push_text_command_old, null, false));
    }

    @Override
    protected MaterialAlertDialogBuilder getBuilder() {
        return new MaterialAlertDialogBuilder(requireActivity(), R.style.ThemeOverlay_WebHTV_LightDialog).setView(getBinding().getRoot());
    }

    @Override
    @NonNull
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        Dialog dialog = super.onCreateDialog(savedInstanceState);
        // 居中框尺寸写死（2026-11-24 他亲裁，W6 补漏）：与 ApkPushUrlDialog 同框
        // 同口径——原先无任何尺寸落定、全靠系统自适应。宽写死 320dp（同类已达标
        // 短框定值）；高＝按终宽把窗面整体实测一遍后写死为该实测值（短框定高、
        // 内容恒定不变），连同 Gravity.CENTER 在 show 之前一次落定。尺寸两皮
        // 同口径：同一量法量各自布局，规则不分皮。
        if (dialog.getWindow() != null) {
            android.view.Window window = dialog.getWindow();
            android.view.WindowManager.LayoutParams lp = window.getAttributes();
            int width = com.fongmi.android.tv.utils.ResUtil.dp2px(320);
            android.view.View decor = window.getDecorView();
            decor.measure(android.view.View.MeasureSpec.makeMeasureSpec(width, android.view.View.MeasureSpec.EXACTLY),
                    android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED));
            lp.width = width;
            lp.height = decor.getMeasuredHeight();
            lp.gravity = android.view.Gravity.CENTER;
            window.setAttributes(lp);
        }
        return dialog;
    }

    @Override
    protected void initView() {
        // 弹窗框换皮（统一落码规格 §2，七面工单 B-02）：内容视图就绪后对根视图调一次，根背景由 SkinSwap 接管
        com.xingchen.tv.theme.SkinSwap.dialogFrame(binding.getRoot());
        binding.title.setText(getString(R.string.push_play_target, device == null ? "" : device.getName()));
        binding.inputLayout.setHint(R.string.remote_trust_push_url);
        binding.positive.setText(R.string.remote_trust_send_push);
        CharSequence clip = Util.getClipText();
        if (!TextUtils.isEmpty(clip)) binding.input.setText(Sniffer.getUrl(clip.toString()));
    }

    @Override
    public void onStart() {
        super.onStart();
        binding.input.requestFocus();
    }

    @Override
    protected void initEvent() {
        binding.negative.setOnClickListener(v -> dismiss());
        binding.positive.setOnClickListener(v -> send());
        if (binding.btnMore != null) {
            binding.btnMore.setOnClickListener(v -> selectDevice());
        }
        binding.input.setOnEditorActionListener((textView, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                send();
                return true;
            }
            return false;
        });
    }

    private void selectDevice() {
        PushPlayDialog.create().listener(device -> {
            this.device = device;
        }).show((androidx.fragment.app.FragmentActivity) getContext());
    }

    private void send() {
        String url = binding.input.getText() == null ? "" : binding.input.getText().toString().trim();
        if (TextUtils.isEmpty(url)) {
            Notify.show(R.string.push_play_url_required);
            binding.input.requestFocus();
            return;
        }
        if (device == null || TextUtils.isEmpty(device.getIp())) {
            Notify.show(R.string.device_offline);
            dismissAllowingStateLoss();
            return;
        }
        binding.positive.setEnabled(false);
        call = OkHttp.newCall(client, device.getIp().concat("/action?do=push"), new FormBody.Builder().add("url", url).build());
        call.enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                if (call.isCanceled()) return;
                App.post(() -> failed(e.getMessage()));
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) {
                try (Response res = response) {
                    String body = res.body() == null ? "" : res.body().string().trim();
                    App.post(() -> {
                        if (res.isSuccessful() && "OK".equals(body)) {
                            Notify.show(R.string.push_play_success);
                            dismissAllowingStateLoss();
                        } else failed(res.isSuccessful() ? null : "HTTP " + res.code());
                    });
                } catch (IOException e) {
                    App.post(() -> failed(e.getMessage()));
                }
            }
        });
    }

    private void failed(String reason) {
        if (binding == null) return;
        binding.positive.setEnabled(true);
        Notify.show(TextUtils.isEmpty(reason) ? getString(R.string.push_play_failed) : getString(R.string.push_play_failed_reason, reason));
    }

    @Override
    public void onDestroyView() {
        if (call != null) call.cancel();
        binding = null;
        super.onDestroyView();
    }
}
