package com.fongmi.android.tv.ui.activity;

import android.app.Activity;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.viewbinding.ViewBinding;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.ActivityXingchenSettingsBinding;
import com.fongmi.android.tv.impl.Callback;
import com.fongmi.android.tv.patch.PatchInstaller;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.fongmi.android.tv.ui.dialog.AboutDialog;
import com.fongmi.android.tv.ui.dialog.ChoiceDialog;
import com.fongmi.android.tv.ui.dialog.PatchDialog;
import com.fongmi.android.tv.utils.AppVersion;
import com.fongmi.android.tv.utils.FileUtil;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.PreviousCrashTrace;
import com.fongmi.android.tv.utils.PreviousProcessExitLogger;
import com.fongmi.android.tv.utils.ResUtil;
import com.fongmi.android.tv.utils.XingChenDoh;
import com.xingchen.tv.theme.SkinSwap;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

public class XingChenSettingsActivity extends BaseActivity {

    private ActivityXingchenSettingsBinding binding;

    private final ActivityResultLauncher<String[]> patchLauncher = registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::onPatchPicked);

    public static void start(Activity activity) {
        activity.startActivity(new Intent(activity, XingChenSettingsActivity.class));
    }

    /**
     * 两套主题彻底分开（双布局，照 SettingFragment.getBinding 定式）：素白（新样子整套）走
     * 现行 activity_xingchen_settings（顶栏亮面＋六行平铺）；磨砂（老样子整套）手工 inflate
     * activity_xingchen_settings_old（HEAD 基线逐字：标题在滚动内、六行玻璃卡，外包
     * LinearLayout＋GONE topBar 桩仅为 Binding 根型/id 全等）＋bind。两布局 id 逐个同名
     * 同类型，同一份 binding 与同一套接线通用。
     */
    @Override
    protected ViewBinding getBinding() {
        if (SkinSwap.isSubai()) {
            binding = ActivityXingchenSettingsBinding.inflate(getLayoutInflater());
        } else {
            binding = ActivityXingchenSettingsBinding.bind(getLayoutInflater().inflate(R.layout.activity_xingchen_settings_old, null, false));
        }
        return binding;
    }

    @Override
    protected void initView(Bundle savedInstanceState) {
        // 顶栏让位配套（2026-11-24 顶栏批，只此一次注册；双布局后按皮分工）：
        // 素白＝根顶垫转给顶栏（rootTopToBar）、顶栏面吃掉状态栏区（barEatsStatusArea），
        // 栏面连满到屏幕上沿（顶栏在新布局内、面自带 xc_bar_face_top）；
        // 磨砂＝顶栏是 _old 里的 GONE 桩、不吃占用，让位由 _old 内层 ScrollView 自带的
        // fitsSystemWindows="true" 复原（HEAD 基线原形：整页落回状态栏之下、状态栏带透
        // 窗口底，是磨砂本形）；外包根不再落 rootFitsPadding——那会与内层 fits 叠成
        // 双倍顶垫、偏离基线。
        if (SkinSwap.isSubai()) {
            SkinSwap.rootTopToBar(binding.getRoot());
            SkinSwap.barEatsStatusArea(binding.topBar);
        }
        applySkin();
        binding.tvVersionSub.setText(AppVersion.fullName());
        binding.cardVersion.setOnClickListener(v -> AboutDialog.show(this));
        // 补丁更新：纯本地拼包（不联网、不查版），点入口选补丁文件才动。
        PatchInstaller.cleanStale(this);
        binding.cardPatch.setOnClickListener(v -> patchLauncher.launch(new String[]{"application/octet-stream"}));
        refreshLastExit();
        updateDohSub();
        binding.cardDoh.setOnClickListener(v -> ChoiceDialog.showSingle(getSupportFragmentManager(), "DoH", XingChenDoh.NAMES, XingChenDoh.getIndex(this), which -> {
            XingChenDoh.setIndex(this, which);
            updateDohSub();
        }));
        refreshCacheSize();
        binding.cardCache.setOnClickListener(v -> FileUtil.clearCache(new Callback() {
            @Override
            public void success() {
                refreshCacheSize();
                Notify.show("缓存已清理");
            }
        }));
        binding.cardBackup.setOnClickListener(v -> doBackup());
        binding.tvRestore.setOnClickListener(v -> doRestore());
    }

    private void onPatchPicked(Uri uri) {
        if (uri == null) return;
        PatchDialog.show(this, uri);
    }

    private void updateDohSub() {
        binding.tvDohSub.setText(XingChenDoh.getName(this));
    }

    // 「上次退出」：logger 启动时已把最新一条主进程死因落盘，这里只读回拼行；
    // 上次崩溃栈文件在时整行可点，点开看栈全文（PreviousCrashTrace 冷启动落盘）。
    private void refreshLastExit() {
        String summary = PreviousProcessExitLogger.lastExitSummary();
        binding.tvLastExitSub.setText(summary != null ? summary : "无记录");
        binding.cardLastExit.setOnClickListener(PreviousCrashTrace.hasTrace(this) ? v -> showPreviousCrashTrace() : null);
    }

    /** 上次崩溃栈全文弹窗：形态照 CrashActivity 的崩溃详情框（同款 Material 框＋
     *  宽 331dp 居中＋素白浅框着色），不新造 UI 风格。栈文本在框内滚动看全。 */
    private void showPreviousCrashTrace() {
        String trace = PreviousCrashTrace.readTrace(this);
        if (trace == null) return;
        AlertDialog dialog = new MaterialAlertDialogBuilder(this, R.style.ThemeOverlay_WebHTV_LightDialog)
                .setTitle(R.string.crash_details_title)
                .setMessage(trace)
                .setPositiveButton(R.string.crash_details_close, null)
                .create();
        Window window = dialog.getWindow();
        if (window != null) {
            WindowManager.LayoutParams params = window.getAttributes();
            params.width = ResUtil.dp2px(331);
            params.gravity = Gravity.CENTER;
            window.setAttributes(params);
            if (SkinSwap.isSubai()) {
                window.setBackgroundDrawableResource(R.drawable.xc_dlg_frame_subai);
                dialog.setOnShowListener(d -> {
                    // 标题视图 id 按名取：androidx.appcompat.R 在离线符号门里缺席
                    // （CrashActivity 等既有同式在门里同报此错），直引会给本文件
                    // 新增一条门错；按名解析运行时等价（id 由 appcompat 并入本包资源表）。
                    int titleId = getResources().getIdentifier("alertTitle", "id", getPackageName());
                    TextView title = titleId != 0 ? dialog.findViewById(titleId) : null;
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

    /** 本页皮面按当前皮重绘（只落底、不重复注册让位监听）：素白＝页面底落设置族
     *  令牌 xc_set_page_bg（与 SettingFragment／UiSettingsActivity 同图，暖柔白三段）；
     *  顶栏亮面由素白布局自带 xc_bar_face_top，旧单布局时代的代码挂面已摘除。
     *  磨砂＝根清底透窗口壁纸、六行卡面由 _old 布局自带 xc_setcard_v2、顶栏桩恒 GONE
     *  不落面，基线本形。 */
    private void applySkin() {
        if (SkinSwap.isSubai()) {
            binding.getRoot().setBackgroundResource(R.drawable.xc_set_page_bg);
        } else {
            binding.getRoot().setBackground(null);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        applySkin();
        refreshLastExit();
        updateDohSub();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
    }

    private void refreshCacheSize() {
        FileUtil.getCacheSize(new Callback() {
            @Override
            public void success(String result) {
                binding.tvCacheSize.setText(result);
            }
        });
    }

    private File backupDir() {
        return new File(getFilesDir(), "xc_backup");
    }

    private void doBackup() {
        try {
            File dir = backupDir();
            deleteRecursive(dir);
            if (!dir.mkdirs()) return;
            File sp = new File(getApplicationInfo().dataDir + "/shared_prefs/xingchen.xml");
            if (sp.exists()) copyFile(sp, new File(dir, "xingchen.xml"));
            File plugins = new File(getFilesDir(), "plugins");
            if (plugins.exists()) copyRecursive(plugins, new File(dir, "plugins"));
            Notify.show("备份完成");
        } catch (Exception e) {
            e.printStackTrace();
            Notify.show("备份失败");
        }
    }

    private void doRestore() {
        try {
            File dir = backupDir();
            if (!dir.exists()) {
                Notify.show("没有备份");
                return;
            }
            File spBak = new File(dir, "xingchen.xml");
            if (spBak.exists()) copyFile(spBak, new File(getApplicationInfo().dataDir + "/shared_prefs/xingchen.xml"));
            File plBak = new File(dir, "plugins");
            if (plBak.exists()) {
                deleteRecursive(new File(getFilesDir(), "plugins"));
                copyRecursive(plBak, new File(getFilesDir(), "plugins"));
            }
            XingChenDoh.apply(this);
            updateDohSub();
            Notify.show("恢复完成");
        } catch (Exception e) {
            e.printStackTrace();
            Notify.show("恢复失败");
        }
    }

    private static void copyFile(File src, File dst) throws Exception {
        try (InputStream in = new FileInputStream(src); OutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        }
    }

    private static void copyRecursive(File src, File dst) throws Exception {
        if (src.isDirectory()) {
            if (!dst.exists()) dst.mkdirs();
            File[] files = src.listFiles();
            if (files != null) for (File f : files) copyRecursive(f, new File(dst, f.getName()));
        } else {
            copyFile(src, dst);
        }
    }

    private static void deleteRecursive(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] files = f.listFiles();
            if (files != null) for (File child : files) deleteRecursive(child);
        }
        f.delete();
    }
}
