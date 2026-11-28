package com.fongmi.android.tv.ui.lab;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.fongmi.android.tv.R;

/**
 * 实验室深底弹窗工具箱（照设计稿 a2-dialogs 五张逐值实现）：
 * 遮罩 rgba(0,0,0,.40)；面板 rgba(26,23,20,.97)、圆角 26dp、内边距 32/28；
 * 标题 22sp #f7f4ee；选项独立卡 rgba(255,255,255,.08)、圆角 16dp；
 * 报错字 #ffa49a；黄钮 #F2B33D＋#171310 字。
 * 实验室所有弹窗（导入三选一/安装二选一/安装中/报错/确认/运行中列表）一律走这里，
 * 不许再用系统白底 AlertDialog。
 */
public final class LabInstallDialog {

    private LabInstallDialog() {
    }

    private static int dp(Activity a, int v) {
        return LabSkin.dp(a, v);
    }

    /** 基础深底 Dialog：透明窗＋居中面板 */
    private static Dialog base(Activity a) {
        Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window w = d.getWindow();
        if (w != null) {
            // 进出统一口径：淡入淡出 200ms（与 BaseAlertDialog 基类同一套 HkDialogFade）
            w.setWindowAnimations(R.style.HkDialogFade);
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setDimAmount(0.40f);
            WindowManager.LayoutParams lp = w.getAttributes();
            // 窗宽钉死 296dp（W4 件8）：原 MATCH_PARENT 满宽＋面板左右各 32dp 边距，
            // 360dp 基准屏下面板实宽＝360−32×2＝296，取整钉死；窗宽同钉 296、
            // 面板边距随之归零（见 panel()），360 屏下视觉位置一字不变（仍左右各留 32）。
            // 高不在此处定：内容随各框构成不同，在 showSafe() 里 show 前按终宽实测写死。
            lp.width = dp(a, 296);
            lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            lp.gravity = Gravity.CENTER;
            w.setAttributes(lp);
        }
        d.setCanceledOnTouchOutside(true);
        return d;
    }

    /** 面板本体 */
    private static LinearLayout panel(Activity a) {
        LinearLayout p = new LinearLayout(a);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setBackground(LabSkin.subai() ? LabSkin.panelSubai(a) : LabSkin.dialogPanel(a));
        p.setPadding(dp(a, 32), dp(a, 32), dp(a, 32), dp(a, 28));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        // 原左右各 32dp 边距已并入窗宽钉死（窗宽 296＝原面板实宽，见 base()），
        // 面板改满窗宽、边距归零，面板本体宽与内边距一字不变。
        lp.setMargins(0, 0, 0, 0);
        p.setLayoutParams(lp);
        return p;
    }

    private static TextView titleTv(Activity a, String text) {
        TextView t = new TextView(a);
        t.setText(text);
        // 字号按皮分流（第五轮修复件 3）：素白＝稿值 15、磨砂＝基线 22。前批把稿值
        // 无分皮写死、串进磨砂，违磨砂冻结；本工厂是全族共用件（安装/确认/选项/
        // 变量/运行各框），分流在此一处全族收口。
        t.setTextSize(LabSkin.subai() ? 15 : 22);
        t.getPaint().setFakeBoldText(true);
        t.setTextColor(LabSkin.subai() ? LabSkin.INK : LabSkin.TEXT_ON_DARK);
        return t;
    }

    /** 选项卡：独立一张，有间距 */
    private static TextView optionTv(Activity a, String text) {
        TextView o = new TextView(a);
        o.setText(text);
        // 字号按皮分流（同 titleTv 注）：素白＝稿值 12.5、磨砂＝基线 20
        o.setTextSize(LabSkin.subai() ? 12.5f : 20);
        o.getPaint().setFakeBoldText(true);
        o.setTextColor(LabSkin.subai() ? LabSkin.INK : LabSkin.TEXT_ON_DARK);
        o.setBackground(LabSkin.subai() ? LabSkin.flatBtnSubai(a) : LabSkin.dialogOption(a));
        o.setPadding(dp(a, 24), dp(a, 21), dp(a, 24), dp(a, 21));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(a, 15);
        o.setLayoutParams(lp);
        o.setClickable(true);
        o.setFocusable(true);
        return o;
    }

    private static TextView yellowBtn(Activity a, String text) {
        TextView b = new TextView(a);
        b.setText(text);
        // 字号按皮分流（同 titleTv 注）：素白＝稿值 13、磨砂＝基线 19
        b.setTextSize(LabSkin.subai() ? 13 : 19);
        b.getPaint().setFakeBoldText(true);
        b.setGravity(Gravity.CENTER);
        b.setTextColor(LabSkin.subai() ? 0xFF2A1E05 : LabSkin.ON_YELLOW);
        b.setBackground(LabSkin.subai() ? LabSkin.goldBtnSubai(a) : LabSkin.buttonYellow(a));
        b.setPadding(0, dp(a, 15), 0, dp(a, 15));
        b.setClickable(true);
        b.setFocusable(true);
        return b;
    }

    private static TextView neutralBtn(Activity a, String text) {
        TextView b = new TextView(a);
        b.setText(text);
        // 字号按皮分流（同 titleTv 注）：素白＝稿值 13、磨砂＝基线 19
        b.setTextSize(LabSkin.subai() ? 13 : 19);
        b.getPaint().setFakeBoldText(true);
        b.setGravity(Gravity.CENTER);
        b.setTextColor(LabSkin.subai() ? LabSkin.INK : LabSkin.TEXT_ON_DARK);
        b.setBackground(LabSkin.subai() ? LabSkin.flatBtnSubai(a) : LabSkin.dialogNeutral(a));
        b.setPadding(0, dp(a, 15), 0, dp(a, 15));
        b.setClickable(true);
        b.setFocusable(true);
        return b;
    }

    /**
     * 全族唯一出口：尺寸在 show() 之前落定（W4 件8），首帧即终态。
     * 宽钉死 296dp（见 base()）；高按终宽实测窗面后写死——构成＝wrap 上下垫 40×2
     * ＋面板上下垫 32/28＋各框内容实测（选择框＝标题＋选项排、确认框＝标题＋说明＋钮排、
     * 安装中＝标题＋进度条＋百分比＋状态行＋取消钮、表单/运行中＝标题＋滚动内容＋钮排，
     * 三框共用同一落法、内容不同实测值各自随内容定）；实测超上限（屏高减上下各 48dp）
     * 钉死为上限，滚动内容（变量表单/运行中列表）在框内滚。
     * LabRunningDialog（走 showView）、LabVarDialog（走 showForm/showChoice）与
     * 本类各框共用 base()/panel()/showSafe() 这一套，没有第二套窗尺寸落法。
     */
    private static void showSafe(Activity a, Dialog d) {
        if (a == null || a.isFinishing() || a.isDestroyed()) return;
        Window w = d.getWindow();
        if (w != null) {
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.width = dp(a, 296);
            View decor = w.getDecorView();
            if (decor != null) {
                decor.measure(View.MeasureSpec.makeMeasureSpec(lp.width, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                int cap = a.getResources().getDisplayMetrics().heightPixels - dp(a, 96);
                if (decor.getMeasuredHeight() > 0) lp.height = Math.min(decor.getMeasuredHeight(), cap);
            }
            lp.gravity = Gravity.CENTER;
            w.setAttributes(lp);
        }
        try {
            d.show();
        } catch (Exception ignored) {
        }
    }

    /**
     * 长内容封顶滚动承接（2026-11-24 换态口径，全族同一落法）：会换态的框
     * （报错长文案／多选项／长说明）不许靠窗高单值钉死把第二态裁掉——内容先按
     * 面板内宽（窗宽 296－面板左右垫 32×2＝232dp）实测，未超封顶按原高出，
     * 超了把滚动区钉到封顶高、超出部分在区内滚；滚动区之外的件（钮行等）
     * 恒留在框内。capPx 由各调用点按「窗高总账－本区之外的固定件」算好传入。
     */
    private static ScrollView capScroll(Activity a, View content, int capPx) {
        ScrollView sv = new ScrollView(a);
        content.measure(View.MeasureSpec.makeMeasureSpec(dp(a, 232), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        // 内容件在滚动区里必须按 WRAP_CONTENT 高承接（ScrollView 子件的正形），
        // 否则被当满高件、滚动行程为零，长内容滚不动。
        content.setLayoutParams(new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        int h = content.getMeasuredHeight();
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                h > capPx ? capPx : ViewGroup.LayoutParams.WRAP_CONTENT);
        sv.setLayoutParams(lp);
        sv.addView(content);
        return sv;
    }

    // ---------------- 三选一 / 二选一 ----------------

    public interface PickCallback {
        void onPick(int which);
    }

    /** 导入三选一 / 安装二选一：深底＋选项横排（潇洒哥定：竖排布局违和，一律横着） */
    public static void showChoice(Activity a, String title, String[] options, PickCallback cb) {
        Dialog d = base(a);
        LinearLayout p = panel(a);
        p.addView(titleTv(a, title));
        if (options.length > 3) {
            // 选项太多横排挤到看不清（如变量取值），仍走竖排；选项区封顶内滚
            // （换态口径）：封顶＝窗高上限（屏高－96）－框外垫 40×2－面板垫 32/28
            // －标题行约 22，选项再多也在区内滚到点得到，不许撑出窗外裁掉尾项。
            LinearLayout col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            for (int i = 0; i < options.length; i++) {
                final int which = i;
                TextView o = optionTv(a, options[i]);
                o.setOnClickListener(v -> {
                    d.dismiss();
                    cb.onPick(which);
                });
                col.addView(o);
            }
            int cap = a.getResources().getDisplayMetrics().heightPixels - dp(a, 258);
            if (cap < dp(a, 120)) cap = dp(a, 120);
            p.addView(capScroll(a, col, cap));
            d.setContentView(wrap(a, p));
            showSafe(a, d);
            return;
        }
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(a, 18);
        row.setLayoutParams(rlp);
        for (int i = 0; i < options.length; i++) {
            final int which = i;
            TextView o = optionTv(a, options[i]);
            o.setGravity(Gravity.CENTER);
            o.setPadding(dp(a, 8), dp(a, 21), dp(a, 8), dp(a, 21));
            LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            if (i > 0) olp.leftMargin = dp(a, 12);
            o.setLayoutParams(olp);
            o.setOnClickListener(v -> {
                d.dismiss();
                cb.onPick(which);
            });
            row.addView(o);
        }
        p.addView(row);
        d.setContentView(wrap(a, p));
        showSafe(a, d);
    }

    // ---------------- 确认 ----------------

    /** 卸载确认等：标题＋人话说明＋黄钮确认/中性取消 */
    public static void showConfirm(Activity a, String title, String message, String okText, Runnable onOk) {
        Dialog d = base(a);
        LinearLayout p = panel(a);
        p.addView(titleTv(a, title));
        TextView m = new TextView(a);
        m.setText(message);
        // 字号按皮分流（同 titleTv 注）：素白＝稿值 12.5、磨砂＝基线 17
        m.setTextSize(LabSkin.subai() ? 12.5f : 17);
        m.setTextColor(LabSkin.subai() ? LabSkin.INK2 : LabSkin.TEXT_ON_DARK_DIM);
        m.setLineSpacing(0, 1.5f);
        // 说明区封顶内滚（换态口径）：封顶＝屏高－96（窗上限）－框外垫 40×2
        // －面板垫 32/28－标题行约 22－说明上距 18－钮行（上距 24＋钮高约 48），
        // 长说明在区内滚、确认钮恒钉框底，不许长文案把钮行顶出框外。
        int msgCap = a.getResources().getDisplayMetrics().heightPixels - dp(a, 348);
        if (msgCap < dp(a, 60)) msgCap = dp(a, 60);
        ScrollView msgScroll = capScroll(a, m, msgCap);
        LinearLayout.LayoutParams mlp = (LinearLayout.LayoutParams) msgScroll.getLayoutParams();
        mlp.topMargin = dp(a, 18);
        msgScroll.setLayoutParams(mlp);
        p.addView(msgScroll);

        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(a, 24);
        row.setLayoutParams(rlp);
        TextView ok = yellowBtn(a, okText);
        ok.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        ok.setOnClickListener(v -> {
            d.dismiss();
            onOk.run();
        });
        TextView cancel = neutralBtn(a, "算了");
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        clp.leftMargin = dp(a, 12);
        cancel.setLayoutParams(clp);
        cancel.setOnClickListener(v -> d.dismiss());
        row.addView(ok);
        row.addView(cancel);
        p.addView(row);
        d.setContentView(wrap(a, p));
        showSafe(a, d);
    }

    // ---------------- 自定义内容（二维码等） ----------------

    /** 标题＋任意 View，深底；返回句柄，调用方可按需关掉重开 */
    public static Dialog showView(Activity a, String title, View content, String dismissText) {
        Dialog d = base(a);
        LinearLayout p = panel(a);
        p.addView(titleTv(a, title));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(a, 18);
        clp.gravity = Gravity.CENTER_HORIZONTAL;
        content.setLayoutParams(clp);
        p.addView(content);
        TextView ok = neutralBtn(a, dismissText == null ? "知道了" : dismissText);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = dp(a, 20);
        ok.setLayoutParams(blp);
        ok.setOnClickListener(v -> d.dismiss());
        p.addView(ok);
        d.setContentView(wrap(a, p));
        showSafe(a, d);
        return d;
    }

    // ---------------- 安装中 / 报错 ----------------

    /** 安装中弹窗句柄（照稿 04）：标题＋黄进度条＋「第 N 片 / 共 M 片 · P%」＋状态行 */
    public static final class Installing {
        private final Activity a;
        private final Dialog d;
        private final LinearLayout p;
        private View fill;
        private TextView pct;
        private TextView status;
        private TextView cancelBtn;
        private Runnable onCancel;
        private boolean cancelling;
        private boolean dead;

        private Installing(Activity a, Dialog d, LinearLayout p) {
            this.a = a;
            this.d = d;
            this.p = p;
        }

        /**
         * 挂取消钮：不挂就不露钮（没有取消去处的弹窗不许摆死钮）。
         * 点钮后冻结进度刷新、状态行转「正在取消…」，真正关弹窗等取消收口回调用 cancelled()。
         */
        public void setOnCancel(Runnable r) {
            onCancel = r;
            a.runOnUiThread(() -> {
                if (cancelBtn != null) {
                    cancelBtn.setVisibility(r == null ? View.GONE : View.VISIBLE);
                }
            });
        }

        /** 取消已收口：直接关弹窗（与 ok() 同形），后续提示由调用方 Notify */
        public void cancelled() {
            dead = true;
            a.runOnUiThread(() -> {
                try {
                    d.dismiss();
                } catch (Exception ignored) {
                }
            });
        }

        /** 进度：pctLine 如「第 5 片 / 共 7 片 · 63%」，statusLine 如「正在下载第 5 片…」 */
        public void progress(String pctLine, String statusLine) {
            if (dead || cancelling) return;
            a.runOnUiThread(() -> {
                if (pct != null && pctLine != null) pct.setText(pctLine);
                if (status != null && statusLine != null) status.setText(statusLine);
                if (fill != null && pctLine != null) {
                    java.util.regex.Matcher m = java.util.regex.Pattern
                            .compile("·\\s*(\\d+)\\s*%").matcher(pctLine);
                    if (m.find()) {
                        try {
                            float w = Math.max(0.01f, Math.min(1f,
                                    Integer.parseInt(m.group(1)) / 100f));
                            LinearLayout.LayoutParams lp =
                                    (LinearLayout.LayoutParams) fill.getLayoutParams();
                            lp.weight = w;
                            fill.setLayoutParams(lp);
                        } catch (Exception ignored) {
                        }
                    }
                }
            });
        }

        /** 不定进度（准备/解压阶段） */
        public void busy(String statusLine) {
            progress(null, statusLine);
        }

        /** 成功：直接关掉 */
        public void ok() {
            dead = true;
            a.runOnUiThread(() -> {
                try {
                    d.dismiss();
                } catch (Exception ignored) {
                }
            });
        }

        /**
         * 失败：切报错态（照稿 05）——浅红人话＋「再试一次」/「算了」。
         * 再试一次：先回忙态，调 retry() 重跑整段。
         */
        public void error(String reason, Runnable retry) {
            if (dead) return;
            a.runOnUiThread(() -> {
                // 失败已是终态：恢复可关（返回键/点外），不再锁着弹窗
                d.setCancelable(true);
                d.setCanceledOnTouchOutside(true);
                p.removeAllViews();
                TextView err = new TextView(a);
                err.setText(reason == null || reason.isEmpty() ? "没装上" : reason);
                err.setTextSize(LabSkin.subai() ? 12.5f : 20);
                err.getPaint().setFakeBoldText(true);
                err.setTextColor(LabSkin.subai() ? LabSkin.DANGER : LabSkin.RED_ON_DARK);
                err.setLineSpacing(0, 1.6f);
                // 报错面封顶内滚（换态口径）：窗高保持打开态（进度态实测）钉值不
                // 重测，文案区封顶＝窗高－框外垫 40×2－面板垫 32/28－钮行（上距
                // 24＋钮高约 48）；长报错在区内滚，钮行钉在框底恒可见，不许
                // 第二态把钮裁出框外（前批留裁的那件在此收口）。
                int winH = 0;
                Window ew = d.getWindow();
                if (ew != null) winH = ew.getAttributes().height;
                int errCap = (winH > 0 ? winH
                        : a.getResources().getDisplayMetrics().heightPixels - dp(a, 96)) - dp(a, 212);
                if (errCap < dp(a, 60)) errCap = dp(a, 60);
                p.addView(capScroll(a, err, errCap));

                LinearLayout row = new LinearLayout(a);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.topMargin = dp(a, 24);
                row.setLayoutParams(rlp);
                TextView again = yellowBtn(a, "再试一次");
                again.setLayoutParams(new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                again.setOnClickListener(v -> {
                    // 重跑即回到安装中：重新锁住，关窗只能走「取消安装」钮
                    d.setCancelable(false);
                    d.setCanceledOnTouchOutside(false);
                    buildProgress(a, p, this);
                    if (retry != null) retry.run();
                });
                TextView cancel = neutralBtn(a, "算了");
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
                clp.leftMargin = dp(a, 12);
                cancel.setLayoutParams(clp);
                cancel.setOnClickListener(v -> {
                    dead = true;
                    d.dismiss();
                });
                row.addView(again);
                row.addView(cancel);
                p.addView(row);
            });
        }
    }

    private static void buildProgress(Activity a, LinearLayout p, Installing h) {
        p.removeAllViews();
        p.addView(titleTv(a, (String) p.getTag()));
        // 进度条：外层轨道＋内层黄 fill（权重实现百分比宽度）
        LinearLayout bar = new LinearLayout(a);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackground(LabSkin.subai() ? LabSkin.trackSubai(a) : LabSkin.progressTrack(a));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(a, 13));
        blp.topMargin = dp(a, 22);
        bar.setLayoutParams(blp);
        View fill = new View(a);
        // 填充色按皮分流（第五轮修复件 4）：素白＝稿金 #B8862E、磨砂＝原点缀黄；
        // 前批轨道分了皮、填充没分，素白下仍是磨砂黄
        fill.setBackground(LabSkin.subai() ? LabSkin.progressFillSubai(a) : LabSkin.progressFill(a));
        fill.setLayoutParams(new LinearLayout.LayoutParams(0, dp(a, 13), 0.01f));
        bar.addView(fill);
        p.addView(bar);
        h.fill = fill;

        TextView pct = new TextView(a);
        pct.setTextSize(LabSkin.subai() ? 13 : 19);
        pct.getPaint().setFakeBoldText(true);
        pct.setTextColor(LabSkin.subai() ? LabSkin.INK : LabSkin.TEXT_ON_DARK);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.topMargin = dp(a, 14);
        pct.setLayoutParams(plp);
        p.addView(pct);
        h.pct = pct;

        TextView status = new TextView(a);
        status.setTextSize(LabSkin.subai() ? 12.5f : 17);
        status.setTextColor(LabSkin.subai() ? LabSkin.INK2 : LabSkin.TEXT_ON_DARK_DIM);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(a, 9);
        status.setLayoutParams(slp);
        p.addView(status);
        h.status = status;

        // 取消钮：照「算了」的中性钮样式；没挂取消处理就不露面
        TextView cancel = neutralBtn(a, "取消安装");
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(a, 20);
        cancel.setLayoutParams(clp);
        cancel.setVisibility(h.onCancel == null ? View.GONE : View.VISIBLE);
        cancel.setOnClickListener(v -> {
            if (h.cancelling || h.dead) return;
            h.cancelling = true;
            cancel.setEnabled(false);
            if (h.status != null) h.status.setText("正在取消…");
            if (h.onCancel != null) h.onCancel.run();
        });
        p.addView(cancel);
        h.cancelBtn = cancel;
    }

    /** 安装中弹窗：title 如「正在安装 Node 环境」。进度百分比由调用方在回调里算好传进来。 */
    public static Installing showInstalling(Activity a, String title) {
        Dialog d = base(a);
        // 安装进行中不可取消：返回键/点外都关不掉，要停只能点「取消安装」走取消链，
        // 免得弹窗关了任务还在后台跑、关后无取消入口、失败终态也没处显示；
        // 失败终态在 error() 里恢复可关，成功/取消终态直接关窗
        d.setCancelable(false);
        d.setCanceledOnTouchOutside(false);
        LinearLayout p = panel(a);
        p.setTag(title);
        Installing h = new Installing(a, d, p);
        buildProgress(a, p, h);
        d.setContentView(wrap(a, p));
        showSafe(a, d);
        return h;
    }

    // ---------------- 表单（带校验的输入弹窗） ----------------

    /** 表单确认回调：返回 true 才关弹窗（校验不过返回 false，弹窗留着） */
    public interface FormCallback {
        boolean onOk();
    }

    /**
     * 表单弹窗：标题＋自定义内容＋可选红色危险行＋「黄ok/算了」双钮。
     * dangerText 为空不放危险行；危险行点后直接关弹窗再跑 onDanger。
     */
    public static Dialog showForm(Activity a, String title, View content,
                                  String okText, FormCallback onOk,
                                  String dangerText, Runnable onDanger) {
        Dialog d = base(a);
        LinearLayout p = panel(a);
        p.addView(titleTv(a, title));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(a, 18);
        content.setLayoutParams(clp);
        p.addView(content);
        if (dangerText != null && !dangerText.isEmpty()) {
            TextView danger = new TextView(a);
            danger.setText(dangerText);
            danger.setTextSize(LabSkin.subai() ? 11 : 16); // 素白值：fix3 映射表（22→15/20→12.5/19→13/17→12.5）无 16，按同表比例均值 0.68 推定 16×0.68≈11
            danger.getPaint().setFakeBoldText(true);
            danger.setGravity(Gravity.CENTER);
            danger.setTextColor(LabSkin.subai() ? LabSkin.DANGER : LabSkin.RED_ON_DARK);
            danger.setPadding(0, dp(a, 10), 0, dp(a, 10));
            danger.setClickable(true);
            danger.setFocusable(true);
            danger.setOnClickListener(v -> {
                d.dismiss();
                if (onDanger != null) onDanger.run();
            });
            p.addView(danger);
        }
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(a, 22);
        row.setLayoutParams(rlp);
        TextView ok = yellowBtn(a, okText == null ? "保存" : okText);
        ok.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        ok.setOnClickListener(v -> {
            boolean close = true;
            try {
                if (onOk != null) close = onOk.onOk();
            } catch (Exception e) {
                close = false;
            }
            if (close) d.dismiss();
        });
        TextView cancel = neutralBtn(a, "算了");
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        nlp.leftMargin = dp(a, 12);
        cancel.setLayoutParams(nlp);
        cancel.setOnClickListener(v -> d.dismiss());
        row.addView(ok);
        row.addView(cancel);
        p.addView(row);
        d.setContentView(wrap(a, p));
        showSafe(a, d);
        return d;
    }

    /** 深底输入框（稿 02）：深底＋浅字＋占位 #a8a29a，看得清 */
    public static android.widget.EditText darkEdit(Activity a, String hint, String value) {
        android.widget.EditText et = new android.widget.EditText(a);
        et.setHint(hint);
        et.setText(value == null ? "" : value);
        et.setTextSize(LabSkin.subai() ? 13 : 16); // 素白值＝新稿实验室节 .dinput 字号 13（稿面真值，代原 0.68 比例推定 11）；磨砂 16 不动
        et.setTextColor(LabSkin.subai() ? LabSkin.INK : LabSkin.TEXT_ON_DARK);
        et.setHintTextColor(LabSkin.subai() ? LabSkin.INK3 : LabSkin.HINT_ON_DARK);
        et.setBackground(LabSkin.subai() ? LabSkin.inputSubai(a) : LabSkin.darkInput(a));
        int h = dp(a, 12), w = dp(a, 16);
        et.setPadding(w, h, w, h);
        return et;
    }

    /** 把分片进度文案「正在下载（3/8）…」翻成稿式「第 3 片 / 共 8 片 · 37%」 */
    public static String shardLine(String progressText) {        if (progressText == null) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("（(\\d+)/(\\d+)）").matcher(progressText);
        if (!m.find()) return null;
        try {
            int done = Integer.parseInt(m.group(1));
            int total = Integer.parseInt(m.group(2));
            int pct = total <= 0 ? 0 : Math.min(99, done * 100 / total);
            return "第 " + done + " 片 / 共 " + total + " 片 · " + pct + "%";
        } catch (Exception e) {
            return null;
        }
    }

    private static View wrap(Activity a, LinearLayout p) {
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(0, dp(a, 40), 0, dp(a, 40));
        root.addView(p);
        return root;
    }
}
