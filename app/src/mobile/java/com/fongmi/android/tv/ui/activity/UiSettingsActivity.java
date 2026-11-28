package com.fongmi.android.tv.ui.activity;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.SeekBar;
import android.widget.TextView;

import com.fongmi.android.tv.R;
import androidx.viewbinding.ViewBinding;
import com.fongmi.android.tv.databinding.ActivityUiSettingsBinding;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.PreviousCrashTrace;
import com.xingchen.tv.theme.SkinSwap;
import com.xingchen.tv.theme.ThemeManager;
import com.xingchen.tv.theme.XingChenTheme;

public class UiSettingsActivity extends BaseActivity {
    private ActivityUiSettingsBinding binding;

    public static void start(Activity activity) {
        activity.startActivity(new Intent(activity, UiSettingsActivity.class));
    }

    /**
     * 两套主题彻底分开（双布局）：素白（新样子整套）走现行 activity_ui_settings（B 稿平铺行、
     * 无顶栏、ConstraintLayout 三等分缩略图）；磨砂（老样子整套）手工 inflate activity_ui_settings_old
     * （38bbe1cab 版：xc_setcard_v2 卡面、老分段、80×120 横滑缩略图、原生 Switch）＋bind。
     * 两布局 id 逐个对照：仅 wp_thumbs 老布局没有，已在老布局补 GONE 占位（同名同类型），
     * 其余全部同名同类型，同一份 binding 通用；老专属形态只在 applySkin／setSegSelected／
     * refreshThumbSkin 的磨砂分支里碰。
     */
    @Override
    protected ViewBinding getBinding() {
        if (SkinSwap.isSubai()) {
            binding = ActivityUiSettingsBinding.inflate(getLayoutInflater());
        } else {
            View root = getLayoutInflater().inflate(R.layout.activity_ui_settings_old, null);
            binding = ActivityUiSettingsBinding.bind(root);
        }
        return binding;
    }

    @Override
    protected void initView(Bundle savedInstanceState) {
        initCoverSizeSection();
        initOrientSection();
        initRatioSection();
        initThemeSection();
        initWallpaperSection();

        updateCoverSizeUI();
        updateOrientUI();
        updateRatioUI();updateVisibility();
    }

    private String getPref(String key, String def) {
        return getSharedPreferences("xingchen", MODE_PRIVATE).getString(key, def);
    }

    private void setPref(String key, String value) {
        getSharedPreferences("xingchen", MODE_PRIVATE).edit().putString(key, value).apply();
        if (key.startsWith("cover_")) markCoverChanged();
    }

    /** 封面变更代次：只递增不清零，每个分类碎片各自比对自己已应用的代次，
     * 避免旧的一次性布尔被先 resume 的碎片消费掉、其余页签永远收不到。 */
    private void markCoverChanged() {
        android.content.SharedPreferences sp = getSharedPreferences("xingchen", MODE_PRIVATE);
        sp.edit().putLong("cover_gen", sp.getLong("cover_gen", 0) + 1).apply();
    }

    private void setPrefAndUpdate(String key, String value, Runnable update) {
        setPref(key, value);
        update.run();
    }

    private void initCoverSizeSection() {
        binding.segCoverSmall.setOnClickListener(v -> setCoverSize(0, this::updateCoverSizeUI));
        binding.segCoverMedium.setOnClickListener(v -> setCoverSize(1, this::updateCoverSizeUI));
        binding.segCoverLarge.setOnClickListener(v -> setCoverSize(2, this::updateCoverSizeUI));
        updateCoverSizeUI();
    }

    private void updateCoverSizeUI() {
        int size = com.fongmi.android.tv.setting.PlayerSetting.getSize();
        setSegSelected(binding.segCoverSmall, size == 0);
        setSegSelected(binding.segCoverMedium, size == 1);
        setSegSelected(binding.segCoverLarge, size == 2);
        String name = size == 0 ? "小" : (size == 3 ? "特大" : (size == 2 ? "大" : "中"));
        int column = com.fongmi.android.tv.Product.getColumn(this);
        binding.tvCoverDesc.setText(name + "封面：一行显示 " + column + " 个海报");
    }

    private void initOrientSection() {
        binding.segOrientPortrait.setOnClickListener(v -> setPrefAndUpdate("cover_orient", "portrait", this::updateOrientUI));
        binding.segOrientLandscape.setOnClickListener(v -> setPrefAndUpdate("cover_orient", "landscape", this::updateOrientUI));
        updateOrientUI();
    }

    private void updateOrientUI() {
        String orient = getPref("cover_orient", "portrait");
        setSegSelected(binding.segOrientPortrait, "portrait".equals(orient));
        setSegSelected(binding.segOrientLandscape, "landscape".equals(orient));
    }

    private void initRatioSection() {
        binding.segRatio23.setOnClickListener(v -> setPrefAndUpdate("cover_ratio", "2:3", this::updateRatioUI));
        binding.segRatio34.setOnClickListener(v -> setPrefAndUpdate("cover_ratio", "3:4", this::updateRatioUI));
        binding.segRatio916.setOnClickListener(v -> setPrefAndUpdate("cover_ratio", "9:16", this::updateRatioUI));
        updateRatioUI();
    }

    private void updateRatioUI() {
        String ratio = getPref("cover_ratio", "2:3");
        setSegSelected(binding.segRatio23, "2:3".equals(ratio));
        setSegSelected(binding.segRatio34, "3:4".equals(ratio));
        setSegSelected(binding.segRatio916, "9:16".equals(ratio));
    }

    /** 分段钮选中态按态分：
     * 素白（新样子）＝现行稿 .seg button.on：金 #E9A63B（与全局 --gold #B8862E 是稿中两个不同值，不混用）、
     * 白字、粗体；金影 0 3px 9px -2px rgba(233,166,59,.6) 在 Android 侧以 elevation 3dp 近似。
     * 未选照稿 .seg button：透明底、字 #5F6267（ink2）。用本页专属 drawable，不动多页共用的 seg_selected。
     * 磨砂（老样子）＝38bbe1cab 版原样：seg_selected／seg_unselected、白字／#333333，不碰字形与 elevation。 */
    private void setSegSelected(TextView tv, boolean selected) {
        if (!SkinSwap.isSubai()) {
            if (selected) {
                tv.setBackgroundResource(R.drawable.seg_selected);
                tv.setTextColor(0xFFFFFFFF);
            } else {
                tv.setBackgroundResource(R.drawable.seg_unselected);
                tv.setTextColor(0xFF333333);
            }
            return;
        }
        if (selected) {
            tv.setBackgroundResource(R.drawable.xc_ui_seg_selected);
            tv.setTextColor(0xFFFFFFFF);
            tv.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
            tv.setElevation(3f * getResources().getDisplayMetrics().density);
        } else {
            tv.setBackgroundResource(R.drawable.xc_ui_seg_unselected);
            tv.setTextColor(0xFF5F6267);
            tv.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.NORMAL);
            tv.setElevation(0f);
        }
    }


    private void initThemeSection() {
        binding.segThemeMosha.setOnClickListener(v -> setSkin(XingChenTheme.SKIN_MOSHA));
        binding.segThemeSubai.setOnClickListener(v -> setSkin(XingChenTheme.SKIN_SUBAI));
        updateThemeUI();
        applySkin();
    }

    private void updateThemeUI() {
        boolean subai = SkinSwap.isSubai();
        setSegSelected(binding.segThemeMosha, !subai);
        setSegSelected(binding.segThemeSubai, subai);
        binding.tvThemeDesc.setText(subai ? "当前：素白（新的样子：简洁立体、无卡片）" : "当前：磨砂（原来的样子：卡片＋壁纸）");
    }

    /** 切换皮：落盘＋换内存主题＋本页当场重绘（不重启、不丢状态）；其余本批页面回前台时各自重绘。 */
    private void setSkin(String skin) {
        XingChenTheme theme = XingChenTheme.load(this);
        if (skin != null && skin.equals(theme.skin)) return;
        // 切皮闪退取证标记（诊断件，只记不用）：赶在落盘前记下要切去哪；切换途中
        // 进程若死，下次冷启动 PreviousCrashTrace 把这条事实拼进上次崩溃栈文件
        // 头部；正常切完回到本页 onResume 即清。标记写失败不许拦切换（件内自守）。
        PreviousCrashTrace.markSkinSwitchPending(this, skin);
        theme.skin = skin;
        theme.save(this);
        ThemeManager.get().setTheme(theme);
        // 开屏入口不在此处同步（181 切皮闪退订正）：当场启停入口必停用一条，
        // 而当前任务的根组件正是启动时在位的那条——运行中停用它，系统核验
        // 任务根失效即拆栈落桌面（两方向同罪，DONT_KILL_APP 只保进程不保任务）。
        // 入口启停的唯一写方收口在 ThemeManager.init：皮已落盘，下次冷启
        // App.onCreate 在任何任务建立之前按已存皮对齐，新皮开屏从那次冷启起
        // 生效；本行只换皮面，不碰组件状态。
        // 两套主题彻底分开后本页是双布局（老骨架/新骨架）：切皮须当场按新皮
        // 重选布局整套重建，只重绘卡面会留旧骨架串味。recreate 是 App 内既有
        // 手法（外观弹窗改 UI 缩放同路）；重建后 onCreate→initThemeSection 按
        // 新皮落分段选中态与壁纸卡显隐，不会再回本法（仅点击分段才走），无递归。
        recreate();
    }

    /**
     * 本页按当前态整页重绘（两套主题彻底分开，卡面＋页面底＋壁纸卡显隐＋壁纸缩略图）：
     * 素白（新样子整套）＝B 稿平铺：行底发丝线在布局 XML 直挂、页面底落中央令牌
     * xc_set_page_bg（2026-11-23 定版暖柔白渐变，与设置页同图），缩略图走 refreshThumbSkin 新框；
     * 用户 2026-11-23 亲定：素白不用壁纸，壁纸卡整卡隐藏。
     * 磨砂（老样子整套）＝38bbe1cab 版 applySkin 原样：五卡＋三缩略图逐件 SkinSwap.card
     * （磨砂档落 xc_setcard_v2 系——173 批 SkinSwap.card 指向的多页共用老玻璃卡本体；
     * 老布局卡面／缩略图底自带同 drawable，此调用为同值重申），页面底清掉、透出宿主壁纸层
     * （模糊靠现行 wallpaperBlur 链供给），壁纸卡显示，不走 refreshThumbSkin（那是新样子框）。
     * setSkin 后本页即时重绘仍走本方法（现行机制保留，不重启、不丢状态）；布局结构本身
     * 按进入本页时的态在 getBinding 选定，切态后重进本页才是另一套布局。
     */
    private void applySkin() {
        if (!SkinSwap.isSubai()) {
            SkinSwap.card(binding.cardCover);
            SkinSwap.card(binding.cardOrient);
            SkinSwap.card(binding.cardRatio);
            SkinSwap.card(binding.cardTheme);
            SkinSwap.card(binding.cardWallpaper);
            SkinSwap.card(binding.thumbDefault);
            SkinSwap.card(binding.thumbLocal);
            SkinSwap.card(binding.thumbUrl);
            binding.cardWallpaper.setVisibility(View.VISIBLE);
            binding.getRoot().setBackgroundColor(0x00000000);
            return;
        }
        // 平铺形（B 稿 06，他 2026-11-24 裁定按稿做）：行底发丝线由素白布局 XML 直挂
        // xc_ui_row_hairline，本支不再换卡面（xc_ui_gcard_subai 随之无引用、已在死件清理中摘除）。
        // 用户 2026-11-23 亲定：素白不用壁纸，壁纸段整段隐藏；切回磨砂再出来（稿同规则）。
        binding.cardWallpaper.setVisibility(View.GONE);
        // 页面底收中央令牌（2026-11-23 定版暖柔白渐变，与设置页同图 xc_set_page_bg；旧硬编码纯色 #F7F6F2 摘除）。
        binding.getRoot().setBackgroundResource(R.drawable.xc_set_page_bg);
        refreshThumbSkin();
    }

    /** 壁纸缩略图按皮换底（只在素白侧调用），当前壁纸类型对应的那张加稿 .wp-slot.sel 的 2dp 金环 #E9A63B（drawable 层近似）。 */
    private void refreshThumbSkin() {
        boolean subai = SkinSwap.isSubai();
        String type = ThemeManager.get().getTheme() == null ? null : ThemeManager.get().getTheme().wallpaperType;
        binding.thumbDefault.setBackgroundResource(thumbRes(subai, XingChenTheme.WP_BUILTIN.equals(type)));
        binding.thumbLocal.setBackgroundResource(thumbRes(subai, XingChenTheme.WP_LOCAL.equals(type)));
        binding.thumbUrl.setBackgroundResource(thumbRes(subai, XingChenTheme.WP_URL.equals(type)));
    }

    private int thumbRes(boolean subai, boolean selected) {
        if (subai) return selected ? R.drawable.xc_wp_thumb_subai_sel : R.drawable.xc_wp_thumb_subai;
        return selected ? R.drawable.xc_wp_thumb_mosha_sel : R.drawable.xc_wp_thumb_mosha;
    }

    private void initWallpaperSection() {
        binding.segWpDefault.setOnClickListener(v -> setWallpaper(XingChenTheme.WP_BUILTIN, "shanjian"));
        binding.segWpLocal.setOnClickListener(v -> pickLocalWallpaper());
        binding.segWpUrl.setOnClickListener(v -> inputUrlWallpaper());
        // Thumbnails click to select
        binding.thumbDefault.setOnClickListener(v -> setWallpaper(XingChenTheme.WP_BUILTIN, "shanjian"));
        binding.thumbLocal.setOnClickListener(v -> pickLocalWallpaper());
        binding.thumbUrl.setOnClickListener(v -> inputUrlWallpaper());
        // Blur switch
        boolean blur = getSharedPreferences("xingchen", MODE_PRIVATE).getBoolean("wallpaper_blur", false);
        binding.switchBlur.setChecked(blur);
        binding.switchBlur.setOnCheckedChangeListener((btn, isChecked) -> {
            try {
                XingChenTheme theme = XingChenTheme.load(this);
                theme.wallpaperBlur = isChecked;
                theme.save(this);
                com.xingchen.tv.theme.ThemeManager.get().setTheme(theme);
                com.xingchen.tv.theme.ThemeManager.get().apply(this);
            } catch (Exception e) {
                Notify.show("壁纸模糊设置保存失败，未生效");
            }
        });
        updateWallpaperUI();
        updateThumbnails();
    }

    private void updateThumbnails() {
        try {
            XingChenTheme theme = XingChenTheme.load(this);
            // Default thumbnail: always show builtin
            // Local thumbnail: show if wallpaperType is local
            if (XingChenTheme.WP_LOCAL.equals(theme.wallpaperType) && theme.wallpaperValue != null) {
                com.bumptech.glide.Glide.with(this).load(theme.wallpaperValue).into(binding.thumbLocal);
            }
            // URL thumbnail: show if wallpaperType is url
            if (XingChenTheme.WP_URL.equals(theme.wallpaperType) && theme.wallpaperValue != null) {
                com.bumptech.glide.Glide.with(this).load(theme.wallpaperValue).into(binding.thumbUrl);
            }
        } catch (Exception e) {
            android.util.Log.e("UiSettingsActivity", "UiSettingsActivity.updateThumbnails failed", e);
        }
    }

    private void setWallpaper(String type, String value) {
        XingChenTheme theme = XingChenTheme.load(this);
        theme.wallpaperType = type;
        theme.wallpaperValue = value;
        theme.save(this);
        try {
            com.xingchen.tv.theme.ThemeManager.get().setTheme(theme);
            com.xingchen.tv.theme.ThemeManager.get().apply(this);
        } catch (Exception e) {
            Notify.show("主题已保存，但应用失败，重新进入本页后生效");
        }
        updateWallpaperUI();
        updateThumbnails();
    }

    private void pickLocalWallpaper() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("image/*");
        startActivityForResult(intent, 1001);
    }

    private void inputUrlWallpaper() {
        com.google.android.material.dialog.MaterialAlertDialogBuilder builder = new com.google.android.material.dialog.MaterialAlertDialogBuilder(this, R.style.ThemeOverlay_WebHTV_LightDialog);
        builder.setTitle("输入图片URL");
        final android.widget.EditText input = new android.widget.EditText(this);
        // 分皮（W5 项17）：素白保持现行样式——输入框内体按统一落码规格 §3 输入框口径（七面工单 B-19）：
        // xc_dlg_input_bg 底、内距 9/12、13sp 墨字、提示 ink3；磨砂恢复系统原样——不落任何样式、
        // 裸 EditText 默认底/距/字（引入素白样式之前的写法）。框体与钮的落定见下方 create 后段
        // （第八轮修复件：宽钉 320＋显式 CENTER＋show 前落定，素白另换实底框面与钮色）。
        if (SkinSwap.isSubai()) {
            float density = getResources().getDisplayMetrics().density;
            input.setBackgroundResource(R.drawable.xc_dlg_input_bg);
            input.setPadding(Math.round(12 * density), Math.round(9 * density), Math.round(12 * density), Math.round(9 * density));
            input.setTextSize(13);
            input.setTextColor(android.graphics.Color.parseColor("#191A1D"));
            input.setHintTextColor(android.graphics.Color.parseColor("#8B8E94"));
        }
        builder.setView(input);
        builder.setPositiveButton("确定", (d, w) -> {
            String url = input.getText().toString().trim();
            if (!url.isEmpty()) {
                downloadAndSetWallpaper(url);
            }
        });
        builder.setNegativeButton("取消", null);
        androidx.appcompat.app.AlertDialog dialog = builder.create();
        // 宽钉＋居中在 show 之前落定（第八轮修复件）：两皮同宽 320dp、显式 CENTER。
        // 宽值出处：同型 Material 输入框 AdBlockActivity 关键词框的已落口径（两皮同宽
        // 320dp＋CENTER＋show 前落定）与稿规范区「居中框宽写死 320dp」；高不钉——Material
        // 面板度量树内量不出，照 AdBlock 同框先例留自适应。
        // 按皮分流：素白换实底框面 xc_dlg_frame_subai，钮色随素白定式（主钮
        // xc_dlg_btn_primary 白字、闲置钮 xc_dlg_btn_idle 墨字、标题墨 #191A1D；钮在
        // show 后经 OnShow 落，照 AdBlock 同定式）；磨砂框面与 Material 主题一字不动。
        boolean subai = SkinSwap.isSubai();
        if (dialog.getWindow() != null) {
            android.view.WindowManager.LayoutParams lp = dialog.getWindow().getAttributes();
            lp.width = com.fongmi.android.tv.utils.ResUtil.dp2px(320);
            lp.height = android.view.WindowManager.LayoutParams.WRAP_CONTENT;
            lp.gravity = android.view.Gravity.CENTER;
            dialog.getWindow().setAttributes(lp);
            if (subai) dialog.getWindow().setBackgroundDrawableResource(R.drawable.xc_dlg_frame_subai);
        }
        if (subai) {
            dialog.setOnShowListener(d -> {
                android.widget.Button pos = dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE);
                if (pos != null) {
                    pos.setBackgroundResource(R.drawable.xc_dlg_btn_primary);
                    pos.setTextColor(0xFFFFFFFF);
                }
                android.widget.Button neg = dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEGATIVE);
                if (neg != null) {
                    neg.setBackgroundResource(R.drawable.xc_dlg_btn_idle);
                    neg.setTextColor(0xFF191A1D);
                }
                TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
                if (title != null) title.setTextColor(0xFF191A1D);
            });
        }
        dialog.show();
    }

    private void downloadAndSetWallpaper(String url) {
        new Thread(() -> {
            try {
                java.net.URL u = new java.net.URL(url);
                java.io.InputStream in = u.openStream();
                java.io.File outFile = new java.io.File(getFilesDir(), "wallpaper_url.jpg");
                java.io.FileOutputStream out = new java.io.FileOutputStream(outFile);
                byte[] buf = new byte[8192];
                int len;
                while ((len = in.read(buf)) > 0) out.write(buf, 0, len);
                out.close();
                in.close();
                runOnUiThread(() -> setWallpaper(XingChenTheme.WP_URL, outFile.getAbsolutePath()));
            } catch (Exception e) {
                e.printStackTrace();
                runOnUiThread(() -> Notify.show("网络壁纸下载失败，未换上"));
            }
        }).start();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 1001 && resultCode == RESULT_OK && data != null) {
            try {
                android.net.Uri uri = data.getData();
                java.io.InputStream in = getContentResolver().openInputStream(uri);
                java.io.File outFile = new java.io.File(getFilesDir(), "wallpaper_local.jpg");
                java.io.FileOutputStream out = new java.io.FileOutputStream(outFile);
                byte[] buf = new byte[8192];
                int len;
                while ((len = in.read(buf)) > 0) out.write(buf, 0, len);
                out.close();
                in.close();
                setWallpaper(XingChenTheme.WP_LOCAL, outFile.getAbsolutePath());
            } catch (Exception e) {
                e.printStackTrace();
                Notify.show("本地壁纸保存失败，未换上");
            }
        }
    }

    private void updateWallpaperUI() {
        String type = ThemeManager.get().getTheme().wallpaperType;
        setSegSelected(binding.segWpDefault, XingChenTheme.WP_BUILTIN.equals(type));
        setSegSelected(binding.segWpLocal, XingChenTheme.WP_LOCAL.equals(type));
        setSegSelected(binding.segWpUrl, XingChenTheme.WP_URL.equals(type));
        String desc = "当前：";
        if (XingChenTheme.WP_BUILTIN.equals(type)) desc += "默认壁纸";
        else if (XingChenTheme.WP_LOCAL.equals(type)) desc += "本地壁纸";
        else if (XingChenTheme.WP_URL.equals(type)) desc += "网络壁纸";
        else desc += "默认壁纸";
        binding.tvWpDesc.setText(desc);
        // 缩略图新框只在素白侧刷；磨砂侧缩略图底是 applySkin 落的 xc_setcard_v2（38bbe1cab 版形态），不许被新框覆盖。
        if (SkinSwap.isSubai()) refreshThumbSkin();
    }

    private void updateVisibility() {
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 切皮取证标记作废点：能正常回到本页＝切换已走完（setSkin 的 recreate
        // 重建后也会走到这里）；切换途中崩掉的话本行执行不到，标记留给冷启动归因。
        PreviousCrashTrace.clearSkinSwitchPending(this);
        updateThemeUI();
        applySkin();
        updateCoverSizeUI();
        updateOrientUI();
        updateRatioUI();
        updateWallpaperUI();
    }

    private void setCoverSize(int size, Runnable updateUI) {
        com.fongmi.android.tv.setting.PlayerSetting.putSize(size);
        markCoverChanged();
        if (updateUI != null) updateUI.run();
    }

}