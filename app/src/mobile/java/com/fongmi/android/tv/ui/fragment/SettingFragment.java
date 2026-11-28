package com.fongmi.android.tv.ui.fragment;

import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.api.config.LiveConfig;
import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.api.config.WallConfig;
import com.fongmi.android.tv.bean.Config;
import com.fongmi.android.tv.bean.Live;
import com.fongmi.android.tv.bean.Site;
import com.fongmi.android.tv.databinding.FragmentSettingBinding;
import com.fongmi.android.tv.event.ConfigEvent;
import com.fongmi.android.tv.impl.Callback;
import com.fongmi.android.tv.impl.ConfigListener;
import com.fongmi.android.tv.impl.LiveListener;
import com.fongmi.android.tv.impl.SiteListener;
import com.fongmi.android.tv.setting.Setting;
import com.fongmi.android.tv.ui.base.BaseFragment;
import com.fongmi.android.tv.utils.FileUtil;
import com.fongmi.android.tv.utils.AppVersion;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.PermissionUtil;

import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

public class SettingFragment extends BaseFragment implements ConfigListener, SiteListener, LiveListener {

    private FragmentSettingBinding mBinding;
    /** 素白顶栏的让位监听是否已在本视图上注册（重复注册会把已吃进的顶垫当基线叠加，只许注册一次；视图销毁时复位）。照 SettingPlayerFragment 同款。 */
    private boolean topBarArmed;
    /** 下载副题等 restore 完成的一次性补刷是否已登记（防 onResume/切签连发重复登记） */
    private boolean downloadRestoreRefreshArmed;

    public static SettingFragment newInstance() {
        return new SettingFragment();
    }

    /**
     * 两套主题彻底分开（双布局）：素白（新样子整套）走现行 fragment_setting（全幅行、无卡片）；
     * 磨砂（老样子整套）手工 inflate fragment_setting_old（38bbe1cab 版玻璃卡片页）＋bind。
     * 两布局 id 逐个同名同类型（已对照，无缺、无占位件），同一份 binding 与同一套接线通用；
     * 老专属形态（卡面、副题无 span）只在 applySkin／gold 系方法的磨砂分支里落。
     */
    @Override
    protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
        if (com.xingchen.tv.theme.SkinSwap.isSubai()) {
            return mBinding = FragmentSettingBinding.inflate(inflater, container, false);
        }
        View root = inflater.inflate(R.layout.fragment_setting_old, container, false);
        return mBinding = FragmentSettingBinding.bind(root);
    }

    /**
     * 素白顶栏吃状态栏区＋宿主让位在本面内闭环（2026-11-24 第三轮，照 SettingPlayerFragment／
     * SettingDanmakuFragment 的 armTopBar/eatHostTopPadding 同款落法）：
     * 本面承载在 HomeActivity 的页签容器里（首页底栏「设置」签、位 1）——容器顶垫由
     * WebHomeChromeController 按「设置各页在前」统一写成状态栏高，那是给无顶栏页
     * 让位的；本面标题容器（挂亮面 xc_bar_face_top）自吃状态栏区后（barEatsStatusArea），
     * 容器再垫同高就是双算：标题被整条压下、状态栏那截露出容器垫的页面底，与栏面
     * #FEFDFB 不是同一张面。故本面在根的 insets 派发里收回容器顶垫——派发顺序祖先
     * 在前，宿主监听先写、本面后收，每次派发都闭环；只收顶垫，左右／底垫（导航区
     * 让位）照宿主原样。HomeActivity 侧 applySettingHostTop 同口径管切签落定那一刻
     * （位 1 已并入其判据），两处同值幂等。
     * 标题落点逐像素不变：改前＝宿主顶垫（状态栏高）＋标题容器上外距 6dp＋标题内垫
     * 上 10dp；改后＝宿主顶垫 0＋标题容器新增顶垫（状态栏高，barEatsStatusArea 落）
     * ＋上外距 6dp＋标题内垫上 10dp——同一笔账换落点，总和不变；栏面背景随容器
     * 顶垫长高、铺满状态栏区。
     * 2026-11-24 第四轮修复批项8 续：容器上外距 6dp 已摘、等量折进容器内垫上
     * （fragment_setting.xml）——barEatsStatusArea 捕获的顶垫基线随之为 6dp，
     * 派发落 状态栏高＋6dp，标题落点与上账逐项相等；外距那条透明带（露舞台
     * 底的 6dp 缝）随之消，栏面自屏幕顶起盖满。本注上文「上外距 6dp」为前批
     * 旧账，自此以本段为准。
     * 标题容器不走 Binding 字段：给它新加 id 会进 FragmentSettingBinding 的必填项，
     * 磨砂侧手工 bind 的 fragment_setting_old 没有该 id（老布局本批一字不动）会当场
     * 抛缺件；故素白支内按根的第一个子件取——素白布局定版结构里根 LinearLayout 的
     * 首子即标题容器。磨砂档一律不注册、不取、不收垫：老标题不吃占用、容器顶垫
     * 让位是老样子本形。
     */
    private void armTopBar() {
        if (topBarArmed) return;
        topBarArmed = true;
        View root = mBinding.getRoot();
        View bar = root instanceof ViewGroup group && group.getChildCount() > 0 ? group.getChildAt(0) : null;
        if (bar != null) com.xingchen.tv.theme.SkinSwap.barEatsStatusArea(bar);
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
    protected void initView() {
        if (com.xingchen.tv.theme.SkinSwap.isSubai()) armTopBar();
        EventBus.getDefault().register(this);
        mBinding.cardConfig.setOnClickListener(v -> com.fongmi.android.tv.ui.activity.ConfigSourceActivity.start(getActivity()));
        mBinding.cardPlayer.setOnClickListener(v -> com.fongmi.android.tv.ui.activity.PlayerSettingsActivity.start(getActivity()));
        mBinding.cardAppearance.setOnClickListener(v -> com.fongmi.android.tv.ui.activity.UiSettingsActivity.start(getActivity()));
        mBinding.cardPlugin.setOnClickListener(v -> com.fongmi.android.tv.ui.activity.PluginActivity.start(getActivity()));
        mBinding.cardDownload.setOnClickListener(v -> com.fongmi.android.tv.ui.activity.DownloadActivity.start(getActivity()));
        mBinding.cardFeatures.setOnClickListener(v -> com.fongmi.android.tv.ui.activity.FeaturesActivity.start(getActivity()));
        // 实验室入口：原「源健康检测」卡的位置与样式保留，文案换实验室（2026-10-18 定）
        mBinding.cardHealth.setOnClickListener(v -> com.fongmi.android.tv.ui.lab.LabHomeActivity.start(getActivity()));
        mBinding.cardXingchen.setOnClickListener(v -> com.fongmi.android.tv.ui.activity.XingChenSettingsActivity.start(getActivity()));
        applySkin();
        updateSubtitles();
    }

    /**
     * 本页按当前态重绘（两套主题彻底分开）：
     * 素白（新样子整套）＝现行：全幅行、无卡面，页面底落稿 .screen 固定浅底（xc_set_page_bg；
     * 2026-11-23 他真机订正：素白不许用户壁纸透入）。整屏铺满还差容器舞台层一手，见
     * HomeActivity.applyContainerBackdrop。
     * 磨砂（老样子整套）＝38bbe1cab 版 applySkin 原样：8 张卡逐张 SkinSwap.card（磨砂档落
     * xc_setcard_v2 玻璃卡面，老布局卡面自带同 drawable、此调用为同值重申），页面底不落
     * 固定浅底——老布局根底透明、透出宿主壁纸，是老样子本形（与素白订正不冲突：那条订正
     * 管的是当时两档同形的单布局，新老分家后磨砂回老本形）。
     * 跨页结构重建（在本页显示期间于别处切了态）由 HomeActivity 侧负责，本页只管重绘。
     */
    private void applySkin() {
        if (mBinding == null) return;
        View root = mBinding.getRoot();
        if (com.xingchen.tv.theme.SkinSwap.isSubai()) {
            root.setBackgroundResource(R.drawable.xc_set_page_bg);
            applySubaiRows();
        } else {
            root.setBackground(null);
            com.xingchen.tv.theme.SkinSwap.card(mBinding.cardConfig);
            com.xingchen.tv.theme.SkinSwap.card(mBinding.cardPlayer);
            com.xingchen.tv.theme.SkinSwap.card(mBinding.cardAppearance);
            com.xingchen.tv.theme.SkinSwap.card(mBinding.cardPlugin);
            com.xingchen.tv.theme.SkinSwap.card(mBinding.cardDownload);
            com.xingchen.tv.theme.SkinSwap.card(mBinding.cardFeatures);
            com.xingchen.tv.theme.SkinSwap.card(mBinding.cardHealth);
            com.xingchen.tv.theme.SkinSwap.card(mBinding.cardXingchen);
            // 磨砂小字维持基线原样：副题位恢复布局缺省的 VISIBLE（老布局上本就是 VISIBLE，此为同值重申，
            // 只为与素白分支的 GONE 成对，防同一视图实例跨态残留隐藏）；行 padding 不碰（老布局 15dp 基线值）。
            setSubtitleVisibility(View.VISIBLE);
        }
    }

    /**
     * 素白态行排（2026-11-23 追加令：设置签小字全摘；同日口径修正压过「收紧」条）：
     * 每行只留行名＋图标——全部副题位（7 个行下副题＋实验室行右侧 textHealthTime）整套 GONE；
     * updateSubtitles 只写字、不改显隐（已 grep 实证无 setVisibility），GONE 不会被刷新链顶回来，
     * 本方法在 initView/onResume/onHiddenChanged 的 applySkin 里反复重申亦无副作用。
     * 行高不许变小：带副题的行现行高是 wrap_content（布局没写死数值），摘副题前先按副题可见态
     * 实测整行高、把 LayoutParams.height 锁成该实测值，再 GONE——行高与摘前逐像素相同；
     * 行容器 padding 一律不碰、维持布局原值。配置源行无副题可摘，不锁定、维持原高。
     * 居中靠行容器既有 android:gravity="center_vertical"（新布局 8 行都有）：文字列是纵排
     * wrap_content，摘后只剩行名一行，被行容器在原行高内垂直居中，不顶上沿。
     * 点击热区＝原整行高，不缩。
     */
    private void applySubaiRows() {
        View[] subtitledRows = {mBinding.cardPlayer, mBinding.cardAppearance, mBinding.cardPlugin,
                mBinding.cardDownload, mBinding.cardFeatures, mBinding.cardHealth, mBinding.cardXingchen};
        for (View row : subtitledRows) {
            if (row.getLayoutParams() != null
                    && row.getLayoutParams().height == ViewGroup.LayoutParams.WRAP_CONTENT) {
                row.measure(View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                row.getLayoutParams().height = row.getMeasuredHeight();
                row.setLayoutParams(row.getLayoutParams());
            }
        }
        setSubtitleVisibility(View.GONE);
    }

    /** 副题位整套显隐（两态成对落：素白 GONE、磨砂 VISIBLE 基线缺省）。只改显隐，不碰刷新链写字逻辑。 */
    private void setSubtitleVisibility(int visibility) {
        mBinding.textPlayerSub.setVisibility(visibility);
        mBinding.textAppearanceSub.setVisibility(visibility);
        mBinding.textPluginSub.setVisibility(visibility);
        mBinding.textDownloadSub.setVisibility(visibility);
        mBinding.textFeaturesSub.setVisibility(visibility);
        mBinding.textHealthSub.setVisibility(visibility);
        mBinding.textHealthTime.setVisibility(visibility);
        mBinding.textXingchenSub.setVisibility(visibility);
    }

    /** 副文案状态值片段染墨 #191A1D＋粗体（倍速、版本号、插件数等状态值；2026-11-23 他令：新主题黄字一律改黑字，原稿金 #B8862E 废）。
     * 只管素白侧：磨砂侧副题按 38bbe1cab 版原样——那版没有 span 逻辑、纯文本，故磨砂档直接不落 span。 */
    private void goldStatus(android.widget.TextView tv, String... targets) {
        if (!com.xingchen.tv.theme.SkinSwap.isSubai()) return;
        if (tv == null || tv.getText() == null) return;
        String text = tv.getText().toString();
        android.text.SpannableString ss = new android.text.SpannableString(text);
        for (String t : targets) {
            if (t == null || t.isEmpty()) continue;
            int i = text.indexOf(t);
            while (i >= 0) {
                ss.setSpan(new android.text.style.ForegroundColorSpan(0xFF191A1D), i, i + t.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                ss.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), i, i + t.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                i = text.indexOf(t, i + t.length());
            }
        }
        tv.setText(ss);
    }

    /** 副文案里的数字整段染墨＋粗体（下载计数、实验室服务数这类状态值，口径同 goldStatus，只管素白侧）。 */
    private void goldDigits(android.widget.TextView tv) {
        if (!com.xingchen.tv.theme.SkinSwap.isSubai()) return;
        if (tv == null || tv.getText() == null) return;
        String text = tv.getText().toString();
        android.text.SpannableString ss = new android.text.SpannableString(text);
        for (int i = 0; i < text.length(); ) {
            if (!Character.isDigit(text.charAt(i))) {
                i++;
                continue;
            }
            int j = i;
            while (j < text.length() && Character.isDigit(text.charAt(j))) j++;
            ss.setSpan(new android.text.style.ForegroundColorSpan(0xFF191A1D), i, j, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            ss.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), i, j, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            i = j;
        }
        tv.setText(ss);
    }

    private void setCacheText() {
        FileUtil.getCacheSize(new Callback() {
            @Override
            public void success(String result) {
            }
        });
    }

    @Override
    protected void initEvent() {
    }

    @Override
    public void setConfig(Config config) {
        if (config == null) return;
        String url = config.getUrl();
        if (!TextUtils.isEmpty(url) && url.startsWith("file")) {
            requireView().post(() -> PermissionUtil.requestFile(this, allGranted -> load(config)));
        } else {
            load(config);
        }
    }

    private void load(Config config) {
        switch (config.getType()) {
            case 0:
                VodConfig.load(config, getCallback());
                break;
            case 1:
                LiveConfig.load(config, getCallback());
                break;
            case 2:
                Setting.putWall(0);
                WallConfig.load(config, getCallback());
                break;
        }
    }

    private Callback getCallback() {
        return new Callback() {
            @Override
            public void start() {
                Notify.progress(requireActivity());
            }

            @Override
            public void success() {
                Notify.dismiss();
                setCacheText();
            }

            @Override
            public void error(String msg) {
                Notify.dismiss();
                Notify.show(msg);
            }
        };
    }

    @Override
    public void setSite(Site item) {
        VodConfig.get().setHome(item);
    }

    @Override
    public void setLive(Live item) {
        LiveConfig.get().setHome(item);
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onConfigEvent(ConfigEvent event) {
        if (event.type() == ConfigEvent.Type.WALL) {
            setWallText();
            return;
        }
        if (event.type() != ConfigEvent.Type.COMMON) return;
        setWallText();
    }

    private void setWallText() {
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        if (hidden) return;
        setCacheText();
        // F-20：壳内 tab 切回不走 onResume，下载卡/插件数等副文案只靠 onResume 刷会停在旧值；
        // 照 SettingPlayerFragment/SettingDanmakuFragment 的 onHiddenChanged(!hidden) 回读口径一并刷。
        // setCacheText 的回调仍是空实现（存量空转，与本次刷新无关，按现状保留）。
        if (mBinding != null) {
            applySkin();
            updateSubtitles();
            // 切回本面当刻先把容器顶垫收回（与 SettingDanmakuFragment 同口径；宿主切签
            // 后的重垫由 HomeActivity 侧 applySettingHostTop 同口径收尾，两处幂等）。
            // eatHostTopPadding 自带素白＋未隐藏双门，磨砂档零执行。
            eatHostTopPadding();
        }
    }

    @Override
    public void onDestroyView() {
        topBarArmed = false;
        super.onDestroyView();
        EventBus.getDefault().unregister(this);
    }

    @Override
    public void onResume() {
        super.onResume();
        applySkin();
        updateSubtitles();
    }

    private void updateSubtitles() {
        // Player subtitles - isolated
        try {
            String kernel = com.fongmi.android.tv.setting.PlayerSetting.getPlayer() == com.fongmi.android.tv.setting.PlayerSetting.MPV ? "MPV" : "ExoPlayer";
            String decode = com.fongmi.android.tv.setting.PlayerSetting.isVideoPrefer() ? "硬解" : "软解";
            float speedVal = com.fongmi.android.tv.setting.PlayerSetting.getDefaultSpeed();
            String speedStr = speedVal + "x";
            if (mBinding.textPlayerSub != null) {
                mBinding.textPlayerSub.setText(kernel + " · " + decode + " · " + speedStr);
                goldStatus(mBinding.textPlayerSub, speedStr);
            }
        } catch (Exception e) { android.util.Log.e("SettingFragment", "refresh player subtitle failed", e); }
        // UI subtitles - isolated
        try {
            android.content.SharedPreferences sp = requireActivity().getSharedPreferences("xingchen", android.content.Context.MODE_PRIVATE);
            int size = -1;
            try { size = com.fongmi.android.tv.setting.PlayerSetting.getSize(); } catch (Exception e) { android.util.Log.e("SettingFragment", "read cover size failed", e); }
            String sizeStr = size == 0 ? "小" : size == 3 ? "特大" : size == 2 ? "大" : "中";
            String orient = sp.getString("cover_orient", "portrait");
            String orientStr = "landscape".equals(orient) ? "横屏" : "竖屏";
            if (size >= 0 && mBinding.textAppearanceSub != null) {
                mBinding.textAppearanceSub.setText(sizeStr + "封面 · " + orientStr);
                goldStatus(mBinding.textAppearanceSub, sizeStr, orientStr);
            }
        } catch (Exception e) { android.util.Log.e("SettingFragment", "refresh appearance subtitle failed", e); }
        // Plugin subtitles - isolated
        try {
            java.io.File pyDir = new java.io.File(requireActivity().getFilesDir(), "plugins/py");
            java.io.File jsDir = new java.io.File(requireActivity().getFilesDir(), "plugins/js");
            java.io.File htmlDir = new java.io.File(requireActivity().getFilesDir(), "plugins/html");
            int pyCount = -1, jsCount = -1, htmlCount = -1;
            try {
                java.io.File[] pyFiles = pyDir.exists() ? pyDir.listFiles((d, n) -> n.endsWith(".py")) : null;
                pyCount = pyFiles != null ? pyFiles.length : 0;
            } catch (Exception e) { android.util.Log.e("SettingFragment", "count py plugins failed", e); }
            try {
                java.io.File[] jsFiles = jsDir.exists() ? jsDir.listFiles((d, n) -> n.endsWith(".js")) : null;
                jsCount = jsFiles != null ? jsFiles.length : 0;
            } catch (Exception e) { android.util.Log.e("SettingFragment", "count js plugins failed", e); }
            try {
                java.io.File[] htmlFiles = htmlDir.exists() ? htmlDir.listFiles((d, n) -> n.endsWith(".html")) : null;
                htmlCount = htmlFiles != null ? htmlFiles.length : 0;
            } catch (Exception e) { android.util.Log.e("SettingFragment", "count html plugins failed", e); }
            if (pyCount >= 0 && jsCount >= 0 && htmlCount >= 0 && mBinding.textPluginSub != null) {
                mBinding.textPluginSub.setText("PY " + pyCount + " · JS " + jsCount + " · HTML " + htmlCount);
                goldStatus(mBinding.textPluginSub, String.valueOf(pyCount), String.valueOf(jsCount), String.valueOf(htmlCount));
            }
        } catch (Exception e) { android.util.Log.e("SettingFragment", "refresh plugin subtitle failed", e); }
        // XingChen version subtitle - isolated
        try {
            if (mBinding.textXingchenSub != null) {
                String version = AppVersion.fullName();
                mBinding.textXingchenSub.setText(version);
                goldStatus(mBinding.textXingchenSub, version);
            }
        } catch (Exception e) { android.util.Log.e("SettingFragment", "refresh version subtitle failed", e); }
        // Download subtitle - isolated：接 DownloadManager 任务表（DownloadActivity 同源），
        // onResume 时 updateSubtitles 重跑，进出下载页后数字会刷新。任务表靠 restore 从
        // 落盘记录灌回：呈现前先触发 restore（幂等），未完成时空表不作数——副题先留
        // 布局缺省，完成当刻经一次性回调补刷（不然重启后没进过下载页就恒显暂无任务）。
        try {
            com.fongmi.android.tv.utils.download.DownloadManager dm =
                    com.fongmi.android.tv.utils.download.DownloadManager.get();
            dm.restore();
            if (!dm.isRestoreCompleted()) {
                // 布局缺省文案就是「暂无下载任务」，未完成时先清空，不许拿假空表结论示人
                if (mBinding.textDownloadSub != null) mBinding.textDownloadSub.setText("");
                if (!downloadRestoreRefreshArmed) {
                    downloadRestoreRefreshArmed = true;
                    dm.runWhenRestored(() -> {
                        downloadRestoreRefreshArmed = false;
                        if (mBinding != null) updateSubtitles();
                    });
                }
            } else if (mBinding.textDownloadSub != null) {
                // 分域：这行是本体下载的入口副文案，音乐的任务（OWNER_MUSIC）不计入，
                // 与下载页同口径——音乐的歌只在音乐自己的下载页里数。
                java.util.List<com.fongmi.android.tv.utils.download.DownloadTask> tasks = new java.util.ArrayList<>();
                for (com.fongmi.android.tv.utils.download.DownloadTask t : dm.getTasks()) {
                    if (!t.isMusicOwned()) tasks.add(t);
                }
                int active = 0;
                int completed = 0;
                int failed = 0;
                for (com.fongmi.android.tv.utils.download.DownloadTask t : tasks) {
                    int st = t.getStatus();
                    if (st == com.fongmi.android.tv.utils.download.DownloadTask.STATUS_COMPLETED) completed++;
                    else if (st == com.fongmi.android.tv.utils.download.DownloadTask.STATUS_ERROR) failed++;
                    else active++;
                }
                // A4：ERROR 不计入完成，全是 ERROR 时不许显示“已完成 N 个”，失败数另计展示。
                // A 类残留：有进行中任务时旧文案的“共 N 个”是全部任务数（含失败数），
                // 失败任务既不算进行中也不算完成，混进总数会误导；改成完成数口径。
                if (tasks.isEmpty()) mBinding.textDownloadSub.setText("暂无下载任务");
                else if (active > 0) mBinding.textDownloadSub.setText("进行中 " + active + " 个，已完成 " + completed + " 个" + (failed > 0 ? "，失败 " + failed + " 个" : ""));
                else if (completed > 0) mBinding.textDownloadSub.setText("已完成 " + completed + " 个" + (failed > 0 ? "，失败 " + failed + " 个" : ""));
                else mBinding.textDownloadSub.setText("下载失败 " + failed + " 个");
                goldDigits(mBinding.textDownloadSub);
            }
        } catch (Exception e) { android.util.Log.e("SettingFragment", "refresh download subtitle failed", e); }
        // Features subtitle - TMDB 配置态（与布局缺省文案同口径）
        try {
            if (mBinding.textFeaturesSub != null) {
                String key = com.fongmi.android.tv.ui.activity.TmdbActivity.getApiKey(requireContext());
                boolean configured = key != null && !key.isEmpty();
                mBinding.textFeaturesSub.setText(configured ? "TMDB 已配置" : "TMDB 未配置");
                goldStatus(mBinding.textFeaturesSub, configured ? "已配置" : "未配置");
            }
        } catch (Exception e) { android.util.Log.e("SettingFragment", "refresh tmdb subtitle failed", e); }
        // Lab subtitle：里面几个服务、几个运行中（原健康检测文案随入口一起换掉）
        try {
            if (mBinding.textHealthSub != null) {
                java.util.List<com.fongmi.android.tv.ui.lab.LabRegistry.Svc> svcs =
                        com.fongmi.android.tv.ui.lab.LabRegistry.get(requireActivity()).visibleServices();
                int running = 0;
                for (com.fongmi.android.tv.ui.lab.LabRegistry.Svc s : svcs) {
                    if (com.fongmi.android.tv.ui.lab.LabRunner.isRunning(requireActivity(), s.id)) running++;
                }
                mBinding.textHealthSub.setText(svcs.isEmpty() ? "装服务、跑服务，一点就用"
                        : "里面 " + svcs.size() + " 个服务、" + running + " 个运行中");
                if (!svcs.isEmpty()) goldDigits(mBinding.textHealthSub);
            }
            if (mBinding.textHealthTime != null) {
                mBinding.textHealthTime.setText("");
            }
        } catch (Exception e) { android.util.Log.e("SettingFragment", "refresh lab subtitle failed", e); }
    }

}
