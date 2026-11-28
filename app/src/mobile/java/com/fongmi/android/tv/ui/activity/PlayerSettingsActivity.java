package com.fongmi.android.tv.ui.activity;
import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import androidx.viewbinding.ViewBinding;
import com.fongmi.android.tv.databinding.ActivityPlayerSettingsBinding;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.fongmi.android.tv.setting.DanmakuSetting;
import com.fongmi.android.tv.setting.BackgroundPlaybackPolicy;
import com.fongmi.android.tv.setting.PlayerSetting;
import com.fongmi.android.tv.setting.SubtitleSetting;
import com.fongmi.android.tv.setting.PlayerButtonSetting;
import com.fongmi.android.tv.utils.Notify;
public class PlayerSettingsActivity extends BaseActivity {
    private ActivityPlayerSettingsBinding binding;
    public static void start(Activity activity) {
        activity.startActivity(new Intent(activity, PlayerSettingsActivity.class));
    }
    @Override
    protected ViewBinding getBinding() {
        binding = com.xingchen.tv.theme.SkinSwap.isSubai() ? ActivityPlayerSettingsBinding.inflate(getLayoutInflater()) : ActivityPlayerSettingsBinding.bind(getLayoutInflater().inflate(com.fongmi.android.tv.R.layout.activity_player_settings_old, null, false));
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
        updateKernelUI();
        updateDecodeUI();
        binding.kernelExo.setOnClickListener(v -> { setKernel("exo"); updateKernelUI(); });
        binding.kernelMpv.setOnClickListener(v -> { setKernel("mpv"); updateKernelUI(); });
        binding.decodeHard.setOnClickListener(v -> { setDecode("hard"); updateDecodeUI(); });
        binding.decodeSoft.setOnClickListener(v -> { setDecode("soft"); updateDecodeUI(); });
        updateRenderUI();
        binding.renderSurface.setOnClickListener(v -> { PlayerSetting.putRender(PlayerSetting.RENDER_SURFACE); updateRenderUI(); });
        binding.renderTexture.setOnClickListener(v -> { PlayerSetting.putRender(PlayerSetting.RENDER_TEXTURE); updateRenderUI(); });
        binding.switchAutonext.setChecked(PlayerSetting.isAutoPlay());
        binding.switchAutonext.setOnCheckedChangeListener((b, c) -> PlayerSetting.putAutoPlay(c));
        binding.switchSkip.setChecked(getSharedPreferences("xingchen", MODE_PRIVATE).getBoolean("skip_intro", true));
        binding.switchSkip.setOnCheckedChangeListener((b, c) -> getSharedPreferences("xingchen", MODE_PRIVATE).edit().putBoolean("skip_intro", c).apply());
        boolean skipOpening = getSharedPreferences("xingchen", MODE_PRIVATE).getBoolean("skip_opening_show", true);
        PlayerButtonSetting.putVisible(PlayerButtonSetting.OPENING, skipOpening);
        binding.switchSkipOpening.setChecked(skipOpening);
        binding.switchSkipOpening.setOnCheckedChangeListener((b, c) -> {
            getSharedPreferences("xingchen", MODE_PRIVATE).edit().putBoolean("skip_opening_show", c).apply();
            PlayerButtonSetting.putVisible(PlayerButtonSetting.OPENING, c);
        });
        boolean skipEnding = getSharedPreferences("xingchen", MODE_PRIVATE).getBoolean("skip_ending_show", true);
        PlayerButtonSetting.putVisible(PlayerButtonSetting.ENDING, skipEnding);
        binding.switchSkipEnding.setChecked(skipEnding);
        binding.switchSkipEnding.setOnCheckedChangeListener((b, c) -> {
            getSharedPreferences("xingchen", MODE_PRIVATE).edit().putBoolean("skip_ending_show", c).apply();
            PlayerButtonSetting.putVisible(PlayerButtonSetting.ENDING, c);
        });
        updateSpeedUI();
        binding.speed075.setOnClickListener(v -> { setSpeed(0.75f); updateSpeedUI(); });
        binding.speed100.setOnClickListener(v -> { setSpeed(1.0f); updateSpeedUI(); });
        binding.speed125.setOnClickListener(v -> { setSpeed(1.25f); updateSpeedUI(); });
        binding.speed150.setOnClickListener(v -> { setSpeed(1.5f); updateSpeedUI(); });
        binding.speed200.setOnClickListener(v -> { setSpeed(2.0f); updateSpeedUI(); });
        updateLongPressUI();
        binding.lpOff.setOnClickListener(v -> { setLongPress(0f); updateLongPressUI(); });
        binding.lp2x.setOnClickListener(v -> { setLongPress(2f); updateLongPressUI(); });
        binding.lp4x.setOnClickListener(v -> { setLongPress(4f); updateLongPressUI(); });
        updateBgPipUI();
        binding.bpOff.setOnClickListener(v -> { setBgPip("off"); updateBgPipUI(); });
        binding.bpBg.setOnClickListener(v -> { setBgPip("bg"); updateBgPipUI(); });
        binding.bpPip.setOnClickListener(v -> { setBgPip("pip"); updateBgPipUI(); });
        binding.cardDanmu.setOnClickListener(v -> DanmakuSettingsActivity.start(this));
        binding.cardSubtitle.setOnClickListener(v -> SubtitleSettingsActivity.start(this));
    }

    @Override
    protected void onResume() {
        super.onResume();
        applySkin();
        binding.tvDanmuStatus.setText(DanmakuSetting.isShow() ? "已开启" : "已关闭");
        binding.tvSubtitleStatus.setText(SubtitleSetting.isEnabled() ? "已开启" : "已关闭");
    }
    /** 本页皮面按当前皮重绘：页面底走 SkinSwap 统一口径（素白暖柔白三段／磨砂清底透壁纸）。 */
    private void applySkin() {
        com.xingchen.tv.theme.SkinSwap.pageBackground(binding.getRoot());
    }

    /** 选项 chip 按态落形：素白＝金线双框签（xc_chip_twin_on/off＋选中深金字加粗）；磨砂＝现行 xc_seg_selected 口径一字不改。 */
    private void setChip(android.widget.TextView v, boolean selected) {
        if (com.xingchen.tv.theme.SkinSwap.isSubai()) {
            v.setBackgroundResource(selected ? com.fongmi.android.tv.R.drawable.xc_chip_twin_on : com.fongmi.android.tv.R.drawable.xc_chip_twin_off);
            v.setTextColor(selected ? 0xFF7A5410 : 0xFF191A1D);
            v.setTypeface(null, selected ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        } else {
            v.setBackgroundResource(selected ? com.fongmi.android.tv.R.drawable.xc_seg_selected : 0);
        }
    }

    private void updateSpeedUI() {
        float s = PlayerSetting.getDefaultSpeed();
        setChip(binding.speed075, s == 0.75f);
        setChip(binding.speed100, s == 1.0f);
        setChip(binding.speed125, s == 1.25f);
        setChip(binding.speed150, s == 1.5f);
        setChip(binding.speed200, s == 2.0f);
    }
    private void setSpeed(float s) {
        PlayerSetting.putDefaultSpeed(s);
    }
    private void updateKernelUI() {
        String k = PlayerSetting.getPlayer() == PlayerSetting.MPV ? "mpv" : "exo";
        setChip(binding.kernelExo, "exo".equals(k));
        setChip(binding.kernelMpv, "mpv".equals(k));
    }
    private void updateDecodeUI() {
        String d = getSharedPreferences("xingchen", MODE_PRIVATE).getString("player_decode", "hard");
        setChip(binding.decodeHard, "hard".equals(d));
        setChip(binding.decodeSoft, "soft".equals(d));
    }
    private void setKernel(String k) {
        int p = "mpv".equals(k) ? PlayerSetting.MPV : PlayerSetting.EXO;
        PlayerSetting.putPlayer(p);
    }
    private void setDecode(String d) {
        getSharedPreferences("xingchen", MODE_PRIVATE).edit().putString("player_decode", d).apply();
        PlayerSetting.putVideoPrefer("hard".equals(d));
    }
    private void updateRenderUI() {
        int r = PlayerSetting.getRender();
        setChip(binding.renderSurface, r == PlayerSetting.RENDER_SURFACE);
        setChip(binding.renderTexture, r == PlayerSetting.RENDER_TEXTURE);
    }

    private void updateLongPressUI() {
        float s = getSharedPreferences("xingchen", MODE_PRIVATE).getFloat("longpress_speed", 0f);
        setChip(binding.lpOff, s == 0f);
        setChip(binding.lp2x, s == 2f);
        setChip(binding.lp4x, s == 4f);
    }
    private void setLongPress(float s) {
        getSharedPreferences("xingchen", MODE_PRIVATE).edit().putFloat("longpress_speed", s).apply();
    }
    private void updateBgPipUI() {
        String m = getSharedPreferences("xingchen", MODE_PRIVATE).getString("bg_pip_mode", "off");
        setChip(binding.bpOff, "off".equals(m));
        setChip(binding.bpBg, "bg".equals(m));
        setChip(binding.bpPip, "pip".equals(m));
        int want = "off".equals(m) ? BackgroundPlaybackPolicy.OFF : BackgroundPlaybackPolicy.ON;
        if (PlayerSetting.getBackground() != want) PlayerSetting.putBackground(want);
    }
    private void setBgPip(String m) {
        PlayerSetting.putBgPipMode(m);
    }
}