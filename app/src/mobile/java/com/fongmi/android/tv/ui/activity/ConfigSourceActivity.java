package com.fongmi.android.tv.ui.activity;
import com.fongmi.android.tv.utils.ToastUtil;
import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import androidx.viewbinding.ViewBinding;
import com.fongmi.android.tv.api.config.LiveConfig;
import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.bean.Config;
import com.fongmi.android.tv.databinding.ActivityConfigSourceBinding;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.fongmi.android.tv.ui.dialog.ConfigDialog;
import com.fongmi.android.tv.ui.adapter.ConfigHistoryAdapter;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.RecyclerView;
import androidx.annotation.NonNull;
public class ConfigSourceActivity extends BaseActivity {
    private ActivityConfigSourceBinding binding;
    public static void start(Activity activity) {
        activity.startActivity(new Intent(activity, ConfigSourceActivity.class));
    }
    @Override
    protected ViewBinding getBinding() {
        binding = com.xingchen.tv.theme.SkinSwap.isSubai() ? ActivityConfigSourceBinding.inflate(getLayoutInflater()) : ActivityConfigSourceBinding.bind(getLayoutInflater().inflate(com.fongmi.android.tv.R.layout.activity_config_source_old, null, false));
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
        binding.cardVod.setOnClickListener(v -> ConfigDialog.create().vod().show(getSupportFragmentManager(), null));
        binding.cardLive.setOnClickListener(v -> ConfigDialog.create().live().show(getSupportFragmentManager(), null));
        // 刷新时机恢复基线：只有 onResume 刷新，不挂 xsg_config_changed 当场刷新（本批新增已摘）。
    }

    /** 本页皮面按当前皮重绘：页面底走 SkinSwap 统一口径（素白暖柔白三段／磨砂清底透壁纸）。 */
    private void applySkin() {
        com.xingchen.tv.theme.SkinSwap.pageBackground(binding.getRoot());
    }

    @Override
    protected void onResume() {
        super.onResume();
        applySkin();
        updateCards();
        updateHistory();
    }
    public void updateCards() {
        updateVodCard();
        updateLiveCard();
    }
    private void updateVodCard() {
        try {
            Config config = VodConfig.get().getConfig();
            String url = config == null ? "" : config.getUrl();
            String name = config == null ? "" : config.getName();
            // 「在用」金标只在素白行上有（稿 05）；磨砂老布局里是 GONE 占位，恒不许亮。
            binding.tvVodBadge.setVisibility(com.xingchen.tv.theme.SkinSwap.isSubai() && url != null && !url.isEmpty() ? View.VISIBLE : View.GONE);
            if (url == null || url.isEmpty()) {
                binding.tvVodEmpty.setVisibility(View.VISIBLE);
                binding.tvVodName.setVisibility(View.GONE);
                binding.tvVodUrl.setVisibility(View.GONE);
            } else {
                binding.tvVodEmpty.setVisibility(View.GONE);
                if (name != null && !name.isEmpty()) {
                    binding.tvVodName.setText(name);
                    binding.tvVodName.setVisibility(View.VISIBLE);
                } else {
                    binding.tvVodName.setVisibility(View.GONE);
                }
                binding.tvVodUrl.setText(url);
                binding.tvVodUrl.setVisibility(View.VISIBLE);
            }
        } catch (Exception e) {
            binding.tvVodEmpty.setVisibility(View.VISIBLE);
            binding.tvVodName.setVisibility(View.GONE);
            binding.tvVodUrl.setVisibility(View.GONE);
            binding.tvVodBadge.setVisibility(View.GONE);
        }
    }
    private void updateLiveCard() {
        try {
            Config config = LiveConfig.get().getConfig();
            String url = config == null ? "" : config.getUrl();
            String name = config == null ? "" : config.getName();
            binding.tvLiveBadge.setVisibility(com.xingchen.tv.theme.SkinSwap.isSubai() && url != null && !url.isEmpty() ? View.VISIBLE : View.GONE);
            if (url == null || url.isEmpty()) {
                binding.tvLiveEmpty.setVisibility(View.VISIBLE);
                binding.tvLiveName.setVisibility(View.GONE);
                binding.tvLiveUrl.setVisibility(View.GONE);
            } else {
                binding.tvLiveEmpty.setVisibility(View.GONE);
                if (name != null && !name.isEmpty()) {
                    binding.tvLiveName.setText(name);
                    binding.tvLiveName.setVisibility(View.VISIBLE);
                } else {
                    binding.tvLiveName.setVisibility(View.GONE);
                }
                binding.tvLiveUrl.setText(url);
                binding.tvLiveUrl.setVisibility(View.VISIBLE);
            }
        } catch (Exception e) {
            binding.tvLiveEmpty.setVisibility(View.VISIBLE);
            binding.tvLiveName.setVisibility(View.GONE);
            binding.tvLiveUrl.setVisibility(View.GONE);
            binding.tvLiveBadge.setVisibility(View.GONE);
        }
    }

    private ConfigHistoryAdapter historyAdapter;

    private void updateHistory() {
        try {
            android.content.Context ctx = this;
            java.util.List<com.fongmi.android.tv.bean.Config> items = com.fongmi.android.tv.db.AppDatabase.get().getConfigDao().findByType(0);
            if (binding.rvHistory == null) return;
            if (historyAdapter == null) {
                historyAdapter = createHistoryAdapter(items);
                binding.rvHistory.setLayoutManager(new LinearLayoutManager(ctx));
                binding.rvHistory.setAdapter(historyAdapter);
                ItemTouchHelper helper = new ItemTouchHelper(new ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT) {
                    @Override
                    public boolean onMove(@NonNull RecyclerView rv, @NonNull RecyclerView.ViewHolder vh, @NonNull RecyclerView.ViewHolder target) {
                        return false;
                    }
                    @Override
                    public void onSwiped(@NonNull RecyclerView.ViewHolder vh, int direction) {
                        int pos = vh.getAdapterPosition();
                        if (pos == RecyclerView.NO_POSITION) return;
                        com.fongmi.android.tv.bean.Config c = historyAdapter.getItem(pos);
                        // 名单内亲手删条目走全清（Config.deleteEntry）：行、派生直播行、
                        // 当前指针、已清空标记一次清干净，并连带删其名下历史与收藏；删中当前条目时内存态一起清，
                        // 不许冷启被剩余行顶替出已删来源的公告，也不许本会话还供着已删配置。
                        boolean wasCurrent = c.getUrl() != null && c.getUrl().equals(VodConfig.get().getConfig().getUrl());
                        boolean slotHit = com.fongmi.android.tv.bean.Config.deleteEntry(c.getUrl(), 0, wasCurrent);
                        com.fongmi.android.tv.api.CatSource.discardBundleIfOrphaned(c.getUrl());
                        historyAdapter.remove(pos);
                        if (slotHit) clearCurrentVod();
                        com.fongmi.android.tv.utils.Notify.show("已删除");
                    }
                });
                helper.attachToRecyclerView(binding.rvHistory);
                binding.tvHistoryClear.setOnClickListener(v -> {
                    androidx.appcompat.app.AlertDialog clearDialog = new com.google.android.material.dialog.MaterialAlertDialogBuilder(ctx, com.fongmi.android.tv.R.style.ThemeOverlay_WebHTV_LightDialog)
                        .setTitle("清空历史")
                        .setMessage("确定要清空全部历史记录吗？")
                        .setPositiveButton("确定", (d, w) -> {
                            // 清空同样走全清：逐条 deleteEntry，当前条目在内时落已清空标记、
                            // 连带删其名下历史与收藏、清内存态；猫源 bundle 孤儿清理等行全删完再做。
                            String currentUrl = VodConfig.get().getConfig().getUrl();
                            boolean slotHit = false;
                            java.util.List<com.fongmi.android.tv.bean.Config> all = com.fongmi.android.tv.db.AppDatabase.get().getConfigDao().findByType(0);
                            for (com.fongmi.android.tv.bean.Config c : all) {
                                slotHit |= com.fongmi.android.tv.bean.Config.deleteEntry(c.getUrl(), 0, c.getUrl() != null && c.getUrl().equals(currentUrl));
                            }
                            for (com.fongmi.android.tv.bean.Config c : all) com.fongmi.android.tv.api.CatSource.discardBundleIfOrphaned(c.getUrl());
                            if (slotHit) clearCurrentVod();
                            updateHistory();
                            com.fongmi.android.tv.utils.Notify.show("已清空");
                        })
                        .setNegativeButton("取消", null)
                        .create();
                    // 定版在 show 之前（W4b 项11）：原 .show() 后才 pinCenteredDialog，
                    // 首帧按系统自适应出框再被钉到 320dp 会动一下；改 create 后、
                    // show 前一次落定。磨砂支在 pin 首行即回、出框形态与基线逐字同。
                    pinCenteredDialog(clearDialog);
                    clearDialog.show();
                });
            } else {
                // Refresh data
                historyAdapter = createHistoryAdapter(items);
                binding.rvHistory.setAdapter(historyAdapter);
            }
        } catch (Exception e) {
            e.printStackTrace();
            com.fongmi.android.tv.utils.Notify.show("历史列表刷新失败");
        }
    }

    private ConfigHistoryAdapter createHistoryAdapter(java.util.List<com.fongmi.android.tv.bean.Config> items) {
        // Use: set as current VOD config (async load, refresh UI on success)
        ConfigHistoryAdapter adapter = new ConfigHistoryAdapter(items, config -> switchVodConfig(config));
        // 稿 05：本页历史条目带「使用／编辑／删除」三件，与线路管理弹窗同一份名单、同一套动作
        // （适配器 manageListener 口径照 ConfigHistoryDialog）；编辑＝配置框预填，删除＝与左滑同路亲手删。
        adapter.setOnManageListener(new ConfigHistoryAdapter.OnManageListener() {
            @Override
            public void onEdit(com.fongmi.android.tv.bean.Config config) {
                ConfigDialog.create().vod().edit(config).show(getSupportFragmentManager(), null);
            }

            @Override
            public void onDelete(com.fongmi.android.tv.bean.Config config) {
                deleteHistoryItem(config);
            }
        });
        return adapter;
    }

    private void deleteHistoryItem(com.fongmi.android.tv.bean.Config c) {
        // 只供 manageListener 的「删除」钮（上一批已认领的补接）：按条目对象本身定位行——
        // 适配器回传的就是名单里那一条的对象，不许按 URL 查第一条命中（同 URL 重复条目会删错行）。
        int pos = -1;
        for (int i = 0; i < historyAdapter.getItemCount(); i++) {
            if (historyAdapter.getItem(i) == c) {
                pos = i;
                break;
            }
        }
        if (pos < 0) return;
        // 名单内亲手删条目走全清（Config.deleteEntry）：行、派生直播行、
        // 当前指针、已清空标记一次清干净，并连带删其名下历史与收藏；删中当前条目时内存态一起清，
        // 不许冷启被剩余行顶替出已删来源的公告，也不许本会话还供着已删配置。
        boolean wasCurrent = c.getUrl() != null && c.getUrl().equals(VodConfig.get().getConfig().getUrl());
        boolean slotHit = com.fongmi.android.tv.bean.Config.deleteEntry(c.getUrl(), 0, wasCurrent);
        com.fongmi.android.tv.api.CatSource.discardBundleIfOrphaned(c.getUrl());
        historyAdapter.remove(pos);
        if (slotHit) clearCurrentVod();
        com.fongmi.android.tv.utils.Notify.show("已删除");
    }

    /** 清空确认框（稿 05 弹窗组·居中框）：素白时照全 App 居中框口径宽写死 320dp、居中（HistoryActivity 先例）；磨砂维持系统自适应原形不动。
     * 高（W4b 项11＋2026-11-24 尺寸新口径）：不再留 WRAP_CONTENT——按终宽 320dp 实测窗面后写死为该实测值（题＋一行正文＋钮排，文案恒定＝短框定高；量法照 SearchFragment 清空框 W6 定式）。调用方须在 show 之前调用。 */
    private void pinCenteredDialog(androidx.appcompat.app.AlertDialog dialog) {
        if (!com.xingchen.tv.theme.SkinSwap.isSubai()) return;
        if (dialog == null || dialog.getWindow() == null) return;
        android.view.WindowManager.LayoutParams lp = dialog.getWindow().getAttributes();
        lp.width = com.fongmi.android.tv.utils.ResUtil.dp2px(320);
        android.view.View decor0 = dialog.getWindow().getDecorView();
        if (decor0 != null) {
            decor0.measure(android.view.View.MeasureSpec.makeMeasureSpec(lp.width, android.view.View.MeasureSpec.EXACTLY),
                    android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED));
            if (decor0.getMeasuredHeight() > 0) lp.height = decor0.getMeasuredHeight();
        }
        lp.gravity = android.view.Gravity.CENTER;
        dialog.getWindow().setAttributes(lp);
        // 素白框面与钮形态补齐（稿 05 弹窗组·清空历史确认框；同类已达标素白框定式照
        // PikPakWebLoginActivity／CloudDriveActivity）：窗底换素白框 xc_dlg_frame_subai
        // （#FEFDFB 面＋rgba(25,26,29,.13) 描边＋16dp 圆角），摘掉 Material 浅色主题的
        // 白面／蓝钮（#1A73E8）；钮按稿 .dbtns——「确定」是清空动作、稿里挂 .red，
        // 走危险钮 xc_dlg_btn_danger_subai（#C0392B）白字；「取消」走闲置钮
        // xc_dlg_btn_idle（rgba(25,26,29,.05)）墨字；正文按稿 confirm-t／confirm-p
        // 分档墨色（题 #191A1D／正文 #5F6267，与 CloudDriveActivity.applySubaiDialog 同法）。
        // 磨砂支在首行已回，框面与钮逐字不动。
        dialog.getWindow().setBackgroundDrawableResource(com.fongmi.android.tv.R.drawable.xc_dlg_frame_subai);
        // 几何与窗面是窗级操作、show 前落定有效（上方原位）；着色须等 show 后
        // 视图才存在——show 前 getButton 取 null、decor 未装内容，照同族
        // CloudDriveActivity／PanLoginActivity 定式拆进 OnShowListener。
        dialog.setOnShowListener(d -> applySubaiDialog(dialog));
    }

    /** 素白清空框着色收口（show 后执行）：钮背景／白字／墨字与标题、正文分档墨色与改前逐字同，只改执行时机。 */
    private void applySubaiDialog(androidx.appcompat.app.AlertDialog dialog) {
        if (dialog == null || dialog.getWindow() == null) return;
        android.widget.Button positive = dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE);
        if (positive != null) {
            positive.setBackgroundResource(com.fongmi.android.tv.R.drawable.xc_dlg_btn_danger_subai);
            positive.setTextColor(0xFFFFFFFF);
        }
        android.widget.Button negative = dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEGATIVE);
        if (negative != null) {
            negative.setBackgroundResource(com.fongmi.android.tv.R.drawable.xc_dlg_btn_idle);
            negative.setTextColor(0xFF191A1D);
        }
        android.view.View decor = dialog.getWindow().getDecorView();
        if (decor == null) return;
        java.util.List<android.widget.TextView> texts = new java.util.ArrayList<>();
        collectClearDialogTexts(decor, texts);
        float max = 0;
        for (android.widget.TextView t : texts) max = Math.max(max, t.getTextSize());
        for (android.widget.TextView t : texts) {
            t.setTextColor(t.getTextSize() >= max - 0.5f ? 0xFF191A1D : 0xFF5F6267);
        }
    }

    /** 素白清空框正文收集（与 CloudDriveActivity.collectDlgTexts 同法：钮自身不入列，钮色已单独落）。 */
    private void collectClearDialogTexts(android.view.View v, java.util.List<android.widget.TextView> out) {
        if (v instanceof android.widget.Button) return;
        if (v instanceof android.widget.TextView) out.add((android.widget.TextView) v);
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collectClearDialogTexts(g.getChildAt(i), out);
        }
    }

    /**
     * 名单里删掉的正是当前点播条目：内存态清回无配置（Config.vod() 已因
     * deleteEntry 落的已清空标记回空，与冷启同一个状态），发与切线成功同一条
     * ConfigEvent 通路，首页落到空首页，不许停在已删配置的旧内容上。
     */
    private void clearCurrentVod() {
        VodConfig.get().clear().config(com.fongmi.android.tv.bean.Config.vod());
        com.fongmi.android.tv.event.ConfigEvent.vod();
    }

    /**
     * Switch to the given VOD config. VodConfig.load() is async: show a loading
     * indicator, and refresh the cards/history only after the load succeeds.
     */
    private void switchVodConfig(com.fongmi.android.tv.bean.Config config) {
        android.app.ProgressDialog progress = new android.app.ProgressDialog(this, com.fongmi.android.tv.R.style.Theme_WebHTV_LightDialog);
        progress.setMessage("正在切换线路…");
        progress.setCancelable(false);
        progress.show();
        // 素白换自家框形（金线双框＋金圈＋墨字，SkinSwap.progressFrame 定式；磨砂空转）
        com.xingchen.tv.theme.SkinSwap.progressFrame(progress);
        com.fongmi.android.tv.api.config.VodConfig.load(config, new com.fongmi.android.tv.impl.Callback() {
            @Override
            public void success() {
                try { progress.dismiss(); } catch (Exception e) {
                    android.util.Log.e("ConfigSourceActivity", "ConfigSourceActivity.success failed", e);
                }
                updateCards();
                updateHistory();
            }
            @Override
            public void error(String msg) {
                try { progress.dismiss(); } catch (Exception e) {
                    android.util.Log.e("ConfigSourceActivity", "ConfigSourceActivity.error failed", e);
                }
                ToastUtil.show(ConfigSourceActivity.this,
                        msg == null || msg.isEmpty() ? "切换失败" : msg,
                        android.widget.Toast.LENGTH_SHORT);
                updateCards();
            }
        });
    }

}