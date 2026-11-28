package com.xingchen.tv.theme;

import android.content.res.ColorStateList;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.shape.CornerFamily;
import com.google.android.material.shape.ShapeAppearanceModel;

/**
 * 两套主题的中央闸（2026-11-23 他亲令「两套主题彻底分开」后的定版语义）：
 *   磨砂（skin=mosha）＝老样子整套：175 落码前的全部形态——卡片、磨砂玻璃、
 *     壁纸、老结构、老 ThemeManager 观感；
 *   素白（skin=subai）＝新样子整套：简洁立体、实底浅色、无卡片。
 * 没有第三档。本类每个方法的职责：在素白档落新样子资源；在磨砂档让老样子
 * 原样生效——老样子的资源在各页的老布局／基线值里，磨砂档多为空转（不覆盖
 * 布局自带的基线背景）或显式换回基线资源（如 card 回 xc_setcard_v2）。
 * 结构件（工具栏、底栏、海报框、弹窗形态）的两态分流不在本类，在各页的
 * 双布局／代码分支里（分离图见 worknotes/theme-separation-20261123.md）。
 *
 * 命名规则（新样子专属 drawable）：
 *   xc_home_<面>.xml          新样子面（底栏 xc_home_dock 等）
 *   xc_skin_<面>_subai.xml    新样子卡面（实底白、描边 rgba(25,26,29,.08)）
 *   xc_home_page_bg.xml       新样子页面底（稿 .screen 渐变）
 */
public final class SkinSwap {

    /** 首页右下 FAB 实底（稿 §6）：两皮同为不透明白 #FFFFFFFF（173 的 #B3FFFFFF 半透已摘）。 */
    private static final int FAB_TINT = 0xFFFFFFFF;
    /** 首页右下 FAB 圆角（稿 §6）：圆角方形 12dp。 */
    private static final float FAB_CORNER_DP = 12f;
    /** 首页右下 FAB 加框款圆角（他 2026-11-26 令加金线双框）：取双框定式 11dp，
     *  与 FAB_CORNER_DP 差 1dp，以双框为准（只素白加框款用，磨砂仍 12dp）。 */
    private static final float FAB_TWIN_CORNER_DP = 11f;

    private SkinSwap() {}

    public static boolean isSubai() {
        XingChenTheme theme = ThemeManager.get().getTheme();
        return theme != null && theme.isSubai();
    }

    /** 卡面：素白＝新样子卡面；磨砂＝回 173 基线的老卡面 xc_setcard_v2（多页共用的老玻璃卡本体）。 */
    public static void card(View view) {
        if (view == null) return;
        view.setBackgroundResource(isSubai() ? R.drawable.xc_skin_card_subai : R.drawable.xc_setcard_v2);
    }

    /** 首页底栏框：两皮整套重落（面＋左右浮距＋底浮距＋投影），不许只落一皮。
     *  宿主 Activity 进程内不重建，栏视图是启动时那套皮的布局建的——背景、边距、
     *  投影全是出生布局的自带值；切皮后回来若只补一皮的面，另一皮就串着出生皮的
     *  脸（176 真机实锤：素白出生切回磨砂，栏还是素白的贴底白面；磨砂出生切到
     *  素白，栏底浮距没转、栏下露一条壁纸）。故每次宿主 onResume 在此按当前皮
     *  整套重落，与两套布局的自带值逐项同值：
     *  素白＝xc_home_dock、左右浮距清零、投影清零，并把当前 LayoutParams 原样
     *  重写一遍触发 XcBottomBar 的贴底转换（残留的「浮距＋导航栏高」bottomMargin
     *  当场转成栏内下内边距，不等下一次 insets 派发）；
     *  磨砂＝xc_bottombar_pill、左右浮距 xc_float_margin、底浮距＝
     *  xc_bottombar_margin_bottom＋当前导航栏高（与 HomeActivity.initNavigationInsets
     *  监听同一口径的绝对值，监听后续派发写同值、幂等）、投影 xc_elevation_float。
     *  栏高不在此处落：归出生布局＋WebHomeChromeController 的 navigationBaseHeight
     *  管（两处口径一致，见 home-spin-dig 卷相碰面记录）。 */
    public static void bottomBar(View view) {
        if (view == null) return;
        android.view.ViewGroup.LayoutParams lp = view.getLayoutParams();
        if (isSubai()) {
            view.setBackgroundResource(R.drawable.xc_home_dock);
            view.setElevation(0f);
            if (lp instanceof android.view.ViewGroup.MarginLayoutParams mlp) {
                mlp.setMarginStart(0);
                mlp.setMarginEnd(0);
                view.setLayoutParams(lp);
            }
        } else {
            view.setBackgroundResource(R.drawable.xc_bottombar_pill);
            android.content.res.Resources res = view.getResources();
            view.setElevation(res.getDimension(R.dimen.xc_elevation_float));
            if (lp instanceof android.view.ViewGroup.MarginLayoutParams mlp) {
                int floatMargin = res.getDimensionPixelSize(R.dimen.xc_float_margin);
                mlp.setMarginStart(floatMargin);
                mlp.setMarginEnd(floatMargin);
                int nav = 0;
                androidx.core.view.WindowInsetsCompat insets = androidx.core.view.ViewCompat.getRootWindowInsets(view);
                if (insets != null) nav = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars()).bottom;
                mlp.bottomMargin = res.getDimensionPixelSize(R.dimen.xc_bottombar_margin_bottom) + nav;
                view.setLayoutParams(lp);
            }
        }
    }

    /** 通用页面底（搜索／历史／收藏／直播／播放等页）：素白＝新样子净面渐变；
     *  磨砂＝清底透现行壁纸（老样子本形：这些页基线根底即透明）。基线根底非空
     *  的页走带 moshaBgRes 的重载。首页不走本法，走 pageBackgroundFixed。 */
    public static void pageBackground(View view) {
        pageBackground(view, 0);
    }

    /** 通用页面底（基线根底非空的页）：磨砂档把根底换回基线资源 moshaBgRes（0＝清底）。 */
    public static void pageBackground(View view, int moshaBgRes) {
        if (view == null) return;
        if (isSubai()) view.setBackgroundResource(R.drawable.xc_home_page_bg);
        else if (moshaBgRes != 0) view.setBackgroundResource(moshaBgRes);
        else view.setBackground(null);
    }

    /** 首页页面底：素白（新样子）＝固定浅底 xc_home_page_bg（2026-11-23 他真机
     *  订正：新样子首页不许壁纸透入，整屏铺满另有 HomeActivity 的舞台垫底，只在
     *  素白档落）；磨砂（老样子）＝空转——老首页根底透明、壁纸透入是老样子本形，
     *  根底由 fragment_vod_old 布局自带。 */
    public static void pageBackgroundFixed(View view) {
        if (view == null) return;
        if (isSubai()) view.setBackgroundResource(R.drawable.xc_home_page_bg);
    }

    /** 弹窗框：素白（新样子）＝xc_dlg_frame_subai；磨砂（老样子）＝空转——弹窗的
     *  老框在各自布局的基线根背景里（分离批已逐件还原／双布局），不许覆盖。
     *  前提：每个带本调用的弹窗，其布局根背景已按基线还原（单布局）或已双布局；
     *  未还原的弹窗在磨砂档会残留新框，属分离图点名件、不许在此兜底。 */
    public static void dialogFrame(View view) {
        if (view == null) return;
        if (isSubai()) view.setBackgroundResource(R.drawable.xc_dlg_frame_subai);
    }

    /** 底部表框：素白（新样子）＝xc_dlg_sheet_subai；磨砂（老样子）＝空转（同 dialogFrame 注）。 */
    public static void dialogSheet(View view) {
        if (view == null) return;
        if (isSubai()) view.setBackgroundResource(R.drawable.xc_dlg_sheet_subai);
    }

    /** 系统 ProgressDialog 换自家框形（2026-11-24 金框批）：素白＝窗面换
     *  xc_dlg_frame_subai 金线双框、圈翻金 #B8862E（与搜索框圈色统一口径）、
     *  文案翻墨 #191A1D（照 NodeDialog 窗面换框＋翻墨的同族落法）；磨砂＝空转，
     *  系统原面一字不动。须在 show() 之后调（窗与圈/文案视图出框才存在）。
     *  显隐与进度逻辑不归本法管，调用方原样。 */
    public static void progressFrame(android.app.Dialog dialog) {
        if (dialog == null || !isSubai()) return;
        android.view.Window window = dialog.getWindow();
        if (window != null) window.setBackgroundDrawableResource(R.drawable.xc_dlg_frame_subai);
        android.view.View progress = dialog.findViewById(android.R.id.progress);
        if (progress instanceof android.widget.ProgressBar bar) {
            android.content.res.ColorStateList gold = android.content.res.ColorStateList.valueOf(0xFFB8862E);
            bar.setProgressTintList(gold);
            bar.setIndeterminateTintList(gold);
        }
        android.view.View message = dialog.findViewById(android.R.id.message);
        if (message instanceof android.widget.TextView text) text.setTextColor(0xFF191A1D);
    }

    /** 顶栏面向上连满状态栏区（他 2026-11-23 定版：「让状态栏跟着顶栏颜色」——
     *  状态栏那一条跟顶栏面走、顶栏面一直顶到屏幕最上沿，两条读作同一片；
     *  不许反过来让顶栏去就背景）。机制：bar 的高＋上内边距吃掉顶部真实占用
     *  （状态栏＋刘海横条，取 BaseActivity.topBarInset 同口径），bar 自己的
     *  背景（一张面）随之铺满状态栏区，内容仍落在原高度带内；wrap_content
     *  的 bar 只长内边距（高度随之长）。基线高与基线顶垫在注册时捕获、重复
     *  派发不叠加；视图随皮重建时由各页 initView 对新视图重注册。宿主根的
     *  fits 顶垫须配套摘掉（rootTopToBar），或宿主根本不设 fits（如搜索页）。
     *  吃掉的占用在一次注册内钉稳（只长不缩）：状态栏高在同一窗口配置内是
     *  常量，切后台/最近任务过渡期系统会下发变小的占用值，那不是新配置、
     *  顶栏不跟着缩（2026-11-26 他亲报首页顶栏切后台变窄）；重注册时从零
     *  重钉，新配置自然取新值。 */
    public static void barEatsStatusArea(View bar) {
        if (bar == null) return;
        ViewGroup.LayoutParams lp0 = bar.getLayoutParams();
        final int baseHeight = lp0 != null ? lp0.height : ViewGroup.LayoutParams.WRAP_CONTENT;
        final int basePadTop = bar.getPaddingTop();
        final int padLeft = bar.getPaddingLeft();
        final int padRight = bar.getPaddingRight();
        final int padBottom = bar.getPaddingBottom();
        final int[] pinnedTop = {0};
        ViewCompat.setOnApplyWindowInsetsListener(bar, (v, insets) -> {
            int top = BaseActivity.topBarInset(insets);
            if (top > pinnedTop[0]) pinnedTop[0] = top;
            int eat = pinnedTop[0];
            v.setPadding(padLeft, basePadTop + eat, padRight, padBottom);
            if (baseHeight > 0) {
                ViewGroup.LayoutParams lp = v.getLayoutParams();
                if (lp != null && lp.height != baseHeight + eat) {
                    lp.height = baseHeight + eat;
                    v.setLayoutParams(lp);
                }
            }
            return insets;
        });
        ViewCompat.requestApplyInsets(bar);
    }

    /** 磨砂侧专用：宿主根的 fits 顶垫按代码恢复。搜索页宿主的布局 fits 已为
     *  素白摘掉，磨砂下由本件把系统栏占用原样落成根四边内边距——与
     *  fitsSystemWindows="true" 的平台行为等价：片段整体落回状态栏之下、
     *  状态栏带透出窗口壁纸。磨砂没有顶栏、全壁纸，透带即本形（他
     *  2026-11-23 10:08 亲裁：状态栏批的磨砂连满只撤磨砂侧、素白一字不动）。 */
    public static void rootFitsPadding(View root) {
        if (root == null) return;
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.captionBar());
            v.setPadding(sys.left, sys.top, sys.right, sys.bottom);
            return insets;
        });
        ViewCompat.requestApplyInsets(root);
    }

    /** 与 barEatsStatusArea 配套：宿主根的 fitsSystemWindows 顶垫摘掉（顶垫的
     *  活转给顶栏面），左右与底部垫（导航区让位）照 insets 原样保留。 */
    public static void rootTopToBar(View root) {
        if (root == null) return;
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.captionBar());
            v.setPadding(sys.left, 0, sys.right, sys.bottom);
            return insets;
        });
        ViewCompat.requestApplyInsets(root);
    }

    /** 首页右下钮组：形状两皮同形——圆角方形 12dp（他 2026-11-22 定版、2026-11-23
     *  再钉「两个主题下都是方块」）；tint 按各皮自身口径：素白实底白、磨砂半透白
     *  #B3FFFFFF（173 的 FAB_TINT_MOSHA 原值）。176 分离批曾把磨砂支写成全圆，
     *  注称「173 基线」——173 的 fab() 只落 tint、从不写形状，在机形态一直是
     *  圆角方形，圆形是分离批基线裁定裁错，已按定版改回。 */
    public static void fab(FloatingActionButton fab) {
        if (fab == null) return;
        fab.setBackgroundTintList(ColorStateList.valueOf(isSubai() ? FAB_TINT : 0xB3FFFFFF));
        float corner = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, FAB_CORNER_DP, fab.getResources().getDisplayMetrics());
        ShapeAppearanceModel model = fab.getShapeAppearanceModel().toBuilder()
                .setAllCorners(CornerFamily.ROUNDED, corner)
                .build();
        fab.setShapeAppearanceModel(model);
    }

    /** 首页右下钮组·加框款（他 2026-11-26 亲令「加个框吧」）：先走 fab() 落
     *  两皮基线（tint＋12dp 圆角），素白再叠金线双框——圆角按
     *  FAB_TWIN_CORNER_DP 改 11dp，双环（xc_home_fab_rings）走 foreground
     *  叠画：钮的背景、形状面与 Material 钮影一概不碰，影照旧；磨砂不加环，
     *  并清 foreground 防切皮残环。只供首页三钮（VodFragment）调，
     *  FolderActivity 的筛选钮仍走 fab()。 */
    public static void fabTwin(FloatingActionButton fab) {
        if (fab == null) return;
        fab(fab);
        if (isSubai()) {
            float corner = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, FAB_TWIN_CORNER_DP, fab.getResources().getDisplayMetrics());
            ShapeAppearanceModel model = fab.getShapeAppearanceModel().toBuilder()
                    .setAllCorners(CornerFamily.ROUNDED, corner)
                    .build();
            fab.setShapeAppearanceModel(model);
            fab.setForeground(ContextCompat.getDrawable(fab.getContext(), R.drawable.xc_home_fab_rings));
        } else {
            fab.setForeground(null);
        }
    }
}
