package com.fongmi.android.tv.ui.lab;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;
import androidx.appcompat.app.AppCompatActivity;

import com.fongmi.android.tv.R;
import com.xingchen.tv.theme.SkinSwap;

/**
 * 实验室 UI 设计语言：跟星辰主 App 同款卡面（抄自设置页 xc_setcard_v2，
 * drawable 实际取值：底 #57FFFFFF、描边 1dp #61FFFFFF、圆角 10dp）。
 * 字色照设置页 activity_xingchen_settings 实际取值：主 #0C0E12、次 #101216、淡 #1B2431。
 * 页面底跟星辰全局壁纸走（ThemeManager 给窗口铺壁纸，实验室页内容根透明；
 * 壁纸没贴上前的兜底底色见 Theme.XingChen.LabPage 的 windowBackground）。
 * 独立成套，不依赖其它模块的皮肤。布局/条目/顺序一律不动，只出皮。
 */
public final class LabSkin {

    /** 点缀黄（只做按钮底） */
    public static final int YELLOW = 0xFFF2B33D;
    /** 主字（标题/名称）#0C0E12 —— 星辰设置页同款 */
    public static final int TEXT_MAIN = 0xFF0C0E12;
    /** 正文 #101216 —— 星辰设置页同款 */
    public static final int TEXT_BODY = 0xFF101216;
    /** 次字 #1B2431 —— 星辰设置页同款 */
    public static final int TEXT_SUB = 0xFF1B2431;
    /** 暗字：次字 70% 透明（white_70 同理的派生） */
    public static final int TEXT_DIM = 0xB31B2431;
    /** 绿字（运行中/已装）#1E7A4C */
    public static final int GREEN = 0xFF1E7A4C;
    /** 绿点 #22B45E */
    public static final int GREEN_DOT = 0xFF22B45E;
    /** 出错红 #E5484D —— 星辰主 App 弹窗/布局同款红，深卡上可读 */
    public static final int RED = 0xFFE5484D;
    /** 琥珀字（状态/进度文案）#9A6206 —— 浅底对比 4.9，看得清的深琥珀 */
    public static final int AMBER = 0xFF9A6206;
    /** 黄钮上的字 #171310 */
    public static final int ON_YELLOW = 0xFF171310;
    /** 深底上的主字 #f7f4ee（稿 a2-dialogs .pt/.opt） */
    public static final int TEXT_ON_DARK = 0xFFF7F4EE;
    /** 深底上的次字 #cfc9bd（稿 .status） */
    public static final int TEXT_ON_DARK_DIM = 0xFFCFC9BD;
    /** 深底输入框占位字 #a8a29a（稿 02 占位色） */
    public static final int HINT_ON_DARK = 0xFFA8A29A;
    /** 深底上的报错红 #ffa49a（稿 .err，报错字跟底拉开对比） */
    public static final int RED_ON_DARK = 0xFFFFA49A;
    /** 壁纸上的标题字 #16181d（稿 h1） */
    public static final int WALL_TITLE = 0xFF16181D;
    /** 壁纸上的副行字 #4a4d54（稿 .sub） */
    public static final int WALL_SUB = 0xFF4A4D54;
    /** 壁纸上的弱字 #3c3f46（稿 .autorun） */
    public static final int WALL_DIM = 0xFF3C3F46;
    /** 金色环境签 #a86e08（稿 .envtag） */
    public static final int GOLD_TAG = 0xFFA86E08;
    /** 运行中绿字 #35d884（稿 .chip.run） */
    public static final int GREEN_ON_DARK = 0xFF35D884;
    /** 运行中计数黄 #f0c040（稿 .pill .n） */
    public static final int COUNT_YELLOW = 0xFFF0C040;

    public interface BoolConsumer {
        void accept(boolean on);
    }

    /** 壁纸上的字：加浅色光晕，深浅壁纸都看得清（稿 h1 text-shadow） */
    public static void halo(android.widget.TextView t) {
        t.setShadowLayer(14, 0, 2, 0x73FFFFFF);
    }

    /** 深玻璃格（稿 .tile）：深渐变＋1dp 浅描边＋16dp 圆角 */
    public static GradientDrawable glassDark(Context c) {
        GradientDrawable d = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xCC26201A, 0xC7181410});
        d.setCornerRadius(dp(c, 16));
        d.setStroke(dp(c, 1), 0x24FFFFFF);
        return d;
    }

    /** 深底弹窗面板（稿 .panel）：rgba(26,23,20,.97)、圆角 26dp */
    public static GradientDrawable dialogPanel(Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0xF71A1714);
        d.setCornerRadius(dp(c, 26));
        d.setStroke(dp(c, 1), 0x24FFFFFF);
        return d;
    }

    /** 弹窗选项卡（稿 .opt）：独立一张 */
    public static GradientDrawable dialogOption(Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0x14FFFFFF);
        d.setCornerRadius(dp(c, 16));
        d.setStroke(dp(c, 1), 0x12FFFFFF);
        return d;
    }

    /** 弹窗中性钮（稿 .btn-n） */
    public static GradientDrawable dialogNeutral(Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0x1AFFFFFF);
        d.setCornerRadius(dp(c, 18));
        return d;
    }

    /** 进度轨道（稿 .track） */
    public static GradientDrawable progressTrack(Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0x24FFFFFF);
        d.setCornerRadius(dp(c, 999));
        return d;
    }

    /** 进度黄条（稿 .fill） */
    public static GradientDrawable progressFill(Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(YELLOW);
        d.setCornerRadius(dp(c, 999));
        return d;
    }

    /** 状态徽：运行中（稿 .chip.run） */
    public static GradientDrawable chipRun(Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0x292FD47E);
        d.setCornerRadius(dp(c, 999));
        d.setStroke(dp(c, 1), 0x5935D884);
        return d;
    }

    /** 状态徽：已停止（稿 .chip.stop） */
    public static GradientDrawable chipStop(Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0x14FFFFFF);
        d.setCornerRadius(dp(c, 999));
        d.setStroke(dp(c, 1), 0x24FFFFFF);
        return d;
    }

    /** 中性小胶囊（稿 .uninstall：卸载钮） */
    public static GradientDrawable capsuleNeutral(Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0x1A18140E);
        d.setCornerRadius(dp(c, 999));
        d.setStroke(dp(c, 1), 0x2E18140E);
        return d;
    }

    /** 黄色小胶囊（稿 env .install：环境名后面的「安装」钮） */
    public static GradientDrawable capsuleYellow(Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(YELLOW);
        d.setCornerRadius(dp(c, 13));
        return d;
    }

    /** 深底大钮（稿 service-detail .bigbtn：「停止/启动」全宽钮，灰底白字） */
    public static GradientDrawable btnBigDark(Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0x1FFFFFFF);
        d.setCornerRadius(dp(c, 15));
        return d;
    }

    /** 运行记录行（稿 service-detail .logrow：深底＋浅描边） */
    public static GradientDrawable logRowDark(Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0x80080C14);
        d.setCornerRadius(dp(c, 14));
        d.setStroke(dp(c, 1), 0x1AFFFFFF);
        return d;
    }

    /** 深底行卡（服务详情页下半区功能行：重启/分享/高级等，稿同语言） */
    public static GradientDrawable rowDark(Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0x14FFFFFF);
        d.setCornerRadius(dp(c, 12));
        d.setStroke(dp(c, 1), 0x12FFFFFF);
        return d;
    }

    /** 深色胶囊钮（稿 .pill：全部停止/运行中） */
    public static GradientDrawable pillDark(Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0xC71E1814);
        d.setCornerRadius(dp(c, 18));
        d.setStroke(dp(c, 1), 0x29FFFFFF);
        return d;
    }

    /** 地址盒（稿 .addr） */
    public static GradientDrawable addrBox(Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0x12FFFFFF);
        d.setCornerRadius(dp(c, 12));
        d.setStroke(dp(c, 1), 0x1AFFFFFF);
        return d;
    }

    /** 深底输入框（稿 02 .box） */
    public static GradientDrawable darkInput(Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0x61000000);
        d.setCornerRadius(dp(c, 14));
        d.setStroke(dp(c, 2), 0x38FFFFFF);
        return d;
    }

    /**
     * 迷你自启开关（稿 .mini）：36×21dp，开态黄底白钮，关态半透明白底。
     * 纯 View 自绘，不用系统 Switch（系统 Switch 在各 ROM 上皮不一）。
     */
    public static View miniSwitch(Context c, boolean on, BoolConsumer cb) {
        final boolean[] state = {on};
        final android.widget.FrameLayout sw = new android.widget.FrameLayout(c);
        int w = dp(c, 36), h = dp(c, 21);
        sw.setLayoutParams(new ViewGroup.LayoutParams(w, h));
        final GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(on ? switchOnColor() : switchOffColor());
        sw.setBackground(bg);
        final View knob = new View(c);
        int ks = dp(c, 16);
        final android.widget.FrameLayout.LayoutParams klp =
                new android.widget.FrameLayout.LayoutParams(ks, ks);
        klp.gravity = android.view.Gravity.CENTER_VERTICAL;
        klp.leftMargin = dp(c, on ? 18 : 3);
        klp.rightMargin = dp(c, on ? 3 : 18);
        knob.setLayoutParams(klp);
        GradientDrawable kd = new GradientDrawable();
        kd.setShape(GradientDrawable.OVAL);
        kd.setColor(0xFFFFFFFF);
        knob.setBackground(kd);
        sw.addView(knob);
        sw.setClickable(true);
        sw.setFocusable(true);
        sw.setOnClickListener(v -> {
            state[0] = !state[0];
            bg.setColor(state[0] ? switchOnColor() : switchOffColor());
            android.widget.FrameLayout.LayoutParams p =
                    (android.widget.FrameLayout.LayoutParams) knob.getLayoutParams();
            p.leftMargin = dp(c, state[0] ? 18 : 3);
            p.rightMargin = dp(c, state[0] ? 3 : 18);
            knob.setLayoutParams(p);
            if (cb != null) cb.accept(state[0]);
        });
        return sw;
    }


    // ================= 素白支（B 稿 23–31，新主题） =================
    // 分流口径：skin=subai 时各页改走下面这套平铺浅格；非素白（磨砂含任何
    // 非 subai 值）时实验室必须与现行深玻璃逐像素同形——上面既有色板/画法
    // 一字未改，素白只许走本段新增分支与既有中央资源（xc_home_page_bg /
    // xc_bar_face_top / XcPageTitle），不改任何现行值。

    /** 唯一判皮口（与全树同源 SkinSwap.isSubai） */
    public static boolean subai() {
        return SkinSwap.isSubai();
    }

    /** 稿 --ink #191A1D */
    public static final int INK = 0xFF191A1D;
    /** 稿 --ink2 #5F6267 */
    public static final int INK2 = 0xFF5F6267;
    /** 稿 --ink3 #8B8E94 */
    public static final int INK3 = 0xFF8B8E94;
    /** 稿 --gold #B8862E */
    public static final int GOLD = 0xFFB8862E;
    /** 稿 --gold-btn #E9A63B */
    public static final int GOLD_BTN = 0xFFE9A63B;
    /** 稿 --ok #3D8B4F */
    public static final int OK_GREEN = 0xFF3D8B4F;
    /** 稿 --danger #C0392B */
    public static final int DANGER = 0xFFC0392B;
    /** 稿 --line rgba(25,26,29,.09) */
    public static final int LINE = 0x17191A1D;

    private static int switchOnColor() {
        return subai() ? GOLD_BTN : YELLOW;
    }

    private static int switchOffColor() {
        // 稿 .switch 关态 #CFCCC2；磨砂支保持现行 0x2EFFFFFF
        return subai() ? 0xFFCFCCC2 : 0x2EFFFFFF;
    }

    /** 页面底：素白盖中央令牌 xc_home_page_bg（暖柔白三段）；磨砂空转（根透明透壁纸＝现行） */
    public static void pageBg(View root) {
        if (root != null && subai()) root.setBackgroundResource(R.drawable.xc_home_page_bg);
    }

    /**
     * 顶栏亮面：素白给 bar 盖 xc_bar_face_top 并走 SkinSwap.barEatsStatusArea
     * （栏面向上吃状态栏区）。调用前 bar 的顶垫须是不含状态栏高的基线值——
     * barEats 以当前 padding 为基线再加状态栏 inset；磨砂支不调本法、
     * 由各页按现行口径自行加 statusBarHeight。
     * rootTopToBar 不在此调：实验室各页根布局顶垫恒为 0（顶垫本就在 bar 里），
     * 底部让位现行已在内容 padding 里按 navBarHeight 落，再叠 root 底垫会双算。
     */
    public static void barTop(View bar) {
        if (bar == null || !subai()) return;
        bar.setBackgroundResource(R.drawable.xc_bar_face_top);
        SkinSwap.barEatsStatusArea(bar);
    }

    /** 页标题：素白挂 @style/XcPageTitle（20sp/bold/#191A1D，协调裁定）；磨砂空转 */
    public static void titleStyle(android.widget.TextView t) {
        if (t != null && subai()) t.setTextAppearance(R.style.XcPageTitle);
    }

    /** 素白格（稿 .labtile）：rgba(255,255,255,.65)＋1dp --line＋圆角 14dp */
    public static GradientDrawable tileSubai(Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0xA6FFFFFF);
        d.setCornerRadius(dp(c, 14));
        d.setStroke(dp(c, 1), LINE);
        return d;
    }

    /** 素白深胶囊（稿 .pillbtn）：#191A1D 实底＋圆角 999 */
    public static GradientDrawable pillSubai(Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(INK);
        d.setCornerRadius(dp(c, 999));
        return d;
    }

    /** 素白状态徽·运行中（稿 .chip.run）：rgba(61,139,79,.13) 无描边 */
    public static GradientDrawable chipRunSubai(Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0x213D8B4F);
        d.setCornerRadius(dp(c, 999));
        return d;
    }

    /** 素白状态徽·已停止（稿 .chip.stop）：rgba(25,26,29,.07) 无描边 */
    public static GradientDrawable chipStopSubai(Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0x12191A1D);
        d.setCornerRadius(dp(c, 999));
        return d;
    }

    /** 素白中性小胶囊（卸载钮）：rgba(25,26,29,.06)＋1dp rgba(25,26,29,.12) */
    public static GradientDrawable capsuleNeutralSubai(Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0x0F191A1D);
        d.setCornerRadius(dp(c, 999));
        d.setStroke(dp(c, 1), 0x1F191A1D);
        return d;
    }

    /** 素白金胶囊（稿 .capsule.gold）：#E9A63B 实底＋圆角 999，配白字；磨砂支仍走 capsuleYellow＋ON_YELLOW、一字未动 */
    public static GradientDrawable capsuleGoldSubai(Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(GOLD_BTN);
        d.setCornerRadius(dp(c, 999));
        return d;
    }

    /** 素白行面（稿 .utilrow button／高级行）：rgba(25,26,29,.06)＋圆角 10dp */
    public static GradientDrawable rowSubai(Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0x0F191A1D);
        d.setCornerRadius(dp(c, 10));
        return d;
    }

    /** 素白大钮（稿 .bigbtn）：#191A1D 实底＋圆角 12dp */
    public static GradientDrawable bigBtnSubai(Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(INK);
        d.setCornerRadius(dp(c, 12));
        return d;
    }

    /** 素白金钮（稿 .yellowbtn）：#E9A63B 实底＋圆角 12dp */
    public static GradientDrawable goldBtnSubai(Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(GOLD_BTN);
        d.setCornerRadius(dp(c, 12));
        return d;
    }

    /** 素白输入框（稿 .pinput/.dinput）：rgba(25,26,29,.055)＋圆角 10dp */
    public static GradientDrawable inputSubai(Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0x0E191A1D);
        d.setCornerRadius(dp(c, 10));
        return d;
    }

    /** 素白输出区（稿 .term）：rgba(25,26,29,.045)＋圆角 12dp */
    public static GradientDrawable termSubai(Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0x0B191A1D);
        d.setCornerRadius(dp(c, 12));
        return d;
    }

    /** 素白快捷键（稿 .keybar span）：rgba(25,26,29,.06)＋圆角 7dp */
    public static GradientDrawable keySubai(Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0x0F191A1D);
        d.setCornerRadius(dp(c, 7));
        return d;
    }

    /** 素白弹窗面板（稿 .dlg）：金线双框（金框补套批，他令实验室族一并套）——与全树
     * 定式 xc_dlg_frame_subai 同值同叠画：填充 #FEFDFB、外圈 1dp #B9BDC4、衬 2dp、
     * 内贴 1dp 金线 #C6A15B、圆角 16dp（内线 14dp）。全族唯一落点
     * （LabInstallDialog.panel；变量/运行中各框经 showView 同路）。磨砂支
     * dialogPanel 逐值未动，本法只在 subai 支被调用。 */
    public static Drawable panelSubai(Context c) {
        GradientDrawable outer = new GradientDrawable();
        outer.setColor(0xFFFEFDFB);
        outer.setCornerRadius(dp(c, 16));
        outer.setStroke(dp(c, 1), 0xFFB9BDC4);
        GradientDrawable inner = new GradientDrawable();
        inner.setColor(Color.TRANSPARENT);
        inner.setCornerRadius(dp(c, 14));
        inner.setStroke(dp(c, 1), 0xFFC6A15B);
        LayerDrawable layers = new LayerDrawable(new Drawable[]{outer, inner});
        int inset = dp(c, 2);
        layers.setLayerInset(1, inset, inset, inset, inset);
        return layers;
    }

    /** 素白弹窗选项/中性钮（稿 .dbtns button）：rgba(25,26,29,.05)＋圆角 10dp */
    public static GradientDrawable flatBtnSubai(Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0x0D191A1D);
        d.setCornerRadius(dp(c, 10));
        return d;
    }

    /** 素白进度轨道（稿 .pbar2）：rgba(25,26,29,.1) */
    public static GradientDrawable trackSubai(Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0x1A191A1D);
        d.setCornerRadius(dp(c, 999));
        return d;
    }

    /** 素白进度填充（第五轮修复件 4）：稿 --gold #B8862E（GOLD，与素白主题金同值）；
     * 磨砂支仍走 progressFill 的点缀黄 #F2B33D、一字未动 */
    public static GradientDrawable progressFillSubai(Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(GOLD);
        d.setCornerRadius(dp(c, 999));
        return d;
    }

    private LabSkin() {
    }

    public static int dp(Context c, int v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()));
    }

    /** 状态栏融合：透明栏＋深色图标，内容延伸到栏下（跟 App 其它页同一写法，浅色版） */
    public static void edgeToEdge(AppCompatActivity a) {
        EdgeToEdge.enable(a,
                SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            a.getWindow().setStatusBarContrastEnforced(false);
            a.getWindow().setNavigationBarContrastEnforced(false);
        }
    }

    public static int statusBarHeight(Context c) {
        int id = c.getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? c.getResources().getDimensionPixelSize(id) : dp(c, 24);
    }

    public static int navBarHeight(Context c) {
        int id = c.getResources().getIdentifier("navigation_bar_height", "dimen", "android");
        return id > 0 ? c.getResources().getDimensionPixelSize(id) : 0;
    }

    /** 卡面：星辰设置页同款毛玻璃卡（xc_setcard_v2：底 #57FFFFFF、1dp #61FFFFFF 描边、10dp 圆角） */
    public static GradientDrawable cardBackground(Context c, boolean running) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0x57FFFFFF);
        d.setCornerRadius(dp(c, 10));
        d.setStroke(dp(c, 1), running ? 0x804ADE80 : 0x61FFFFFF);
        return d;
    }

    /** 状态徽：灰（未装/已停止） */
    public static GradientDrawable tagGray(Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0x140C0E12); // 深字 8%，浅卡上看得见
        d.setCornerRadius(dp(c, 999));
        return d;
    }

    /** 状态徽：绿（运行中） */
    public static GradientDrawable tagGreen(Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0x334ADE80); // rgba(74,222,128,.20)
        d.setCornerRadius(dp(c, 999));
        return d;
    }

    /** 黄色主钮（只做点缀） */
    public static GradientDrawable buttonYellow(Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(YELLOW);
        d.setCornerRadius(dp(c, 999));
        return d;
    }

    /** 灰色次钮 */
    public static GradientDrawable buttonGray(Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0x140C0E12); // 深字 8%
        d.setCornerRadius(dp(c, 999));
        return d;
    }

    /** 小圆点（运行中） */
    public static GradientDrawable dot(Context c, int color) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        int s = dp(c, 8);
        d.setSize(s, s);
        return d;
    }
}
