package com.fongmi.android.tv.node;

import android.app.Activity;
import android.app.Dialog;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.TextView;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.DialogNodeProgressBinding;
import com.fongmi.android.tv.utils.ResUtil;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.Locale;

/**
 * 猫源首次启动的进度对话框：下载 Node 运行时要几十 MB，没有可见反馈的话
 * 用户只会看到界面卡住不动。
 *
 * <p>整个启动流程跑在配置加载的后台线程上，没有可靠的 Activity；所以这里
 * 每次更新都重新取前台 Activity，取不到就静默跳过（通知栏那份仍在推进度）。
 * 所有 UI 操作都 post 到主线程。
 */
final class NodeDialog {

    /** 速度按滑动窗口算，窗口太短会剧烈抖动。 */
    private static final long SPEED_WINDOW = 1500;

    private Dialog dialog;
    private DialogNodeProgressBinding binding;
    /** 弹窗依附的 Activity；它一旦销毁就必须放手，否则会把 Activity 一直持有到流程结束。 */
    private java.lang.ref.WeakReference<Activity> host;
    private long windowStart;
    private long windowBytes;
    private long lastDone;
    private String speed = "";

    static NodeDialog create() {
        return new NodeDialog();
    }

    void show() {
        App.post(() -> {
            // 宿主口径与 alive()/detach() 统一（G1 结构改法）：先入 WeakReference 再回读，
            // 引用为空＝宿主已不在，自然不弹并顺手 detach，不判活
            host = new java.lang.ref.WeakReference<>(App.activity());
            Activity activity = host.get();
            if (activity == null) {
                detach();
                return;
            }
            if (dialog != null && dialog.isShowing()) return;
            try {
                binding = DialogNodeProgressBinding.inflate(LayoutInflater.from(activity));
                dialog = new MaterialAlertDialogBuilder(activity, R.style.ThemeOverlay_WebHTV_LightDialog)
                        .setTitle(R.string.node_title)
                        .setView(binding.getRoot())
                        // 允许退到后台：下载可能要一分钟以上，不该把用户锁在弹窗里
                        .setNegativeButton(R.string.node_background, (d, w) -> d.dismiss())
                        .setCancelable(true)
                        .create();
                configureWindow();
                dialog.show();
            } catch (Exception ignored) {
            }
        });
    }

    /**
     * 居中框定式（fix11 件 5，show 前落定）：两皮同钉宽 331dp（照同族先例——
     * AboutDialog/ShieldWebViewDialog 等 C1 钉死批的公版换算值，360dp 竖屏
     * 0.92×360＝331.2→331）＋显式 CENTER。素白加浅框定式：窗面换
     * xc_dlg_frame_subai、题/正文翻墨、钮翻金 #B8862E；磨砂保留 Material
     * 原面、只钉几何，不强加 dialog_glass。
     *
     * <p>fix12 订正：窗参数与窗面 show 前落定有效、保持原位；自定义布局
     * 四行（Binding 视图、show 前已存在）的着色亦保持原位。但 AlertDialog
     * 的标题与按钮视图在 show() 触发 onCreate 时才建，show 前
     * findViewById(alertTitle) 与 getButton(...) 全取 null、被判空守卫静默
     * 跳过（fix11 件 5 该两处实为空操作）——照树内定式（AdBlockActivity、
     * UiSettingsActivity 同类框：钮在 show 后经 OnShowListener 落、标题在
     * show 后取）把标题与「后台」钮的着色挪进 OnShowListener，判空守卫
     * 照定式保留。着色只在素白支执行，磨砂支零着色。
     */
    private void configureWindow() {
        if (dialog == null) return;
        Window window = dialog.getWindow();
        if (window == null) return;
        WindowManager.LayoutParams params = window.getAttributes();
        params.width = ResUtil.dp2px(331);
        params.gravity = Gravity.CENTER;
        window.setAttributes(params);
        if (!com.xingchen.tv.theme.SkinSwap.isSubai()) return;
        window.setBackgroundDrawableResource(R.drawable.xc_dlg_frame_subai);
        if (binding != null) {
            binding.status.setTextColor(0xFF191A1D);
            binding.detail.setTextColor(0xFF5F6267);
            binding.speed.setTextColor(0xFF5F6267);
            binding.hint.setTextColor(0xFF5F6267);
            // 素白支进度条补墨（金框批，照 BackupProgressDialog 分皮口径：条走墨；磨砂不进本支）
            binding.progress.setIndicatorColor(0xFF191A1D);
        }
        dialog.setOnShowListener(d -> {
            TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
            if (title != null) title.setTextColor(0xFF191A1D);
            if (dialog instanceof androidx.appcompat.app.AlertDialog) {
                android.widget.Button negative = ((androidx.appcompat.app.AlertDialog) dialog)
                        .getButton(android.content.DialogInterface.BUTTON_NEGATIVE);
                if (negative != null) negative.setTextColor(0xFFB8862E);
            }
        });
    }

    /** 阶段性文案，无字节进度（如"解压中"、"启动服务"）。 */
    void status(String text) {
        App.post(() -> {
            if (!alive()) return;
            binding.status.setText(text);
            binding.progress.setIndeterminate(true);
            binding.detail.setText("");
            binding.speed.setText("");
        });
        resetSpeed();
    }

    /** 下载进度：百分比、已下载/总量、实时速度。 */
    void progress(String text, long done, long total) {
        String detail = total > 0 ? App.get().getString(R.string.node_size_pair, size(done), size(total)) : size(done);
        int percent = total > 0 ? (int) Math.min(100, done * 100 / total) : -1;
        String rate = rate(done);
        App.post(() -> {
            if (!alive()) return;
            binding.status.setText(percent >= 0 ? text + "  " + percent + "%" : text);
            binding.detail.setText(detail);
            binding.speed.setText(rate);
            if (percent >= 0) {
                binding.progress.setIndeterminate(false);
                binding.progress.setMax(100);
                binding.progress.setProgressCompat(percent, true);
            } else {
                binding.progress.setIndeterminate(true);
            }
        });
    }

    void dismiss() {
        App.post(() -> {
            try {
                if (dialog != null && dialog.isShowing()) dialog.dismiss();
            } catch (Exception ignored) {
            } finally {
                detach();
            }
        });
    }

    /**
     * 对话框还在、且它当初依附的那个 Activity 仍然有效。
     *
     * <p>判据必须是 host 而不是当前前台 Activity：用户切到别的页面后旧 Activity 会销毁，
     * 此时继续操作它的视图会抛异常，也会把它一直持有着。
     */
    private boolean alive() {
        if (dialog == null || binding == null) return false;
        // 判据只认 WeakReference 回读（与 show() 同口径，G1 结构改法）：
        // 宿主被回收＝引用为空，就地放手。不再加 isFinishing/isDestroyed
        // 判活——宿主销毁时对话框由窗口系统连带摘除、isShowing() 自然为
        // false；对已摘除对话框的视图写字是无附着空写，不抛异常。旧形在
        // 回读之外再判活，是同一个问题查两遍（2026-11-21 批6 按 G1 口径摘）。
        Activity activity = host == null ? null : host.get();
        if (activity == null) {
            detach();
            return false;
        }
        return dialog.isShowing();
    }

    /** host 已失效时就地放手，不再触碰它的视图。 */
    private void detach() {
        dialog = null;
        binding = null;
        host = null;
    }

    private void resetSpeed() {
        windowStart = 0;
        windowBytes = 0;
        lastDone = 0;
        speed = "";
    }

    /**
     * 由累计已下载字节推算速度。回调间隔不固定，所以累计一个时间窗口再折算，
     * 窗口未满就沿用上一次的值，避免数字乱跳。
     */
    private String rate(long done) {
        long now = System.currentTimeMillis();
        if (windowStart == 0) {
            windowStart = now;
            lastDone = done;
            return speed;
        }
        long delta = done - lastDone;
        if (delta > 0) windowBytes += delta;
        lastDone = done;
        long elapsed = now - windowStart;
        if (elapsed >= SPEED_WINDOW) {
            long perSecond = windowBytes * 1000 / elapsed;
            speed = App.get().getString(R.string.node_speed, size(perSecond));
            windowStart = now;
            windowBytes = 0;
        }
        return speed;
    }

    private static String size(long bytes) {
        if (bytes < 1024) return bytes + "B";
        if (bytes < 1048576) return String.format(Locale.US, "%.0fKB", bytes / 1024f);
        return String.format(Locale.US, "%.1fMB", bytes / 1048576f);
    }
}
