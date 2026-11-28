package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.DialogPassBinding;
import com.fongmi.android.tv.impl.PassListener;
import com.fongmi.android.tv.utils.ResUtil;

public class PassDialog extends BaseBottomSheetDialog {

    private DialogPassBinding binding;

    public static PassDialog create() {
        return new PassDialog();
    }

    public void show(FragmentActivity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed() || activity.getSupportFragmentManager().isStateSaved()) return;
        for (Fragment f : activity.getSupportFragmentManager().getFragments()) if (f instanceof PassDialog) return;
        show(activity.getSupportFragmentManager(), null);
    }

    @Override
    protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
        return binding = com.xingchen.tv.theme.SkinSwap.isSubai() ? DialogPassBinding.inflate(inflater, container, false) : DialogPassBinding.bind(inflater.inflate(R.layout.dialog_pass_old, container, false));
    }

    @Override
    protected void initEvent() {
        // 弹窗框换皮（统一落码规格 §2）：内容视图就绪后对根视图调一次，根背景由 SkinSwap 接管
        com.xingchen.tv.theme.SkinSwap.dialogFrame(binding.getRoot());
        binding.pass.setOnEditorActionListener(this::onDone);
    }

    private void onPass() {
        String pass = binding.pass.getText().toString().trim();
        if (!pass.isEmpty() && requireActivity() instanceof PassListener) ((PassListener) requireActivity()).setPass(pass);
        dismiss();
    }

    private boolean onDone(TextView view, int actionId, KeyEvent event) {
        if (actionId == EditorInfo.IME_ACTION_DONE) onPass();
        return true;
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        Dialog dialog = super.onCreateDialog(savedInstanceState);
        // 宽在 show 之前落定（第五轮修复件 5，与同批已落框同式）：原 onResume 里
        // setLayout 是出框后再定宽，打开时横向跳一下；挪到 onCreateDialog 对本地
        // dialog 落宽，首帧即终宽。宽值与原 onResume 同值 250dp。
        if (dialog.getWindow() != null) dialog.getWindow().setLayout(ResUtil.dp2px(250), -1);
        return dialog;
    }
}
