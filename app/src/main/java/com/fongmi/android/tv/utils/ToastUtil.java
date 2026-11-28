package com.fongmi.android.tv.utils;

import android.app.Activity;
import android.content.Context;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.coordinatorlayout.widget.CoordinatorLayout;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.ui.minibar.ListenMiniBar;
import com.fongmi.android.tv.ui.minibar.MiniBarHost;
import com.google.android.material.snackbar.Snackbar;

/**
 * 全应用提示统一入口：优先用实底白字的 Snackbar。
 * 他手机上系统 Toast 是浅色透底，盖在亮色画面上字看不清；自定义 Toast 视图在高版本
 * 系统上会被忽略回系统样式，改了也白改，所以不再走 Toast 自定义视图。
 * 没有可用 Activity 时才回落系统 Toast。
 *
 * 宿主口径（2026-11-15，账 app-toast-layer-toastmgr-20261115）：Snackbar 先挂
 * {@link TopPromptWindow} 的顶层窗——136 的抬 Z 只压得住 Activity 窗内的页面内容，
 * 压不过任何 Dialog 窗（XPopup 全屏查看器等）；顶层窗在一切 Dialog 窗之上，
 * 且不依赖 Activity 存活。顶层窗不可用（无悬浮窗权限）时回落原 Activity 内容框
 * 路径（136 形态原样），再不行才回落系统 Toast。
 */
public class ToastUtil {

    private static Snackbar current;

    public static void show(Context context, CharSequence text) {
        show(context, text, Toast.LENGTH_SHORT);
    }

    public static void show(Context context, CharSequence text, int duration) {
        if (context == null || text == null) return;
        if (Looper.myLooper() != Looper.getMainLooper()) {
            App.post(() -> show(context, text, duration));
            return;
        }
        try {
            Activity activity = context instanceof Activity ? (Activity) context : App.activity();
            boolean activityAlive = activity != null && !activity.isFinishing() && !activity.isDestroyed();
            View anchor = null;
            boolean hosted = false;
            FrameLayout hostRoot = TopPromptWindow.hostRoot();
            if (hostRoot != null) {
                anchor = hostRoot;
                hosted = true;
            } else if (activityAlive) {
                anchor = activity.findViewById(android.R.id.content);
            }
            if (anchor != null) {
                if (current != null) current.dismiss();
                int len = duration == Toast.LENGTH_LONG ? Snackbar.LENGTH_LONG : Snackbar.LENGTH_SHORT;
                Snackbar bar = Snackbar.make(anchor, text, len);
                View sbView = bar.getView();
                Resources res = activityAlive ? activity.getResources() : context.getResources();
                float density = res.getDisplayMetrics().density;
                int screenW = res.getDisplayMetrics().widthPixels;
                // 2026-10-22 潇洒哥纠正：提示不许贴底盖 tab 栏、不许满宽大条。
                // 改回老 Toast 的形态：居中小胶囊，字白底深；位置浮在 tab 栏上方（有 tab 栏时按其实高＋底边距＋8dp 缝顶上去，
                // 无 tab 栏时按老 Toast 的 64dp 底边距），不再是贴底满宽大条。
                GradientDrawable pill = new GradientDrawable();
                pill.setColor(Color.parseColor("#FF262626"));
                pill.setCornerRadius(24 * density);
                sbView.setBackground(pill);
                int padH = Math.round(10 * density);
                int padV = Math.round(5 * density);
                sbView.setPadding(padH, padV, padH, padV);
                TextView tv = sbView.findViewById(com.google.android.material.R.id.snackbar_text);
                if (tv != null) {
                    tv.setTextColor(Color.WHITE);
                    tv.setMaxLines(5);
                    tv.setMaxWidth(Math.round(screenW * 0.85f));
                }
                int bottomMargin = Math.round(64 * density);
                if (activityAlive) {
                    int navId = res.getIdentifier("navigation", "id", activity.getPackageName());
                    View tabBar = navId != 0 ? activity.findViewById(navId) : null;
                    // 2026-11-20：重做音乐页的切页栏换了 id（mrTabBar），旧 id 找不到时
                    // 按新 id 认——不许再回落 64dp 平底（音乐首页实测：64dp 只清开切页栏，
                    // 胶囊主体正送进浮空播放条带里被盖住，只剩无字底边露缝，账
                    // music-bar-blackblob-20261120）。旧本体首页的 navigation 路原样不动。
                    boolean redoTab = false;
                    if (tabBar == null) {
                        int mrId = res.getIdentifier("mrTabBar", "id", activity.getPackageName());
                        if (mrId != 0) {
                            tabBar = activity.findViewById(mrId);
                            redoTab = tabBar != null;
                        }
                    }
                    if (tabBar != null && tabBar.getVisibility() == View.VISIBLE) {
                        int tabH = tabBar.getHeight();
                        if (tabH <= 0) {
                            if (redoTab) {
                                tabH = Math.round(60 * density);
                            } else {
                                int dimId = res.getIdentifier("xc_bottombar_height", "dimen", activity.getPackageName());
                                tabH = dimId != 0 ? res.getDimensionPixelSize(dimId) : Math.round(56 * density);
                            }
                        }
                        int tabBottomMargin = 0;
                        ViewGroup.LayoutParams tlp = tabBar.getLayoutParams();
                        if (tlp instanceof ViewGroup.MarginLayoutParams) tabBottomMargin = ((ViewGroup.MarginLayoutParams) tlp).bottomMargin;
                        if (tabBottomMargin <= 0) {
                            if (redoTab) {
                                // 新切页栏的底边距是宿主页按「10dp＋系统导航区」动态写进
                                // LayoutParams 的（padTabBarForNav），还没写时按同口径补齐，
                                // 不许拿旧底栏的 dimen 冒充。
                                tabBottomMargin = navInsetPx(activity) + Math.round(10 * density);
                            } else {
                                int dimId = res.getIdentifier("xc_bottombar_margin_bottom", "dimen", activity.getPackageName());
                                if (dimId != 0) tabBottomMargin = res.getDimensionPixelSize(dimId);
                            }
                        }
                        bottomMargin = tabH + tabBottomMargin + Math.round(8 * density);
                        // 2026-11-20 他亲口：音乐播放器里这种提示往上放，避开播放条与
                        // 切页栏。挂着浮空播放条的页（现行只有音乐首页）在切页栏之上
                        // 再清开条带：切页栏段读宿主与条侧同一份口径（MiniBarHost），
                        // 其上加条的浮空 18dp＋条高 68dp＋8dp 缝。没挂条的页维持上一
                        // 行落点，全应用其它页的存量位置一概不动。
                        if (redoTab && activity instanceof MiniBarHost
                                && ListenMiniBar.isBarShownFor(activity)) {
                            try {
                                int seg = ((MiniBarHost) activity).miniBarBottomExtraPx();
                                bottomMargin = navInsetPx(activity) + seg
                                        + Math.round((18 + 68 + 8) * density);
                            } catch (Throwable ignored) {
                                // 静默可忽略：迷你条附加高度量不到即用缺省底边距：提示位置略有偏差但提示本身照常展示
                            }
                        }
                    }
                }
                ViewGroup.LayoutParams lp = sbView.getLayoutParams();
                if (lp instanceof FrameLayout.LayoutParams) {
                    FrameLayout.LayoutParams flp = (FrameLayout.LayoutParams) lp;
                    flp.width = ViewGroup.LayoutParams.WRAP_CONTENT;
                    flp.gravity = Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM;
                    flp.bottomMargin = bottomMargin;
                    sbView.setLayoutParams(flp);
                } else if (lp instanceof CoordinatorLayout.LayoutParams) {
                    CoordinatorLayout.LayoutParams clp = (CoordinatorLayout.LayoutParams) lp;
                    clp.width = ViewGroup.LayoutParams.WRAP_CONTENT;
                    clp.gravity = Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM;
                    clp.bottomMargin = bottomMargin;
                    sbView.setLayoutParams(clp);
                }
                // 层级钉死（2026-11-14 他亲口：提示必须在当前页面上面）：本条是挂进
                // 宿主 Activity 内容框的普通子 View，无自有窗口、原本不设 Z，
                // 在位与否全靠「最后追加」这一瞬——页面随后加进同框的浮层、
                // 高 elevation 层都能直接盖住它（多页实报被盖住看不见）。
                // 只抬绘制层级，不动位置/底色/字色/时长：translationZ 顶到页面层
                // 达不到的高位（页面 elevation 均为 dp 级小值），抬 Z 后页面内容
                // 无论先后都压不到它；空轮廓防抬 Z 附带投影改了样式。
                // 2026-11-15 补：宿主为顶层窗时本手冗余但无害（窗本身已在最上），
                // 回落 Activity 路径时仍是命根，保留不拆。
                sbView.setOutlineProvider(new android.view.ViewOutlineProvider() {
                    @Override
                    public void getOutline(View view, android.graphics.Outline outline) {
                        outline.setEmpty();
                    }
                });
                sbView.setTranslationZ(4096f);
                if (hosted) {
                    bar.addCallback(new Snackbar.Callback() {
                        @Override
                        public void onDismissed(Snackbar transientBottomBar, int event) {
                            TopPromptWindow.releaseIfIdle();
                        }
                    });
                }
                current = bar;
                bar.show();
                sbView.post(() -> sbView.bringToFront());
                return;
            }
        } catch (Throwable ignored) {
            // 静默可忽略：自绘提示装配失败即走下方系统 Toast 兜底，提示内容不丢
        }
        try {
            // 兜底必须是系统 Toast 原样调用，不许再走 ToastUtil.show，否则自递归
            android.widget.Toast.makeText(context.getApplicationContext(), text, duration).show();
        } catch (Throwable ignored) {
            // 静默可忽略：系统 Toast 也失败时已无更外层出口：本次提示内容为一次性文案，无状态依赖，无法再投递
        }
    }

    /** 当前 Activity 的系统导航区高度（读法与迷你条侧 ListenMiniBar.bottomMargin 同型）。 */
    private static int navInsetPx(Activity activity) {
        try {
            Insets in = ViewCompat.getRootWindowInsets(activity.getWindow().getDecorView())
                    .getInsets(WindowInsetsCompat.Type.navigationBars());
            return in.bottom;
        } catch (Throwable t) {
            return 0;
        }
    }

    public static void dismiss() {
        try {
            if (current != null) current.dismiss();
        } catch (Throwable ignored) {
            // 静默可忽略：提示关闭清理失败无后续依赖：current 随即置空，下次提示重建
        }
        current = null;
    }
}
