package com.fongmi.android.tv.ui.activity;

import android.app.Activity;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.ActivityAdblockBinding;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.fongmi.android.tv.utils.AdBlock;
import com.fongmi.android.tv.utils.Notify;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class AdBlockActivity extends BaseActivity {

    private ActivityAdblockBinding binding;
    private KeywordAdapter adapter;

    public static void start(Activity activity) {
        activity.startActivity(new Intent(activity, AdBlockActivity.class));
    }

    /** 开关只有一套：与播放器设置页共用 Setting 的 adblock（默认开）。 */
    public static boolean isEnabled(Context context) {
        return com.fongmi.android.tv.setting.Setting.isAdblock();
    }

    /** 关键词只有一份：Setting 的 adblock_keywords（与弹幕/流内去广告共用）。 */
    public static Set<String> getKeywords(Context context) {
        return new HashSet<>(com.fongmi.android.tv.setting.Setting.getAdblockKeywords());
    }

    @Override
    protected ViewBinding getBinding() {
        binding = com.xingchen.tv.theme.SkinSwap.isSubai() ? ActivityAdblockBinding.inflate(getLayoutInflater()) : ActivityAdblockBinding.bind(getLayoutInflater().inflate(R.layout.activity_adblock_old, null, false));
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
        binding.swAdblock.setChecked(isEnabled(this));
        binding.swAdblock.setOnCheckedChangeListener((btn, checked) -> {
            com.fongmi.android.tv.setting.Setting.putAdblock(checked);
            AdBlock.refresh(this);
            Notify.show(checked ? "去广告已启用" : "去广告已关闭");
        });
        adapter = new KeywordAdapter();
        binding.rvKeywords.setLayoutManager(new LinearLayoutManager(this));
        binding.rvKeywords.setAdapter(adapter);
        binding.btnAddKeyword.setOnClickListener(v -> showAddKeyword());
        refreshList();
    }

    /** 本页皮面按当前皮重绘：页面底走 SkinSwap 统一口径（素白暖柔白三段／磨砂清底透壁纸）。 */
    private void applySkin() {
        com.xingchen.tv.theme.SkinSwap.pageBackground(binding.getRoot());
    }

    @Override
    protected void onResume() {
        super.onResume();
        applySkin();
    }

    private void refreshList() {
        List<String> keywords = new ArrayList<>(getKeywords(this));
        adapter.setData(keywords);
        boolean empty = keywords.isEmpty();
        binding.tvEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        binding.rvKeywords.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    private void showAddKeyword() {
        boolean subai = com.xingchen.tv.theme.SkinSwap.isSubai();
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint(subai ? "输入要过滤的关键词" : "输入广告关键词");
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        input.setPadding(pad, pad, pad, pad);
        if (subai) {
            // 稿 16 弹窗组·输入框按态落：墨字 13sp、三级灰提示、rgba(25,26,29,.055) 底圆角 9（xc_dlg_input_bg）。
            input.setTextColor(0xFF191A1D);
            input.setHintTextColor(0xFF8B8E94);
            input.setTextSize(13);
            input.setBackgroundResource(R.drawable.xc_dlg_input_bg);
            int padH = (int) (12 * getResources().getDisplayMetrics().density);
            int padV = (int) (9 * getResources().getDisplayMetrics().density);
            input.setPadding(padH, padV, padH, padV);
        }
        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(this, com.fongmi.android.tv.R.style.ThemeOverlay_WebHTV_LightDialog)
                .setTitle("添加关键词")
                .setView(input)
                .setPositiveButton("添加", (d, w) -> {
                    String keyword = input.getText().toString().trim();
                    if (!keyword.isEmpty()) {
                        com.fongmi.android.tv.setting.Setting.addAdblockKeyword(keyword);
                        AdBlock.refresh(this);
                        refreshList();
                        Notify.show("已添加");
                    }
                })
                .setNegativeButton("取消", null)
                .create();
        if (!subai && dialog.getWindow() != null) {
            // 磨砂支补宽钉（2026-11-24 C2 批，框面 Material 原形一字不动）：与素白支同宽
            // 320dp、show 之前落定。高不钉：本框两支都是 Material 构建器自带面板，
            // 标题行/钮行的度量在 Material 库默认主题里、树内量不出——已停下报回交卷。
            android.view.WindowManager.LayoutParams lp = dialog.getWindow().getAttributes();
            lp.width = com.fongmi.android.tv.utils.ResUtil.dp2px(320);
            lp.gravity = android.view.Gravity.CENTER;
            dialog.getWindow().setAttributes(lp);
        }
        if (subai) {
            // 素白补齐框面（全修批 13-乙）：原先只钉尺寸、外观仍是共用 Material 浅色主题
            // （白面蓝钮）。照同类已达标素白框定式（CloudDriveActivity/PanLoginActivity 的
            // attachDialogSkin＋styleDlgButton）：窗底换素白框 xc_dlg_frame_subai
            // （#FEFDFB 面＋1dp 描边＋16dp 圆角）、钮在 show 后按定式落——主钮
            // xc_dlg_btn_primary（墨底）白字、闲置钮 xc_dlg_btn_idle（浅底）墨字；
            // 标题翻墨色 #191A1D。尺寸改在 show 之前落定（宽 320dp 写死＋居中＋高自适应，
            // 首帧即终态，不再 show 后拽尺寸）；磨砂支一字不动、维持系统自适应＋原主题。
            if (dialog.getWindow() != null) {
                dialog.getWindow().setBackgroundDrawableResource(R.drawable.xc_dlg_frame_subai);
                android.view.WindowManager.LayoutParams lp = dialog.getWindow().getAttributes();
                lp.width = com.fongmi.android.tv.utils.ResUtil.dp2px(320);
                lp.height = android.view.WindowManager.LayoutParams.WRAP_CONTENT;
                lp.gravity = android.view.Gravity.CENTER;
                dialog.getWindow().setAttributes(lp);
            }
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

    private class KeywordAdapter extends RecyclerView.Adapter<KeywordAdapter.Holder> {

        private final List<String> data = new ArrayList<>();

        void setData(List<String> list) {
            data.clear();
            data.addAll(list);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(com.xingchen.tv.theme.SkinSwap.isSubai() ? R.layout.item_adblock_keyword : R.layout.item_adblock_keyword_old, parent, false);
            return new Holder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            String keyword = data.get(position);
            holder.tvKeyword.setText(keyword);
            holder.tvDelete.setOnClickListener(v -> {
                com.fongmi.android.tv.setting.Setting.removeAdblockKeyword(keyword);
                AdBlock.refresh(AdBlockActivity.this);
                refreshList();
            });
        }

        @Override
        public int getItemCount() {
            return data.size();
        }

        class Holder extends RecyclerView.ViewHolder {
            TextView tvKeyword;
            TextView tvDelete;

            Holder(View itemView) {
                super(itemView);
                tvKeyword = itemView.findViewById(R.id.tv_keyword);
                tvDelete = itemView.findViewById(R.id.tv_delete);
            }
        }
    }
}
