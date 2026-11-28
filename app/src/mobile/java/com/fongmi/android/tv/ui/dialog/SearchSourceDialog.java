package com.fongmi.android.tv.ui.dialog;
import android.view.View;
import android.widget.CheckBox;

import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.bean.Site;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.DialogSearchSourceBinding;
import com.fongmi.android.tv.ui.adapter.CheckableAdapter;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class SearchSourceDialog extends BaseAlertDialog {

    private DialogSearchSourceBinding binding;
    private CheckableAdapter vodAdapter;
    private CheckableAdapter pyAdapter;
    private CheckableAdapter jsAdapter;
    private List<String> vodKeys = new ArrayList<>();

    public static void show(Fragment fragment) {
        if (fragment == null || !fragment.isAdded() || fragment.getChildFragmentManager().isStateSaved()) return;
        new SearchSourceDialog().show(fragment.getChildFragmentManager(), null);
    }

    @Override
    protected ViewBinding getBinding() {
        return binding = com.xingchen.tv.theme.SkinSwap.isSubai() ? DialogSearchSourceBinding.inflate(getLayoutInflater()) : DialogSearchSourceBinding.bind(getLayoutInflater().inflate(R.layout.dialog_search_source_old, null, false));
    }

    @Override
    protected MaterialAlertDialogBuilder getBuilder() {
        return builder().setView(getBinding().getRoot());
    }

    @Override
    protected void initView() {
        setupVodColumn();
        setupPyColumn();
        setupJsColumn();
        // 弹窗框换皮（统一落码规格 §2）：内容视图就绪后对根视图调一次，根背景由 SkinSwap 接管
        com.xingchen.tv.theme.SkinSwap.dialogFrame(binding.getRoot());
    }

    @androidx.annotation.NonNull
    @Override
    public android.app.Dialog onCreateDialog(@androidx.annotation.Nullable android.os.Bundle savedInstanceState) {
        android.app.Dialog dialog = super.onCreateDialog(savedInstanceState);
        // 宽在此处对本地 dialog 落定：initView 在 super.onCreateDialog 内部执行、
        // 那时 getDialog() 还没赋值，原 initView 里的 setWidth(0.92f) 实际落空；
        // 挪到这里按原值在 show 之前钉死
        // 居中框宽高写死（2026-11-24 C2 批）：宽＝原 setWidth(0.92f) 在竖屏 360dp 下
        // 0.92×360＝331dp；高＝内容实测上限 475dp（磨砂形态：垫20＋标题行32＋列区339
        // （列题25＋全选行18＋列表 maxHeight 280＋列距16）＋确定钮64＋垫20；素白形态
        // 471dp），两皮同钉；三列列表各自 maxHeight 280dp 内滚、不裁切。
        if (dialog.getWindow() != null) {
            android.view.WindowManager.LayoutParams params = dialog.getWindow().getAttributes();
            params.width = com.fongmi.android.tv.utils.ResUtil.dp2px(331);
            params.height = com.fongmi.android.tv.utils.ResUtil.dp2px(475);
            params.gravity = android.view.Gravity.CENTER;
            dialog.getWindow().setAttributes(params);
            // 窗底透明也在 show 之前落定（原 onStart 里出框后才铺）
            dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        }
        return dialog;
    }

    private void setupVodColumn() {
        List<Site> sites = VodConfig.get().getSites();
        if (sites == null || sites.isEmpty()) {
            binding.vodColumn.setVisibility(View.GONE);
            return;
        }
        List<String> names = new ArrayList<>();
        vodKeys = new ArrayList<>();
        for (Site site : sites) {
            names.add(site.getName());
            vodKeys.add(site.getKey());
        }
        binding.vodRecycler.setLayoutManager(new LinearLayoutManager(getContext()));
        binding.vodRecycler.setAdapter(vodAdapter = new CheckableAdapter(names));
        // 有现行选择时按 key 还原勾选（按下标，不按名：同名站不互相带入），显示与实际生效一致
        if (hasSelection) {
            List<Integer> restore = new ArrayList<>();
            for (int i = 0; i < vodKeys.size(); i++) if (selectedKeys.contains(vodKeys.get(i))) restore.add(i);
            vodAdapter.setSelectedIndices(restore);
        }
        binding.vodSelectAll.setChecked(vodAdapter.isAllSelected());
        binding.vodSelectAll.setOnCheckedChangeListener((v, checked) -> vodAdapter.selectAll(checked));
    }

    private void setupPyColumn() {
        List<String> names = listScriptNames("py", ".py");
        if (names.isEmpty()) {
            binding.pyColumn.setVisibility(View.GONE);
            return;
        }
        // Adjust margins if vod is gone
        if (binding.vodColumn.getVisibility() == View.GONE) {
            ((android.widget.LinearLayout.LayoutParams) binding.pyColumn.getLayoutParams()).setMarginStart(0);
        }
        binding.pyRecycler.setLayoutManager(new LinearLayoutManager(getContext()));
        binding.pyRecycler.setAdapter(pyAdapter = new CheckableAdapter(names));
        if (hasSelection) {
            List<Integer> restore = new ArrayList<>();
            for (int i = 0; i < names.size(); i++) if (selectedKeys.contains("py_" + names.get(i))) restore.add(i);
            pyAdapter.setSelectedIndices(restore);
        }
        binding.pySelectAll.setChecked(pyAdapter.isAllSelected());
        binding.pySelectAll.setOnCheckedChangeListener((v, checked) -> pyAdapter.selectAll(checked));
    }

    private void setupJsColumn() {
        List<String> names = listScriptNames("js", ".js");
        if (names.isEmpty()) {
            binding.jsColumn.setVisibility(View.GONE);
            return;
        }
        binding.jsRecycler.setLayoutManager(new LinearLayoutManager(getContext()));
        binding.jsRecycler.setAdapter(jsAdapter = new CheckableAdapter(names));
        // 与点播/PY 列同口径恢复勾选态：JS 勾选照常记录，重开弹窗显示与上次一致
        List<Integer> restore = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) if (selectedKeys.contains("js_" + names.get(i))) restore.add(i);
        if (!restore.isEmpty()) jsAdapter.setSelectedIndices(restore);
        binding.jsSelectAll.setChecked(jsAdapter.isAllSelected());
        binding.jsSelectAll.setOnCheckedChangeListener((v, checked) -> jsAdapter.selectAll(checked));
    }

    private List<String> listScriptNames(String dir, String ext) {
        List<String> result = new ArrayList<>();
        File folder = new File(requireContext().getFilesDir(), "plugins/" + dir);
        if (folder.exists() && folder.isDirectory()) {
            File[] files = folder.listFiles((d, name) -> name.endsWith(ext) || ("js".equals(dir) && name.endsWith(".wv")));
            if (files != null) {
                for (File f : files) {
                    String name = f.getName();
                    // Strip extension (.js or .wv)
                    int dot = name.lastIndexOf('.');
                    result.add(dot > 0 ? name.substring(0, dot) : name);
                }
            }
        }
        return result;
    }

    @Override
    protected void initEvent() {
        binding.close.setOnClickListener(v -> dismiss());
        binding.confirm.setOnClickListener(v -> onConfirm());
    }

    /** Selected source keys for search. Empty means search all. */
    private static final Set<String> selectedKeys = new HashSet<>();
    private static boolean hasSelection = false;

    public static Set<String> getSelectedKeys() {
        return selectedKeys;
    }

    public static boolean hasSelection() {
        return hasSelection;
    }

    public static void clearSelection() {
        selectedKeys.clear();
        hasSelection = false;
    }

    private void onConfirm() {
        selectedKeys.clear();
        boolean effective = false;
        // VOD sources: map selected indices to site keys （按下标取 key，同名站不互相带入）
        if (vodAdapter != null) {
            for (int index : vodAdapter.getSelectedIndices()) {
                if (index >= 0 && index < vodKeys.size()) {
                    selectedKeys.add(vodKeys.get(index));
                    effective = true;
                }
            }
        }
        // PY scripts: build py_ keys
        if (pyAdapter != null) {
            for (String name : pyAdapter.getSelected()) {
                selectedKeys.add("py_" + name);
                effective = true;
            }
        }
        // JS scripts: build js_ keys （与 PY 同口径：勾选即生效，消费方按 key 合成 JS 站点参与搜索）
        if (jsAdapter != null) {
            for (String name : jsAdapter.getSelected()) {
                selectedKeys.add("js_" + name);
                effective = true;
            }
        }
        hasSelection = effective;
        dismiss();
    }
}
