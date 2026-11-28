package com.fongmi.android.tv.ui.activity;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.LinearLayoutCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Observer;
import androidx.lifecycle.ViewModelProvider;
import androidx.media3.common.C;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.ui.PlayerView;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewbinding.ViewBinding;

import com.bumptech.glide.Glide;
import com.bumptech.glide.request.transition.Transition;
import com.fongmi.android.tv.App;
import com.fongmi.android.tv.Constant;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.api.config.LiveConfig;
import com.fongmi.android.tv.bean.CastVideo;
import com.fongmi.android.tv.bean.Channel;
import com.fongmi.android.tv.bean.Config;
import com.fongmi.android.tv.bean.Epg;
import com.fongmi.android.tv.bean.EpgData;
import com.fongmi.android.tv.bean.Group;
import com.fongmi.android.tv.bean.Keep;
import com.fongmi.android.tv.bean.Live;
import com.fongmi.android.tv.bean.Result;
import com.fongmi.android.tv.bean.Track;
import com.fongmi.android.tv.databinding.ActivityLiveBinding;
import com.fongmi.android.tv.event.RefreshEvent;
import com.fongmi.android.tv.impl.Callback;
import com.fongmi.android.tv.impl.ConfigListener;
import com.fongmi.android.tv.impl.CustomTarget;
import com.fongmi.android.tv.impl.LiveListener;
import com.fongmi.android.tv.impl.PassListener;
import com.fongmi.android.tv.model.LiveViewModel;
import com.fongmi.android.tv.player.PlayerHelper;
import com.fongmi.android.tv.player.PlayerManager;
import com.fongmi.android.tv.player.Source;
import com.fongmi.android.tv.playback.PlaybackOrientation;
import com.fongmi.android.tv.service.PlaybackService;
import com.fongmi.android.tv.setting.DanmakuSetting;
import com.fongmi.android.tv.setting.LiveEpgSetting;
import com.fongmi.android.tv.setting.LiveSetting;
import com.fongmi.android.tv.setting.PlayerSetting;
import com.fongmi.android.tv.setting.CustomCspSetting;
import com.fongmi.android.tv.ui.adapter.ChannelAdapter;
import com.fongmi.android.tv.ui.adapter.EpgDataAdapter;
import com.fongmi.android.tv.ui.adapter.GroupAdapter;
import com.fongmi.android.tv.ui.custom.CustomKeyDown;
import com.fongmi.android.tv.ui.custom.CustomSeekView;
import com.fongmi.android.tv.ui.custom.PlayerOsdController;
import com.fongmi.android.tv.ui.dialog.CastDialog;
import com.fongmi.android.tv.ui.dialog.DanmakuSettingDialog;
import com.fongmi.android.tv.ui.dialog.HistoryDialog;
import com.fongmi.android.tv.ui.dialog.InfoDialog;
import com.fongmi.android.tv.ui.dialog.LiveControlDialog;
import com.fongmi.android.tv.ui.dialog.LiveDialog;
import com.fongmi.android.tv.ui.dialog.LiveEpgDialog;
import com.fongmi.android.tv.ui.dialog.LiveLineDialog;
import com.fongmi.android.tv.ui.dialog.LiveProgramDialog;
import com.fongmi.android.tv.ui.dialog.PassDialog;
import com.fongmi.android.tv.ui.dialog.PlayerKernelDialog;
import com.fongmi.android.tv.ui.dialog.SubtitleDialog;
import com.fongmi.android.tv.ui.dialog.TrackDialog;
import com.fongmi.android.tv.utils.Biometric;
import com.fongmi.android.tv.utils.XcFadeTransition;
import com.fongmi.android.tv.utils.ImgUtil;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.PiP;
import com.fongmi.android.tv.utils.ResUtil;
import com.fongmi.android.tv.utils.Traffic;
import com.fongmi.android.tv.utils.Util;
import com.xingchen.tv.theme.SkinSwap;

import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public class LiveActivity extends PlaybackActivity implements CustomKeyDown.Listener, TrackDialog.Listener, Biometric.Callback, PassListener, ConfigListener, LiveListener, GroupAdapter.OnClickListener, ChannelAdapter.OnClickListener, EpgDataAdapter.OnClickListener, CastDialog.Listener, InfoDialog.Listener, LiveControlDialog.Listener, LiveEpgDialog.Listener {

    private static final int LIVE_PIP_WIDTH = 16;
    private static final int LIVE_PIP_HEIGHT = 9;
    private static final String ORIENTATION_TAG = "LiveOrientation";

    private ActivityLiveBinding mBinding;
    private ChannelAdapter mChannelAdapter;
    private EpgDataAdapter mEpgDataAdapter;
    private Observer<Result> mObserveUrl;
    private GroupAdapter mGroupAdapter;
    private Observer<Epg> mObserveEpg;
    private LiveViewModel mViewModel;
    private CustomKeyDown mKeyDown;
    private PlayerOsdController mOsd;
    private Result mPendingStartResult;
    private List<Group> mHides;
    private String mPlaybackKey;
    private String mPendingReloadUrl;
    private String mPendingReloadMsg;
    private Channel mChannel;
    private Group mGroup;
    private Runnable mR1;
    private Runnable mR2;
    private Runnable mR3;
    private boolean rotate;
    private int count;
    private PiP mPiP;
    private boolean mListVisibleBeforePiP;
    private boolean liveMenuRendered;
    private Boolean embeddedUiMode;
    private Channel lastLineClickChannel;
    private CustomTarget<Drawable> mArtworkTarget;
    private long lastLineClickTime;
    private boolean pendingShowEpg;
    private boolean pendingShowProgram;
    private boolean playbackCatchup;
    private boolean liveMenuOverlay;
    private VideoSize videoSize;
    private int groupBasePaddingBottom;
    private int channelBasePaddingBottom;
    private int epgBasePaddingBottom;
    private int controlBottomBasePadding;

    public static void start(Context context) {
        context.startActivity(new Intent(context, LiveActivity.class).putExtra("empty", LiveConfig.isEmpty()));
    }

    private boolean isEmpty() {
        return getIntent().getBooleanExtra("empty", true);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        // singleTop 顶上重进（H1）：旧形全链无 onNewIntent，快捷方式/自启再次 start 时
        // 新 intent 的 empty 被丢弃、落点不重做。重进按新 intent 重走落点：已渲染过先走
        // 与 setLive 同款重置（停播＋清三列＋摘渲染旗）再 checkLive 按新 empty 分流；
        // 没渲染过（首进竞态未落）直走 checkLive。
        if (!liveMenuRendered) {
            checkLive();
            return;
        }
        PlayerManager manager = player();
        if (manager != null) {
            manager.reset();
            manager.clear();
            manager.stop();
        }
        resetAdapter();
        hideControl();
        checkLive();
    }

    private Group getKeep() {
        return mGroupAdapter.get(0);
    }

    private Live getHome() {
        return LiveConfig.get().getHome();
    }


    @Override
    protected boolean isLutAllowed() {
        return false;
    }


    @Override
    protected ViewBinding getBinding() {
        // 两套主题分离（W4）：素白＝现行新布局；磨砂＝b2fbac5e5 老布局 activity_live_old
        // （layout/ 与 layout-land/ 各一份，inflate 按当前方向自动选）。老布局与现行
        // binding 的 id／类型逐项核过全等，无占位件；老布局零 xc_live_* 引用。
        if (SkinSwap.isSubai()) return mBinding = ActivityLiveBinding.inflate(getLayoutInflater());
        return mBinding = ActivityLiveBinding.bind(getLayoutInflater().inflate(R.layout.activity_live_old, null, false));
    }

    // LiveControlDialog 系统重建后实例字段（parent）丢失时，从宿主重新取当前 binding。
    public ActivityLiveBinding liveBinding() {
        return mBinding;
    }

    @Override
    protected PlaybackService.NavigationCallback getNavigationCallback() {
        return mNavigationCallback;
    }

    @Override
    protected String getPlaybackKey() {
        return mPlaybackKey;
    }

    @Override
    protected PlayerView getExoView() {
        return mBinding.exo;
    }

    @Override
    protected CustomSeekView getSeekView() {
        return mBinding.control.seek;
    }

    @Override
    protected void onServiceConnected() {
        player().setDanmakuController(mBinding.exo.getDanmakuController());
        setPlayerKernel();
        setDecode();
        mBinding.control.action.speed.setText(player().getSpeedText());
        if (mPendingStartResult != null) {
            Result result = mPendingStartResult;
            mPendingStartResult = null;
            start(result);
        } else {
            checkLive();
        }
    }

    @Override
    protected void onPlayerRebuilt() {
        setPlayerKernel();
        setDecode();
        refreshControlDialog();
    }

    private void refreshControlDialog() {
        for (Fragment fragment : getSupportFragmentManager().getFragments()) {
            if (fragment instanceof LiveControlDialog dialog) dialog.setPlayer();
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        requestOrientation("launch", getLaunchOrient());
        super.onCreate(savedInstanceState);
        updateSystemUI();
        // 主导航整页跳转（主页↔直播）：进出都走页签交叉淡出（250ms＋缓动），与底栏页签互切同款
        overridePendingTransition(R.anim.xc_tab_fade_in, R.anim.xc_tab_fade_out);
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(R.anim.xc_tab_fade_in, R.anim.xc_tab_fade_out);
    }

    @Override
    protected void initView(Bundle savedInstanceState) {
        super.initView(savedInstanceState);
        mKeyDown = CustomKeyDown.create(this, mBinding.exo);
        captureLiveListBasePadding();
        // 顶栏亮面盖住状态栏区只限素白（稿通则，同 KeepActivity 口径）：亮面条
        // top_bar 吃掉顶部占用、面随之铺满状态栏那截；横屏布局无此条（全屏
        // 沉浸、系统栏隐藏），空判跳过。磨砂无顶栏面、状态栏压视频是老样子
        // 本形，不吃占用（他 2026-11-23 10:08 亲裁：只撤磨砂侧）。
        if (SkinSwap.isSubai() && mBinding.topBar != null) SkinSwap.barEatsStatusArea(mBinding.topBar);
        setupWindowInsets();
        updateControlInsets();
        updateLiveMenuInsets();
        mObserveEpg = this::setEpg;
        mObserveUrl = this::start;
        mHides = new ArrayList<>();
        mR1 = this::hideControl;
        mR2 = this::setTraffic;
        mR3 = this::hideInfo;
        mPiP = new PiP();
        mPiP.useXingchenBackgroundMode();
        setRecyclerView();
        mOsd = new PlayerOsdController(mBinding.osd.getRoot(), mBinding.osd.osdTopLeft, mBinding.osd.osdTopRight, mBinding.osd.osdBottomLeft, mBinding.osd.osdBottomRight, mBinding.osd.osdDiagnostics, mBinding.osd.osdMiniProgress, new PlayerOsdController.Source() {
            @Override
            public PlayerManager getPlayer() {
                return service() == null ? null : player();
            }

            @Override
            public String getTitle() {
                return mChannel == null ? "" : mChannel.getName();
            }
        }, 12f);
        setVideoView();
        setViewModel();
        applyPadLiveMode();
    }

    @Override
    @SuppressLint("ClickableViewAccessibility")
    protected void initEvent() {
        // 返回箭头（照基线恢复接线＋磨砂门控）：仅磨砂可见可点，素白恒 GONE 不出面
        mBinding.control.back.setVisibility(SkinSwap.isSubai() ? View.GONE : View.VISIBLE);
        if (!SkinSwap.isSubai()) mBinding.control.back.setOnClickListener(view -> onBack());
        mBinding.control.info.setOnClickListener(view -> onInfo());
        mBinding.control.osdDiagnostics.setOnClickListener(view -> onPlayParams());
        mBinding.control.fineSetting.setOnClickListener(view -> onFineSetting());
        mBinding.control.danmaku.setOnClickListener(view -> onDanmakuShow());
        checkDanmakuImg();
        mBinding.control.play.setOnClickListener(view -> checkPlay());
        mBinding.control.next.setOnClickListener(view -> nextChannel());
        mBinding.control.prev.setOnClickListener(view -> prevChannel());
        mBinding.control.right.lock.setOnClickListener(view -> onLock());
        mBinding.control.right.rotate.setOnClickListener(view -> onRotate());
        mBinding.control.action.text.setOnClickListener(this::onTrack);
        mBinding.control.action.audio.setOnClickListener(this::onTrack);
        mBinding.control.action.video.setOnClickListener(this::onTrack);
        mBinding.control.action.source.setOnClickListener(view -> onFullscreenLiveSource());
        mBinding.control.action.line.setOnClickListener(view -> onLine());
        mBinding.control.action.scale.setOnClickListener(view -> onScale());
        mBinding.control.action.speed.setOnClickListener(view -> onSpeed());
        mBinding.control.action.config.setOnClickListener(view -> onConfig());
        mBinding.control.action.invert.setOnClickListener(view -> onInvert());
        mBinding.control.action.across.setOnClickListener(view -> onAcross());
        mBinding.control.action.change.setOnClickListener(view -> onChange());
        mBinding.control.action.player.setOnClickListener(view -> onPlayerKernel());
        mBinding.control.action.player.setOnLongClickListener(view -> onChooseLong());
        mBinding.control.action.decode.setOnClickListener(view -> onDecode());
        mBinding.control.action.playParams.setOnClickListener(view -> onPlayParams());
        mBinding.control.action.text.setOnLongClickListener(view -> onTextLong());
        mBinding.control.action.speed.setOnLongClickListener(view -> onSpeedLong());
        mBinding.control.action.getRoot().setOnTouchListener(this::onActionTouch);
        if (mBinding.liveSource != null) {
            mBinding.liveSource.setOnClickListener(view -> onLiveSource());
            mBinding.liveSource.setOnTouchListener(this::onLiveSettingTouch);
        }
        if (mBinding.liveSetting != null) {
            mBinding.liveSetting.setOnClickListener(view -> onLiveSetting());
            mBinding.liveSetting.setOnTouchListener(this::onLiveSettingTouch);
        }
        if (mBinding.liveCurrent != null) mBinding.liveCurrent.setOnClickListener(view -> onLiveProgram());
        if (mBinding.liveProgram != null) mBinding.liveProgram.setOnClickListener(view -> onLiveProgram());
        if (mBinding.liveProgramNext != null) mBinding.liveProgramNext.setOnClickListener(view -> onLiveProgram());
        mBinding.video.setOnTouchListener((view, event) -> mKeyDown.onTouchEvent(event));
    }

    private void setRecyclerView() {
        mBinding.group.setItemAnimator(null);
        mBinding.channel.setItemAnimator(null);
        mBinding.epgData.setItemAnimator(null);
        mBinding.group.setHasFixedSize(true);
        mBinding.channel.setHasFixedSize(true);
        mBinding.epgData.setHasFixedSize(true);
        mBinding.group.setAdapter(mGroupAdapter = new GroupAdapter(this));
        mBinding.channel.setAdapter(mChannelAdapter = new ChannelAdapter(this));
        mBinding.channel.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                mChannelAdapter.scheduleWindowUpdate(recyclerView);
            }

            @Override
            public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int newState) {
                if (isFinishing() || isDestroyed()) return;
                if (newState == RecyclerView.SCROLL_STATE_IDLE) Glide.with(recyclerView).resumeRequests();
                else Glide.with(recyclerView).pauseRequests();
            }
        });
        mBinding.epgData.setAdapter(mEpgDataAdapter = new EpgDataAdapter(this));
    }

    private void captureLiveListBasePadding() {
        groupBasePaddingBottom = mBinding.group.getPaddingBottom();
        channelBasePaddingBottom = mBinding.channel.getPaddingBottom();
        epgBasePaddingBottom = mBinding.epgData.getPaddingBottom();
        controlBottomBasePadding = mBinding.control.bottom.getPaddingBottom();
    }

    private void setupWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(mBinding.getRoot(), (view, insets) -> {
            updateLiveListBottomInset(insets);
            updateControlBottomInset(insets);
            return insets;
        });
        ViewCompat.requestApplyInsets(mBinding.getRoot());
    }

    private void setVideoView() {
        updateVideoHeight(VideoSize.UNKNOWN);
        setScale(LiveSetting.getScale());
        mBinding.control.action.invert.setSelected(LiveSetting.isInvert());
        mBinding.control.action.across.setSelected(LiveSetting.isAcross());
        mBinding.control.action.change.setSelected(LiveSetting.isChange());
        applyLiveListStyle();
        applySkin();
        mBinding.video.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> mPiP.update(this, view));
    }

    private void setDecode() {
        PlayerManager manager = player();
        if (manager == null) return;
        mBinding.control.action.decode.setText(manager.getDecodeText());
    }

    private void setPlayerKernel() {
        PlayerManager manager = player();
        if (manager == null) return;
        mBinding.control.action.player.setText(manager.getPlayerText());
    }

    private void setScale(int scale) {
        LiveSetting.putScale(scale);
        applyLiveResizeMode(scale);
        mBinding.control.action.scale.setText(ResUtil.getStringArray(R.array.select_scale)[scale]);
    }

    private void applyLiveResizeMode(int scale) {
        applyResizeMode(scale);
        updatePlayerBounds(scale);
        mBinding.exo.post(() -> {
            int current = LiveSetting.getScale();
            applyResizeMode(current);
            updatePlayerBounds(current);
        });
    }

    private void updatePlayerBounds(int scale) {
        int parentWidth = mBinding.video.getWidth();
        int parentHeight = mBinding.video.getHeight();
        if (parentWidth <= 0 || parentHeight <= 0) return;
        FrameLayout.LayoutParams params = getPlayerLayoutParams();
        if (scale == 1 || scale == 2) {
            float ratio = scale == 1 ? 16f / 9f : 4f / 3f;
            int width = parentWidth;
            int height = Math.round(width / ratio);
            if (height > parentHeight) {
                height = parentHeight;
                width = Math.round(height * ratio);
            }
            if (params.width == width && params.height == height && params.gravity == Gravity.CENTER) return;
            params.width = width;
            params.height = height;
            params.gravity = Gravity.CENTER;
        } else {
            if (params.width == ViewGroup.LayoutParams.MATCH_PARENT && params.height == ViewGroup.LayoutParams.MATCH_PARENT && params.gravity == Gravity.CENTER) return;
            params.width = ViewGroup.LayoutParams.MATCH_PARENT;
            params.height = ViewGroup.LayoutParams.MATCH_PARENT;
            params.gravity = Gravity.CENTER;
        }
        mBinding.exo.setLayoutParams(params);
    }

    private FrameLayout.LayoutParams getPlayerLayoutParams() {
        ViewGroup.LayoutParams params = mBinding.exo.getLayoutParams();
        if (params instanceof FrameLayout.LayoutParams frame) return frame;
        return new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER);
    }

    private void setViewModel() {
        mViewModel = new ViewModelProvider(this).get(LiveViewModel.class);
        mViewModel.url().observeForever(mObserveUrl);
        mViewModel.xml().observe(this, this::setEpg);
        mViewModel.epg().observeForever(mObserveEpg);
        mViewModel.live().observe(this, this::renderLive);
    }

    private void checkLive() {
        if (isEmpty()) {
            LiveConfig.get().init().load(getCallback());
        } else {
            getLive();
        }
    }

    private Callback getCallback() {
        return new Callback() {
            @Override
            public void success() {
                getLive();
            }

            @Override
            public void error(String msg) {
                Notify.show(msg);
            }
        };
    }

    private void getLive() {
        renderLive(getHome());
        mViewModel.parse(getHome());
        showProgress();
    }

    private void renderLive(Live live) {
        if (live == null || live.getGroups().isEmpty() || liveMenuRendered) return;
        liveMenuRendered = true;
        mViewModel.parseXml(live);
        setGroup(live);
        setWidth(live);
    }

    private void setGroup(Live live) {
        List<Group> items = new ArrayList<>();
        for (Group group : live.getGroups()) (group.isHidden() ? mHides : items).add(group);
        mGroupAdapter.addAll(items);
        setPosition(LiveConfig.get().findKeepPosition(items));
    }

    private void setWidth(Live live) {
        if (isEmbeddedLiveUi()) return;
        int padding = ResUtil.dp2px(48);
        if (live.getWidth() == 0) for (Group item : live.getGroups()) live.setWidth(Math.max(live.getWidth(), ResUtil.getTextWidth(item.getName(), 14)));
        int width = live.getWidth() == 0 ? 0 : Math.min(live.getWidth() + padding, ResUtil.getScreenWidth() / 4);
        setWidth(mBinding.group, width);
    }

    @Override
    public void setWidth(Group group) {
        if (isEmbeddedLiveUi()) return;
        int logo = ResUtil.dp2px(56);
        int padding = ResUtil.dp2px(60);
        if (group.isKeep()) group.setWidth(0);
        if (group.getWidth() == 0) for (Channel item : group.getChannel()) group.setWidth(Math.max(group.getWidth(), (item.getLogo().isEmpty() ? 0 : logo) + ResUtil.getTextWidth(item.getNumber() + item.getName(), 14)));
        int width = group.getWidth() == 0 ? 0 : Math.min(group.getWidth() + padding, ResUtil.getScreenWidth() / 2);
        setWidth(mBinding.channel, width);
    }

    private void setWidth(Epg epg) {
        if (isEmbeddedLiveUi()) return;
        int padding = ResUtil.dp2px(48);
        if (epg.getList().isEmpty()) return;
        int minWidth = ResUtil.getTextWidth(epg.getList().get(0).getTime(), 12);
        if (epg.getWidth() == 0) for (EpgData item : epg.getList()) epg.setWidth(Math.max(epg.getWidth(), ResUtil.getTextWidth(item.getTitle(), 14)));
        int width = epg.getWidth() == 0 ? 0 : Math.min(Math.max(epg.getWidth(), minWidth) + padding, ResUtil.getScreenWidth() / 2);
        setWidth(mBinding.epgData, width);
    }

    private void setWidth(View view, int width) {
        if (isEmbeddedLiveUi()) return;
        ViewGroup.LayoutParams params = view.getLayoutParams();
        if (params.width == width) return;
        params.width = width;
        view.setLayoutParams(params);
    }

    private void setPosition(int[] position) {
        if (position[0] == -1) return;
        int size = mGroupAdapter.getItemCount();
        if (size == 1 || position[0] >= size) return;
        mGroup = mGroupAdapter.get(position[0]);
        mGroup.setPosition(position[1]);
        onItemClick(mGroup);
        selectChannel(mGroup.current(), true);
    }

    private void setPosition() {
        if (mChannel == null) return;
        mGroup = mChannel.getGroup();
        int position = mGroupAdapter.indexOf(mGroup);
        boolean change = mGroupAdapter.getPosition() != position;
        if (change) mGroupAdapter.setSelected(position);
        if (change) mChannelAdapter.addAll(mGroup.getChannel(), mGroup.getPosition());
        if (!change) mChannelAdapter.setSelected(mGroup.getPosition());
        scrollToChannelPosition(mGroup.getPosition());
        scrollToPosition(mBinding.group, position);
    }

    private void onBack() {
        if (isPadLiveFullscreenMode() && !isEmbeddedLiveUi()) {
            finishLivePlayback();
            return;
        }
        if (!isEmbeddedLiveUi()) {
            exitFullscreenLive();
            return;
        }
        finishLivePlayback();
    }

    private void finishLivePlayback() {
        markPlaybackExiting();
        if (service() != null) service().shutdown();
        else stopPlayback();
        if (isTaskRoot()) startActivity(new Intent(this, HomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        finish();
    }

    private void onCast() {
        PlayerManager manager = player();
        if (manager == null) return;
        CastDialog.create().video(new CastVideo(mBinding.control.title.getText().toString(), manager.getUrl(), androidx.media3.common.C.TIME_UNSET, manager.getHeaders())).fm(false).show(this);
    }

    private void onInfo() {
        PlayerManager manager = player();
        if (manager == null) return;
        InfoDialog.create().title(mBinding.control.title.getText()).headers(manager.getHeaders()).url(manager.getUrl()).show(this);
    }

    private void onLock() {
        int requested = getRequestedOrientation();
        setLock(!isLock());
        Log.i(ORIENTATION_TAG, "lock changed locked=" + isLock() + " requestedUnchanged=" + requested + " " + orientationState());
        mKeyDown.setLock(isLock());
        checkLockImg();
        showControl();
    }

    private void onRotate() {
        Log.i(ORIENTATION_TAG, "rotate clicked embedded=" + isEmbeddedLiveUi() + " " + orientationState());
        // 先藏控件再进/出全屏：系统旋转转场会冻取发起那刻的整窗拷贝盖在新界面上，
        // 控件在拷贝里就是残影。与点播 VideoActivity.onRotate 同口径（c6d49133）：
        // 现成 hideControl() 是 200ms 淡出而非同步消失，必须等控件根 GONE 定格后
        // 才走 enter/exit 发方向请求，拷贝里只剩干净视频帧。enter/exit 本体不动，
        // 返回键等其他调用方行为一字不变；进出方向在点击时定格，等待期间不重判。
        boolean enter = isEmbeddedLiveUi();
        hideControl();
        requestRotateWhenControlGone(enter);
    }

    private void requestRotateWhenControlGone(boolean enter) {
        View controlRoot = mBinding.control.getRoot();
        if (controlRoot.getVisibility() == View.GONE) {
            if (enter) enterFullscreenLive();
            else exitFullscreenLive();
            return;
        }
        controlRoot.postOnAnimation(new Runnable() {
            @Override
            public void run() {
                if (isFinishing() || isDestroyed()) return;
                if (controlRoot.getVisibility() == View.GONE) {
                    if (enter) enterFullscreenLive();
                    else exitFullscreenLive();
                } else controlRoot.postOnAnimation(this);
            }
        });
    }

    private void enterFullscreenLive() {
        setRotate(true);
        hideInfo();
        hideControl();
        hideUI();
        updateEmbeddedUiMode();
        Util.hideSystemUI(this);
        requestOrientation("enter-fullscreen", getFullscreenOrient());
    }

    private void enterFullscreenLiveOnPad() {
        if (!isPadLiveFullscreenMode() || isRotate() || isInPictureInPictureMode()) return;
        requestOrientation("enter-fullscreen-pad", getFullscreenOrient());
        if (!ResUtil.isLand(this)) return;
        enterFullscreenLive();
    }

    private void exitFullscreenLive() {
        setRotate(false);
        hideInfo();
        hideControl();
        requestOrientation("exit-fullscreen", getEmbeddedOrient());
    }

    private int getLaunchOrient() {
        if (isPadLiveFullscreenMode()) return ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE;
        return PlaybackOrientation.getPortraitVideoSizeOrientation();
    }

    private int getFullscreenOrient() {
        if (ResUtil.isPad()) return ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE;
        PlayerManager manager = player();
        // initView 期服务未绑回时 player() 为 null：按竖屏兜底，尺寸回调到后再纠正
        if (manager == null) return PlaybackOrientation.getEnterFullscreenOrientation(true);
        // 尺寸未知时 isPortrait() 恒 false 不可信（同 VideoActivity 口径）：先跟当前屏幕实际方向，
        // 尺寸回调到后 onSizeChanged 会按真尺寸重新请求
        if (manager.getVideoWidth() <= 0 || manager.getVideoHeight() <= 0) return PlaybackOrientation.getEnterFullscreenOrientation(!ResUtil.isLand(this));
        return PlaybackOrientation.getEnterFullscreenOrientation(manager.isPortrait());
    }

    private int getEmbeddedOrient() {
        if (isPadLiveFullscreenMode()) return ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE;
        return PlaybackOrientation.getPortraitVideoSizeOrientation();
    }

    private void requestOrientation(String reason, int orientation) {
        Log.i(ORIENTATION_TAG, "request reason=" + reason + " from=" + getRequestedOrientation() + " to=" + orientation + " " + orientationState());
        setRequestedOrientation(orientation);
    }

    private String orientationState() {
        return "config=" + getResources().getConfiguration().orientation
                + " displayRotation=" + ResUtil.getDisplay(this).getRotation()
                + " rotate=" + isRotate()
                + " locked=" + isLock();
    }

    private boolean isPadLiveFullscreenMode() {
        return ResUtil.isPad() && PlayerSetting.isPadLiveFullscreen();
    }

    private void applyPadLiveMode() {
        if (!ResUtil.isPad() || isInPictureInPictureMode()) return;
        if (PlayerSetting.isPadLiveFullscreen()) {
            enterFullscreenLiveOnPad();
        } else if (!isRotate()) {
            requestOrientation("apply-pad-embedded", getEmbeddedOrient());
        }
    }

    private void checkPlay() {
        // 服务被回收未绑回时 player() 为 null：点播放直接吞掉，不许裸解崩溃（深挖 S1）
        if (player() == null) return;
        if (player().isPlaying()) onPaused();
        else onPlay();
    }

    private void onTrack(View view) {
        if (player() == null) return;
        Object tag = view.getTag();
        if (tag == null) return;
        int type;
        try {
            type = Integer.parseInt(tag.toString());
        } catch (NumberFormatException e) {
            return;
        }
        TrackDialog.create().type(type).player(player()).show(this);
        hideControl();
    }

    private void onHome() {
        refreshInjectedLives();
        if (LiveConfig.isOnly()) setLive(getHome());
        else LiveDialog.show(this);
        hideControl();
    }

    private void onLiveSource() {
        refreshInjectedLives();
        LiveDialog.show(this);
        hideControl();
        hideInfo();
    }

    private void onFullscreenLiveSource() {
        refreshInjectedLives();
        LiveDialog.create().drawer().show(getSupportFragmentManager(), null);
        hideControl();
        hideInfo();
    }

    private void refreshInjectedLives() {
        if (!CustomCspSetting.hasLives()) return;
        Live home = getHome();
        CustomCspSetting.inject(LiveConfig.get().getLives(), "");
        LiveConfig.get().getLives().removeIf(Live::isEmpty);
        LiveConfig.get().getLives().forEach(item -> item.setSelected(home));
    }

    private void onLine() {
        nextLine(false);
    }

    private void onScale() {
        int index = LiveSetting.getScale();
        String[] array = ResUtil.getStringArray(R.array.select_scale);
        if (mKeyDown.getScale() != 1.0f) mKeyDown.resetScale();
        else setScale(index == array.length - 1 ? 0 : ++index);
        setR1Callback();
    }

    private void onSpeed() {
        PlayerManager manager = player();
        if (manager == null || !manager.isVod()) return;
        mBinding.control.action.speed.setText(manager.addSpeed());
        PlayerSetting.putDefaultSpeed(manager.getSpeed());
        setR1Callback();
    }

    private boolean onSpeedLong() {
        PlayerManager manager = player();
        if (manager == null || !manager.isVod()) return true;
        mBinding.control.action.speed.setText(manager.toggleSpeed());
        PlayerSetting.putDefaultSpeed(manager.getSpeed());
        setR1Callback();
        return true;
    }

    private void onConfig() {
        HistoryDialog.create().live().readOnly().show(this);
        hideControl();
    }

    private void onLiveSetting() {
        LiveControlDialog.create().parent(mBinding).show(this);
        hideInfo();
    }

    private boolean onLiveSettingTouch(View view, MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_DOWN) {
            view.animate().scaleX(1.08f).scaleY(1.08f).alpha(0.82f).setDuration(90).start();
        } else if (event.getAction() == MotionEvent.ACTION_UP || event.getAction() == MotionEvent.ACTION_CANCEL) {
            view.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(130).start();
        }
        return false;
    }

    private void onInvert() {
        setR1Callback();
        LiveSetting.putInvert(!LiveSetting.isInvert());
        mBinding.control.action.invert.setSelected(LiveSetting.isInvert());
    }

    private void onAcross() {
        setR1Callback();
        LiveSetting.putAcross(!LiveSetting.isAcross());
        mBinding.control.action.across.setSelected(LiveSetting.isAcross());
    }

    private void onChange() {
        setR1Callback();
        LiveSetting.putChange(!LiveSetting.isChange());
        mBinding.control.action.change.setSelected(LiveSetting.isChange());
    }

    private void onDecode() {
        PlayerManager manager = player();
        if (manager == null) return;
        manager.toggleDecode();
        setR1Callback();
        setDecode();
    }

    private void onChoose() {
        PlayerManager manager = player();
        if (manager == null) return;
        PlayerHelper.choose(this, manager.getUrl(), manager.getHeaders(), manager.isVod(), manager.getPosition(), mBinding.control.title.getText());
        setRedirect(true);
    }

    private boolean onChooseLong() {
        onChoose();
        return true;
    }

    private void onPlayerKernel() {
        PlayerManager manager = player();
        if (manager == null) return;
        PlayerKernelDialog.show(this, manager.getPlayerType(), this::switchPlayerKernel);
    }

    private void switchPlayerKernel(int type) {
        PlayerManager manager = player();
        if (manager == null) return;
        manager.switchPlayer(type);
        setPlayerKernel();
        setDecode();
        setR1Callback();
    }

    private boolean onTextLong() {
        PlayerManager manager = player();
        if (manager == null || !manager.haveTrack(C.TRACK_TYPE_TEXT)) return false;
        onSubtitleClick();
        return true;
    }

    private boolean onActionTouch(View v, MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_UP) setR1Callback();
        return false;
    }

    private void hideUI() {
        hideUI(true);
    }

    private void hideUI(boolean syncPosition) {
        if (isEmbeddedLiveUi()) {
            keepLiveMenuVisible();
            if (syncPosition) setPosition();
            return;
        }
        if (isGone(mBinding.recycler)) return;
        mBinding.recycler.setVisibility(View.GONE);
        setPosition();
    }

    private void showUI() {
        if (isEmbeddedLiveUi()) {
            keepLiveMenuVisible();
            setPosition();
            return;
        }
        setLiveMenuOverlay(true);
        if (isVisible(mBinding.recycler) || mGroupAdapter.getItemCount() == 0) return;
        mBinding.recycler.setVisibility(View.VISIBLE);
        mBinding.channel.requestFocus();
        updateOverlayMenuWidths();
        setPosition();
        hideEpg();
    }

    private void showEpg(Channel item) {
        if (isEmbeddedLiveUi()) return;
        if (mChannel == null || mChannel.getData(mViewModel.getZoneId()).getList().isEmpty() || mEpgDataAdapter.getItemCount() == 0 || !mChannel.equals(item) || !mChannel.getGroup().equals(mGroup)) return;
        scrollToPosition(mBinding.epgData, item.getData(mViewModel.getZoneId()).getSelected());
        mBinding.epgData.setVisibility(View.VISIBLE);
        mBinding.channel.setVisibility(View.GONE);
        mBinding.group.setVisibility(View.GONE);
    }

    private void hideEpg() {
        mBinding.channel.setVisibility(View.VISIBLE);
        mBinding.group.setVisibility(View.VISIBLE);
        mBinding.epgData.setVisibility(View.GONE);
    }

    private boolean isEmbeddedLiveUi() {
        return !ResUtil.isLand(this) && !isRotate() && !isInPictureInPictureMode();
    }

    private void keepLiveMenuVisible() {
        mBinding.recycler.setVisibility(View.VISIBLE);
        mBinding.group.setVisibility(View.VISIBLE);
        mBinding.channel.setVisibility(View.VISIBLE);
    }

    private void showProgress() {
        mBinding.progress.getRoot().setVisibility(View.VISIBLE);
        App.post(mR2, 0);
        hideError();
    }

    private void hideProgress() {
        mBinding.progress.getRoot().setVisibility(View.GONE);
        App.removeCallbacks(mR2);
        Traffic.reset();
    }

    private void showError(String text) {
        mBinding.widget.error.setVisibility(View.VISIBLE);
        mBinding.widget.error.setText(text);
        hideProgress();
    }

    private void hideError() {
        mBinding.widget.error.setVisibility(View.GONE);
        mBinding.widget.error.setText("");
    }

    private void showControl() {
        if (service() == null || isInPictureInPictureMode()) return;
        setPlayParamsState();
        boolean embedded = isEmbeddedLiveUi();
        if (!embedded && isVisible(mBinding.recycler)) hideUI(false);
        mBinding.control.info.setVisibility(player().isEmpty() ? View.GONE : View.VISIBLE);
        mBinding.control.right.rotate.setVisibility(isLock() || isPadLiveFullscreenMode() ? View.GONE : View.VISIBLE);
        // 弹幕开关常驻（与点播同口径，用户明令）：未锁屏就露脸，图标两态随 isShow
        mBinding.control.danmaku.setVisibility(isLock() ? View.GONE : View.VISIBLE);
        checkDanmakuImg();
        mBinding.control.center.setVisibility(isLock() ? View.GONE : View.VISIBLE);
        mBinding.control.bottom.setVisibility(isLock() ? View.GONE : View.VISIBLE);
        refreshSeekVisibility();
        mBinding.control.action.getRoot().setVisibility(embedded ? View.GONE : View.VISIBLE);
        mBinding.control.back.setVisibility(!SkinSwap.isSubai() && !isLock() ? View.VISIBLE : View.GONE);
        mBinding.control.top.setVisibility(isLock() ? View.GONE : View.VISIBLE);
        View controlRoot = mBinding.control.getRoot();
        if (controlRoot.getVisibility() != View.VISIBLE || controlRoot.getAlpha() < 1f) XcFadeTransition.fadeIn(controlRoot);
        if (mOsd != null) mOsd.setControlsVisible(true);
        setR1Callback();
        hideInfo();
        hideWidgetOverlay();
    }

    private void hideControl() {
        XcFadeTransition.fadeOutThenGone(mBinding.control.getRoot());
        if (mOsd != null) mOsd.setControlsVisible(false);
        App.removeCallbacks(mR1);
    }

    /** 弹幕真开关（与点播 VideoActivity.onDanmakuShow 同语义）：翻转 DanmakuSetting 并即时作用到渲染层。 */
    private void onDanmakuShow() {
        DanmakuSetting.putShow(!DanmakuSetting.isShow());
        checkDanmakuImg();
        PlayerManager manager = player();
        if (manager != null) manager.setDanmakuEnabled(DanmakuSetting.isShow());
    }

    private void checkDanmakuImg() {
        mBinding.control.danmaku.setImageResource(DanmakuSetting.isShow() ? R.drawable.ic_control_danmaku_on : R.drawable.ic_control_danmaku_off);
    }

    /** 右上角细设齿轮（与点播同位置同行为）：直开与点播同一细设面板/存储/生效链；不带 restoreParent（那是回点播弹幕源列表用的，直播无此父面）。显隐随顶栏走，不挂 haveDanmaku()/isShow() 闸。 */
    private void onFineSetting() {
        if (player() == null) return;
        DanmakuSettingDialog.create().player(player()).show(this);
        hideControl();
    }

    private void onPlayParams() {
        if (mOsd == null) return;
        boolean visible = !mOsd.isDiagnosticsVisible();
        PlayerSetting.putOsdDiagnostics(visible);
        mOsd.setDiagnosticsVisible(visible);
        setPlayParamsState();
        hideControl();
    }

    private void setPlayParamsState() {
        boolean visible = mOsd != null && mOsd.isDiagnosticsVisible();
        mBinding.control.action.playParams.setSelected(visible);
        mBinding.control.osdDiagnostics.setSelected(visible);
        mBinding.control.osdDiagnostics.setAlpha(visible ? 1f : 0.6f);
    }

    private void showInfo() {
        mBinding.widget.infoPip.setVisibility(isInPictureInPictureMode() ? View.VISIBLE : View.GONE);
        mBinding.widget.info.setVisibility(isInPictureInPictureMode() ? View.GONE : View.VISIBLE);
        setR3Callback();
        hideControl();
        setInfo();
    }

    private void hideInfo() {
        mBinding.widget.infoPip.setVisibility(View.GONE);
        mBinding.widget.info.setVisibility(View.GONE);
        App.removeCallbacks(mR3);
    }

    private void hideWidgetOverlay() {
        mBinding.widget.seek.setVisibility(View.GONE);
        mBinding.widget.speed.clearAnimation();
        mBinding.widget.speed.setVisibility(View.GONE);
        mBinding.widget.bright.setVisibility(View.GONE);
        mBinding.widget.volume.setVisibility(View.GONE);
    }

    private void setTraffic() {
        Traffic.setSpeed(mBinding.progress.traffic);
        App.post(mR2, 1000);
    }

    private void setR1Callback() {
        App.post(mR1, Constant.INTERVAL_HIDE);
    }

    private void setR3Callback() {
        App.post(mR3, Constant.INTERVAL_HIDE);
    }

    private void onToggle() {
        if (isEmbeddedLiveUi()) {
            if (isVisible(mBinding.control.getRoot())) hideControl();
            else showControl();
        } else if (isVisible(mBinding.control.getRoot())) hideControl();
        else if (isVisible(mBinding.recycler)) hideUI();
        else showUI();
        hideInfo();
    }

    private void resetPass() {
        this.count = 0;
    }

    private void setArtwork() {
        clearArtworkTarget();
        if (isFinishing() || isDestroyed()) return;
        int size = ResUtil.dp2px(128);
        ImgUtil.load(getApplicationContext(), mChannel.getLogo(), size, size, mArtworkTarget = new CustomTarget<>() {
            @Override
            public void onResourceReady(@NonNull Drawable resource, @Nullable Transition<? super Drawable> transition) {
                if (isFinishing() || isDestroyed()) return;
                mBinding.exo.setDefaultArtwork(resource);
            }

            @Override
            public void onLoadFailed(@Nullable Drawable errorDrawable) {
                if (isFinishing() || isDestroyed()) return;
                mBinding.exo.setDefaultArtwork(errorDrawable);
            }
        });
    }

    @Override
    public void onItemClick(Group item) {
        mGroupAdapter.setSelected(mGroup = item);
        mChannelAdapter.addAll(item.getChannel(), getCurrentChannelPosition(item));
        scrollToChannelPosition(Math.max(item.getPosition(), 0));
        if (!item.isKeep() || ++count < 5 || mHides.isEmpty()) return;
        if (Biometric.enable()) Biometric.show(this);
        else PassDialog.create().show(this);
        resetPass();
    }

    private int getCurrentChannelPosition(Group group) {
        if (mChannel == null || mChannel.getGroup() == null || !group.equals(mChannel.getGroup())) return -1;
        for (int i = 0; i < group.getChannel().size(); i++) if (group.getChannel().get(i) == mChannel) return i;
        return group.getChannel().indexOf(mChannel);
    }

    @Override
    public void onItemClick(Channel item) {
        selectChannel(item, false);
    }

    private void selectChannel(Channel item, boolean syncPosition) {
        if (item.isSelected() && mChannel != null && mChannel.equals(item) && mChannel.getGroup().equals(mGroup) && isLineDoubleClick(item)) {
            showLineDialog(item);
        } else if (!item.getData(mViewModel.getZoneId()).getList().isEmpty() && item.isSelected() && mChannel != null && mChannel.equals(item) && mChannel.getGroup().equals(mGroup)) {
            if (!isEmbeddedLiveUi()) {
                hideUI();
                hideControl();
                hideInfo();
                return;
            }
            showEpg(item);
        } else if (mGroup != null) {
            mGroup.setPosition(mChannelAdapter.setSelected(item.group(mGroup)));
            mChannel = item;
            setArtwork();
            showInfo();
            hideUI(syncPosition);
            fetch();
            rememberLineClick(item);
        }
    }

    private boolean isLineDoubleClick(Channel item) {
        long now = System.currentTimeMillis();
        boolean result = lastLineClickChannel != null && lastLineClickChannel.equals(item) && now - lastLineClickTime <= ViewConfiguration.getDoubleTapTimeout();
        rememberLineClick(item, now);
        return result && !item.isOnly();
    }

    private void rememberLineClick(Channel item) {
        rememberLineClick(item, System.currentTimeMillis());
    }

    private void rememberLineClick(Channel item, long time) {
        lastLineClickChannel = item;
        lastLineClickTime = time;
    }

    private void showLineDialog(Channel item) {
        hideControl();
        hideInfo();
        LiveLineDialog.create().channel(item).listener(this::setLine).show(this);
    }

    @Override
    public boolean onLongClick(Channel item) {
        if (mGroup.isHidden()) return false;
        boolean exist = Keep.exist(item.getName());
        Notify.show(exist ? R.string.keep_del : R.string.keep_add);
        if (exist) delKeep(item);
        else addKeep(item);
        return true;
    }

    @Override
    public void onItemClick(EpgData item) {
        if (item.isSelected()) {
            fetch(item);
        } else if (mChannel.hasCatchup() || mChannel.isRtsp()) {
            mBinding.control.title.setText(getString(R.string.detail_title, mChannel.getShow(), item.getTitle()));
            Notify.show(getString(R.string.play_ready, item.getTitle()));
            mEpgDataAdapter.setSelected(item);
            fetch(item);
        } else {
            // 不支持回看的台点历史节目给反馈（H2）：旧形无任何响应（不弹提示、不取流），点 like 没点
            Notify.show("该频道不支持回看");
        }
    }

    private void addKeep(Channel item) {
        getKeep().add(item);
        Keep keep = new Keep();
        keep.setKey(item.getName());
        keep.setType(1);
        // 带当前直播配置 cid 落库：直播收藏按 cid＋频道名双键，同名跨源不顶替（深挖 F-05）
        keep.save(LiveConfig.get().getConfig().getId());
    }

    private void delKeep(Channel item) {
        if (mGroup.isKeep()) mChannelAdapter.remove(item);
        getKeep().getChannel().remove(item);
        Keep.delete(item.getName());
    }

    private void setInfo() {
        mViewModel.getEpg(mChannel);
        mBinding.widget.play.setText("");
        mBinding.widget.name.setMaxEms(48);
        mChannel.loadLogo(mBinding.widget.logo);
        setLiveHeader();
        mBinding.control.title.setSelected(true);
        mBinding.widget.line.setText(mChannel.getLine());
        mBinding.widget.name.setText(mChannel.getShow());
        mBinding.control.title.setText(mChannel.getShow());
        setSizeText();
        mBinding.widget.namePip.setText(mChannel.getShow());
        mBinding.widget.number.setText(mChannel.getNumber());
        mBinding.widget.numberPip.setText(mChannel.getNumber());
        mBinding.widget.line.setVisibility(mChannel.getLineVisible());
        mBinding.control.action.line.setText(mBinding.widget.line.getText());
        mBinding.control.action.line.setVisibility(mBinding.widget.line.getVisibility());
    }

    private void setLiveHeader() {
        if (mBinding.liveTitle == null || mChannel == null) return;
        mBinding.liveTitle.setText(mChannel.getShow());
        mBinding.liveTitle.setSelected(true);
        // 保险性判空：横屏布局无 liveTitle 时上面已早返，logo 两处与标题同进退、
        // 目前走不到空分支；仍逐个判空（照同文件 initEvent 对 liveSource/liveSetting 的口径），
        // 防止日后布局增减 id 时这里先崩。getLogo() 本身已对空串兜底。
        if (mBinding.liveLogoFallback != null) {
            // 兜底字面：素白（新样子）＝频道名；磨砂（老样子）＝老布局自带 "TV"，不覆盖（b2fbac5e5 基线只切显隐）。
            if (SkinSwap.isSubai()) mBinding.liveLogoFallback.setText(mChannel.getName());
            mBinding.liveLogoFallback.setVisibility(mChannel.getLogo().isEmpty() ? View.VISIBLE : View.GONE);
        }
        if (mBinding.liveLogo != null) mChannel.loadLogo(mBinding.liveLogo);
        setLiveProgram(null);
    }

    private void setLiveProgram(Epg epg) {
        if (mBinding.liveProgram == null) return;
        String empty = getString(R.string.live_no_epg);
        if (epg == null || epg.getList().isEmpty()) {
            mBinding.liveProgram.setText(empty);
            mBinding.liveProgramNext.setText(empty);
            mBinding.liveProgramNext.setVisibility(View.VISIBLE);
            return;
        }
        int selected = epg.getSelected();
        EpgData current = selected >= 0 && selected < epg.getList().size() ? epg.getList().get(selected) : epg.getEpgData();
        EpgData next = selected + 1 < epg.getList().size() ? epg.getList().get(selected + 1) : null;
        mBinding.liveProgram.setText(getProgramText(current, empty));
        mBinding.liveProgramNext.setText(getProgramText(next, empty));
        mBinding.liveProgramNext.setVisibility(View.VISIBLE);
    }

    private void onLiveProgram() {
        if (mChannel == null) return;
        if (!mChannel.getDataList().isEmpty()) {
            showLiveProgram();
            return;
        }
        pendingShowProgram = true;
        mViewModel.getEpg(mChannel);
        Notify.show(R.string.live_program_empty);
    }

    private void showLiveProgram() {
        if (mChannel == null || mChannel.getDataList().isEmpty()) {
            Notify.show(R.string.live_program_empty);
            return;
        }
        LiveProgramDialog.create().channel(mChannel).zoneId(mViewModel.getZoneId()).listener(this::onItemClick).show(this);
        hideControl();
        hideInfo();
    }

    private String getProgramText(EpgData data, String empty) {
        return data == null || data.format().isEmpty() ? empty : data.format();
    }

    private void setEpg(Epg epg) {
        if (mChannel == null) return;
        if (!mChannel.getTvgId().equals(epg.getKey())) {
            pendingShowEpg = false;
            pendingShowProgram = false;
            return;
        }
        EpgData data = epg.getEpgData();
        boolean hasTitle = !data.getTitle().isEmpty();
        mEpgDataAdapter.addAll(epg.getList());
        if (hasTitle) mBinding.control.title.setText(getString(R.string.detail_title, mChannel.getShow(), data.getTitle()));
        mBinding.widget.name.setMaxEms(hasTitle ? 12 : 48);
        mBinding.widget.play.setText(data.format());
        setLiveProgram(epg);
        setWidth(epg);
        setMetadata();
        if (pendingShowEpg) {
            pendingShowEpg = false;
            showEpg(mChannel);
        }
        if (pendingShowProgram) {
            pendingShowProgram = false;
            showLiveProgram();
        }
    }

    private void setEpg(boolean success) {
        if (mChannel != null && success)
            mViewModel.getEpg(mChannel);
    }

    private void fetch(EpgData item) {
        if (mChannel == null) return;
        playbackCatchup = true;
        mViewModel.getUrl(mChannel, item);
        if (service() != null) {
            player().clear();
            player().stop();
        }
        // 回看取流先行亮圈（H2）：与直播 fetch 同口——旧形不亮圈、靠 STATE_BUFFERING 补亮，
        // 取流往返慢时有一段无指示空档
        showProgress();
        hideUI();
    }

    private void fetch() {
        if (mChannel == null) return;
        playbackCatchup = false;
        LiveConfig.get().setKeep(mChannel);
        mViewModel.getUrl(mChannel);
        if (service() != null) {
            player().clear();
            player().stop();
        }
        showProgress();
    }

    private void start(Result result) {
        if (service() == null) {
            mPendingStartResult = result;
            return;
        }
        String realUrl = result.getRealUrl();
        if (isSameReloadUrl(realUrl)) {
            String msg = mPendingReloadMsg;
            clearPendingReload();
            handleSameReloadUrl(msg);
            return;
        }
        clearPendingReload();
        mPlaybackKey = realUrl;
        updateNavigationKey();
        startPlayer(mPlaybackKey, result, false, getHome().getTimeout(), buildMetadata());
        refreshSeekVisibility();
        mBinding.control.action.speed.setText(player().setSpeed(playbackCatchup ? PlayerSetting.getDefaultSpeed() : 1f));
    }

    /** 进度条显隐（L4-7）：纯直播时长不定长、条恒 00:00 空转——只在回看（VOD 型内容）时露真进度条；
     * 判据用本页 playbackCatchup 旗（回看取流置真、直播取流置假），唤栏与起播两处同口刷新 */
    private void refreshSeekVisibility() {
        mBinding.control.seek.setVisibility(playbackCatchup ? View.VISIBLE : View.GONE);
    }

    private boolean isSameReloadUrl(String realUrl) {
        return !TextUtils.isEmpty(mPendingReloadUrl) && TextUtils.equals(mPendingReloadUrl, realUrl);
    }

    private void clearPendingReload() {
        mPendingReloadUrl = null;
        mPendingReloadMsg = null;
    }

    private void handleSameReloadUrl(String msg) {
        if (mChannel != null && !mChannel.isOnly()) {
            nextLine(true);
        } else {
            onError(msg);
        }
    }

    private void checkControl() {
        if (isVisible(mBinding.control.getRoot())) showControl();
    }

    private void checkLockImg() {
        mBinding.control.right.lock.setImageResource(isLock() ? R.drawable.ic_control_lock_on : R.drawable.ic_control_lock_off);
    }

    private void setSizeText() {
        String text = service() == null ? "" : player().getSizeText();
        mBinding.control.size.setText(text);
        mBinding.control.size.setVisibility(text.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void resetAdapter() {
        liveMenuRendered = false;
        mBinding.control.action.line.setVisibility(View.GONE);
        mBinding.control.title.setText("");
        mBinding.control.size.setText("");
        mBinding.control.size.setVisibility(View.GONE);
        mEpgDataAdapter.clear();
        mChannelAdapter.clear();
        mGroupAdapter.clear();
        mHides.clear();
        mChannel = null;
        mGroup = null;
    }

    @Override
    public void onLiveConfigPanel() {
        onConfig();
    }

    @Override
    public void onLiveSourcePanel() {
        onHome();
    }

    @Override
    public void onLiveEpgPanel() {
        LiveEpgDialog.create().show(this);
        hideControl();
        hideInfo();
    }

    @Override
    public void onLiveEpgSelected(String url) {
        if (mChannel == null) return;
        LiveEpgSetting.apply(getHome());
        pendingShowEpg = true;
        if (LiveEpgSetting.isGlobalXmlUrl(LiveEpgSetting.getUrl()) || (LiveEpgSetting.getUrl().isEmpty() && !getHome().getEpgXml().isEmpty())) {
            mViewModel.parseXml(getHome());
        } else {
            mViewModel.getEpg(mChannel);
        }
        hideControl();
        hideInfo();
    }

    @Override
    public void onLiveCastPanel() {
        onCast();
        hideControl();
    }

    @Override
    public void onLivePiPPanel() {
        enterPiP("panel");
    }

    @Override
    public void onLiveBackgroundPanel() {
        dismissLiveControlDialog();
        Util.moveToBackground(this);
        setAudioOnly(true);
    }

    // C-01 恢复（仅磨砂侧可达：开关只在 dialog_live_control_old 里，素白无此回调路径）：
    // 照 b2fbac5e5 基线——写值后整页重落列表样式。
    @Override
    public void onLiveListStylePanel(boolean classic) {
        LiveSetting.putListStyleClassic(classic);
        applyLiveListStyle();
    }

    @Override
    public void onLiveScalePanel(int scale) {
        if (mKeyDown.getScale() != 1.0f) mKeyDown.resetScale();
        setScale(scale);
        setR1Callback();
    }

    @Override
    public void onLiveTrackPanel(int type) {
        if (player() == null) return;
        TrackDialog.create().type(type).player(player()).show(this);
        hideControl();
    }

    private final PlaybackService.NavigationCallback mNavigationCallback = new PlaybackService.NavigationCallback() {
        @Override
        public void onNext() {
            nextChannel();
        }

        @Override
        public void onPrev() {
            prevChannel();
        }

        @Override
        public void onStop() {
            finish();
        }

        @Override
        public void onAudio() {
            Util.moveToBackground(LiveActivity.this);
            setAudioOnly(true);
        }
    };

    @Override
    protected void onPrepare() {
        setDecode();
    }

    @Override
    protected void onTracksChanged() {
        setTrackVisible();
    }

    @Override
    protected void onError(String msg) {
        PlayerManager manager = player();
        if (manager != null) {
            Track.delete(manager.getKey());
            manager.resetTrack();
            manager.reset();
            manager.stop();
        }
        showError(msg);
        startFlow();
    }

    @Override
    protected void onReload(String msg) {
        if (mChannel == null) {
            onError(msg);
            return;
        }
        PlayerManager manager = player();
        mPendingReloadUrl = mPlaybackKey != null ? mPlaybackKey : manager == null ? null : manager.getUrl();
        mPendingReloadMsg = msg;
        if (manager != null) {
            manager.resetTrack();
            manager.reset();
            manager.stop();
        }
        fetch();
    }

    @Override
    protected void onReclaim() {
        Result result = mViewModel.url().getValue();
        if (result != null) start(result);
    }

    @Override
    protected void onStateChanged(int state) {
        switch (state) {
            case Player.STATE_BUFFERING:
                showProgress();
                break;
            case Player.STATE_READY: {
                hideProgress();
                checkControl();
                PlayerManager manager = player();
                if (manager != null) manager.reset();
                break;
            }
            case Player.STATE_ENDED:
                checkEnded();
                updatePlayControl(false);
                break;
        }
    }

    @Override
    protected void onSizeChanged(VideoSize size) {
        mPiP.update(this, LIVE_PIP_WIDTH, LIVE_PIP_HEIGHT, LiveSetting.getScale());
        videoSize = size;
        updateVideoHeight(size);
        applyLiveResizeMode(LiveSetting.getScale());
        if (!isEmbeddedLiveUi() && !isLock() && !ResUtil.isPad()) requestOrientation("video-size-fullscreen", getFullscreenOrient());
        setSizeText();
    }

    @Override
    protected void onSurfaceAttached() {
        applyLiveResizeMode(LiveSetting.getScale());
    }

    @Override
    protected void onPlayingChanged(boolean isPlaying) {
        if (isPlaying || isPaused()) updatePlayControl(isPlaying);
    }

    private void updatePlayControl(boolean isPlaying) {
        mPiP.update(this, isPlaying);
        mBinding.control.play.setImageResource(isPlaying ? androidx.media3.ui.R.drawable.exo_icon_pause : androidx.media3.ui.R.drawable.exo_icon_play);
    }

    @Override
    public void onSubtitleClick() {
        if (player() == null) return;
        SubtitleDialog.create().view(mBinding.exo.getSubtitleView()).player(player()).show(this);
        hideControl();
    }

    @Override
    public void setConfig(Config config) {
        Config current = LiveConfig.get().getConfig();
        LiveConfig.load(config, getCallback(current));
    }

    private Callback getCallback(Config config) {
        return new Callback() {
            @Override
            public void start() {
                showProgress();
            }

            @Override
            public void success() {
                setLive(getHome());
            }

            @Override
            public void error(String msg) {
                LiveConfig.load(config, new Callback());
                Notify.show(msg);
                hideProgress();
            }
        };
    }

    @Override
    public void setLive(Live item) {
        // 切源同名接续（H2）：先记当前台名，换源落定后新源有同名台就接回同名台；
        // 旧形跨源只认新源自家 keep（无记录即第一组第一台），在 A 源看 CCTV-1 切 B 源被带离本台
        String carryName = mChannel == null ? "" : mChannel.getName();
        if (item.isSelected()) item.getGroups().clear();
        LiveConfig.get().setHome(item);
        PlayerManager manager = player();
        if (manager != null) {
            manager.reset();
            manager.clear();
            manager.stop();
        }
        resetAdapter();
        hideControl();
        getLive();
        if (!carryName.isEmpty()) carrySameNameChannel(carryName);
    }

    /** 同名接续落点：keep 落点已是同名台则不重复取流；新源未渲染完（三列未建）时无台可接、自然落空 */
    private void carrySameNameChannel(String name) {
        if (mChannel != null && name.equals(mChannel.getName())) return;
        for (int i = 0; i < mGroupAdapter.getItemCount(); i++) {
            Group group = mGroupAdapter.get(i);
            if (group.isKeep()) continue;
            java.util.List<Channel> channels = group.getChannel();
            for (int j = 0; j < channels.size(); j++) {
                if (!name.equals(channels.get(j).getName())) continue;
                mGroup = group;
                mGroup.setPosition(j);
                onItemClick(mGroup);
                selectChannel(mGroup.current(), true);
                return;
            }
        }
    }

    @Override
    public void setPass(String pass) {
        unlock(pass);
    }

    @Override
    public void onBiometricSuccess() {
        unlock(null);
    }

    private void unlock(String pass) {
        boolean first = true;
        Iterator<Group> iterator = mHides.iterator();
        while (iterator.hasNext()) {
            Group item = iterator.next();
            if (pass != null && !pass.equals(item.getPass())) continue;
            mGroupAdapter.add(item);
            if (first) onItemClick(item);
            iterator.remove();
            first = false;
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onRefreshEvent(RefreshEvent event) {
        switch (event.getType()) {
            case LIVE -> setLive(getHome());
            case PLAYER -> fetch();
        }
    }

    private void checkEnded() {
        PlayerManager manager = player();
        if (manager == null) return;
        if (manager.isLive()) {
            checkNext();
        } else if (playbackCatchup) {
            // 回看播完回本台直播（H2）：旧形与普通 VOD 同走 nextChannel 切下一台，把人带离正在看的台；
            // 回看是借本台的历史节目，播完的去向是本台直播——fetch() 即本台直播取流口
            fetch();
        } else {
            nextChannel();
        }
    }

    private void setTrackVisible() {
        PlayerManager manager = player();
        if (manager == null) return;
        mBinding.control.action.text.setVisibility(manager.haveTrack(C.TRACK_TYPE_TEXT) || manager.isVod() ? View.VISIBLE : View.GONE);
        mBinding.control.action.audio.setVisibility(manager.haveTrack(C.TRACK_TYPE_AUDIO) ? View.VISIBLE : View.GONE);
        mBinding.control.action.video.setVisibility(manager.haveTrack(C.TRACK_TYPE_VIDEO) ? View.VISIBLE : View.GONE);
        mBinding.control.action.speed.setVisibility(manager.isVod() ? View.VISIBLE : View.GONE);
    }

    private MediaMetadata buildMetadata() {
        String artist = mBinding.widget.play.getText().toString();
        String title = mChannel == null ? "" : mChannel.getShow();
        String logo = mChannel == null ? "" : mChannel.getLogo();
        return PlayerManager.buildMetadata(title, artist, logo);
    }

    private void setMetadata() {
        if (service() == null) return;
        player().setMetadata(buildMetadata());
    }

    private void startFlow() {
        if (mChannel == null || !LiveSetting.isChange()) return;
        if (!mChannel.isLast()) nextLine(true);
    }

    private boolean prevGroup() {
        int count = mGroupAdapter.getItemCount();
        if (count <= 0) return false;
        Group origin = mGroup;
        int originPosition = mGroupAdapter.getPosition();
        for (int visited = 0; visited < count; visited++) {
            int position = mGroupAdapter.getPosition() - 1;
            if (position < 0) position = count - 1;
            if (mGroup.equals(mGroupAdapter.get(position))) break;
            mGroup = mGroupAdapter.get(position);
            mGroupAdapter.setSelected(position);
            if (!mGroup.skip()) {
                mGroup.setPosition(mGroup.getChannel().size() - 1);
                mChannelAdapter.addAll(mGroup.getChannel(), mGroup.getPosition());
                return true;
            }
        }
        if (mGroup != origin) {
            mGroup = origin;
            mGroupAdapter.setSelected(originPosition);
        }
        return false;
    }

    private boolean nextGroup() {
        int count = mGroupAdapter.getItemCount();
        if (count <= 0) return false;
        Group origin = mGroup;
        int originPosition = mGroupAdapter.getPosition();
        for (int visited = 0; visited < count; visited++) {
            int position = mGroupAdapter.getPosition() + 1;
            if (position > count - 1) position = 0;
            if (mGroup.equals(mGroupAdapter.get(position))) break;
            mGroup = mGroupAdapter.get(position);
            mGroupAdapter.setSelected(position);
            if (!mGroup.skip()) {
                mGroup.setPosition(0);
                mChannelAdapter.addAll(mGroup.getChannel(), mGroup.getPosition());
                return true;
            }
        }
        if (mGroup != origin) {
            mGroup = origin;
            mGroupAdapter.setSelected(originPosition);
        }
        return false;
    }

    private void prevChannel() {
        if (mGroup == null) return;
        int position = mGroup.getPosition() - 1;
        boolean limit = position < 0;
        if (LiveSetting.isAcross() & limit) prevGroup();
        else mGroup.setPosition(limit ? mGroup.getChannel().size() - 1 : position);
        if (!mGroup.isEmpty()) selectChannel(mGroup.current(), true);
    }

    private void nextChannel() {
        if (mGroup == null) return;
        int position = mGroup.getPosition() + 1;
        boolean limit = position > mGroup.getChannel().size() - 1;
        if (LiveSetting.isAcross() && limit) nextGroup();
        else mGroup.setPosition(limit ? 0 : position);
        if (!mGroup.isEmpty()) selectChannel(mGroup.current(), true);
    }

    private void checkNext() {
        if (mChannel == null) return;
        int current = mChannel.getData(mViewModel.getZoneId()).getInRange();
        int position = mChannel.getData(mViewModel.getZoneId()).getSelected() + 1;
        boolean hasNext = position <= current && position > 0;
        if (hasNext) onItemClick(mChannel.getData(mViewModel.getZoneId()).getList().get(position));
        else fetch();
    }

    private void nextLine(boolean show) {
        if (mChannel == null || mChannel.isOnly()) return;
        mChannel.switchLine(true);
        if (show) showInfo();
        else setInfo();
        fetch();
    }

    private void setLine(int position) {
        if (mChannel == null || position < 0 || position >= mChannel.getUrls().size()) return;
        if (mChannel.getIndex() == position) return;
        mChannel.setIndex(position);
        setInfo();
        fetch();
    }

    private void onPaused() {
        controller().pause();
    }

    private void onPlay() {
        controller().play();
    }

    public boolean isRotate() {
        return rotate;
    }

    public void setRotate(boolean rotate) {
        this.rotate = rotate;
        Log.i(ORIENTATION_TAG, "rotate state=" + rotate + " " + orientationState());
        updateSystemUI();
        if (rotate) {
            noPadding(mBinding.recycler);
            noPadding(mBinding.control.getRoot());
            updateControlBottomInset(ViewCompat.getRootWindowInsets(mBinding.getRoot()));
        } else {
            updateLiveMenuInsets();
            updateControlInsets();
        }
        updateVideoHeight(videoSize);
        applyLiveResizeMode(LiveSetting.getScale());
    }

    private void scrollToPosition(RecyclerView view, int position) {
        RecyclerView.Adapter<?> adapter = view.getAdapter();
        if (adapter == null || position < 0 || position >= adapter.getItemCount()) return;
        view.post(() -> view.scrollToPosition(position));
    }

    private void scrollToChannelPosition(int position) {
        int adapterPosition = mChannelAdapter.ensurePosition(position);
        if (adapterPosition != -1) scrollToPosition(mBinding.channel, adapterPosition);
    }

    private void clearArtworkTarget() {
        if (mArtworkTarget == null) return;
        Glide.with(getApplicationContext()).clear(mArtworkTarget);
        mArtworkTarget = null;
    }

    @Override
    public void onCasted() {
        PlayerManager manager = player();
        if (manager != null) manager.stop();
    }

    @Override
    public void onSpeedUp() {
        PlayerManager manager = player();
        if (manager == null) return;
        if (manager.isLive()) return;
        if (!manager.isPlaying()) return;
        mBinding.widget.speed.setVisibility(View.VISIBLE);
        mBinding.widget.speed.startAnimation(ResUtil.getAnim(R.anim.forward));
        mBinding.control.action.speed.setText(manager.setSpeed(PlayerSetting.getSpeed()));
    }

    @Override
    public void onSpeedEnd() {
        PlayerManager manager = player();
        if (manager == null) return;
        if (manager.isLive()) return;
        mBinding.widget.speed.clearAnimation();
        mBinding.control.action.speed.setText(manager.setSpeed(PlayerSetting.getDefaultSpeed()));
    }

    @Override
    public void onBright(int progress) {
        mBinding.widget.bright.setVisibility(View.VISIBLE);
        mBinding.widget.brightProgress.setProgress(progress);
        if (progress < 35) mBinding.widget.brightIcon.setImageResource(R.drawable.ic_widget_bright_low);
        else if (progress < 70) mBinding.widget.brightIcon.setImageResource(R.drawable.ic_widget_bright_medium);
        else mBinding.widget.brightIcon.setImageResource(R.drawable.ic_widget_bright_high);
    }

    @Override
    public void onVolume(int progress) {
        mBinding.widget.volume.setVisibility(View.VISIBLE);
        mBinding.widget.volumeProgress.setProgress(progress);
        if (progress < 35) mBinding.widget.volumeIcon.setImageResource(R.drawable.ic_widget_volume_low);
        else if (progress < 70) mBinding.widget.volumeIcon.setImageResource(R.drawable.ic_widget_volume_medium);
        else mBinding.widget.volumeIcon.setImageResource(R.drawable.ic_widget_volume_high);
    }

    @Override
    public void onFlingUp() {
        if (LiveSetting.isInvert()) nextChannel();
        else prevChannel();
    }

    @Override
    public void onFlingDown() {
        if (LiveSetting.isInvert()) prevChannel();
        else nextChannel();
    }

    @Override
    public void onSeeking(long time) {
        PlayerManager manager = player();
        if (manager == null) return;
        if (manager.isLive()) return;
        mBinding.widget.action.setImageResource(time > 0 ? R.drawable.ic_widget_forward : R.drawable.ic_widget_rewind);
        mBinding.widget.time.setText(manager.getPositionTime(time));
        mBinding.widget.seek.setVisibility(View.VISIBLE);
        hideProgress();
    }

    @Override
    public void onSeekEnd(long time) {
        PlayerManager manager = player();
        if (manager == null) return;
        if (manager.isLive()) return;
        seekTo(time);
    }

    @Override
    public void onSingleTap() {
        if (isLock()) {
            Log.i(ORIENTATION_TAG, "single tap blocked while locked " + orientationState());
            showControl();
            return;
        }
        onToggle();
    }

    @Override
    public void onSingleTap(float x, float width) {
        if (isLock()) {
            Log.i(ORIENTATION_TAG, "split tap blocked while locked x=" + x + " width=" + width + " " + orientationState());
            hideInfo();
            hideUI(false);
            showControl();
            return;
        }
        if (width <= 0 || isEmbeddedLiveUi()) {
            onToggle();
            return;
        }
        hideInfo();
        if (x < width / 2f) {
            if (isVisible(mBinding.recycler)) hideUI();
            else {
                hideControl();
                showUI();
            }
        } else {
            if (isVisible(mBinding.control.getRoot())) hideControl();
            else {
                hideUI(false);
                showControl();
            }
        }
    }

    @Override
    public void onDoubleTap() {
        if (isLock()) {
            Log.i(ORIENTATION_TAG, "double tap blocked while locked " + orientationState());
            showControl();
            return;
        }
        if (isVisible(mBinding.recycler)) hideUI();
        if (isVisible(mBinding.control.getRoot())) hideControl();
        else showControl();
    }

    @Override
    public void onTouchEnd() {
        mBinding.widget.seek.setVisibility(View.GONE);
        mBinding.widget.speed.setVisibility(View.GONE);
        mBinding.widget.bright.setVisibility(View.GONE);
        mBinding.widget.volume.setVisibility(View.GONE);
    }

    @Override
    public void onShare(CharSequence title) {
        PlayerManager manager = player();
        if (manager == null) return;
        PlayerHelper.share(this, manager.getUrl(), manager.getHeaders(), title);
        setRedirect(true);
    }

    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        // 按三档分流：只有"画中画"档才自动进小窗，"后台播放"档只播声音、"关闭"档走暂停链
        if (!"pip".equals(PlayerSetting.getBgPipMode())) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            preparePiP("userLeaveHint");
        } else {
            requestPiP("userLeaveHint");
        }
    }

    @Override
    public boolean onPictureInPictureRequested() {
        // 系统回调（android.app.Activity#onPictureInPictureRequested，API 26+），非死代码
        if (!"pip".equals(PlayerSetting.getBgPipMode())) return false;
        return requestPiP("systemRequest");
    }

    private boolean preparePiP(String reason) {
        if (isRedirect() || isPlaybackExiting()) return false;
        if (service() == null || player() == null || !player().haveTrack(C.TRACK_TYPE_VIDEO)) return false;
        mPiP.update(this, LIVE_PIP_WIDTH, LIVE_PIP_HEIGHT, LiveSetting.getScale());
        return true;
    }

    private boolean requestPiP(String reason) {
        if (!preparePiP(reason)) return false;
        if (isLock()) App.post(this::onLock, 500);
        return enterPiP(reason);
    }

    @Override
    public void onPictureInPictureModeChanged(boolean isInPictureInPictureMode, @NonNull Configuration newConfig) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig);
        if (isInPictureInPictureMode) {
            mListVisibleBeforePiP = isVisible(mBinding.recycler);
            dismissLiveControlDialog();
            hideControl();
            hideInfo();
            hideUI();
        } else {
            hideInfo();
            // 退出画中画恢复进小窗前的频道列表显隐（深挖 L-13：hideUI 置 GONE 后从不回）
            if (mListVisibleBeforePiP) showUI();
            mListVisibleBeforePiP = false;
            if (isStop()) finish();
        }
    }

    private boolean enterPiP(String reason) {
        if (service() == null || player() == null || !player().haveTrack(C.TRACK_TYPE_VIDEO)) return false;
        dismissLiveControlDialog();
        return mPiP.enter(this, LIVE_PIP_WIDTH, LIVE_PIP_HEIGHT, LiveSetting.getScale());
    }

    private void dismissLiveControlDialog() {
        for (Fragment fragment : getSupportFragmentManager().getFragments()) {
            if (fragment instanceof LiveControlDialog dialog) dialog.dismissAllowingStateLoss();
        }
        getSupportFragmentManager().executePendingTransactions();
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        Log.i(ORIENTATION_TAG, "configuration changed new=" + newConfig.orientation + " " + orientationState());
        updateSystemUI();
        applyPadLiveMode();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) updateSystemUI();
    }

    private void updateSystemUI() {
        updateEmbeddedUiMode();
        updateLiveMenuInsets();
        if (isEmbeddedLiveUi()) {
            Util.showSystemUI(this);
            getWindow().setStatusBarColor(Color.TRANSPARENT);
            getWindow().setNavigationBarColor(Color.TRANSPARENT);
            WindowInsetsControllerCompat insets = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
            // 素白状态栏下是顶栏亮面，状态图标须转深色才看得清；磨砂仍压黑
            // 视频面，维持基线浅色图标（老样子一字不变）。
            insets.setAppearanceLightStatusBars(SkinSwap.isSubai());
            insets.setAppearanceLightNavigationBars(false);
        } else {
            getWindow().setStatusBarColor(Color.TRANSPARENT);
            getWindow().setNavigationBarColor(Color.TRANSPARENT);
            Util.hideSystemUI(this);
        }
    }

    private void updateEmbeddedUiMode() {
        boolean embedded = isEmbeddedLiveUi();
        setLiveMenuOverlay(!embedded);
        if (embeddedUiMode != null && embeddedUiMode && !embedded) {
            hideControl();
            hideUI();
        } else if (embedded) {
            keepLiveMenuVisible();
        }
        embeddedUiMode = embedded;
        updateControlInsets();
        updateVideoHeight(videoSize);
        applyLiveResizeMode(LiveSetting.getScale());
    }

    private void setLiveMenuOverlay(boolean overlay) {
        if (liveMenuOverlay == overlay) return;
        liveMenuOverlay = overlay;
        if (overlay) {
            moveLiveMenuToVideo();
            mBinding.recycler.setOrientation(LinearLayoutCompat.HORIZONTAL);
            if (mBinding.liveCurrent != null) mBinding.liveCurrent.setVisibility(View.GONE);
            setLiveListContainerOverlay();
            updateOverlayMenuWidths();
        } else {
            moveLiveMenuToRoot();
            mBinding.recycler.setOrientation(LinearLayoutCompat.VERTICAL);
            if (mBinding.liveCurrent != null) mBinding.liveCurrent.setVisibility(View.VISIBLE);
            setLiveListContainerEmbedded();
            restoreEmbeddedMenuWidths();
        }
        applyLiveListStyle();
        applySkin();
    }

    /** 回前台重绘（主题切换反复推演专节补）：本页皮面原只在 setVideoView／菜单形态切换两处落，
     * singleTop 重进与 PiP 还原等回前台路径不经那两处，皮会停在进后台前那一档；照播放页
     * initView＋onResume 口径补齐，applySkin 本体幂等（纯覆写），重复调用无叠加。 */
    @Override
    protected void onResume() {
        super.onResume();
        applySkin();
    }

    /** 页面换皮（统一落码）：根底走 SkinSwap.pageBackground；EPG 列底随皮——素白 xc_live_epg_bg_subai、磨砂透明。 */
    private void applySkin() {
        if (mBinding == null) return;
        // 磨砂根底核 b2fbac5e5：activity_live 根 background=@color/transparent（175 未改根底），
        // 故磨砂侧走带基线值的重载落回 R.color.transparent，与基线逐字一致（非清底 null）。
        SkinSwap.pageBackground(mBinding.getRoot(), R.color.transparent);
        mBinding.epgData.setBackgroundResource(SkinSwap.isSubai() ? R.drawable.xc_live_epg_bg_subai : R.color.transparent);
    }

    private void applyLiveListStyle() {
        if (mBinding == null) return;
        if (!SkinSwap.isSubai()) {
            // 磨砂（老样子整套，C-01 恢复）：照 b2fbac5e5 基线——列表样式 classic/glass
            // 两档真实生效（LiveSetting 读值），与老布局自带底配合。
            if (liveMenuOverlay) {
                mBinding.recycler.setBackgroundResource(R.drawable.shape_live_list);
            } else {
                mBinding.recycler.setBackgroundResource(LiveSetting.isListStyleClassic() ? R.color.transparent : R.drawable.shape_live_embedded_list);
            }
            if (mBinding.liveCurrent != null) {
                mBinding.liveCurrent.setBackgroundResource(LiveSetting.isListStyleClassic() ? R.drawable.shape_live_classic : R.drawable.shape_live);
            }
        } else if (liveMenuOverlay) {
            mBinding.recycler.setBackgroundResource(R.drawable.shape_live_list);
        } else {
            // 新样子口径：classic/glass 两档合一，列表区底统一透明（原 glass 档 shape_live_embedded_list 摘除）。
            mBinding.recycler.setBackgroundResource(R.color.transparent);
        }
        if (SkinSwap.isSubai() && mBinding.liveCurrent != null) {
            // 新样子口径：两档合一，信息带底统一 xc_live_band_bg。
            mBinding.liveCurrent.setBackgroundResource(R.drawable.xc_live_band_bg);
        }
        if (mGroupAdapter != null) mGroupAdapter.notifyDataSetChanged();
        if (mChannelAdapter != null) mChannelAdapter.notifyDataSetChanged();
        if (mEpgDataAdapter != null) mEpgDataAdapter.notifyDataSetChanged();
    }

    private void moveLiveMenuToVideo() {
        if (mBinding.recycler.getParent() == mBinding.video) return;
        ViewGroup parent = (ViewGroup) mBinding.recycler.getParent();
        if (parent != null) parent.removeView(mBinding.recycler);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START);
        mBinding.video.addView(mBinding.recycler, params);
    }

    private void moveLiveMenuToRoot() {
        if (mBinding.recycler.getParent() == mBinding.getRoot()) return;
        ViewGroup parent = (ViewGroup) mBinding.recycler.getParent();
        if (parent != null) parent.removeView(mBinding.recycler);
        if (mBinding.getRoot() instanceof LinearLayoutCompat root) {
            LinearLayoutCompat.LayoutParams params = new LinearLayoutCompat.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0);
            params.weight = 14;
            // 落点恒在 video 之后一位：素白根首位多了 top_bar 顶栏条，写死 1 会
            // 把列表插到 video 之前；按 video 现位算，两皮同值（磨砂 video 在
            // 0 位、落点仍是 1，与基线逐字等价）。
            int slot = root.indexOfChild(mBinding.video) + 1;
            root.addView(mBinding.recycler, Math.min(slot, root.getChildCount()), params);
        } else if (mBinding.getRoot() instanceof FrameLayout root) {
            root.addView(mBinding.recycler, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START));
        }
    }

    private void setLiveListContainerOverlay() {
        if (mBinding.recycler.getChildCount() < 2) return;
        View view = mBinding.recycler.getChildAt(1);
        if (!(view instanceof LinearLayoutCompat layout)) return;
        layout.setOrientation(LinearLayoutCompat.HORIZONTAL);
        layout.setPadding(ResUtil.dp2px(8), ResUtil.dp2px(8), ResUtil.dp2px(8), ResUtil.dp2px(8));
        LinearLayoutCompat.LayoutParams params = new LinearLayoutCompat.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT);
        layout.setLayoutParams(params);
    }

    private void setLiveListContainerEmbedded() {
        if (mBinding.recycler.getChildCount() < 2) return;
        View view = mBinding.recycler.getChildAt(1);
        if (!(view instanceof LinearLayoutCompat layout)) return;
        layout.setOrientation(LinearLayoutCompat.HORIZONTAL);
        layout.setPadding(ResUtil.dp2px(12), 0, ResUtil.dp2px(12), ResUtil.dp2px(10));
        LinearLayoutCompat.LayoutParams params = new LinearLayoutCompat.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0);
        params.weight = 1;
        layout.setLayoutParams(params);
    }

    private void updateOverlayMenuWidths() {
        if (!liveMenuOverlay) return;
        if (getHome() != null) setWidth(getHome());
        if (mGroup != null) setWidth(mGroup);
        if (mChannel != null) setWidth(mChannel.getData(mViewModel.getZoneId()));
    }

    private void restoreEmbeddedMenuWidths() {
        setWeightedLayout(mBinding.group, 31);
        setWeightedLayout(mBinding.channel, 57);
        setWeightedLayout(mBinding.epgData, 0);
    }

    private void setWeightedLayout(View view, float weight) {
        LinearLayoutCompat.LayoutParams params = new LinearLayoutCompat.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT);
        params.weight = weight;
        view.setLayoutParams(params);
    }

    private void updateLiveMenuInsets() {
        if (isEmbeddedLiveUi()) noPadding(mBinding.recycler);
        else setPadding(mBinding.recycler, true);
        updateLiveListBottomInset(ViewCompat.getRootWindowInsets(mBinding.getRoot()));
    }

    private void updateControlInsets() {
        if (isEmbeddedLiveUi()) noPadding(mBinding.control.getRoot());
        else setPadding(mBinding.control.getRoot());
        updateControlBottomInset(ViewCompat.getRootWindowInsets(mBinding.getRoot()));
    }

    /** 全屏控制条底部让位：嵌入形态控制条只盖视频区、不贴屏底，不加；全屏（含转屏）时底行（进度+动作行）垫高导航区真实高度，防手势横杠压住、底部点击被系统手势吃掉。与 updateLiveListBottomInset 同款：基础底距＋insets，手势与三键都按真实高度走。 */
    private void updateControlBottomInset(@Nullable WindowInsetsCompat insets) {
        int bottom = !isEmbeddedLiveUi() && insets != null ? insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom : 0;
        int target = controlBottomBasePadding + bottom;
        View view = mBinding.control.bottom;
        if (view.getPaddingBottom() == target) return;
        view.setPaddingRelative(view.getPaddingStart(), view.getPaddingTop(), view.getPaddingEnd(), target);
    }

    private void updateLiveListBottomInset(@Nullable WindowInsetsCompat insets) {
        // 全屏浮层底部同补手势让位（L2-5）：原只给内嵌态算导航区，全屏频道列表浮层末行被手势横杠压；
        // 口径照同屏控件底行 updateControlBottomInset——导航区高度直接垫进列表底 padding，内嵌态原样（导航区＋6dp）
        int bottom = insets != null ? insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom : 0;
        int extra = isEmbeddedLiveUi() ? bottom + ResUtil.dp2px(6) : bottom;
        setRecyclerBottomPadding(mBinding.group, groupBasePaddingBottom + extra);
        setRecyclerBottomPadding(mBinding.channel, channelBasePaddingBottom + extra);
        setRecyclerBottomPadding(mBinding.epgData, epgBasePaddingBottom + extra);
    }

    private void setRecyclerBottomPadding(RecyclerView view, int bottom) {
        if (view.getPaddingBottom() == bottom) return;
        view.setPaddingRelative(view.getPaddingStart(), view.getPaddingTop(), view.getPaddingEnd(), bottom);
    }

    private void updateVideoHeight(VideoSize size) {
        ViewGroup.LayoutParams params = mBinding.video.getLayoutParams();
        if (!(params instanceof LinearLayoutCompat.LayoutParams layout)) {
            if (!isEmbeddedLiveUi()) {
                params.width = ViewGroup.LayoutParams.MATCH_PARENT;
                params.height = ViewGroup.LayoutParams.MATCH_PARENT;
                mBinding.video.setLayoutParams(params);
            }
            return;
        }
        if (!isEmbeddedLiveUi()) {
            if (params.height == ViewGroup.LayoutParams.MATCH_PARENT && layout.weight == 0) return;
            params.height = ViewGroup.LayoutParams.MATCH_PARENT;
            layout.weight = 0;
            mBinding.video.setLayoutParams(params);
            return;
        }
        int height = getEmbeddedVideoHeight(size);
        if (params.height == height && layout.weight == 0) return;
        params.height = height;
        layout.weight = 0;
        mBinding.video.setLayoutParams(params);
    }

    private int getEmbeddedVideoHeight(VideoSize size) {
        int width = ResUtil.getScreenWidth();
        int screen = ResUtil.getScreenHeight(this);
        int height = Math.round(width * 9f / 16f);
        int max = Math.round(screen * 0.40f);
        return Math.max(ResUtil.dp2px(180), Math.min(height, max));
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (mOsd != null) {
            mOsd.setDiagnosticsVisible(PlayerSetting.isOsdDiagnostics());
            mOsd.start();
        }
        setPlayParamsState();
        setAudioOnly(false);
        setStop(false);
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (mOsd != null) mOsd.stop();
        if (!isAudioOnly()) setStop(true);
    }

    @Override
    protected void onBackInvoked() {
        if (isLock()) {
            return;
        } else {
            onBack();
        }
    }

    @Override
    protected void onDestroy() {
        clearArtworkTarget();
        // 提取器是全 App 共享单例：配置变更 recreate 也走 onDestroy，无条件 exit 会把
        // 别人正在用的提取器（迅雷任务/运行时/TVBus）连锅端（深挖 S6）。照 HomeActivity
        // 口径：只有真 finish 才拆。
        if (isFinishing()) Source.get().exit();
        App.removeCallbacks(mR1, mR2, mR3);
        if (mOsd != null) mOsd.release();
        mViewModel.url().removeObserver(mObserveUrl);
        mViewModel.epg().removeObserver(mObserveEpg);
        super.onDestroy();
    }
}
