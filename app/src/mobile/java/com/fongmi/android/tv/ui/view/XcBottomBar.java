package com.fongmi.android.tv.ui.view;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AnimationUtils;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.fongmi.android.tv.R;
import com.xingchen.tv.theme.SkinSwap;

import java.util.ArrayList;
import java.util.List;

/**
 * 星辰自家底栏（替代 Material BottomNavigationView）。
 *
 * 换里子的原因：Material 菜单写死最多 6 项（MAX_BOTTOM_TABS 时代加第 7 项必崩，
 * 1.3.53 实锤），实验室与小程序被迫共用一格抢位；自家实现没有项数上限，
 * 页签由注册表（{@link BottomTabs.Spec}）驱动，可见序列恒等于注册顺序，
 * 增减格靠等宽权重均分，不挤压不变形。
 *
 * 形态（他 2026-10-27 20:06 发图改定）：图标在上、文字标签在下，选中格
 * 图标与字一起变高亮色。
 *
 * 两套主题彻底分开（W1）双渲染，量表两态对位（applySkin 按 SkinSwap.isSubai() 切）：
 *   素白（新样子，设计稿「简洁立体」量账 §2＋2026-11-23 定版）：贴底平铺——
 *     图标 26dp、签字 12sp（他 2026-11-23 看图亲点「大一点点」：24/11→26/12）、图标-文字间距 4dp、栏内边距 左8/上6/右8/下6dp（下边距他 2026-11-23 看图亲点 6：175 的 4 太低、10/12/16 又过高，「加一点点就行」）、
 *     签内上下 4dp；选中＝图标暖金 #B8862E（色表 selector_nav）＋字墨
 *     #191A1D＋粗体、未选 ink2 #5F6267（2026-11-23 他令：黄字改黑字，图标金
 *     与字墨拆色，字单走 labelSelectedColor）。系统手势区让位：HomeActivity
 *     的 insets 监听把「浮距＋导航栏高」写进 bottomMargin，本类在
 *     setLayoutParams 处把浮距部分剥掉、导航栏高转成栏内下内边距，
 *     让底面色延到屏幕底边（稿 .gesture 同色手势区口径）。
 *   磨砂（老样子，38bbe1cab 版 XcBottomBar 基线整套）：悬浮胶囊（底在布局
 *     activity_home_old 的 xc_bottombar_pill＋dimen 边距里，本类不落底）——
 *     图标＝dimen xc_bottombar_icon_size（24dp）、间距＝dimen
 *     xc_bottombar_label_gap（2dp）、签字＝dimen xc_bottombar_label_size
 *     （11sp，按 PX 直取 dimen）、栏内边距无、签内边距无；图标与字同色：
 *     未选 #171B23、选中 #F0A400（38 版 selector_nav 基线值，本类内按态直取，
 *     不读已被素白改值的现行 selector_nav.xml）、无粗体切换；bottomMargin
 *     是真浮距，setLayoutParams 不转换、原样透传。
 *
 * 接口刻意对齐原 BottomNavigationView 在 HomeActivity 里的用法
 * （setOnItemSelectedListener / setSelectedItemId / getSelectedItemId），
 * 让宿主改动最小：程序化选中同样走监听器，监听器返回 false 不落选；
 * 点已选中格不重复回调（与原组件无 reselected 监听时的行为一致）。
 */
public class XcBottomBar extends LinearLayout {

    /** 选中回调：返回 true 才落选（与原 NavigationBarView.OnItemSelectedListener 同语义）。 */
    public interface OnItemSelectedListener {
        boolean onItemSelected(int itemId);
    }

    /** 标签策略：全部带字（当前定案）。 */
    public static final int LABEL_MODE_ALL = 0;
    /** 标签策略：只给选中格带字（策略层预留，切换不需改结构）。 */
    public static final int LABEL_MODE_SELECTED_ONLY = 1;

    private static final long SELECT_ANIM_MS = 150;

    private final List<BottomTabs.Spec> specs = new ArrayList<>();
    private final List<Item> items = new ArrayList<>();
    private final ArgbEvaluator evaluator = new ArgbEvaluator();
    // 以下皮面量由 applySkin() 按当前皮整套赋值（双渲染），构造时先落一次。
    private int normalColor;
    private int selectedColor;
    /** 选中字色：素白＝墨 #191A1D（2026-11-23 他令黄字改黑字；图标仍走 selector_nav 暖金）；磨砂＝与图标同色（基线选中金）。 */
    private int labelSelectedColor;
    private final int pressColor;
    private int iconSizePx;
    private int labelGapPx;
    private int baseBottomPaddingPx;
    private final int floatMarginPx;
    /** 当前渲染皮（true＝素白／false＝磨砂）；applySkin 据此判「皮已变才重建签排」。 */
    private boolean subaiSkin;
    /** 素白贴底转换已吃进栏内的导航栏高（setLayoutParams 记录，applySkin 重落下内边距时续上）。 */
    private int navInsetPx;

    private OnItemSelectedListener listener;
    private int selectedId = View.NO_ID;
    private int labelMode = LABEL_MODE_ALL;
    private ValueAnimator colorAnimator;

    private static final class Item {
        BottomTabs.Spec spec;
        LinearLayout root;
        ImageView icon;
        TextView label;
        float fraction; // 0=未选中色，1=选中色，切换动画中间值
        boolean filledIcon; // 双态图标当前是否已切到选中图
    }

    public XcBottomBar(Context context) {
        this(context, null);
    }

    public XcBottomBar(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public XcBottomBar(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        // 按压反馈色与系统波纹同源（colorControlHighlight），形态换自家状态驱动
        // 实现（见 TabPressDrawable 的类注：系统波纹的退场会话会被切页盖窗掐死）
        TypedValue highlight = new TypedValue();
        int resolvedPress = 0x1F000000;
        if (context.getTheme().resolveAttribute(android.R.attr.colorControlHighlight, highlight, true)) {
            if (highlight.type >= TypedValue.TYPE_FIRST_COLOR_INT && highlight.type <= TypedValue.TYPE_LAST_COLOR_INT) {
                resolvedPress = highlight.data;
            } else if (highlight.resourceId != 0) {
                resolvedPress = ContextCompat.getColor(context, highlight.resourceId);
            }
        }
        pressColor = resolvedPress;
        floatMarginPx = getResources().getDimensionPixelSize(R.dimen.xc_bottombar_margin_bottom);
        subaiSkin = SkinSwap.isSubai();
        applySkinValues();
    }

    /** 皮面量整套赋值（不碰签排）：素白读现行 selector_nav＋定版量；磨砂直取基线色＋dimen 基线量。 */
    private void applySkinValues() {
        if (subaiSkin) {
            // 未选色＋选中色同源：都取自底栏现成的 selector_nav（素白值：未选 ink2
            // #5F6267／选中暖金 #B8862E）。不再从主题 colorControlNormal 取未选色——该
            // attr 在当前主题上解析出的值让未选格图标与文字看不见（1.4.52 真机实证）。
            ColorStateList navColors = ContextCompat.getColorStateList(getContext(), R.color.selector_nav);
            normalColor = navColors.getColorForState(new int[]{-android.R.attr.state_checked}, navColors.getDefaultColor());
            selectedColor = navColors.getColorForState(new int[]{android.R.attr.state_checked}, navColors.getDefaultColor());
            labelSelectedColor = 0xFF191A1D;
            // 素白定版量（2026-11-23）：图标 26、字 12、间距 4、栏下内边距 6
            iconSizePx = dp(26);
            labelGapPx = dp(4);
            baseBottomPaddingPx = dp(6);
            setPadding(dp(8), dp(6), dp(8), baseBottomPaddingPx + navInsetPx);
        } else {
            // 磨砂基线（38bbe1cab）：色不读现行 selector_nav（已被素白改值），直取
            // 基线值未选 #171B23／选中 #F0A400，图标与字同色；量走基线 dimen。
            normalColor = 0xFF171B23;
            selectedColor = 0xFFF0A400;
            labelSelectedColor = selectedColor;
            iconSizePx = getResources().getDimensionPixelSize(R.dimen.xc_bottombar_icon_size);
            labelGapPx = getResources().getDimensionPixelSize(R.dimen.xc_bottombar_label_gap);
            baseBottomPaddingPx = 0;
            setPadding(0, 0, 0, 0);
        }
    }

    /**
     * 按当前皮重渲染（宿主在 onResume 与皮肤变化时调）：皮面量整套重落；皮已变且
     * 签排已建时整排重建（尺寸/字号/间距都是建签时写进子视图的，只换色不够）。
     * 重建保留选中格与显隐（specs 原样、selectedId 不动、监听器不经手），
     * 点击/选中接口语义两态一致。
     */
    public void applySkin() {
        boolean now = SkinSwap.isSubai();
        boolean changed = now != subaiSkin;
        subaiSkin = now;
        applySkinValues();
        if (changed && !specs.isEmpty()) setTabs(new ArrayList<>(specs));
        else refreshSelectionVisuals(false);
    }

    private int dp(float value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()));
    }

    /**
     * 贴底转换（见类注）：宿主 insets 监听写来的 bottomMargin＝浮距＋导航栏高。
     * 浮距是旧悬浮形态的量、贴底形态不要；导航栏高转成栏内下内边距，让位
     * 总量与现行机制一分不差，只是从「栏外浮距」变成「栏内同色手势区」。
     * 转换按写来的 margin 值现算（不累加），重复写入幂等。
     */
    @Override
    public void setLayoutParams(ViewGroup.LayoutParams params) {
        // 转换只限素白（贴底平铺）；磨砂是悬浮胶囊，bottomMargin＝真浮距，原样透传。
        if (SkinSwap.isSubai() && params instanceof ViewGroup.MarginLayoutParams marginParams && marginParams.bottomMargin > 0) {
            int navInset = marginParams.bottomMargin - floatMarginPx;
            if (navInset >= 0) {
                navInsetPx = navInset;
                marginParams.bottomMargin = 0;
                if (getPaddingBottom() != baseBottomPaddingPx + navInset) {
                    setPadding(getPaddingLeft(), getPaddingTop(), getPaddingRight(), baseBottomPaddingPx + navInset);
                }
            }
        }
        super.setLayoutParams(params);
    }

    /** 注册全部页签（只在初始化时调一次；之后的显隐走 setTabVisible，不重建，避免切页闪跳）。 */
    public void setTabs(List<BottomTabs.Spec> tabs) {
        specs.clear();
        specs.addAll(tabs);
        items.clear();
        removeAllViews();
        for (BottomTabs.Spec spec : specs) items.add(buildItem(spec));
        for (Item item : items) applyVisibility(item);
        refreshSelectionVisuals(false);
    }

    private Item buildItem(BottomTabs.Spec spec) {
        Item item = new Item();
        item.spec = spec;
        LinearLayout root = new LinearLayout(getContext());
        root.setId(spec.id);
        root.setOrientation(VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setLayoutParams(new LayoutParams(0, LayoutParams.MATCH_PARENT, 1f));
        root.setClickable(true);
        root.setFocusable(true);
        // 签内上下边距：素白 4dp；磨砂基线无（38 版 buildItem 不设签内边距）。
        if (subaiSkin) root.setPadding(0, dp(4), 0, dp(4));
        root.setContentDescription(spec.title);
        root.setBackground(new TabPressDrawable(pressColor));
        ImageView icon = new ImageView(getContext());
        icon.setLayoutParams(new LinearLayout.LayoutParams(iconSizePx, iconSizePx));
        icon.setImageResource(spec.iconRes);
        root.addView(icon);
        TextView label = new TextView(getContext());
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        labelParams.topMargin = labelGapPx;
        label.setLayoutParams(labelParams);
        label.setText(spec.title);
        // 签字：素白定版 12sp；磨砂基线走 dimen xc_bottombar_label_size（11sp，38 版按 PX 直取 dimen）。
        if (subaiSkin) label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        else label.setTextSize(TypedValue.COMPLEX_UNIT_PX, getResources().getDimension(R.dimen.xc_bottombar_label_size));
        label.setSingleLine(true);
        label.setIncludeFontPadding(false);
        label.setGravity(Gravity.CENTER);
        root.addView(label);
        item.root = root;
        item.icon = icon;
        item.label = label;
        root.setOnClickListener(view -> onItemClicked(spec.id));
        addView(root);
        return item;
    }

    private void applyVisibility(Item item) {
        item.root.setVisibility(item.spec.visible ? View.VISIBLE : View.GONE);
    }

    public void setTabVisible(int itemId, boolean visible) {
        BottomTabs.Spec spec = BottomTabs.find(specs, itemId);
        if (spec == null || spec.visible == visible) return;
        spec.visible = visible;
        for (Item item : items) if (item.spec == spec) applyVisibility(item);
    }

    public boolean isTabVisible(int itemId) {
        BottomTabs.Spec spec = BottomTabs.find(specs, itemId);
        return spec != null && spec.visible;
    }

    public void setOnItemSelectedListener(OnItemSelectedListener listener) {
        this.listener = listener;
    }

    public int getSelectedItemId() {
        return selectedId;
    }

    /** 程序化选中：与原组件同语义——走监听器，监听器不放行就不落选；已选中同一格不重复触发。 */
    public void setSelectedItemId(int itemId) {
        if (itemId == selectedId) return;
        if (!BottomTabs.isSelectable(specs, itemId)) return;
        if (listener == null || listener.onItemSelected(itemId)) applySelection(itemId, true);
    }

    private void onItemClicked(int itemId) {
        if (itemId == selectedId) return; // 点已选中格：原组件无 reselected 监听时同样无动作
        if (!BottomTabs.isSelectable(specs, itemId)) return;
        if (listener == null || listener.onItemSelected(itemId)) applySelection(itemId, true);
    }

    private void applySelection(int itemId, boolean animate) {
        Item oldItem = findItem(selectedId);
        Item newItem = findItem(itemId);
        selectedId = itemId;
        if (colorAnimator != null) colorAnimator.cancel();
        // 动画中途改选：其余格先各自落定，避免残留中间色
        for (Item item : items) {
            if (item != oldItem && item != newItem) {
                item.fraction = item.spec.id == itemId ? 1f : 0f;
                applyItemVisual(item);
            }
        }
        if (newItem != null) applyLabelMode(newItem);
        if (oldItem != null && oldItem != newItem) applyLabelMode(oldItem);
        if (!animate || oldItem == null || newItem == null || !isLaidOut()) {
            if (oldItem != null) {
                oldItem.fraction = 0f;
                applyItemVisual(oldItem);
            }
            if (newItem != null) {
                newItem.fraction = 1f;
                applyItemVisual(newItem);
            }
            return;
        }
        // 选中色 150ms 交叉淡入（与原组件选中反馈同档的短动画），不做硬变色跳变
        Item from = oldItem;
        Item to = newItem;
        colorAnimator = ValueAnimator.ofFloat(0f, 1f);
        colorAnimator.setDuration(SELECT_ANIM_MS);
        colorAnimator.addUpdateListener(animation -> {
            float progress = (float) animation.getAnimatedValue();
            from.fraction = 1f - progress;
            to.fraction = progress;
            applyItemVisual(from);
            applyItemVisual(to);
        });
        colorAnimator.start();
    }

    private void refreshSelectionVisuals(boolean animate) {
        for (Item item : items) {
            item.fraction = item.spec.id == selectedId ? 1f : 0f;
            applyLabelMode(item);
            applyItemVisual(item);
        }
    }

    private void applyLabelMode(Item item) {
        boolean show = labelMode == LABEL_MODE_ALL || item.spec.id == selectedId;
        item.label.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private void applyItemVisual(Item item) {
        int color = (int) evaluator.evaluate(item.fraction, normalColor, selectedColor);
        int labelColor = (int) evaluator.evaluate(item.fraction, normalColor, labelSelectedColor);
        if (item.spec.selectedIconRes != 0) {
            boolean filled = item.fraction >= 0.5f;
            if (filled != item.filledIcon) {
                item.filledIcon = filled;
                item.icon.setImageResource(filled ? item.spec.selectedIconRes : item.spec.iconRes);
            }
        }
        item.icon.setImageTintList(ColorStateList.valueOf(color));
        item.label.setTextColor(labelColor);
        // 稿 §2 选中态字重 700（素白专属）：随选中分数过半切换粗体（与双态图标同一阈值）；磨砂基线无字重切换、恒常规。
        boolean selected = subaiSkin && item.fraction >= 0.5f;
        android.graphics.Typeface want = selected ? android.graphics.Typeface.DEFAULT_BOLD : android.graphics.Typeface.DEFAULT;
        if (item.label.getTypeface() != want) item.label.setTypeface(want);
    }

    private Item findItem(int itemId) {
        for (Item item : items) if (item.spec.id == itemId) return item;
        return null;
    }

    /** 标签策略切换（全部带字／只选中带字），默认全部带字。 */
    public void setLabelMode(int mode) {
        if (labelMode == mode) return;
        labelMode = mode;
        for (Item item : items) applyLabelMode(item);
    }

    public int getLabelMode() {
        return labelMode;
    }

    @Override
    protected void onDetachedFromWindow() {
        if (colorAnimator != null) colorAnimator.cancel();
        super.onDetachedFromWindow();
    }

    /**
     * 页签按压反馈（自家实现，替代系统无边界波纹 selectableItemBackgroundBorderless）。
     *
     * 换掉的根（框架源码实证）：系统波纹（图案式 RippleDrawable）的按下/松开只在
     * onStateChange 里置标志，进场与退场都要等宿主下一次 draw 才真正执行；退场
     * 动画是绑在那次 draw 画布上的 RenderNodeAnimator（先等进场剩余时长、再走
     * 375ms），泡泡会话只在退场动画的 onAnimationEnd 里摘除。而咱家点活动型
     * 页签是在点击回调里（系统清 pressed 之前）当场拉起新 Activity 盖住本窗——
     * 退场所需的出帧被这次跳转掐断时，动画永不结束、会话永不摘除，回来重绘
     * 就把冻住的泡泡原样画在那格上，一直卡住（内部页签只换 Fragment、本窗
     * 持续出帧，所以只有活动型页签「有时候」卡）。
     *
     * 本实现把反馈做成状态与时间的纯函数：画什么只由当前 state_pressed 与
     * 按下/松开的时间戳决定，没有动画会话、没有结束回调。出帧中断多久，
     * 下一帧按时间算都已过退场点、自然不画——视觉状态不可能与视图的真实
     * 状态脱节，所以断根。
     */
    private static final class TabPressDrawable extends Drawable {

        private static final long FADE_IN_MS = 120;
        private static final long FADE_OUT_MS = 250;

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int baseColor;
        private boolean pressed;
        private long pressStartMs;
        private long releaseMs = -1L;
        private int alphaScale = 255;

        TabPressDrawable(int color) {
            baseColor = color;
            paint.setStyle(Paint.Style.FILL);
        }

        @Override
        public boolean isStateful() {
            return true;
        }

        @Override
        protected boolean onStateChange(int[] stateSet) {
            boolean nowPressed = false;
            for (int state : stateSet) {
                if (state == android.R.attr.state_pressed) nowPressed = true;
            }
            if (nowPressed == pressed) return false;
            pressed = nowPressed;
            long now = AnimationUtils.currentAnimationTimeMillis();
            if (pressed) {
                pressStartMs = now;
            } else {
                releaseMs = now;
            }
            invalidateSelf();
            return true;
        }

        @Override
        public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            if (bounds.width() <= 0 || bounds.height() <= 0) return;
            long now = AnimationUtils.currentAnimationTimeMillis();
            float factor;
            if (pressed) {
                factor = Math.min(1f, (now - pressStartMs) / (float) FADE_IN_MS);
            } else if (releaseMs >= 0L) {
                float t = (now - releaseMs) / (float) FADE_OUT_MS;
                if (t >= 1f) return;
                factor = 1f - t;
                // 退场中自续一帧把渐隐画完；出帧被切页中断时，下一帧按时间
                // 已过退场点、直接不画，不留残影
                invalidateSelf();
            } else {
                return;
            }
            int alpha = Math.round(Color.alpha(baseColor) * factor * alphaScale / 255f);
            if (alpha <= 0) return;
            paint.setColor(baseColor);
            paint.setAlpha(alpha);
            float radius = Math.min(bounds.width(), bounds.height()) / 2f;
            canvas.drawCircle(bounds.centerX(), bounds.centerY(), radius, paint);
        }

        @Override
        public void setAlpha(int alpha) {
            alphaScale = alpha;
            invalidateSelf();
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            paint.setColorFilter(colorFilter);
            invalidateSelf();
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }

        @Override
        public void jumpToCurrentState() {
            releaseMs = -1L;
            if (pressed) pressStartMs = AnimationUtils.currentAnimationTimeMillis();
            invalidateSelf();
        }
    }
}
