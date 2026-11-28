package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.AdapterSyncPathDirBinding;
import com.fongmi.android.tv.databinding.DialogSyncPathBinding;
import com.fongmi.android.tv.setting.Setting;
import com.fongmi.android.tv.ui.custom.SpaceItemDecoration;
import com.fongmi.android.tv.utils.ResUtil;
import com.fongmi.android.tv.utils.SyncFiles;
import com.github.catvod.utils.Path;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class SyncPathDialog extends BaseAlertDialog {

    private static final int TREE_LIMIT = 300;
    private static final int INDENT_DP = 18;

    private final Set<String> selected = new LinkedHashSet<>();
    private final Set<String> expanded = new LinkedHashSet<>();
    private final List<Item> items = new ArrayList<>();

    private DialogSyncPathBinding binding;
    private DirAdapter adapter;
    private Runnable callback;

    public static void show(Fragment fragment, Runnable callback) {
        SyncPathDialog dialog = new SyncPathDialog();
        dialog.callback = callback;
        dialog.show(fragment.getChildFragmentManager(), null);
    }

    @Override
    protected ViewBinding getBinding() {
        return binding = DialogSyncPathBinding.inflate(getLayoutInflater());
    }

    @Override
    protected MaterialAlertDialogBuilder getBuilder() {
        return new MaterialAlertDialogBuilder(requireActivity(), R.style.Theme_WebHTV_LightDialog).setView(getBinding().getRoot());
    }

    @Override
    protected void initView() {
        // 素白面（W5 项18）：本框自有浅面板＋墨字在两皮同形，素白只把框面换 xc_dlg_frame_subai（SkinSwap.dialogFrame，磨砂空转、原面板一字不动）；字底两皮自洽，不另翻色。
        com.xingchen.tv.theme.SkinSwap.dialogFrame(binding.getRoot());
        selected.addAll(SyncFiles.getPaths(Setting.getSyncPaths()));
        expanded.add("");
        selected.forEach(this::expandPath);
        binding.recycler.setHasFixedSize(false);
        binding.recycler.addItemDecoration(new SpaceItemDecoration(1, 4));
        binding.recycler.setAdapter(adapter = new DirAdapter());
        rebuild();
    }

    @Override
    protected void initEvent() {
        binding.up.setOnClickListener(v -> collapseAll());
        binding.refresh.setOnClickListener(v -> rebuild());
        binding.reset.setOnClickListener(v -> reset());
        binding.negative.setOnClickListener(v -> dismiss());
        binding.positive.setOnClickListener(v -> onPositive());
    }

    @Override
    @NonNull
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        Dialog dialog = super.onCreateDialog(savedInstanceState);
        // 摆位在 show 之前落定（原 onStart 里 setWidth 是出框后改宽，会动一下）
        // 宽写死 331dp（C1 钉死批：原 setWidth 因子 横0.52/竖0.92，360dp 竖屏 =331.2→331；本框无高代码、高不动）
        // 高写死 522dp（2026-11-24 补钉，与同批框同口径）：内容实测求和——根内距
        // 上 16＋下 12＋标题行 32（20sp＋底垫 8）＋摘要两行 36（13sp×2，maxLines=2
        // 全显形态）＋工具行 46（上距 10＋行高 36）＋目录列表区 328（上距 8＋
        // maxHeight 320 封顶、区内滚）＋钮行 52（上距 12＋行高 40）＝522；目录再
        // 多也在列表区内滚（布局 app:maxHeight 既有封顶），总高不随目录数变。
        if (dialog.getWindow() != null) {
            android.view.WindowManager.LayoutParams lp = dialog.getWindow().getAttributes();
            lp.width = ResUtil.dp2px(331);
            lp.height = ResUtil.dp2px(522);
            lp.gravity = android.view.Gravity.CENTER;
            dialog.getWindow().setAttributes(lp);
        }
        return dialog;
    }

    public void onStart() {
        super.onStart();
    }

    private void rebuild() {
        items.clear();
        appendChildren("", 0);
        adapter.notifyDataSetChanged();
        updateState();
    }

    private void appendChildren(String path, int depth) {
        File root;
        File dir;
        try {
            root = Path.root().getCanonicalFile();
            dir = path.isEmpty() ? root : new File(root, path).getCanonicalFile();
            if (!inside(root, dir) || !dir.isDirectory()) return;
            File[] files = dir.listFiles(file -> file.isDirectory() && !file.getName().startsWith("."));
            if (files != null) Arrays.sort(files, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
            int count = 0;
            for (File file : files == null ? new File[0] : files) {
                if (count++ >= TREE_LIMIT) break;
                String child = relativeTo(root, file);
                if (child.isEmpty()) continue;
                Item item = new Item(file.getName(), child, depth, hasChildren(file));
                items.add(item);
                if (expanded.contains(child)) appendChildren(child, depth + 1);
            }
        } catch (Exception ignored) {
            // 可忽略：逐目录列表探针，读不动的目录按空目录处理、其余目录照常
            // 列出，不写任何状态。
        }
    }

    private boolean hasChildren(File dir) {
        File[] files = dir.listFiles(file -> file.isDirectory() && !file.getName().startsWith("."));
        return files != null && files.length > 0;
    }

    private void collapseAll() {
        expanded.clear();
        expanded.add("");
        selected.forEach(this::expandPath);
        rebuild();
    }

    private void reset() {
        selected.clear();
        selected.addAll(SyncFiles.getPaths(SyncFiles.DEFAULT_PATHS));
        collapseAll();
    }

    private void toggle(String path) {
        path = SyncFiles.normalize(path);
        if (path.isEmpty()) return;
        if (selected.contains(path)) selected.remove(path);
        else selected.add(path);
        rebuild();
    }

    private void toggleExpanded(String path) {
        path = SyncFiles.normalize(path);
        if (expanded.contains(path)) expanded.remove(path);
        else expanded.add(path);
        rebuild();
    }

    private void expandPath(String path) {
        path = SyncFiles.normalize(path);
        while (!path.isEmpty()) {
            int index = path.lastIndexOf('/');
            path = index < 0 ? "" : path.substring(0, index);
            expanded.add(path);
        }
    }

    private void onPositive() {
        Setting.putSyncPaths(SyncFiles.getPathsText(new ArrayList<>(selected)));
        if (callback != null) callback.run();
        dismiss();
    }

    private void updateState() {
        binding.current.setText("/");
        binding.up.setEnabled(expanded.size() > 1);
        binding.recycler.setVisibility(items.isEmpty() ? View.GONE : View.VISIBLE);
        binding.empty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
        List<String> paths = SyncFiles.getPaths(SyncFiles.getPathsText(new ArrayList<>(selected)));
        selected.clear();
        selected.addAll(paths);
        binding.summary.setText(paths.isEmpty() ? getString(R.string.sync_paths_selected_empty) : getString(R.string.sync_paths_selected, TextUtils.join(", ", paths)));
    }

    private boolean inside(File root, File file) throws IOException {
        String rootPath = root.getCanonicalPath();
        String filePath = file.getCanonicalPath();
        return filePath.equals(rootPath) || filePath.startsWith(rootPath + File.separator);
    }

    private String relativeTo(File root, File file) throws IOException {
        return root.toPath().relativize(file.getCanonicalFile().toPath()).toString().replace(File.separatorChar, '/');
    }

    private static class Item {

        private final String name;
        private final String path;
        private final int depth;
        private final boolean hasChildren;

        private Item(String name, String path, int depth, boolean hasChildren) {
            this.name = name;
            this.path = path;
            this.depth = depth;
            this.hasChildren = hasChildren;
        }
    }

    private class DirAdapter extends RecyclerView.Adapter<DirAdapter.ViewHolder> {

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new ViewHolder(AdapterSyncPathDirBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            holder.bind(items.get(position));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        private class ViewHolder extends RecyclerView.ViewHolder {

            private final AdapterSyncPathDirBinding binding;

            private ViewHolder(@NonNull AdapterSyncPathDirBinding binding) {
                super(binding.getRoot());
                this.binding = binding;
            }

            private void bind(Item item) {
                ViewGroup.MarginLayoutParams iconParams = (ViewGroup.MarginLayoutParams) binding.icon.getLayoutParams();
                iconParams.leftMargin = ResUtil.dp2px(4 + item.depth * INDENT_DP);
                binding.icon.setLayoutParams(iconParams);
                binding.name.setText(item.name);
                binding.path.setText(item.path);
                binding.check.setChecked(selected.contains(item.path));
                binding.getRoot().setOnClickListener(v -> toggle(item.path));
                binding.getRoot().setOnKeyListener((v, keyCode, event) -> {
                    if (event.getAction() != KeyEvent.ACTION_DOWN || keyCode != KeyEvent.KEYCODE_DPAD_RIGHT) return false;
                    if (item.hasChildren) toggleExpanded(item.path);
                    return true;
                });
                binding.enter.setVisibility(item.hasChildren ? View.VISIBLE : View.INVISIBLE);
                binding.enter.setImageResource(expanded.contains(item.path) ? R.drawable.ic_detail_minus : R.drawable.ic_detail_plus);
                binding.enter.setOnClickListener(v -> {
                    if (item.hasChildren) toggleExpanded(item.path);
                });
            }
        }
    }
}
