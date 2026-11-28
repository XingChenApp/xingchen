package com.xingchen.tv.theme;
import com.fongmi.android.tv.R;

import android.app.Activity;
import android.app.Application;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.util.Log;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class ThemeManager {
    // 壁纸缓存只存「图源」（解码后的位图 / 纯色值），不存 Drawable 本体：
    // 每个窗口贴图时按图源新建一份 Drawable，避免全 App 共用同一个
    // Drawable 实例时跨窗口 detach/回调互相污染（一处 detach 满屏黑）。
    private static android.graphics.Bitmap sCachedBitmap = null;
    private static Integer sCachedColor = null;
    private static String sCachedKey = "";
    // 上一张成功贴出的壁纸图源：真图拿不到时兜底用，永不落透明黑。
    private static android.graphics.Bitmap sLastBitmap = null;
    private static Integer sLastColor = null;
    // 每个窗口上次成功贴上的壁纸键（与缓存键同口径）。回前台重贴时新图与
    // 窗口已贴的同键＝同一张图，此时绝不许再走交叉淡变：新旧两层同图叠淡
    // 中段合成不透明度掉到约 0.75、透出窗口黑底，整屏暗闪一下（他真机
    // 「每次从后台回首页闪一下」2026-10-26 的定罪点）。淡变只留给壁纸真换时。
    private static final java.util.WeakHashMap<android.view.Window, String> sAppliedKeyByWindow =
            new java.util.WeakHashMap<>();
    // 连上一张都没有时的深色占位（深蓝黑，与阅读底色同族）。
    private static final int PLACEHOLDER_COLOR = 0xFF0E1622;
    // 素白皮的窗口底（B10 开屏配套，2026-11-24）：清冷白 #FCFCFD，与素白开屏底、
    // 素白首页首帧底（xc_home_page_bg 头段）同色——素白链首帧不许落深色占位
    // 闪黑，也不贴磨砂的壁纸图（素白定案不用壁纸）。仅普通支用：海阔/音乐
    // 类名分流支排在它之前判定（见 applyCachedNow），三域首帧不吃此色。
    private static final int SUBAI_WINDOW_COLOR = 0xFFFCFCFD;

    private static ThemeManager instance;
    private XingChenTheme theme;
    private static final String TAG = "XC_WALLPAPER";
    private static void flog(String msg) {
        Log.d(TAG, msg);
        try {
            File dir = new File("/sdcard/XingChen");
            if (!dir.exists()) dir.mkdirs();
            File f = new File(dir, "wallpaper.log");
            SimpleDateFormat sdf = new SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault());
            String line = sdf.format(new Date()) + " " + msg + "\n";
            FileWriter w = new FileWriter(f, true);
            w.write(line);
            w.close();
        } catch (IOException e) {
            Log.e(TAG, "flog failed", e);
        }
    }

    private ThemeManager() {}

    public static synchronized ThemeManager get() {
        if (instance == null) instance = new ThemeManager();
        return instance;
    }

    public static void init(Application app) {
        get().theme = XingChenTheme.load(app);
        // 开屏入口按已存皮对齐（B10）：治「升级前已是素白皮、别名仍是清单默认
        // 关闭」这一存量错位——进程起来先把入口启停态与皮对齐，下一次冷启的
        // 静态首帧即是当前皮那套。状态已对齐时本调用零写入。
        get().syncSplashEntry(app);
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityCreated(Activity a, Bundle b) {}
            @Override public void onActivityStarted(Activity a) {}
            @Override public void onActivityResumed(Activity a) { currentActivity = a; get().apply(a); }
            @Override public void onActivityPaused(Activity a) {}
            @Override public void onActivityStopped(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
            @Override public void onActivityDestroyed(Activity a) {}
        });
    }

    public XingChenTheme getTheme() {
        return theme;
    }

    public void refresh(android.content.Context ctx) {
        theme = XingChenTheme.load(ctx);
    }

    public void setWallpaper(android.content.Context ctx, String type, String value) {
        theme.wallpaperType = type;
        theme.wallpaperValue = value;
        theme.save(ctx);
        // Invalidate wallpaper cache: local/url reuse fixed filenames, so the
        // cache key (type:value) would otherwise match the stale drawable.
        sCachedKey = "";
        sCachedBitmap = null;
        sCachedColor = null;
        // 已贴登记一并清：换壁纸后第一贴必须走淡变（真切换的定案行为）。
        sAppliedKeyByWindow.clear();
        applyAll();
    }

    private void applyAll() {
        try {
            if (currentActivity != null) apply(currentActivity);
        } catch (Exception e) { flog("ERROR applyAll failed: " + e); }
    }
    private static android.app.Activity currentActivity;

    public void setTheme(XingChenTheme theme) {
        this.theme = theme;
    }

    // 开屏桌面入口的组件名：磨砂入口＝SplashActivity 本体（清单默认启用、
    // 现行条目未动）；素白入口＝清单里默认关闭的别名（指向 SplashSubaiActivity）。
    private static final String SPLASH_SUBAI_ENTRY =
            "com.fongmi.android.tv.ui.activity.SplashSubaiEntry";

    /**
     * 按当前皮启停两条开屏桌面入口（B10 开屏配套）：清单主题静态，系统静态
     * 首帧只能靠「哪条入口在位」选皮，运行时代码改底够不到那一帧。
     * 顺序写死：先启用目标入口、再停用另一条——任一瞬间至少一条 LAUNCHER
     * 入口在位，桌面图标不消失；两边都带 DONT_KILL_APP，切入口不杀进程。
     * 状态已与当前皮一致时零写入（init 每次进程启动调用本法即靠此条免扰动）。
     * 调用点只有 init 一处，且只许在那里调（181 切皮闪退订正）：本法必停用
     * 其中一条入口，而运行中的任务根组件正是启动时在位的那条——进程活着
     * 时停用它，系统核验任务根失效即拆栈落桌面，DONT_KILL_APP 只保进程、
     * 不保任务。init 跑在 App.onCreate、本进程尚无任务建立，停用谁都不碰
     * 在跑的任务；切皮页 setSkin 只落盘，入口对齐一律等下次冷启在此完成。
     */
    public void syncSplashEntry(android.content.Context ctx) {
        if (theme == null) theme = XingChenTheme.load(ctx);
        boolean subai = theme.isSubai();
        android.content.pm.PackageManager pm = ctx.getPackageManager();
        android.content.ComponentName moshaEntry = new android.content.ComponentName(
                ctx, com.fongmi.android.tv.ui.activity.SplashActivity.class);
        android.content.ComponentName subaiEntry = new android.content.ComponentName(
                ctx.getPackageName(), SPLASH_SUBAI_ENTRY);
        boolean moshaOn = isEntryEnabled(pm, moshaEntry, true);
        boolean subaiOn = isEntryEnabled(pm, subaiEntry, false);
        if (subai == subaiOn && subai != moshaOn) return;
        if (subai) {
            pm.setComponentEnabledSetting(subaiEntry,
                    android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    android.content.pm.PackageManager.DONT_KILL_APP);
            pm.setComponentEnabledSetting(moshaEntry,
                    android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    android.content.pm.PackageManager.DONT_KILL_APP);
        } else {
            pm.setComponentEnabledSetting(moshaEntry,
                    android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    android.content.pm.PackageManager.DONT_KILL_APP);
            pm.setComponentEnabledSetting(subaiEntry,
                    android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    android.content.pm.PackageManager.DONT_KILL_APP);
        }
        flog("syncSplashEntry: subai=" + subai);
    }

    // 组件当前有效启停：显式 ENABLED 算启；DEFAULT 回落清单默认（入参）。
    private boolean isEntryEnabled(android.content.pm.PackageManager pm,
                                   android.content.ComponentName entry, boolean manifestDefault) {
        int state = pm.getComponentEnabledSetting(entry);
        if (state == android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED) return true;
        if (state == android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DEFAULT) return manifestDefault;
        return false;
    }

    public void apply(Activity activity) {
        // 第一贴（同步）：命中缓存或有上一张图时先把窗口底贴上，不等 post。
        // 以前只靠 post 的异步一贴，那次失败被吞掉首页就持久黑；
        // 同步这步只贴已解码的缓存图，绝不在此新开大图解码（89MB 教训）。
        try {
            applyCachedNow(activity);
        } catch (Exception e) {
            Log.e(TAG, "sync wallpaper apply failed", e);
            flog("ERROR sync apply failed: " + e);
        }
        // 第二贴（异步）：全量校验/解码，在其后覆盖同步贴的结果。
        try {
            activity.getWindow().getDecorView().post(new Runnable() {
                @Override public void run() {
                    doApply(activity);
                }
            });
        } catch (Exception e) {
            Log.e(TAG, "async wallpaper apply failed", e);
            flog("ERROR apply failed: " + e);
        }
    }

    private boolean isHkPage(Activity activity) {
        String actName = activity.getClass().getName();
        return actName.endsWith(".ui.hk.HkListActivity")
                || actName.endsWith(".ui.hk.HkSearchActivity")
                || actName.endsWith(".ui.activity.HkPageActivity")
                || actName.endsWith(".ui.activity.HkRuleSearchActivity");
    }

    // 本管理器给窗口落过底的登记：占位兜底只许在窗口还没落过任何底时用，
    // 不许盖掉先前已落的真底（个别内置图转不成位图、不进缓存的那条支路）。
    private static final java.util.WeakHashMap<android.view.Window, Boolean> sBgTouched =
            new java.util.WeakHashMap<>();

    private void setWindowColorNow(Activity activity, int color) {
        try {
            activity.getWindow().setBackgroundDrawable(
                    new android.graphics.drawable.ColorDrawable(color));
            sBgTouched.put(activity.getWindow(), Boolean.TRUE);
        } catch (Exception e) { flog("ERROR setWindowColor failed: " + e); }
    }

    // 同步贴（apply 第一贴）：全类页面都在这一贴把窗口底落到定案值，不许等 post 的 doApply。
    // 此前海阔/音乐/播放页在这一贴被整段跳过、底色只靠异步 doApply 落，进页首帧与落底
    // 之间留空档＝他点名「进所有页都会闪」的共用病根之一（2026-10-26 全域进页闪普查）。
    // 普通页同步贴仍只用已有图源（当前缓存优先，其次上一张），不在此新开大图解码。
    private void applyCachedNow(Activity activity) {
        if (activity == null) return;
        if (isHkPage(activity)) {
            try {
                setWindowColorNow(activity, activity.getColor(com.fongmi.android.tv.R.color.hk_status_bar));
            } catch (Exception e) { flog("ERROR applyCachedNow hk color failed: " + e); }
            return;
        }
        if (theme == null) theme = XingChenTheme.load(activity);
        // 素白支（B10，判定顺序死守：海阔支、音乐支在上先判，本支只落普通页）：
        // 素白定案不用壁纸，窗口同步首帧直接落清冷白 #FCFCFD——与素白开屏底、
        // 首页首帧页面底同色衔接，不许先贴一张深色壁纸/占位再变白（闪黑根）。
        // 本支只管同步第一贴；异步 doApply 的最终窗口底口径本批未动。
        if (theme.isSubai()) {
            setWindowColorNow(activity, SUBAI_WINDOW_COLOR);
            return;
        }
        android.graphics.drawable.Drawable dw = null;
        boolean fromCache = false;
        if (currentCacheKey().equals(sCachedKey)) {
            dw = freshDrawableFromCache(activity);
            fromCache = dw != null;
        }
        if (dw == null) dw = freshDrawableFromLast(activity);
        if (dw != null) {
            activity.getWindow().setBackgroundDrawable(dw);
            sBgTouched.put(activity.getWindow(), Boolean.TRUE);
            // 贴的正是当前缓存键那一张：登记本窗口已贴键，其后 doApply 同键
            // 直贴不淡变（开页与回前台都不再对同图自淡一遍）。
            if (fromCache) sAppliedKeyByWindow.put(activity.getWindow(), currentCacheKey());
            flog("applyCachedNow: sync-pasted for " + activity.getClass().getSimpleName());
        } else if (!sBgTouched.containsKey(activity.getWindow())) {
            // 真图还没解出来：先同步落占位（与 doApply 兜底同色），不许让主题
            // 起始底留在首帧上；doApply 解出真图后按既有口径换上。
            setWindowColorNow(activity, placeholderColor());
            flog("applyCachedNow: placeholder for " + activity.getClass().getSimpleName());
        }
    }

    // 按当前缓存图源新建一份本窗口独立的 Drawable（位图本体可共享，状态不共享）。
    private android.graphics.drawable.Drawable freshDrawableFromCache(Activity activity) {
        if (sCachedColor != null) return new android.graphics.drawable.ColorDrawable(sCachedColor);
        if (sCachedBitmap != null && !sCachedBitmap.isRecycled()) {
            android.graphics.drawable.BitmapDrawable bd = new android.graphics.drawable.BitmapDrawable(activity.getResources(), sCachedBitmap);
            bd.setTintList(null);
            return bd;
        }
        return null;
    }

    private android.graphics.drawable.Drawable freshDrawableFromLast(Activity activity) {
        if (sLastColor != null) return new android.graphics.drawable.ColorDrawable(sLastColor);
        if (sLastBitmap != null && !sLastBitmap.isRecycled()) {
            android.graphics.drawable.BitmapDrawable bd = new android.graphics.drawable.BitmapDrawable(activity.getResources(), sLastBitmap);
            bd.setTintList(null);
            return bd;
        }
        return null;
    }

    // 占位色按皮分：磨砂深蓝黑 #0E1622（现行值一字未动）；素白清冷白 #FCFCFD
    // （B10：素白链无图可贴时也不许落深色闪黑）。
    private int placeholderColor() {
        return theme != null && theme.isSubai() ? SUBAI_WINDOW_COLOR : PLACEHOLDER_COLOR;
    }

    // 兜底：上一张也没有就落占位色，绝不落透明（透明＝黑）。
    private android.graphics.drawable.Drawable fallbackDrawable(Activity activity) {
        android.graphics.drawable.Drawable dw = freshDrawableFromLast(activity);
        if (dw != null) return dw;
        return new android.graphics.drawable.ColorDrawable(placeholderColor());
    }

    private String currentCacheKey() {
        String type = theme.wallpaperType;
        String value = theme.wallpaperValue;
        boolean blur = theme.wallpaperBlur;
        String cacheKey = type + ":" + value + (blur ? ":blur" : "");
        // Local/url wallpapers reuse fixed filenames; include lastModified so
        // picking a new image with the same path busts the cache.
        if ((XingChenTheme.WP_LOCAL.equals(type) || XingChenTheme.WP_URL.equals(type)) && value != null) {
            try {
                java.io.File f = new java.io.File(value);
                if (f.exists()) cacheKey += ":" + f.lastModified();
            } catch (Exception e) { /* 取不到 mtime 就用不带时间戳的键：只影响缓存命中、不影响正确性，明确忽略 */ }
        }
        return cacheKey;
    }

    private void doApply(Activity activity) {
        try {
            flog("doApply: activity=" + activity.getClass().getSimpleName());
            // 海阔浅色页（列表页/搜索页/聚合页/规则搜索页）不跟主 App 主题走：不铺星辰壁纸，
            // 窗口底用动态背景顶色兜底；状态栏各页自己管（透明＋深色图标），这里不再强制不透明，
            // 否则会盖住 decor 注入的动态背景，状态栏区又和页面断成两截
            if (isHkPage(activity)) {
                try {
                    activity.getWindow().setBackgroundDrawable(
                            new android.graphics.drawable.ColorDrawable(activity.getColor(com.fongmi.android.tv.R.color.hk_status_bar)));
                    sBgTouched.put(activity.getWindow(), Boolean.TRUE);
                } catch (Exception e) { flog("ERROR doApply hk bg failed: " + e); }
                return;
            }
            if (theme == null) theme = XingChenTheme.load(activity);
            android.graphics.drawable.Drawable dw = obtainWallpaper(activity);
            boolean real = dw != null;
            // 真图拿不到也绝不落透明黑：上一张优先，没有就深色占位。
            if (!real) {
                dw = fallbackDrawable(activity);
                // MISS 的解码（采样＋解码＋模糊）搬后台线程（2026-11-22 结构账
                // 件3）：本贴先行落兜底，解完由 decodeWallpaperAsync 的完成回调
                // 回主线程经 setWindowBackgroundWithFade 换上真图；解码不再在
                // 主线程同步跑全尺寸图。纯色型无解码可搬，decodeWallpaperAsync
                // 内部直接跳过。
                decodeWallpaperAsync(activity);
            }
            flog("doApply: setting window background, real=" + real);
            try {
                // 真图时图源键就是当前缓存键（命中缓存或刚按此键解码入缓存）；
                // 兜底图（上一张/占位）传 null：不登记、不冒充当前壁纸键。
                setWindowBackgroundWithFade(activity, dw, real ? currentCacheKey() : null);
            } catch (Exception e) {
                Log.e(TAG, "setting window background failed", e);
                flog("ERROR setting window bg: " + e);
            }
            // 真图缺失时先落兜底图收口，不约延迟重试盖症状（2026-11-21
            // 扫查摘除）：解码在飞时由其完成回调换上真图；解码失败则由
            // 下一次 onActivityResumed 的 apply 按生命周期正路重新落真图。
            try {
                android.view.View decor = activity.getWindow().getDecorView();
                flog("DIAG DecorView: class=" + decor.getClass().getSimpleName() + ", bg=" + bgDesc(decor.getBackground()));
                if (decor instanceof android.view.ViewGroup) {
                    android.view.ViewGroup dg = (android.view.ViewGroup) decor;
                    for (int i = 0; i < dg.getChildCount() && i < 3; i++) {
                        android.view.View child = dg.getChildAt(i);
                        flog("DIAG Decor child " + i + ": class=" + child.getClass().getSimpleName() + ", bg=" + bgDesc(child.getBackground()));
                        if (child instanceof android.view.ViewGroup && ((android.view.ViewGroup) child).getChildCount() > 0) {
                            android.view.View grandchild = ((android.view.ViewGroup) child).getChildAt(0);
                            flog("DIAG   grandchild: class=" + grandchild.getClass().getSimpleName() + ", bg=" + bgDesc(grandchild.getBackground()));
                        }
                    }
                }
            } catch (Exception e) {
                flog("DIAG error: " + e);
            }
            // Clear opaque ColorDrawable cover views sitting directly in the DecorView
            // (e.g. a solid beige View that hides the window wallpaper). Only plain
            // Views are touched: ViewGroups (content) and ImageViews (wallpaper
            // layer) are left alone.
            try {
                android.view.View decor2 = activity.getWindow().getDecorView();
                if (decor2 instanceof android.view.ViewGroup) {
                    android.view.ViewGroup dg2 = (android.view.ViewGroup) decor2;
                    for (int i = 0; i < dg2.getChildCount(); i++) {
                        android.view.View child = dg2.getChildAt(i);
                        if (child == null) continue;
                        if (child instanceof android.view.ViewGroup) continue;
                        if (child instanceof android.widget.ImageView) continue;
                        if ("xc_wallpaper".equals(child.getTag())) continue;
                        android.graphics.drawable.Drawable bg = child.getBackground();
                        if (bg instanceof android.graphics.drawable.ColorDrawable) {
                            int color = ((android.graphics.drawable.ColorDrawable) bg).getColor();
                            if (android.graphics.Color.alpha(color) == 255) {
                                child.setBackground(null);
                                flog("Cleared opaque cover view: child " + i + " (" + child.getClass().getSimpleName() + ")");
                            }
                        }
                    }
                }
            } catch (Exception e) {
                flog("ERROR clearing cover views: " + e);
            }
        } catch (Exception e) { flog("ERROR doApply failed: " + e); }
    }

    // 主题/壁纸切换淡变（统一 200ms）：窗口已有旧底时新旧底交叉淡化，不再硬换；
    // 首贴无旧底、或系统动画关时直接落，与防闪的同步贴口径不冲突。
    // 同图重贴直落（防闪定罪，2026-10-26）：新图源键与本窗口已贴键一致＝同一张
    // 图——回前台的无条件重贴正落此类。若仍造 TransitionDrawable 对同图交叉淡，
    // 中段两层各半透明、合成不透明度约 0.75，窗口黑底透出，整屏暗闪 200ms，
    // 且回前台 apply 跑两遍就闪两轮。淡变只在图源键真变了（换壁纸/换主题）时走。
    // 旧底若已是上一次淡变的 TransitionDrawable，只取其末层作旧底，避免逐次套娃。
    private void setWindowBackgroundWithFade(Activity activity, Drawable newBg, String sourceKey) {
        android.view.Window window = activity.getWindow();
        Drawable oldBg = window.getDecorView().getBackground();
        boolean unchanged = sourceKey != null && sourceKey.equals(sAppliedKeyByWindow.get(window));
        if (oldBg == null || newBg == null || unchanged
                || !com.fongmi.android.tv.utils.XcFadeTransition.isAnimEnabled(activity)) {
            window.setBackgroundDrawable(newBg);
            sBgTouched.put(window, Boolean.TRUE);
            if (sourceKey != null) sAppliedKeyByWindow.put(window, sourceKey);
            return;
        }
        if (oldBg instanceof android.graphics.drawable.TransitionDrawable) {
            android.graphics.drawable.TransitionDrawable prev =
                    (android.graphics.drawable.TransitionDrawable) oldBg;
            if (prev.getNumberOfLayers() > 0) oldBg = prev.getDrawable(prev.getNumberOfLayers() - 1);
        }
        android.graphics.drawable.TransitionDrawable td =
                new android.graphics.drawable.TransitionDrawable(new Drawable[]{oldBg, newBg});
        td.setCrossFadeEnabled(true);
        window.setBackgroundDrawable(td);
        sBgTouched.put(window, Boolean.TRUE);
        td.startTransition(200);
        if (sourceKey != null) sAppliedKeyByWindow.put(window, sourceKey);
    }

    // 同步可得的真壁纸：命中缓存直接现取一份本窗口独立的 Drawable；纯色型
    // 无解码、同步解析入缓存。MISS 且要解码（文件/内置）时同步只回 null——
    // 解码已搬后台（decodeWallpaperAsync），doApply 先行落兜底、解完再换真图，
    // 主线程不再同步跑解码（全尺寸 decodeFile 是 89MB 事故与进页卡顿的根）。
    private android.graphics.drawable.Drawable obtainWallpaper(Activity activity) {
        try {
            String type = theme.wallpaperType;
            String value = theme.wallpaperValue;
            String cacheKey = currentCacheKey();
            // Check cache first - avoids re-decoding on every page switch (black flash fix)
            if (cacheKey.equals(sCachedKey)) {
                android.graphics.drawable.Drawable hit = freshDrawableFromCache(activity);
                if (hit != null) {
                    flog("obtainWallpaper: cache HIT for " + cacheKey);
                    return hit;
                }
            }
            if (XingChenTheme.WP_COLOR.equals(type)) {
                try {
                    int color = android.graphics.Color.parseColor(value);
                    cacheColor(cacheKey, color);
                    return new android.graphics.drawable.ColorDrawable(color);
                } catch (Exception e) {
                    flog("ERROR color parse: " + e);
                    return null;
                }
            }
            flog("obtainWallpaper: cache MISS for " + cacheKey + ", decode offloaded to background");
            return null;
        } catch (Exception e) {
            Log.e(TAG, "obtainWallpaper failed", e);
            flog("ERROR obtainWallpaper: " + e);
            return null;
        }
    }

    // 正在后台解码的缓存键：同一键只许一趟在飞，重复 resume 不重复起解码。
    private static String sDecodingKey;

    // MISS 解码调度：把采样＋解码＋模糊整段搬到后台线程，完成回主线程换图。
    private void decodeWallpaperAsync(final Activity activity) {
        if (theme == null) return;
        final String type = theme.wallpaperType;
        // 纯色型没有解码这一步（obtainWallpaper 同步已处理），不进后台。
        if (XingChenTheme.WP_COLOR.equals(type)) return;
        final String value = theme.wallpaperValue;
        final boolean blur = theme.wallpaperBlur;
        final String cacheKey = currentCacheKey();
        synchronized (ThemeManager.class) {
            if (cacheKey.equals(sDecodingKey)) return;
            sDecodingKey = cacheKey;
        }
        com.fongmi.android.tv.utils.Task.execute(new Runnable() {
            @Override public void run() {
                final android.graphics.drawable.Drawable direct =
                        decodeWallpaper(activity, type, value, blur, cacheKey);
                com.fongmi.android.tv.App.post(new Runnable() {
                    @Override public void run() {
                        synchronized (ThemeManager.class) {
                            if (cacheKey.equals(sDecodingKey)) sDecodingKey = null;
                        }
                        applyDecodedWallpaper(activity, cacheKey, direct);
                    }
                });
            }
        });
    }

    // 后台解码完成回主线程换图：解码期间主题已换（键对不上）就不贴——解出的
    // 图只留在单槽缓存里，对不上当前键下次自然 MISS 重解；贴法走既有
    // setWindowBackgroundWithFade（同图不淡变登记在真图键对位后才发生）。
    private void applyDecodedWallpaper(Activity from, String cacheKey, android.graphics.drawable.Drawable direct) {
        try {
            if (!cacheKey.equals(currentCacheKey())) return;
            Activity fg = currentActivity;
            if (direct != null) {
                // 直出图（内置图转不成位图的兜底 Drawable）只有一个实例，
                // 只许贴一个窗口：给当前前台页，没有前台登记就给触发页。
                applyDecodedTo(fg != null ? fg : from, cacheKey, direct);
                return;
            }
            // 缓存图每窗口现取一份新 Drawable（位图共享、Drawable 不共享），
            // 触发页与当前前台页都可贴。
            applyDecodedTo(from, cacheKey, null);
            if (fg != null && fg != from) applyDecodedTo(fg, cacheKey, null);
        } catch (Exception e) { flog("ERROR applyDecodedWallpaper: " + e); }
    }

    private void applyDecodedTo(Activity activity, String cacheKey, android.graphics.drawable.Drawable direct) {
        if (activity == null) return;
        // 海阔页自带底、doApply 本就不落主壁纸，这趟完成回调同样不贴。
        if (isHkPage(activity)) return;
        android.graphics.drawable.Drawable dw = direct != null ? direct : freshDrawableFromCache(activity);
        if (dw == null) return;
        setWindowBackgroundWithFade(activity, dw, cacheKey);
    }

    // MISS 解码本体（只在后台线程跑）：文件支与内置支的采样、解码、模糊全在
    // 这里。解出的位图进缓存后返回 null（回主线程按缓存现取 Drawable）；只有
    // 内置图转不成位图时才直出 Drawable 本体（不进缓存，与旧同步形同口径）。
    // 解码失败返回 null：兜底已先行落下，不在此重试。
    private android.graphics.drawable.Drawable decodeWallpaper(Activity activity, String type, String value, boolean blur, String cacheKey) {
        if (XingChenTheme.WP_LOCAL.equals(type) || XingChenTheme.WP_URL.equals(type)) {
            try {
                // 本地支补采样（2026-11-22）：照同文件内置支正形——先
                // inJustDecodeBounds 量尺寸、inSampleSize 压到 ≤2× 屏幕再解，
                // 不再无采样全尺寸 decodeFile。
                android.graphics.BitmapFactory.Options fopts = new android.graphics.BitmapFactory.Options();
                fopts.inJustDecodeBounds = true;
                android.graphics.BitmapFactory.decodeFile(value, fopts);
                int fscreenW = activity.getResources().getDisplayMetrics().widthPixels;
                int fscreenH = activity.getResources().getDisplayMetrics().heightPixels;
                int fsample = 1;
                while ((fopts.outWidth / fsample) > fscreenW * 2 || (fopts.outHeight / fsample) > fscreenH * 2) {
                    fsample *= 2;
                }
                fopts.inJustDecodeBounds = false;
                fopts.inSampleSize = fsample;
                android.graphics.Bitmap bm = android.graphics.BitmapFactory.decodeFile(value, fopts);
                if (bm != null) {
                    flog("obtainWallpaper: file bitmap loaded, " + bm.getWidth() + "x" + bm.getHeight());
                    if (blur) bm = WallpaperBlur.blurredWallpaper(bm);
                    cacheBitmap(cacheKey, bm);
                    return null;
                } else {
                    flog("obtainWallpaper: file decode failed, fallback to builtin");
                }
            } catch (Exception e) {
                flog("ERROR file decode: " + e);
            }
        }
        boolean preBlurred = blur && "shanjian".equals(value);
        int id = getBuiltinRes(activity, value, blur);
        flog("obtainWallpaper: builtin id=" + id);
        if (id != 0) {
            try {
                // Decode with sampling to avoid 89MB full-size bitmap (black flash fix)
                android.graphics.BitmapFactory.Options opts = new android.graphics.BitmapFactory.Options();
                opts.inJustDecodeBounds = true;
                android.graphics.BitmapFactory.decodeResource(activity.getResources(), id, opts);
                int screenW = activity.getResources().getDisplayMetrics().widthPixels;
                int screenH = activity.getResources().getDisplayMetrics().heightPixels;
                int sample = 1;
                while ((opts.outWidth / sample) > screenW * 2 || (opts.outHeight / sample) > screenH * 2) {
                    sample *= 2;
                }
                opts.inJustDecodeBounds = false;
                opts.inSampleSize = sample;
                flog("obtainWallpaper: decoding with sample=" + sample + " for " + opts.outWidth + "x" + opts.outHeight);
                android.graphics.Bitmap bm = android.graphics.BitmapFactory.decodeResource(activity.getResources(), id, opts);
                if (bm != null) {
                    if (blur && !preBlurred) bm = WallpaperBlur.blurredWallpaper(bm);
                    flog("obtainWallpaper: builtin bitmap decoded, " + bm.getWidth() + "x" + bm.getHeight() + ", caching");
                    cacheBitmap(cacheKey, bm);
                    return null;
                }
            } catch (Exception e) {
                flog("ERROR builtin decode: " + e);
            }
            android.graphics.drawable.Drawable fallback = activity.getResources().getDrawable(id, null);
            if (fallback != null) {
                android.graphics.Bitmap fbm = drawableToBitmap(activity, fallback);
                if (fbm != null) {
                    if (blur && !preBlurred) fbm = WallpaperBlur.blurredWallpaper(fbm);
                    cacheBitmap(cacheKey, fbm);
                    return null;
                }
                // 转不成位图就直接用这一份（不进缓存），也好过落黑。
                return fallback;
            }
        }
        return null;
    }

    private void cacheBitmap(String key, android.graphics.Bitmap bm) {
        sCachedBitmap = bm;
        sCachedColor = null;
        sCachedKey = key;
        sLastBitmap = bm;
        sLastColor = null;
    }

    private void cacheColor(String key, int color) {
        sCachedColor = color;
        sCachedBitmap = null;
        sCachedKey = key;
        sLastColor = color;
        sLastBitmap = null;
    }

    private android.graphics.Bitmap drawableToBitmap(Activity activity, android.graphics.drawable.Drawable d) {
        try {
            int w = d.getIntrinsicWidth() > 0 ? d.getIntrinsicWidth() : activity.getResources().getDisplayMetrics().widthPixels;
            int h = d.getIntrinsicHeight() > 0 ? d.getIntrinsicHeight() : activity.getResources().getDisplayMetrics().heightPixels;
            android.graphics.Bitmap bm = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas c = new android.graphics.Canvas(bm);
            d.setBounds(0, 0, w, h);
            d.draw(c);
            return bm;
        } catch (Exception e) {
            flog("ERROR drawableToBitmap: " + e);
            return null;
        }
    }

    private int getBuiltinRes(android.content.Context ctx, String name, boolean blur) {
        try {
            if ("shanjian".equals(name)) {
                // Blur OFF -> clear original; Blur ON -> pre-blurred soft version (moderate).
                // Runtime blur is skipped for the pre-blurred resource (no double blur).
                return blur ? R.drawable.poster_shanjian_blur_soft : R.drawable.poster_shanjian;
            }
            return ctx.getResources().getIdentifier(name, "drawable", ctx.getPackageName());
        } catch (Exception e) {
            flog("ERROR getBuiltinRes failed for name: " + e);
            return 0;
        }
    }

    private void makeTransparent(ViewGroup root) {
        try {
            for (int i = 0; i < root.getChildCount(); i++) {
                View child = root.getChildAt(i);
                if ("xc_wallpaper".equals(child.getTag())) continue;
                String cls = child.getClass().getName();
                if (cls.contains("BottomNavigationView")) continue;
                if (child instanceof ViewGroup) {
                    ViewGroup vg = (ViewGroup) child;
                    try {
                        Drawable bg = vg.getBackground();
                        if (bg instanceof android.graphics.drawable.ColorDrawable) {
                            vg.setBackgroundColor(0x00000000);
                            flog("makeTransparent: cleared root bg in " + cls);
                        }
                    } catch (Exception e) { flog("makeTransparent: child bg clear failed: " + e); }
                    // Only go one level deep, do not touch nested cards
                }
            }
        } catch (Exception e) { flog("ERROR makeTransparent failed: " + e); }
    }

    private String bgDesc(android.graphics.drawable.Drawable bg) {
        if (bg == null) return "null";
        String cls = bg.getClass().getSimpleName();
        if (bg instanceof android.graphics.drawable.ColorDrawable) {
            int c = ((android.graphics.drawable.ColorDrawable) bg).getColor();
            return cls + "(color=#" + Integer.toHexString(c) + ")";
        }
        return cls;
    }
}