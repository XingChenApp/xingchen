package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.WindowCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.DialogLiveEpgBinding;
import com.fongmi.android.tv.setting.LiveEpgSetting;
import com.fongmi.android.tv.ui.adapter.LiveEpgAdapter;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.ResUtil;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;

public class LiveEpgDialog extends BaseBottomSheetDialog implements LiveEpgAdapter.OnClickListener {

    private DialogLiveEpgBinding binding;
    private LiveEpgAdapter adapter;
    private String editingUrl;

    public static LiveEpgDialog create() {
        return new LiveEpgDialog();
    }

    public LiveEpgDialog show(FragmentActivity activity) {
        for (Fragment fragment : activity.getSupportFragmentManager().getFragments()) if (fragment instanceof LiveEpgDialog) return this;
        show(activity.getSupportFragmentManager(), null);
        return this;
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(Bundle savedInstanceState) {
        Dialog dialog = super.onCreateDialog(savedInstanceState);
        configureWindow(dialog);
        return dialog;
    }

    @Override
    public void onStart() {
        super.onStart();
        configureWindow(getDialog());
    }

    @Override
    protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
        // 两套主题分离（W4）：根背景＋内里（字色／输入框底／分隔线）均变 → 双布局。素白＝现行布局
        // （含工作区小修：金字 #B8862E 改黑 #191A1D，只在素白侧）；磨砂＝b2fbac5e5 老布局
        // dialog_live_epg_old（白／金字为基线形态、不跟改黑；id／类型全等核过）。
        if (com.xingchen.tv.theme.SkinSwap.isSubai()) return binding = DialogLiveEpgBinding.inflate(inflater, container, false);
        return binding = DialogLiveEpgBinding.bind(inflater.inflate(R.layout.dialog_live_epg_old, container, false));
    }

    @Override
    protected void initView() {
        // 弹窗框换皮（统一落码规格 §2）：内容视图就绪后对根视图调一次，根背景由 SkinSwap 接管
        com.xingchen.tv.theme.SkinSwap.dialogSheet(binding.getRoot());
        binding.input.setText(LiveEpgSetting.getUrl());
        binding.recycler.setHasFixedSize(false);
        binding.recycler.setItemAnimator(null);
        binding.recycler.setAdapter(adapter = new LiveEpgAdapter(this));
    }

    @Override
    protected void initEvent() {
        binding.clear.setOnClickListener(v -> select(""));
        binding.add.setOnClickListener(v -> addInput());
        binding.input.setOnEditorActionListener((textView, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                addInput();
                return true;
            }
            return false;
        });
    }

    private void addInput() {
        String url = binding.input.getText() == null ? "" : binding.input.getText().toString().trim();
        if (url.isEmpty()) {
            Notify.show(com.fongmi.android.tv.R.string.live_epg_empty);
            return;
        }
        if (editingUrl != null) LiveEpgSetting.replaceHistory(editingUrl, url);
        select(url);
        adapter.reload();
    }

    private void select(String url) {
        if (editingUrl == null) LiveEpgSetting.putUrl(url);
        if (requireActivity() instanceof Listener) ((Listener) requireActivity()).onLiveEpgSelected(url);
        dismiss();
    }

    @Override
    public void onEpgClick(String url) {
        select(url);
    }

    @Override
    public void onEpgEdit(String url) {
        editingUrl = url;
        binding.input.setText(url);
        binding.input.setSelection(binding.input.length());
        binding.add.setText(com.fongmi.android.tv.R.string.live_epg_save);
        binding.input.requestFocus();
    }

    @Override
    public void onEpgDelete(String url) {
        boolean current = url.equals(LiveEpgSetting.getUrl());
        if (url.equals(editingUrl)) {
            editingUrl = null;
            binding.input.setText("");
            binding.add.setText(com.fongmi.android.tv.R.string.live_epg_apply);
        }
        LiveEpgSetting.removeHistory(url);
        adapter.reload();
        if (current && requireActivity() instanceof Listener) ((Listener) requireActivity()).onLiveEpgSelected("");
    }

    private void configureWindow(Dialog dialog) {
        if (dialog == null || dialog.getWindow() == null) return;
        Window window = dialog.getWindow();
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        window.setDimAmount(0f);
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING);
        WindowCompat.setDecorFitsSystemWindows(window, true);
    }

    @Override
    protected boolean transparent() {
        return true;
    }

    @Override
    protected boolean stableOverlay() {
        return true;
    }

    @Override
    protected void setBehavior(BottomSheetDialog dialog) {
        FrameLayout sheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
        if (sheet == null) return;
        sheet.setBackgroundColor(ResUtil.getColor(com.fongmi.android.tv.R.color.transparent));
        int height = getPanelHeight();
        ViewGroup.LayoutParams params = sheet.getLayoutParams();
        params.height = height;
        sheet.setLayoutParams(params);
        BottomSheetBehavior<FrameLayout> behavior = behaviorOf(sheet);
        if (behavior != null) {
            behavior.setPeekHeight(height);
            behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
            behavior.setSkipCollapsed(true);
            behavior.setDraggable(false);
        }
    }

    private int getPanelHeight() {
        int screen = ResUtil.getScreenHeight(requireContext());
        if (ResUtil.isLand(requireContext())) return Math.max(ResUtil.dp2px(260), Math.min(ResUtil.dp2px(430), Math.round(screen * 0.76f)));
        return Math.max(ResUtil.dp2px(330), Math.min(ResUtil.dp2px(560), Math.round(screen * 0.58f)));
    }

    public interface Listener {

        void onLiveEpgSelected(String url);
    }
}
