package com.fongmi.android.tv.ui.activity;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;

import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.ActivitySubtitleSettingsBinding;
import com.fongmi.android.tv.setting.PlayerButtonSetting;
import com.fongmi.android.tv.setting.SubtitleSetting;
import com.fongmi.android.tv.ui.base.BaseActivity;

public class SubtitleSettingsActivity extends BaseActivity {

    private ActivitySubtitleSettingsBinding binding;

    public static void start(Activity activity) {
        activity.startActivity(new Intent(activity, SubtitleSettingsActivity.class));
    }

    @Override
    protected ViewBinding getBinding() {
        binding = com.xingchen.tv.theme.SkinSwap.isSubai() ? ActivitySubtitleSettingsBinding.inflate(getLayoutInflater()) : ActivitySubtitleSettingsBinding.bind(getLayoutInflater().inflate(R.layout.activity_subtitle_settings_old, null, false));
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
        boolean subEnable = SubtitleSetting.isEnabled();
        binding.switchSubEnable.setChecked(subEnable);
        binding.switchSubEnable.setOnCheckedChangeListener((b, c) -> {
            SubtitleSetting.putEnabled(c);
            updateSubCardsVisibility(c);
        });
        // 字幕按钮常驻播放器控制栏，不随开关隐藏
        PlayerButtonSetting.putVisible(PlayerButtonSetting.TEXT, true);
        updateSubCardsVisibility(subEnable);

        updateSubSizeUI();
        binding.subSizeSmall.setOnClickListener(v -> {
            SubtitleSetting.putSizeMode("small");
            updateSubSizeUI();
        });
        binding.subSizeMedium.setOnClickListener(v -> {
            SubtitleSetting.putSizeMode("medium");
            updateSubSizeUI();
        });
        binding.subSizeLarge.setOnClickListener(v -> {
            SubtitleSetting.putSizeMode("large");
            updateSubSizeUI();
        });

        updateSubColorUI();
        binding.colorWhite.setOnClickListener(v -> {
            SubtitleSetting.putColor(Color.WHITE);
            updateSubColorUI();
        });
        binding.colorYellow.setOnClickListener(v -> {
            SubtitleSetting.putColor(Color.YELLOW);
            updateSubColorUI();
        });
        binding.colorRed.setOnClickListener(v -> {
            SubtitleSetting.putColor(Color.RED);
            updateSubColorUI();
        });
        binding.colorGreen.setOnClickListener(v -> {
            SubtitleSetting.putColor(Color.GREEN);
            updateSubColorUI();
        });
        binding.colorCyan.setOnClickListener(v -> {
            SubtitleSetting.putColor(Color.CYAN);
            updateSubColorUI();
        });
        binding.colorBlue.setOnClickListener(v -> {
            SubtitleSetting.putColor(Color.BLUE);
            updateSubColorUI();
        });

        updateSubPosUI();
        binding.posTop.setOnClickListener(v -> {
            SubtitleSetting.putPositionMode("top");
            updateSubPosUI();
        });
        binding.posMiddle.setOnClickListener(v -> {
            SubtitleSetting.putPositionMode("middle");
            updateSubPosUI();
        });
        binding.posBottom.setOnClickListener(v -> {
            SubtitleSetting.putPositionMode("bottom");
            updateSubPosUI();
        });

        updateSubDelayUI();
        binding.delayM2.setOnClickListener(v -> {
            SubtitleSetting.putDelayMs(-2000L);
            updateSubDelayUI();
        });
        binding.delayM1.setOnClickListener(v -> {
            SubtitleSetting.putDelayMs(-1000L);
            updateSubDelayUI();
        });
        binding.delay0.setOnClickListener(v -> {
            SubtitleSetting.putDelayMs(0L);
            updateSubDelayUI();
        });
        binding.delayP1.setOnClickListener(v -> {
            SubtitleSetting.putDelayMs(1000L);
            updateSubDelayUI();
        });
        binding.delayP2.setOnClickListener(v -> {
            SubtitleSetting.putDelayMs(2000L);
            updateSubDelayUI();
        });

        binding.switchSubAutomatch.setChecked(SubtitleSetting.isAutoMatch());
        binding.switchSubAutomatch.setOnCheckedChangeListener((b, c) -> SubtitleSetting.putAutoMatch(c));

        updateSubLangUI();
        binding.langCnFirst.setOnClickListener(v -> {
            SubtitleSetting.putLang("cn_first");
            updateSubLangUI();
        });
        binding.langCnS.setOnClickListener(v -> {
            SubtitleSetting.putLang("cn_s");
            updateSubLangUI();
        });
        binding.langCnT.setOnClickListener(v -> {
            SubtitleSetting.putLang("cn_t");
            updateSubLangUI();
        });
        binding.langEn.setOnClickListener(v -> {
            SubtitleSetting.putLang("en");
            updateSubLangUI();
        });

        binding.switchSrcOpensub.setChecked(SubtitleSetting.isSrcEnabled("opensubtitles"));
        binding.switchSrcOpensub.setOnCheckedChangeListener((b, c) -> SubtitleSetting.putSrcEnabled("opensubtitles", c));
        binding.switchSrcSubhd.setChecked(SubtitleSetting.isSrcEnabled("subhd"));
        binding.switchSrcSubhd.setOnCheckedChangeListener((b, c) -> SubtitleSetting.putSrcEnabled("subhd", c));
        binding.switchSrcShooter.setChecked(SubtitleSetting.isSrcEnabled("shooter"));
        binding.switchSrcShooter.setOnCheckedChangeListener((b, c) -> SubtitleSetting.putSrcEnabled("shooter", c));
        binding.switchSrcZimuku.setChecked(SubtitleSetting.isSrcEnabled("zimuku"));
        binding.switchSrcZimuku.setOnCheckedChangeListener((b, c) -> SubtitleSetting.putSrcEnabled("zimuku", c));

        updateOpensubUI();
        binding.btnOpensubSave.setOnClickListener(v -> {
            SubtitleSetting.putOpenSubtitlesKey(binding.etOpensubKey.getText().toString());
            updateOpensubUI();
        });
        binding.btnOpensubClear.setOnClickListener(v -> {
            SubtitleSetting.putOpenSubtitlesKey("");
            binding.etOpensubKey.setText("");
            updateOpensubUI();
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
    private void setChip(android.widget.TextView v, boolean selected) {
        if (com.xingchen.tv.theme.SkinSwap.isSubai()) {
            v.setBackgroundResource(selected ? R.drawable.xc_chip_twin_on : R.drawable.xc_chip_twin_off);
            v.setTextColor(selected ? 0xFF7A5410 : 0xFF191A1D);
            v.setTypeface(null, selected ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        } else {
            v.setBackgroundResource(selected ? R.drawable.xc_seg_selected : 0);
        }
    }

    private void updateSubCardsVisibility(boolean enable) {
        int v = enable ? View.VISIBLE : View.GONE;
        binding.cardSubSize.setVisibility(v);
        binding.cardSubColor.setVisibility(v);
        binding.cardSubPos.setVisibility(v);
        binding.cardSubDelay.setVisibility(v);
        binding.cardSubAutomatch.setVisibility(v);
        binding.cardSubLang.setVisibility(v);
        binding.cardSubSrc.setVisibility(v);
        binding.cardSubOpensub.setVisibility(v);
    }

    private void updateSubSizeUI() {
        String s = SubtitleSetting.getSizeMode();
        setChip(binding.subSizeSmall, "small".equals(s));
        setChip(binding.subSizeMedium, "medium".equals(s));
        setChip(binding.subSizeLarge, "large".equals(s));
    }

    private void updateSubColorUI() {
        int c = SubtitleSetting.hasCustomColor() ? SubtitleSetting.getColor() : Color.WHITE;
        if (com.xingchen.tv.theme.SkinSwap.isSubai()) {
            // 素白＝稿 .cdot.on：选中点换金圈版底图、其余恒亮（不走磨砂的 alpha 压暗口径）。
            binding.colorWhite.setBackgroundResource(c == Color.WHITE ? R.drawable.xc_cdot_white_sel_subai : R.drawable.xc_cdot_white_subai);
            binding.colorYellow.setBackgroundResource(c == Color.YELLOW ? R.drawable.xc_cdot_yellow_sel_subai : R.drawable.xc_cdot_yellow_subai);
            binding.colorRed.setBackgroundResource(c == Color.RED ? R.drawable.xc_cdot_red_sel_subai : R.drawable.xc_cdot_red_subai);
            binding.colorGreen.setBackgroundResource(c == Color.GREEN ? R.drawable.xc_cdot_green_sel_subai : R.drawable.xc_cdot_green_subai);
            binding.colorCyan.setBackgroundResource(c == Color.CYAN ? R.drawable.xc_cdot_cyan_sel_subai : R.drawable.xc_cdot_cyan_subai);
            binding.colorBlue.setBackgroundResource(c == Color.BLUE ? R.drawable.xc_cdot_blue_sel_subai : R.drawable.xc_cdot_blue_subai);
            return;
        }
        float sel = 1.0f, unsel = 0.45f;
        binding.colorWhite.setAlpha(c == Color.WHITE ? sel : unsel);
        binding.colorYellow.setAlpha(c == Color.YELLOW ? sel : unsel);
        binding.colorRed.setAlpha(c == Color.RED ? sel : unsel);
        binding.colorGreen.setAlpha(c == Color.GREEN ? sel : unsel);
        binding.colorCyan.setAlpha(c == Color.CYAN ? sel : unsel);
        binding.colorBlue.setAlpha(c == Color.BLUE ? sel : unsel);
    }

    private void updateSubPosUI() {
        String p = SubtitleSetting.getPositionMode();
        setChip(binding.posTop, "top".equals(p));
        setChip(binding.posMiddle, "middle".equals(p));
        setChip(binding.posBottom, "bottom".equals(p));
    }

    private void updateSubDelayUI() {
        int d = (int) (SubtitleSetting.getDelayMs() / 1000L);
        setChip(binding.delayM2, d == -2);
        setChip(binding.delayM1, d == -1);
        setChip(binding.delay0, d == 0);
        setChip(binding.delayP1, d == 1);
        setChip(binding.delayP2, d == 2);
    }

    private void updateSubLangUI() {
        String l = SubtitleSetting.getLang();
        setChip(binding.langCnFirst, "cn_first".equals(l));
        setChip(binding.langCnS, "cn_s".equals(l));
        setChip(binding.langCnT, "cn_t".equals(l));
        setChip(binding.langEn, "en".equals(l));
    }

    private void updateOpensubUI() {
        String key = SubtitleSetting.getOpenSubtitlesKey();
        if (key == null || key.isEmpty()) {
            binding.tvOpensubStatus.setText("未配置，OpenSubtitles 源暂不可用");
        } else {
            binding.tvOpensubStatus.setText("已配置");
            if (binding.etOpensubKey.getText().toString().isEmpty()) binding.etOpensubKey.setText(key);
        }
    }
}
