package com.fongmi.android.tv.ui.fragment;

import android.content.Intent;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.FragmentSettingPlayerBinding;
import com.fongmi.android.tv.impl.BufferListener;
import com.fongmi.android.tv.impl.SpeedListener;
import com.fongmi.android.tv.impl.UaListener;
import com.fongmi.android.tv.player.lut.LutSetting;
import com.fongmi.android.tv.player.mpv.MpvConfigStore;
import com.fongmi.android.tv.setting.PlaybackPerformanceSetting;
import com.fongmi.android.tv.setting.PlayerButtonSetting;
import com.fongmi.android.tv.setting.PlayerSetting;
import com.fongmi.android.tv.setting.PreloadSetting;
import com.fongmi.android.tv.setting.Setting;
import com.fongmi.android.tv.ui.base.BaseFragment;
import com.fongmi.android.tv.ui.dialog.BufferDialog;
import com.fongmi.android.tv.ui.dialog.ChoiceDialog;
import com.fongmi.android.tv.ui.dialog.LutDialog;
import com.fongmi.android.tv.ui.dialog.MpvConfigDialog;
import com.fongmi.android.tv.ui.dialog.PlaybackPerformanceDialog;
import com.fongmi.android.tv.ui.dialog.PlayerButtonConfigDialog;
import com.fongmi.android.tv.ui.dialog.PlayerKernelDialog;
import com.fongmi.android.tv.ui.dialog.PlayerOsdDialog;
import com.fongmi.android.tv.ui.dialog.SpeedDialog;
import com.fongmi.android.tv.ui.dialog.UaDialog;
import com.fongmi.android.tv.utils.FileUtil;
import com.fongmi.android.tv.utils.ResUtil;

import java.text.DecimalFormat;

public class SettingPlayerFragment extends BaseFragment implements UaListener, BufferListener, SpeedListener {

    private FragmentSettingPlayerBinding mBinding;
    /** 素白顶栏的让位监听是否已在本视图上注册（initView 经 onHiddenChanged 反复重入，重复注册会把已吃进的顶垫当基线叠加，只许注册一次；视图销毁时复位）。 */
    private boolean topBarArmed;
    private DecimalFormat format;
    private String[] background;
    private String[] backBuffer;
    private String[] bufferBytes;
    private String[] caption;
    private String[] kernel;
    private String[] padLiveMode;
    private String[] playCache;
    private String[] render;
    private String[] scale;
    private String[] osd;

    public static SettingPlayerFragment newInstance() {
        return new SettingPlayerFragment();
    }

    private String getSwitch(boolean value) {
        return getString(value ? R.string.setting_on : R.string.setting_off);
    }

    /**
     * 两套主题彻底分开（双布局）：素白（新样子整套）走现行 fragment_setting_player（顶栏亮面＋
     * 全幅平铺行，与 Activity 版 PlayerSettingsActivity 同稿口径）；磨砂（老样子整套）手工 inflate
     * fragment_setting_player_old（原布局逐字转存，仅顶栏补了绑定所需的 id）＋bind。
     * 两布局 id 逐个同名同类型（已对照 65 个 id、差集 0），同一份 binding 与同一套接线通用；
     * 本方法之外不按皮分叉——行值回填、弹窗接线、显隐（hidePerformanceRows 等）两皮共用原逻辑。
     */
    @Override
    protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
        if (com.xingchen.tv.theme.SkinSwap.isSubai()) {
            return mBinding = FragmentSettingPlayerBinding.inflate(inflater, container, false);
        }
        View root = inflater.inflate(R.layout.fragment_setting_player_old, container, false);
        return mBinding = FragmentSettingPlayerBinding.bind(root);
    }

    /**
     * 素白顶栏吃状态栏区＋宿主让位在本面内闭环（2026-11-24 顶栏批）：
     * 本面没有独立宿主，承载在 HomeActivity 的页签容器里——容器顶垫由
     * WebHomeChromeController 按「设置各页在前」统一写成状态栏高，那是给无顶栏页
     * 让位的；本面顶栏（亮面 xc_bar_face_top）自吃状态栏区后（barEatsStatusArea，
     * 与 Activity 版 PlayerSettingsActivity 同口径），容器再垫同高就是双算：标题被
     * 整条压下、状态栏那截露出容器底（透壁纸）。故本面在根的 insets 派发里收回
     * 容器顶垫——派发顺序祖先在前，宿主监听先写、本面后收，每次派发都闭环；
     * 只收顶垫，左右／底垫（导航区让位）照宿主原样。磨砂档一律不注册、不收垫：
     * 老顶栏不吃占用、容器顶垫让位与透带都是老样子本形。
     * HomeActivity 侧在切签后另有一次同口径收垫（applySettingHostTop），
     * 管事务落定那一刻，两处同值幂等。
     */
    private void armTopBar() {
        if (topBarArmed) return;
        topBarArmed = true;
        com.xingchen.tv.theme.SkinSwap.barEatsStatusArea(mBinding.toolbar);
        View root = mBinding.getRoot();
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            eatHostTopPadding();
            return insets;
        });
        ViewCompat.requestApplyInsets(root);
    }

    /** 把宿主容器顶垫收回 0（仅本面可见且素白时；被其它页签盖住时不许动容器，顶垫归当面页）。 */
    private void eatHostTopPadding() {
        if (!com.xingchen.tv.theme.SkinSwap.isSubai() || isHidden() || mBinding == null) return;
        View root = mBinding.getRoot();
        if (root.getParent() instanceof View parent && parent.getPaddingTop() != 0) {
            parent.setPadding(parent.getPaddingLeft(), 0, parent.getPaddingRight(), parent.getPaddingBottom());
        }
    }

    @Override
    public void onDestroyView() {
        topBarArmed = false;
        super.onDestroyView();
    }

    @Override
    protected void initView() {
        if (com.xingchen.tv.theme.SkinSwap.isSubai()) armTopBar();
        format = new DecimalFormat("0.#");
        PlaybackPerformanceSetting.ensureInitialized();
        mBinding.uaText.setText(Setting.getUa());
        mBinding.aacText.setText(getSwitch(PlayerSetting.isPreferAAC()));
        mBinding.tunnelText.setText(getSwitch(PlayerSetting.isTunnel()));
        setPerformanceText();
        setPadLiveModeText();
        setPlayerButtonsText();
        mBinding.adblockText.setText(getSwitch(Setting.isAdblock()));
        mBinding.speedText.setText(format.format(PlayerSetting.getSpeed()));
        mBinding.bufferText.setText(String.valueOf(PlayerSetting.getBuffer()));
        mBinding.bufferBytesText.setText(at(bufferBytes = ResUtil.getStringArray(R.array.select_buffer_bytes), PlayerSetting.getBufferBytesOption()));
        mBinding.backBufferText.setText(at(backBuffer = ResUtil.getStringArray(R.array.select_back_buffer), PlayerSetting.getBackBufferOption()));
        mBinding.playCacheText.setText(at(playCache = ResUtil.getStringArray(R.array.select_play_cache), PlayerSetting.getPlayCacheOption()));
        setPreloadText();
        mBinding.autoPlayText.setText(getSwitch(PlayerSetting.isAutoPlay()));
        mBinding.autoChangeText.setText(getSwitch(PlayerSetting.isAutoChange()));
        mBinding.audioDecodeText.setText(getSwitch(PlayerSetting.isAudioPrefer()));
        mBinding.audioPassThroughText.setText(getSwitch(PlayerSetting.isAudioPassThrough()));
        mBinding.videoDecodeText.setText(getSwitch(PlayerSetting.isVideoPrefer()));
        mBinding.caption.setVisibility(PlayerSetting.hasCaption() ? View.VISIBLE : View.GONE);
        mBinding.osdText.setText(getOsdText(osd = ResUtil.getStringArray(R.array.select_player_osd)));
        mBinding.kernelText.setText(at(kernel = ResUtil.getStringArray(R.array.select_player_kernel), PlayerSetting.playerToIndex(PlayerSetting.getPlayer())));
        mBinding.scaleText.setText(at(scale = ResUtil.getStringArray(R.array.select_scale), PlayerSetting.getScale()));
        mBinding.lutText.setText(LutSetting.getSummary());
        setMpvRows();
        mBinding.renderText.setText(at(render = ResUtil.getStringArray(R.array.select_render), PlayerSetting.getRender()));
        mBinding.captionText.setText((caption = ResUtil.getStringArray(R.array.select_caption))[PlayerSetting.isCaption() ? 1 : 0]);
        mBinding.backgroundText.setText(at(background = ResUtil.getStringArray(R.array.select_background), PlayerSetting.getBackground()));
        hidePerformanceRows();
    }

    @Override
    protected void initEvent() {
        mBinding.ua.setOnClickListener(this::onUa);
        mBinding.aac.setOnClickListener(this::setAAC);
        mBinding.kernel.setOnClickListener(this::onKernel);
        mBinding.scale.setOnClickListener(this::onScale);
        mBinding.lut.setOnClickListener(this::onLut);
        mBinding.mpvConfig.setOnClickListener(view -> MpvConfigDialog.show(this, () -> mBinding.mpvConfigText.setText(MpvConfigStore.summary())));
        mBinding.blurayMenu.setOnClickListener(view -> {
            PlayerSetting.putBlurayMenu(!PlayerSetting.isBlurayMenu());
            mBinding.blurayMenuText.setText(getSwitch(PlayerSetting.isBlurayMenu()));
        });
        mBinding.osd.setOnClickListener(this::onOsd);
        mBinding.playerButtons.setOnClickListener(view -> PlayerButtonConfigDialog.show(this, this::setPlayerButtonsText));
        mBinding.padLive.setOnClickListener(this::setPadLiveMode);
        mBinding.speed.setOnClickListener(this::onSpeed);
        mBinding.buffer.setOnClickListener(this::onBuffer);
        mBinding.bufferBytes.setOnClickListener(this::onBufferBytes);
        mBinding.backBuffer.setOnClickListener(this::onBackBuffer);
        mBinding.playCache.setOnClickListener(this::onPlayCache);
        mBinding.preload.setOnClickListener(this::setPreload);
        mBinding.preloadThread.setOnClickListener(this::onPreloadThread);
        mBinding.preloadSize.setOnClickListener(this::onPreloadSize);
        mBinding.preloadTime.setOnClickListener(this::onPreloadTime);
        mBinding.preloadAhead.setOnClickListener(this::onPreloadAhead);
        mBinding.preloadPause.setOnClickListener(this::onPreloadPause);
        mBinding.autoPlay.setOnClickListener(this::setAutoPlay);
        mBinding.autoChange.setOnClickListener(this::setAutoChange);
        mBinding.render.setOnClickListener(this::setRender);
        mBinding.tunnel.setOnClickListener(this::setTunnel);
        mBinding.exo4kCompat.setOnClickListener(this::onPerformance);
        mBinding.caption.setOnClickListener(this::setCaption);
        mBinding.adblock.setOnClickListener(this::setAdblock);
        // TODO: 关键词管理对话框待修复
        // mBinding.adblock.setOnLongClickListener(v -> {
        //     AdblockKeywordDialog.show(getChildFragmentManager());
        //     return true;
        // });
        mBinding.caption.setOnLongClickListener(this::onCaption);
        mBinding.background.setOnClickListener(this::onBackground);
        mBinding.audioDecode.setOnClickListener(this::setAudioDecode);
        mBinding.audioPassThrough.setOnClickListener(this::setAudioPassThrough);
        mBinding.videoDecode.setOnClickListener(this::setVideoDecode);
    }

    private void onUa(View view) {
        UaDialog.show(this);
    }

    @Override
    public void setUa(String ua) {
        mBinding.uaText.setText(ua);
        Setting.putUa(ua);
    }

    private void setAAC(View view) {
        PlayerSetting.putPreferAAC(!PlayerSetting.isPreferAAC());
        PlaybackPerformanceSetting.markCustom();
        mBinding.aacText.setText(getSwitch(PlayerSetting.isPreferAAC()));
        setPerformanceText();
    }

    private void onKernel(View view) {
        PlayerKernelDialog.show(this, PlayerSetting.getPlayer(), player -> {
            mBinding.kernelText.setText(kernel[PlayerSetting.playerToIndex(player)]);
            PlayerSetting.putPlayer(player);
            setMpvRows();
            setPerformanceText();
        });
    }

    private void onScale(View view) {
        ChoiceDialog.showSingle(this, R.string.player_scale, scale, PlayerSetting.getScale(), which -> {
            mBinding.scaleText.setText(scale[which]);
            PlayerSetting.putScale(which);
        });
    }

    private void onLut(View view) {
        LutDialog.show(this, () -> mBinding.lutText.setText(LutSetting.getSummary()));
    }

    private void setMpvRows() {
        boolean visible = PlayerSetting.getPlayer() == PlayerSetting.MPV;
        mBinding.mpvConfig.setVisibility(visible ? View.VISIBLE : View.GONE);
        mBinding.blurayMenu.setVisibility(visible ? View.VISIBLE : View.GONE);
        mBinding.mpvConfigText.setText(MpvConfigStore.summary());
        mBinding.blurayMenuText.setText(getSwitch(PlayerSetting.isBlurayMenu()));
    }

    private void onOsd(View view) {
        PlayerOsdDialog.show(this, osd, getOsdChecked(), checked -> {
            setOsdChecked(checked);
            mBinding.osdText.setText(getOsdText(osd));
        });
    }

    private void setPlayerButtonsText() {
        mBinding.playerButtonsText.setText(getString(R.string.player_button_config_summary, PlayerButtonSetting.getVisibleCount(), PlayerButtonSetting.getTotalCount()));
    }

    private void setPadLiveModeText() {
        mBinding.padLive.setVisibility(ResUtil.isPad() ? View.VISIBLE : View.GONE);
        mBinding.padLiveText.setText(at(padLiveMode = ResUtil.getStringArray(R.array.select_pad_live_mode), PlayerSetting.getPadLiveMode()));
    }

    private void setPadLiveMode(View view) {
        int index = (PlayerSetting.getPadLiveMode() + 1) % padLiveMode.length;
        PlayerSetting.putPadLiveMode(index);
        mBinding.padLiveText.setText(padLiveMode[index]);
    }

    private boolean[] getOsdChecked() {
        return new boolean[]{PlayerSetting.isOsdTitle(), PlayerSetting.isOsdResolution(), PlayerSetting.isOsdTime(), PlayerSetting.isOsdProgress(), PlayerSetting.isOsdTraffic(), PlayerSetting.isOsdMini(), PlayerSetting.isOsdDiagnostics()};
    }

    private void setOsdChecked(boolean[] checked) {
        PlayerSetting.putOsdTitle(checked[0]);
        PlayerSetting.putOsdResolution(checked[1]);
        PlayerSetting.putOsdTime(checked[2]);
        PlayerSetting.putOsdProgress(checked[3]);
        PlayerSetting.putOsdTraffic(checked[4]);
        PlayerSetting.putOsdMini(checked[5]);
        PlayerSetting.putOsdDiagnostics(checked[6]);
    }

    /** 偏好值直索引字符串数组的统一钳位：存储值损坏/越界时钳到最近项，不崩。 */
    private static String at(String[] array, int index) {
        return array[Math.max(0, Math.min(index, array.length - 1))];
    }

    private String getOsdText(String[] items) {
        boolean[] checked = getOsdChecked();
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < checked.length && i < items.length; i++) {
            if (!checked[i]) continue;
            if (builder.length() > 0) builder.append(" / ");
            builder.append(items[i]);
        }
        return builder.length() == 0 ? getString(R.string.setting_off) : builder.toString();
    }

    private void onSpeed(View view) {
        SpeedDialog.show(this);
    }

    @Override
    public void setSpeed(float speed) {
        mBinding.speedText.setText(format.format(speed));
        PlayerSetting.putSpeed(speed);
    }

    private void onBuffer(View view) {
        BufferDialog.show(this);
    }

    @Override
    public void setBuffer(int times) {
        mBinding.bufferText.setText(String.valueOf(times));
        PlayerSetting.putBuffer(times);
        PlaybackPerformanceSetting.markCustom();
        setPerformanceText();
    }

    private void onBufferBytes(View view) {
        ChoiceDialog.showSingle(this, R.string.player_buffer_bytes, bufferBytes, PlayerSetting.getBufferBytesOption(), which -> {
            mBinding.bufferBytesText.setText(bufferBytes[which]);
            PlayerSetting.putBufferBytesOption(which);
            PlaybackPerformanceSetting.markCustom();
            setPerformanceText();
        });
    }

    private void onBackBuffer(View view) {
        ChoiceDialog.showSingle(this, R.string.player_back_buffer, backBuffer, PlayerSetting.getBackBufferOption(), which -> {
            mBinding.backBufferText.setText(backBuffer[which]);
            PlayerSetting.putBackBufferOption(which);
            PlaybackPerformanceSetting.markCustom();
            setPerformanceText();
        });
    }

    private void onPlayCache(View view) {
        ChoiceDialog.showSingle(this, R.string.player_cache, playCache, PlayerSetting.getPlayCacheOption(), which -> {
            mBinding.playCacheText.setText(playCache[which]);
            PlayerSetting.putPlayCacheOption(which);
            PlaybackPerformanceSetting.markCustom();
            setPerformanceText();
        });
    }

    private void setPreload(View view) {
        PreloadSetting.putPreload(!PreloadSetting.isPreload());
        PlaybackPerformanceSetting.markCustom();
        setPreloadText();
        setPerformanceText();
    }

    private void onPreloadThread(View view) {
        String[] items = getPreloadThreadItems();
        ChoiceDialog.showSingle(this, R.string.player_preload_threads, items, PreloadSetting.getPreloadThreads() - PreloadSetting.MIN_THREADS, which -> {
            PreloadSetting.putPreloadThreads(PreloadSetting.MIN_THREADS + which);
            PlaybackPerformanceSetting.markCustom();
            setPreloadText();
            setPerformanceText();
        });
    }

    private void onPreloadSize(View view) {
        String[] items = getPreloadSizeItems();
        ChoiceDialog.showSingle(this, R.string.player_preload_size, items, PreloadSetting.getPreloadSizeIndex(), which -> {
            PreloadSetting.putPreloadSizeMb(PreloadSetting.getPreloadSizeMbAt(which));
            PlaybackPerformanceSetting.markCustom();
            setPreloadText();
            setPerformanceText();
        });
    }

    private void onPreloadTime(View view) {
        String[] items = getPreloadTimeItems();
        ChoiceDialog.showSingle(this, R.string.player_preload_time, items, getPreloadTimeIndex(), which -> {
            PreloadSetting.putPreloadTimeSeconds(PreloadSetting.MIN_TIME_SECONDS + which * PreloadSetting.STEP_TIME_SECONDS);
            PlaybackPerformanceSetting.markCustom();
            setPreloadText();
            setPerformanceText();
        });
    }

    private void onPreloadAhead(View view) {
        String[] items = new String[PreloadSetting.getPreloadAheadOptionCount()];
        for (int i = 0; i < items.length; i++) {
            items[i] = getPreloadAheadText(PreloadSetting.getPreloadAheadSecondsAt(i));
        }
        ChoiceDialog.showSingle(this, R.string.player_preload_ahead, items, PreloadSetting.getPreloadAheadIndex(), which -> {
            PreloadSetting.putPreloadAheadSeconds(PreloadSetting.getPreloadAheadSecondsAt(which));
            PlaybackPerformanceSetting.markCustom();
            setPreloadText();
            setPerformanceText();
        });
    }

    private void onPreloadPause(View view) {
        String[] items = {
                getString(R.string.player_preload_pause_always),
                getString(R.string.player_preload_pause_wifi)};
        ChoiceDialog.showSingle(this, R.string.player_preload_pause, items, PreloadSetting.getPausePreloadPolicyIndex(), which -> {
            PreloadSetting.putPausePreloadPolicy(PreloadSetting.getPausePreloadPolicyAt(which));
            PlaybackPerformanceSetting.markCustom();
            setPreloadText();
            setPerformanceText();
        });
    }

    private void setPreloadText() {
        boolean preload = PreloadSetting.isPreload();
        mBinding.preloadText.setText(getSwitch(preload));
        mBinding.preloadThread.setVisibility(preload ? View.VISIBLE : View.GONE);
        mBinding.preloadSize.setVisibility(preload ? View.VISIBLE : View.GONE);
        mBinding.preloadTime.setVisibility(preload ? View.VISIBLE : View.GONE);
        mBinding.preloadAhead.setVisibility(preload ? View.VISIBLE : View.GONE);
        mBinding.preloadPause.setVisibility(preload ? View.VISIBLE : View.GONE);
        mBinding.preloadThreadText.setText(getString(R.string.player_preload_threads_value, PreloadSetting.getPreloadThreads()));
        mBinding.preloadSizeText.setText(FileUtil.byteCountToDisplaySize(PreloadSetting.getPreloadSizeBytes()));
        mBinding.preloadTimeText.setText(getString(R.string.player_preload_time_value, PreloadSetting.getPreloadTimeSeconds()));
        mBinding.preloadAheadText.setText(getPreloadAheadText(PreloadSetting.getPreloadAheadSeconds()));
        mBinding.preloadPauseText.setText(getPreloadPauseText());
    }

    private String[] getPreloadThreadItems() {
        String[] items = new String[PreloadSetting.MAX_THREADS - PreloadSetting.MIN_THREADS + 1];
        for (int i = 0; i < items.length; i++) items[i] = getString(R.string.player_preload_threads_value, PreloadSetting.MIN_THREADS + i);
        return items;
    }

    private String[] getPreloadSizeItems() {
        String[] items = new String[PreloadSetting.getPreloadSizeOptionCount()];
        for (int i = 0; i < items.length; i++) items[i] = FileUtil.byteCountToDisplaySize(PreloadSetting.getPreloadSizeMbAt(i) * 1024L * 1024L);
        return items;
    }

    private String[] getPreloadTimeItems() {
        String[] items = new String[getPreloadTimeCount()];
        for (int i = 0; i < items.length; i++) items[i] = getString(R.string.player_preload_time_value, PreloadSetting.MIN_TIME_SECONDS + i * PreloadSetting.STEP_TIME_SECONDS);
        return items;
    }

    private int getPreloadTimeIndex() {
        return Math.min(Math.max((PreloadSetting.getPreloadTimeSeconds() - PreloadSetting.MIN_TIME_SECONDS) / PreloadSetting.STEP_TIME_SECONDS, 0), getPreloadTimeCount() - 1);
    }

    private int getPreloadTimeCount() {
        return (PreloadSetting.MAX_TIME_SECONDS - PreloadSetting.MIN_TIME_SECONDS) / PreloadSetting.STEP_TIME_SECONDS + 1;
    }

    private String getPreloadAheadText(int seconds) {
        return seconds == PreloadSetting.WHOLE_MEDIA_AHEAD_SECONDS
                ? getString(R.string.player_preload_ahead_whole)
                : getString(R.string.player_preload_ahead_value, seconds / 60);
    }

    private String getPreloadPauseText() {
        return getString(switch (PreloadSetting.getPausePreloadPolicy()) {
            case PreloadSetting.PAUSE_PRELOAD_ALWAYS -> R.string.player_preload_pause_always;
            default -> R.string.player_preload_pause_wifi;
        });
    }

    private void setAutoPlay(View view) {
        PlayerSetting.putAutoPlay(!PlayerSetting.isAutoPlay());
        mBinding.autoPlayText.setText(getSwitch(PlayerSetting.isAutoPlay()));
    }

    private void setAutoChange(View view) {
        PlayerSetting.putAutoChange(!PlayerSetting.isAutoChange());
        mBinding.autoChangeText.setText(getSwitch(PlayerSetting.isAutoChange()));
    }

    private void setRender(View view) {
        if (PlayerSetting.isTunnel() && PlayerSetting.getRender() == 0) setTunnel(view);
        int index = (PlayerSetting.getRender() + 1) % render.length;
        mBinding.renderText.setText(render[index]);
        PlayerSetting.putRender(index);
        PlaybackPerformanceSetting.markCustom();
        setPerformanceText();
    }

    private void setTunnel(View view) {
        PlayerSetting.putTunnel(!PlayerSetting.isTunnel());
        PlaybackPerformanceSetting.markCustom();
        mBinding.tunnelText.setText(getSwitch(PlayerSetting.isTunnel()));
        if (PlayerSetting.isTunnel() && PlayerSetting.getRender() == 1) setRender(view);
        setPerformanceText();
    }

    private void onPerformance(View view) {
        PlaybackPerformanceDialog.show(this, this::refreshPerformanceSettings);
    }

    private void refreshPerformanceSettings() {
        mBinding.bufferText.setText(String.valueOf(PlayerSetting.getBuffer()));
        mBinding.bufferBytesText.setText(at(bufferBytes, PlayerSetting.getBufferBytesOption()));
        mBinding.backBufferText.setText(at(backBuffer, PlayerSetting.getBackBufferOption()));
        mBinding.playCacheText.setText(at(playCache, PlayerSetting.getPlayCacheOption()));
        mBinding.renderText.setText(at(render, PlayerSetting.getRender()));
        mBinding.tunnelText.setText(getSwitch(PlayerSetting.isTunnel()));
        mBinding.aacText.setText(getSwitch(PlayerSetting.isPreferAAC()));
        mBinding.audioDecodeText.setText(getSwitch(PlayerSetting.isAudioPrefer()));
        mBinding.audioPassThroughText.setText(getSwitch(PlayerSetting.isAudioPassThrough()));
        mBinding.videoDecodeText.setText(getSwitch(PlayerSetting.isVideoPrefer()));
        setPreloadText();
        setPerformanceText();
        hidePerformanceRows();
    }

    private void setPerformanceText() {
        mBinding.exo4kCompatText.setText(PlaybackPerformanceSetting.getSummary());
    }

    private void hidePerformanceRows() {
        mBinding.render.setVisibility(View.GONE);
        mBinding.buffer.setVisibility(View.GONE);
        mBinding.bufferBytes.setVisibility(View.GONE);
        mBinding.backBuffer.setVisibility(View.GONE);
        mBinding.playCache.setVisibility(View.GONE);
        mBinding.preload.setVisibility(View.GONE);
        mBinding.preloadThread.setVisibility(View.GONE);
        mBinding.preloadSize.setVisibility(View.GONE);
        mBinding.preloadTime.setVisibility(View.GONE);
        mBinding.preloadAhead.setVisibility(View.GONE);
        mBinding.preloadPause.setVisibility(View.GONE);
        mBinding.tunnel.setVisibility(View.GONE);
        mBinding.audioDecode.setVisibility(View.GONE);
        mBinding.audioPassThrough.setVisibility(View.GONE);
        mBinding.videoDecode.setVisibility(View.GONE);
        mBinding.aac.setVisibility(View.GONE);
    }

    private void setCaption(View view) {
        PlayerSetting.putCaption(!PlayerSetting.isCaption());
        mBinding.captionText.setText(caption[PlayerSetting.isCaption() ? 1 : 0]);
    }

    private boolean onCaption(View view) {
        if (PlayerSetting.isCaption()) startActivity(new Intent(Settings.ACTION_CAPTIONING_SETTINGS));
        return PlayerSetting.isCaption();
    }

    private void setAdblock(View view) {
        Setting.putAdblock(!Setting.isAdblock());
        mBinding.adblockText.setText(getSwitch(Setting.isAdblock()));
    }

    private void onBackground(View view) {
        ChoiceDialog.showSingle(this, R.string.player_background, background, PlayerSetting.getBackground(), which -> {
            mBinding.backgroundText.setText(background[which]);
            // 老的二选行也走统一入口：三档原文和派生镜像一起写，不再只写老值
            PlayerSetting.putBgPipMode(which == 0 ? "off" : "bg");
        });
    }

    private void setAudioDecode(View view) {
        PlayerSetting.putAudioPrefer(!PlayerSetting.isAudioPrefer());
        PlaybackPerformanceSetting.markCustom();
        mBinding.audioDecodeText.setText(getSwitch(PlayerSetting.isAudioPrefer()));
        setPerformanceText();
    }

    private void setAudioPassThrough(View view) {
        PlayerSetting.putAudioPassThrough(!PlayerSetting.isAudioPassThrough());
        PlaybackPerformanceSetting.markCustom();
        mBinding.audioPassThroughText.setText(getSwitch(PlayerSetting.isAudioPassThrough()));
        setPerformanceText();
    }

    private void setVideoDecode(View view) {
        PlayerSetting.putVideoPrefer(!PlayerSetting.isVideoPrefer());
        PlaybackPerformanceSetting.markCustom();
        mBinding.videoDecodeText.setText(getSwitch(PlayerSetting.isVideoPrefer()));
        setPerformanceText();
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        if (!hidden) {
            initView();
            // 切回本面当刻先把容器顶垫收回（宿主切签后的重垫由 HomeActivity 侧同口径收尾，两处幂等）。
            eatHostTopPadding();
        }
    }
}
