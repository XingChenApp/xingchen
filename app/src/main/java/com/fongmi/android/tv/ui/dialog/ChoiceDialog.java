package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.annotation.Nullable;
import androidx.core.widget.TextViewCompat;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.fragment.app.FragmentManager;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.utils.ResUtil;
import com.fongmi.android.tv.utils.Util;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textview.MaterialTextView;

import java.util.Arrays;

public final class ChoiceDialog extends DialogFragment {

    private CharSequence title;
    private CharSequence message;
    private String positive;
    private String negative;
    private String neutral;
    private CharSequence[] items;
    private boolean[] checked;
    private int selected = -1;
    private boolean multi;
    private boolean showCancel = true;
    private boolean dismissOnChoice = true;
    private OnChoice choice;
    private OnApply apply;
    private OnItemEnabled itemEnabled;
    private OnNeutral neutralAction;
    private Runnable positiveAction;

    public interface OnChoice {
        void onChoice(int which);
    }

    public interface OnApply {
        void onApply(boolean[] checked);
    }

    public interface OnItemEnabled {
        boolean isEnabled(int which, boolean[] checked);
    }

    public interface OnNeutral {
        CharSequence onNeutral();
    }

    // 全族 show* 的统一收口：状态已保存后再 show 必抛
    // IllegalStateException。调用方多为活页点击，但也有异步链回调用法，
    // 守卫放在这一处，全族一起生效——宁可不开窗，不许崩掉整条链。
    @Override
    public void show(@NonNull FragmentManager manager, @Nullable String tag) {
        if (manager.isStateSaved()) return;
        super.show(manager, tag);
    }

    public static void showSingle(Fragment fragment, int titleRes, CharSequence[] items, int selected, OnChoice choice) {
        showSingle(fragment.getChildFragmentManager(), fragment.getString(titleRes), items, selected, choice);
    }

    public static void showSingle(FragmentActivity activity, int titleRes, CharSequence[] items, int selected, OnChoice choice) {
        showSingle(activity.getSupportFragmentManager(), activity.getString(titleRes), items, selected, choice);
    }

    public static void showSingleNoCancel(Fragment fragment, int titleRes, CharSequence[] items, int selected, OnChoice choice) {
        showSingle(fragment.getChildFragmentManager(), fragment.getString(titleRes), items, selected, false, choice);
    }

    public static void showSingleNoCancel(FragmentActivity activity, int titleRes, CharSequence[] items, int selected, OnChoice choice) {
        showSingle(activity.getSupportFragmentManager(), activity.getString(titleRes), items, selected, false, choice);
    }

    public static void showSingle(FragmentManager manager, CharSequence title, CharSequence[] items, int selected, OnChoice choice) {
        showSingle(manager, title, items, selected, true, choice);
    }

    private static void showSingle(FragmentManager manager, CharSequence title, CharSequence[] items, int selected, boolean showCancel, OnChoice choice) {
        ChoiceDialog dialog = new ChoiceDialog();
        dialog.title = title;
        dialog.items = items == null ? new CharSequence[0] : Arrays.copyOf(items, items.length);
        dialog.selected = selected;
        dialog.showCancel = showCancel;
        dialog.choice = choice;
        dialog.show(manager, ChoiceDialog.class.getSimpleName());
    }

    public static void showSingle(FragmentManager manager, CharSequence title, CharSequence[] items, int selected, String neutral, OnNeutral neutralAction, OnChoice choice) {
        ChoiceDialog dialog = new ChoiceDialog();
        dialog.title = title;
        dialog.items = items == null ? new CharSequence[0] : Arrays.copyOf(items, items.length);
        dialog.selected = selected;
        dialog.neutral = neutral;
        dialog.neutralAction = neutralAction;
        dialog.choice = choice;
        dialog.positive = ResUtil.getString(R.string.dialog_positive);
        dialog.dismissOnChoice = false;
        dialog.show(manager, ChoiceDialog.class.getSimpleName());
    }

    public static void showMulti(FragmentActivity activity, int titleRes, CharSequence[] items, boolean[] checked, OnApply apply) {
        showMulti(activity.getSupportFragmentManager(), activity.getString(titleRes), items, checked, apply);
    }

    public static void showMulti(Fragment fragment, int titleRes, CharSequence[] items, boolean[] checked, OnApply apply) {
        showMulti(fragment.getChildFragmentManager(), fragment.getString(titleRes), items, checked, apply);
    }

    public static void showMulti(FragmentManager manager, CharSequence title, CharSequence[] items, boolean[] checked, OnApply apply) {
        showMulti(manager, title, items, checked, null, apply);
    }

    public static void showMulti(FragmentManager manager, CharSequence title, CharSequence[] items, boolean[] checked, OnItemEnabled itemEnabled, OnApply apply) {
        ChoiceDialog dialog = new ChoiceDialog();
        dialog.title = title;
        dialog.items = items == null ? new CharSequence[0] : Arrays.copyOf(items, items.length);
        dialog.checked = checked == null ? new boolean[dialog.items.length] : Arrays.copyOf(checked, dialog.items.length);
        dialog.multi = true;
        dialog.apply = apply;
        dialog.itemEnabled = itemEnabled;
        dialog.positive = ResUtil.getString(R.string.dialog_positive);
        dialog.negative = ResUtil.getString(R.string.dialog_negative);
        dialog.show(manager, ChoiceDialog.class.getSimpleName());
    }

    public static void showConfirm(FragmentActivity activity, int titleRes, CharSequence message, Runnable positiveAction) {
        showConfirm(activity, titleRes, message, R.string.dialog_positive, positiveAction);
    }

    public static void showConfirm(FragmentActivity activity, int titleRes, CharSequence message, int positiveRes, Runnable positiveAction) {
        ChoiceDialog dialog = new ChoiceDialog();
        dialog.title = activity.getString(titleRes);
        dialog.message = message;
        dialog.positive = activity.getString(positiveRes);
        dialog.negative = activity.getString(R.string.dialog_negative);
        dialog.positiveAction = positiveAction;
        dialog.show(activity.getSupportFragmentManager(), ChoiceDialog.class.getSimpleName());
    }

    public static void showConfirm(Fragment fragment, int titleRes, CharSequence message, Runnable positiveAction) {
        showConfirm(fragment, titleRes, message, R.string.dialog_positive, positiveAction);
    }

    public static void showConfirm(Fragment fragment, int titleRes, CharSequence message, int positiveRes, Runnable positiveAction) {
        showConfirm(fragment.getChildFragmentManager(), fragment.getString(titleRes), message, fragment.getString(positiveRes), positiveAction);
    }

    public static void showConfirm(FragmentManager manager, CharSequence title, CharSequence message, String positive, Runnable positiveAction) {
        ChoiceDialog dialog = new ChoiceDialog();
        dialog.title = title;
        dialog.message = message;
        dialog.positive = positive;
        dialog.negative = ResUtil.getString(R.string.dialog_negative);
        dialog.positiveAction = positiveAction;
        dialog.show(manager, ChoiceDialog.class.getSimpleName());
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        Dialog dialog = new Dialog(requireContext());
        if (dialog.getWindow() != null) dialog.getWindow().setWindowAnimations(R.style.HkDialogFade); // 统一淡入淡出 200ms
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(createView(LayoutInflater.from(requireContext())));
        dialog.setCanceledOnTouchOutside(true);
        // 摆位在 show 之前落定（原 onStart 里整段改窗是出框后再定尺寸，会动一下）
        applyWindow(dialog);
        return dialog;
    }

    private void applyWindow(Dialog dialog) {
        Window window = dialog == null ? null : dialog.getWindow();
        if (window == null) return;
        WindowManager.LayoutParams params = window.getAttributes();
        // 宽写死 324dp 两向共用（W2 件4：原公式 屏宽×(竖 0.9／横 0.52)，按 360dp 基准换算竖屏 0.9×360＝324 钉死；横屏不再另算，与本批「一框一值」定式一致）
        params.width = dp(324);
        // 框高写死（C1 钉死批，只钉高）：标题＋消息（可变行数）＋列表区定式高（min(有钮300/无钮360, max(56, 条数×54))＋16 间距，已在 addItems 落定）
        // ＋钮行（18+40）＋内距随内容构成而变，无法凑成单一常数；按终宽实测窗面后写死（非 WRAP、show 前落定，
        // 照 SubtitleSearchDialog 令牌框在树定式），列表在 ScrollView 内滚不裁切
        params.height = WindowManager.LayoutParams.WRAP_CONTENT;
        android.view.View decor = window.getDecorView();
        if (decor != null) {
            decor.measure(android.view.View.MeasureSpec.makeMeasureSpec(params.width, android.view.View.MeasureSpec.EXACTLY),
                    android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED));
            if (decor.getMeasuredHeight() > 0) params.height = decor.getMeasuredHeight();
        }
        // 居中显式落（W4b 项15）：原先只设宽高与暗度、居中靠窗默认重力——明写 CENTER，位置不变。
        params.gravity = Gravity.CENTER;
        params.dimAmount = 0.58f;
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.getDecorView().setPadding(0, 0, 0, 0);
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setAttributes(params);
        window.setLayout(params.width, params.height);
    }

    @Override
    public void onStart() {
        super.onStart();
        Dialog dialog = getDialog();
        Window window = dialog == null ? null : dialog.getWindow();
        if (window == null) return;
        window.getDecorView().post(this::focusSelectedItem);
    }

    private View createView(LayoutInflater inflater) {
        if (showCancel && !multi && items != null && items.length > 0 && negative == null) negative = getString(R.string.dialog_negative);
        LinearLayout root = new LinearLayout(requireContext());
        root.setOrientation(LinearLayout.VERTICAL);
        // 框体换皮（补缺，与其余弹窗同口径）：根背景由 SkinSwap.dialogFrame 按当前皮接管，
        // 不再用旧玻璃白面板 shape_dialog_glass_white_panel（该件多家共用，本体不动）。
        // 两套主题分离：素白＝SkinSwap 新框＋新内距；磨砂＝老本玻璃白面板＋老内距（b2fbac5e5）。
        if (com.xingchen.tv.theme.SkinSwap.isSubai()) {
            com.xingchen.tv.theme.SkinSwap.dialogFrame(root);
            root.setPadding(dp(14), dp(12), dp(14), dp(14));
        } else {
            root.setBackgroundResource(R.drawable.shape_dialog_glass_white_panel);
            int vertical = dp(24);
            int horizontal = dp(actionCount() >= 3 ? 18 : 24);
            root.setPadding(horizontal, vertical, horizontal, vertical);
        }

        MaterialTextView titleView = new MaterialTextView(requireContext());
        titleView.setText(title);
        if (com.xingchen.tv.theme.SkinSwap.isSubai()) {
            titleView.setTextColor(Color.parseColor("#191A1D"));
            titleView.setTextSize(14);
            titleView.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        } else {
            titleView.setTextColor(Color.parseColor("#202124"));
            titleView.setTextSize(18);
        }
        titleView.setGravity(Gravity.CENTER_VERTICAL);
        titleView.setSingleLine(false);
        root.addView(titleView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        if (message != null) addMessage(root);
        if (items != null && items.length > 0) addItems(root);
        if (positive != null || negative != null) addActions(root);
        return root;
    }

    private void addMessage(LinearLayout root) {
        MaterialTextView messageView = new MaterialTextView(requireContext());
        messageView.setText(message);
        if (com.xingchen.tv.theme.SkinSwap.isSubai()) {
            messageView.setTextColor(Color.parseColor("#5F6267"));
            messageView.setTextSize(12.5f);
        } else {
            messageView.setTextColor(Color.parseColor("#5F6368"));
            messageView.setTextSize(14);
        }
        messageView.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(12);
        root.addView(messageView, params);
    }

    private void addItems(LinearLayout root) {
        ScrollView scroll = new ScrollView(requireContext());
        scroll.setFillViewport(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout list = new LinearLayout(requireContext());
        list.setOrientation(LinearLayout.VERTICAL);
        list.setTag("choice_list");
        scroll.addView(list, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        for (int i = 0; i < items.length; i++) list.addView(createItem(i));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(16);
        int maxHeight = positive != null || negative != null || neutral != null ? dp(300) : dp(360);
        params.height = Math.min(maxHeight, Math.max(dp(56), items.length * dp(54)));
        root.addView(scroll, params);
    }

    private View createItem(int position) {
        MaterialButton button = new MaterialButton(requireContext());
        button.setAllCaps(false);
        button.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        button.setSingleLine(false);
        button.setMinHeight(dp(44));
        button.setInsetTop(0);
        button.setInsetBottom(0);
        button.setStrokeWidth(dp(1));
        button.setCornerRadius(com.xingchen.tv.theme.SkinSwap.isSubai() ? dp(9) : dp(6));
        setItemEnabled(button, position);
        button.setText(itemText(position));
        styleItem(button, position);
        button.setOnFocusChangeListener((view, hasFocus) -> styleItem(button, position));
        button.setOnClickListener(view -> onItemClick(position));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
        params.bottomMargin = dp(8);
        button.setLayoutParams(params);
        return button;
    }

    private CharSequence itemText(int position) {
        return items[position];
    }

    private boolean itemSelected(int position) {
        return multi ? position < checked.length && checked[position] : position == selected;
    }

    private boolean itemEnabled(int position) {
        return itemEnabled == null || itemEnabled.isEnabled(position, Arrays.copyOf(checked, checked.length));
    }

    private void setItemEnabled(MaterialButton button, int position) {
        boolean enabled = itemEnabled(position);
        button.setEnabled(enabled);
        button.setFocusable(enabled);
        button.setFocusableInTouchMode(enabled && Util.isLeanback());
    }

    private void styleItem(MaterialButton button, int position) {
        // 换皮口径（补缺）：旧蓝系（#1A73E8/#174EA6/#E8F0FE）改新皮金/墨。
        // 素白：选项钮走金线双框——底 xc_chip_twin_bg（state_selected 出两态）、字色 xc_chip_twin_text、
        // 选中加粗（与 SiteDialog 分组签同为 MaterialButton 换资源底的式样）；禁用只字转灰 #8B8E94、底同常态双框。
        // 磨砂：原值系一字不动（选中蓝字＋#E8F0FE 底＋#8AB4F8 边、聚焦蓝底白字、闲置白底＋#DADCE0 边、禁用灰字＋#F1F3F4 底）。
        boolean subai = com.xingchen.tv.theme.SkinSwap.isSubai();
        if (subai) {
            boolean enabled = itemEnabled(position);
            boolean on = enabled && itemSelected(position);
            button.setSelected(on);
            button.setBackgroundResource(R.drawable.xc_chip_twin_bg);
            button.setBackgroundTintList(null);
            button.setTextColor(enabled ? ContextCompat.getColorStateList(button.getContext(), R.color.xc_chip_twin_text) : ColorStateList.valueOf(Color.parseColor("#8B8E94")));
            button.setTypeface(on ? android.graphics.Typeface.DEFAULT_BOLD : android.graphics.Typeface.DEFAULT);
            return;
        }
        if (!itemEnabled(position)) {
            button.setTextColor(ColorStateList.valueOf(Color.parseColor("#616161")));
            button.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#F1F3F4")));
            button.setStrokeColor(ColorStateList.valueOf(Color.parseColor("#E0E0E0")));
            return;
        }
        boolean on = itemSelected(position);
        boolean focused = button.isFocused();
        int text, bg, stroke;
        text = focused ? Color.WHITE : on ? Color.parseColor("#174EA6") : Color.parseColor("#202124");
        bg = focused ? Color.parseColor("#1A73E8") : on ? Color.parseColor("#E8F0FE") : Color.WHITE;
        stroke = focused ? Color.parseColor("#174EA6") : on ? Color.parseColor("#8AB4F8") : Color.parseColor("#DADCE0");
        button.setTextColor(ColorStateList.valueOf(text));
        button.setBackgroundTintList(ColorStateList.valueOf(bg));
        button.setStrokeColor(ColorStateList.valueOf(stroke));
    }

    private void focusSelectedItem() {
        if (!Util.isLeanback() || multi || selected < 0) return;
        View root = viewRoot();
        View listView = root == null ? null : root.findViewWithTag("choice_list");
        if (!(listView instanceof ViewGroup list) || selected >= list.getChildCount()) return;
        list.getChildAt(selected).requestFocus();
    }

    private void onItemClick(int position) {
        if (!itemEnabled(position)) return;
        if (multi) {
            if (position >= 0 && position < checked.length) checked[position] = !checked[position];
            View root = viewRoot();
            refreshItems(root == null ? null : root.findViewWithTag("choice_list"));
        } else {
            if (choice != null) choice.onChoice(position);
            selected = position;
            if (dismissOnChoice) dismiss();
            else {
                View root = viewRoot();
                refreshItems(root == null ? null : root.findViewWithTag("choice_list"));
            }
        }
    }

    private View viewRoot() {
        Dialog dialog = getDialog();
        Window window = dialog == null ? null : dialog.getWindow();
        return window == null ? null : window.getDecorView();
    }

    private void refreshItems(ViewGroup list) {
        if (list == null) return;
        for (int i = 0; i < list.getChildCount(); i++) {
            View child = list.getChildAt(i);
            if (child instanceof MaterialButton button) {
                setItemEnabled(button, i);
                button.setText(itemText(i));
                styleItem(button, i);
            }
        }
    }

    private void addActions(LinearLayout root) {
        LinearLayout actions = new LinearLayout(requireContext());
        actions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        boolean compact = actionCount() >= 3;
        int index = 0;
        if (neutral != null) actions.addView(actionButton(neutral, false, view -> {
            if (neutralAction == null || !(view instanceof MaterialButton button)) return;
            CharSequence next = neutralAction.onNeutral();
            if (next != null) button.setText(next);
        }, compact, index++ == 0));
        if (negative != null) actions.addView(actionButton(negative, false, view -> dismiss(), compact, index++ == 0));
        if (positive != null) actions.addView(actionButton(positive, true, view -> {
            if (multi && apply != null) apply.onApply(Arrays.copyOf(checked, checked.length));
            if (positiveAction != null) positiveAction.run();
            dismiss();
        }, compact, index == 0));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(18);
        root.addView(actions, params);
    }

    private int actionCount() {
        return (positive == null ? 0 : 1) + (negative == null ? 0 : 1) + (neutral == null ? 0 : 1);
    }

    private MaterialButton actionButton(String text, boolean primary, View.OnClickListener listener, boolean compact, boolean first) {
        MaterialButton button = new MaterialButton(requireContext());
        button.setAllCaps(false);
        button.setText(text);
        button.setSingleLine(true);
        button.setMaxLines(1);
        button.setEllipsize(TextUtils.TruncateAt.END);
        button.setGravity(Gravity.CENTER);
        boolean subaiBtn = com.xingchen.tv.theme.SkinSwap.isSubai();
        button.setTextSize(subaiBtn ? 13 : (compact ? 14 : 15));
        button.setIncludeFontPadding(false);
        button.setPadding(dp(compact ? 6 : 16), 0, dp(compact ? 6 : 16), 0);
        if (compact) TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(button, 10, subaiBtn ? 13 : 14, 1, TypedValue.COMPLEX_UNIT_SP);
        button.setMinWidth(compact ? 0 : dp(88));
        button.setMinimumWidth(0);
        button.setMinHeight(dp(40));
        button.setInsetTop(0);
        button.setInsetBottom(0);
        button.setCornerRadius(subaiBtn ? dp(10) : dp(6));
        button.setFocusable(true);
        button.setFocusableInTouchMode(Util.isLeanback());
        // 换皮口径（补缺）：不再引共用蓝系资源 dialog_primary/outlined_button_*（多家弹窗共用、本体不动），
        // 改本框显式色表——主钮墨底白字（xc_dlg_btn_primary 同值）、闲置钮 #0D191A1D 底墨字（xc_dlg_btn_idle 同值）。
        if (!subaiBtn) {
            // 磨砂＝老本（b2fbac5e5）：共用蓝系资源色表。
            button.setTextColor(ContextCompat.getColorStateList(requireContext(), primary ? R.color.dialog_primary_button_text : R.color.dialog_outlined_button_text));
            button.setBackgroundTintList(ContextCompat.getColorStateList(requireContext(), primary ? R.color.dialog_primary_button_bg : R.color.dialog_outlined_button_bg));
            button.setStrokeColor(ContextCompat.getColorStateList(requireContext(), R.color.dialog_outlined_button_stroke));
        } else if (primary) {
            button.setTextColor(new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled}, new int[]{}}, new int[]{Color.parseColor("#8B8E94"), Color.WHITE}));
            button.setBackgroundTintList(new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled}, new int[]{}}, new int[]{Color.parseColor("#E3E1DC"), Color.parseColor("#191A1D")}));
            button.setStrokeColor(ColorStateList.valueOf(Color.parseColor("#191A1D")));
        } else {
            button.setTextColor(new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled}, new int[]{}}, new int[]{Color.parseColor("#8B8E94"), Color.parseColor("#191A1D")}));
            button.setBackgroundTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_pressed}, new int[]{android.R.attr.state_focused}, new int[]{}}, new int[]{Color.parseColor("#1F191A1D"), Color.parseColor("#1F191A1D"), Color.parseColor("#0D191A1D")}));
            button.setStrokeColor(ColorStateList.valueOf(Color.parseColor("#21191A1D")));
        }
        button.setStrokeWidth(primary ? 0 : dp(1));
        button.setOnClickListener(listener);
        LinearLayout.LayoutParams params = compact ? new LinearLayout.LayoutParams(0, dp(40), 1) : new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40));
        params.leftMargin = first ? 0 : dp(compact ? 6 : 12);
        button.setLayoutParams(params);
        return button;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
