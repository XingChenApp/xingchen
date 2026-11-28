package com.fongmi.android.tv.ui.activity;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.ActivityDanmakuSettingsBinding;
import com.fongmi.android.tv.setting.DanmakuSetting;
import com.fongmi.android.tv.setting.PlayerButtonSetting;
import com.fongmi.android.tv.ui.base.BaseActivity;

public class DanmakuSettingsActivity extends BaseActivity {

    private ActivityDanmakuSettingsBinding binding;

    public static void start(Activity activity) {
        activity.startActivity(new Intent(activity, DanmakuSettingsActivity.class));
    }

    @Override
    protected ViewBinding getBinding() {
        binding = com.xingchen.tv.theme.SkinSwap.isSubai() ? ActivityDanmakuSettingsBinding.inflate(getLayoutInflater()) : ActivityDanmakuSettingsBinding.bind(getLayoutInflater().inflate(R.layout.activity_danmaku_settings_old, null, false));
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
        binding.switchDanmuLoad.setChecked(DanmakuSetting.isLoad());
        binding.switchDanmuLoad.setOnCheckedChangeListener((b, c) -> DanmakuSetting.putLoad(c));

        updateApiDesc();
        binding.cardDanmuApi.setOnClickListener(v -> showServerDialog());

        binding.switchDanmuAutosearch.setChecked(DanmakuSetting.isAuto());
        binding.switchDanmuAutosearch.setOnCheckedChangeListener((b, c) -> DanmakuSetting.putAuto(c));

        binding.switchDanmuSpiderFirst.setChecked(DanmakuSetting.isSpiderFirst());
        binding.switchDanmuSpiderFirst.setOnCheckedChangeListener((b, c) -> DanmakuSetting.putSpiderFirst(c));

        boolean enable = DanmakuSetting.isShow();
        binding.switchDanmuEnable.setChecked(enable);
        binding.switchDanmuEnable.setOnCheckedChangeListener((b, c) -> {
            DanmakuSetting.putShow(c);
            PlayerButtonSetting.putVisible(PlayerButtonSetting.DANMAKU, c);
            updateSubCardsVisibility(c);
        });
        updateSubCardsVisibility(enable);

        int alpha = Math.round((1f - DanmakuSetting.getTransparency()) * 100f);
        binding.seekDanmuAlpha.setProgress(alpha);
        binding.tvDanmuAlpha.setText(alpha + "%");
        binding.seekDanmuAlpha.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                binding.tvDanmuAlpha.setText(p + "%");
                if (fromUser) DanmakuSetting.putTransparency(1f - p / 100f);
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
            }
        });

        updateSpeedUI();
        binding.speedSlow.setOnClickListener(v -> {
            DanmakuSetting.putDurationMs(12000L);
            updateSpeedUI();
        });
        binding.speedNormal.setOnClickListener(v -> {
            DanmakuSetting.putDurationMs(8000L);
            updateSpeedUI();
        });
        binding.speedFast.setOnClickListener(v -> {
            DanmakuSetting.putDurationMs(5000L);
            updateSpeedUI();
        });

        updateSizeUI();
        binding.sizeSmall.setOnClickListener(v -> {
            DanmakuSetting.putTextScale(0.8f);
            updateSizeUI();
        });
        binding.sizeMedium.setOnClickListener(v -> {
            DanmakuSetting.putTextScale(1.0f);
            updateSizeUI();
        });
        binding.sizeLarge.setOnClickListener(v -> {
            DanmakuSetting.putTextScale(1.25f);
            updateSizeUI();
        });

        updateAreaUI();
        binding.areaTop.setOnClickListener(v -> {
            DanmakuSetting.putAreaMode("top");
            updateAreaUI();
        });
        binding.areaFull.setOnClickListener(v -> {
            DanmakuSetting.putAreaMode("full");
            updateAreaUI();
        });
        binding.areaBottom.setOnClickListener(v -> {
            DanmakuSetting.putAreaMode("bottom");
            updateAreaUI();
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        applySkin();
    }

    /** 本页皮面按当前皮重绘：页面底走 SkinSwap 统一口径（素白暖柔白三段／磨砂清底透壁纸）。 */
    private void applySkin() {
        com.xingchen.tv.theme.SkinSwap.pageBackground(binding.getRoot());
    }

    /** 选项 chip 按态落形：素白＝金线双框签（xc_chip_twin_on/off＋选中深金字加粗）；磨砂＝现行 xc_seg_selected 口径一字不改。 */
    private void setChip(TextView v, boolean selected) {
        if (com.xingchen.tv.theme.SkinSwap.isSubai()) {
            v.setBackgroundResource(selected ? R.drawable.xc_chip_twin_on : R.drawable.xc_chip_twin_off);
            v.setTextColor(selected ? 0xFF7A5410 : 0xFF191A1D);
            v.setTypeface(null, selected ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        } else {
            v.setBackgroundResource(selected ? R.drawable.xc_seg_selected : 0);
        }
    }

    private void updateApiDesc() {
        if (com.xingchen.tv.theme.SkinSwap.isSubai()) {
            // 稿 09 副文案形：默认源恒在、自定义源填了才算第二个源，计数随之变。
            binding.tvDanmuApiDesc.setText("默认：弹弹play · 共 " + (DanmakuSetting.hasSourceServer() ? 2 : 1) + " 个源");
            return;
        }
        binding.tvDanmuApiDesc.setText(DanmakuSetting.hasSourceServer() ? "弹弹play" : "弹弹play（未配置）");
    }

    private void showServerDialog() {
        // 弹幕源框按态落形（稿 09 弹窗组唯一一件，本页页内自建）：素白＝居中亮面框＋稿值字色/输入/双钮＋宽 320dp 写死；
        // 磨砂＝现行玻璃白板形一字不改（下方非 subai 分支即原形）。
        boolean subai = com.xingchen.tv.theme.SkinSwap.isSubai();
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        int dark = Color.parseColor(subai ? "#191A1D" : "#202124");
        int darkGray = Color.parseColor(subai ? "#8B8E94" : "#5F6368");
        int accent = Color.parseColor("#F0A400");

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        if (subai) com.xingchen.tv.theme.SkinSwap.dialogFrame(layout);
        else layout.setBackgroundResource(R.drawable.shape_dialog_glass_white_panel);
        layout.setPadding(pad, pad, pad, pad);

        TextView titleView = new TextView(this);
        titleView.setText("弹幕源");
        titleView.setTextSize(subai ? 15 : 18);
        if (subai) titleView.setTypeface(null, android.graphics.Typeface.BOLD);
        titleView.setTextColor(dark);
        layout.addView(titleView);

        TextView defaultView = new TextView(this);
        defaultView.setText("默认：弹弹play");
        defaultView.setTextSize(subai ? 12.5f : 16);
        defaultView.setTextColor(dark);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = pad / 2;
        if (subai) {
            LinearLayout defaultRow = new LinearLayout(this);
            defaultRow.setOrientation(LinearLayout.HORIZONTAL);
            defaultRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
            defaultView.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            defaultRow.addView(defaultView);
            TextView usingView = new TextView(this);
            usingView.setText("使用中");
            usingView.setTextSize(12.5f);
            usingView.setTypeface(null, android.graphics.Typeface.BOLD);
            usingView.setTextColor(Color.parseColor("#B8862E"));
            defaultRow.addView(usingView);
            layout.addView(defaultRow, dlp);
        } else {
            layout.addView(defaultView, dlp);
        }

        if (subai) {
            TextView labelView = new TextView(this);
            labelView.setText("自定义源（可选填）");
            labelView.setTextSize(11);
            labelView.setTypeface(null, android.graphics.Typeface.BOLD);
            labelView.setTextColor(darkGray);
            labelView.setLetterSpacing(0.08f);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            llp.topMargin = pad * 3 / 4;
            llp.bottomMargin = pad / 4;
            layout.addView(labelView, llp);
        }

        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setText(DanmakuSetting.getSourceServer());
        input.setHint(subai ? "https://danmu.example.com/api" : "自定义源（可选填）");
        input.setTextColor(dark);
        input.setHintTextColor(darkGray);
        input.setSelection(input.getText().length());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = pad / 2;
        if (subai) {
            input.setBackgroundResource(R.drawable.xc_dlg_input_bg);
            input.setTextSize(13);
            int ip = (int) (11 * getResources().getDisplayMetrics().density);
            input.setPadding(ip, ip, ip, ip);
            lp.topMargin = 0;
        }
        layout.addView(input, lp);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(android.view.Gravity.END | android.view.Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        alp.topMargin = pad;
        layout.addView(actions, alp);

        TextView cancelBtn;
        TextView saveBtn;
        if (subai) {
            cancelBtn = makeSubaiActionBtn(R.drawable.xc_dlg_btn_idle, 0xFF191A1D, "取消");
            saveBtn = makeSubaiActionBtn(R.drawable.xc_dlg_btn_dark_subai, 0xFFFFFFFF, "保存");
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, (int) (40 * getResources().getDisplayMetrics().density), 1f);
            actions.addView(cancelBtn, blp);
            LinearLayout.LayoutParams blp2 = new LinearLayout.LayoutParams(0, (int) (40 * getResources().getDisplayMetrics().density), 1f);
            blp2.leftMargin = (int) (10 * getResources().getDisplayMetrics().density);
            actions.addView(saveBtn, blp2);
        } else {
            cancelBtn = makeGlassActionBtn(accent, "取消");
            saveBtn = makeGlassActionBtn(accent, "保存");
            actions.addView(cancelBtn);
            actions.addView(saveBtn);
        }

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(layout)
                .create();
        cancelBtn.setOnClickListener(v -> dialog.dismiss());
        saveBtn.setOnClickListener(v -> {
            DanmakuSetting.putSourceServer(input.getText().toString());
            updateApiDesc();
            dialog.dismiss();
        });
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }
        if (dialog.getWindow() != null) {
            // 居中框宽高写死（全 App 口径）：320dp、居中。全修批 14：定版从 show() 之后
            // 挪到 show() 之前（窗在 create() 后已存在、属性可先落），消首帧先按系统宽
            // 出框再缩的跳动。2026-11-24 C2 批：尺寸钉扩到两支同钉（磨砂支框面原形不动、
            // 只补尺寸）——高 251dp＝素白形态内容实测（垫16＋标题18＋默认行23＋组题行29＋
            // 输入行38＋钮行56＋注记行55＋垫16；注记 11sp 行距 1.65、两行；磨砂形态约
            // 169dp），表单行数定长、无内滚需求。
            android.view.WindowManager.LayoutParams wlp = dialog.getWindow().getAttributes();
            wlp.width = com.fongmi.android.tv.utils.ResUtil.dp2px(320);
            wlp.height = com.fongmi.android.tv.utils.ResUtil.dp2px(251);
            wlp.gravity = android.view.Gravity.CENTER;
            dialog.getWindow().setAttributes(wlp);
        }
        dialog.show();
    }

    private TextView makeSubaiActionBtn(int bgRes, int textColor, String text) {
        TextView btn = new TextView(this);
        btn.setText(text);
        btn.setTextSize(13);
        btn.setTypeface(null, android.graphics.Typeface.BOLD);
        btn.setTextColor(textColor);
        btn.setGravity(android.view.Gravity.CENTER);
        btn.setBackgroundResource(bgRes);
        return btn;
    }

    private TextView makeGlassActionBtn(int color, String text) {
        TextView btn = new TextView(this);
        btn.setText(text);
        btn.setTextSize(15);
        btn.setTextColor(color);
        int hp = (int) (16 * getResources().getDisplayMetrics().density);
        int vp = (int) (8 * getResources().getDisplayMetrics().density);
        btn.setPadding(hp, vp, hp, vp);
        return btn;
    }

    private void updateSubCardsVisibility(boolean enable) {
        int v = enable ? View.VISIBLE : View.GONE;
        binding.cardDanmuAlpha.setVisibility(v);
        binding.cardDanmuSpeed.setVisibility(v);
        binding.cardDanmuSize.setVisibility(v);
        binding.cardDanmuArea.setVisibility(v);
    }

    private String currentSpeed() {
        long d = DanmakuSetting.getDurationMs();
        if (d >= 10000L) return "slow";
        if (d <= 6000L) return "fast";
        return "normal";
    }

    private void updateSpeedUI() {
        String s = currentSpeed();
        setChip(binding.speedSlow, "slow".equals(s));
        setChip(binding.speedNormal, "normal".equals(s));
        setChip(binding.speedFast, "fast".equals(s));
    }

    private String currentSize() {
        float s = DanmakuSetting.getTextScale();
        if (s < 0.9f) return "small";
        if (s > 1.1f) return "large";
        return "medium";
    }

    private void updateSizeUI() {
        String s = currentSize();
        setChip(binding.sizeSmall, "small".equals(s));
        setChip(binding.sizeMedium, "medium".equals(s));
        setChip(binding.sizeLarge, "large".equals(s));
    }

    private void updateAreaUI() {
        String s = DanmakuSetting.getAreaMode();
        setChip(binding.areaTop, "top".equals(s));
        setChip(binding.areaFull, "full".equals(s));
        setChip(binding.areaBottom, "bottom".equals(s));
    }
}
