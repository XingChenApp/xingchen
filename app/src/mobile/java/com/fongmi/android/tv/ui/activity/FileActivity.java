package com.fongmi.android.tv.ui.activity;

import android.app.Activity;
import android.content.Intent;
import android.text.TextUtils;
import android.net.Uri;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.databinding.ActivityFileBinding;
import com.fongmi.android.tv.ui.adapter.FileAdapter;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.fongmi.android.tv.utils.PermissionUtil;
import com.github.catvod.utils.Path;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class FileActivity extends BaseActivity implements FileAdapter.OnClickListener {

    private ActivityFileBinding mBinding;
    private FileAdapter mAdapter;
    private File dir;
    private boolean selectDir;

    private boolean isRoot() {
        return Path.root().equals(dir);
    }

    @Override
    protected ViewBinding getBinding() {
        // 两套主题彻底分开（双布局，照 HistoryActivity 模板）：素白＝现行 activity_file
        // （顶栏亮面＋路径副行）；磨砂＝activity_file_old（改前形态逐字存＋subtitle
        // GONE 同类型占位）。两布局 id/类型逐个全等，同一 binding 通用。
        return mBinding = com.xingchen.tv.theme.SkinSwap.isSubai() ? ActivityFileBinding.inflate(getLayoutInflater()) : ActivityFileBinding.bind(getLayoutInflater().inflate(com.fongmi.android.tv.R.layout.activity_file_old, null, false));
    }

    /** 本页皮面按当前皮重绘：页面底走 SkinSwap.pageBackground（素白 xc_home_page_bg／磨砂清底）。 */
    private void applySkin() {
        com.xingchen.tv.theme.SkinSwap.pageBackground(mBinding.getRoot());
    }

    @Override
    public void setSupportActionBar(@Nullable Toolbar toolbar) {
        super.setSupportActionBar(toolbar);
        setTitle("");
    }

    @Override
    protected void initView(Bundle savedInstanceState) {
        selectDir = getIntent().getBooleanExtra("select_dir", false);
        setSupportActionBar(mBinding.toolbar);
        applySkin();
        // 顶栏配套只限素白（照 HistoryActivity）：根顶垫摘掉、顶栏亮面吃状态栏区；
        // 磨砂支一字不动（老布局 fits 顶垫本形）。
        if (com.xingchen.tv.theme.SkinSwap.isSubai()) {
            com.xingchen.tv.theme.SkinSwap.rootTopToBar(mBinding.getRoot());
            com.xingchen.tv.theme.SkinSwap.barEatsStatusArea(mBinding.toolbar);
        }
        setRecyclerView();
        mBinding.progressLayout.setEmptySubText(getString(com.fongmi.android.tv.R.string.empty_sub_file));
        checkPermission();
    }

    @Override
    protected void onResume() {
        super.onResume();
        applySkin();
    }

    private void setRecyclerView() {
        mBinding.recycler.setHasFixedSize(true);
        mBinding.recycler.setAdapter(mAdapter = new FileAdapter(this));
        mBinding.recycler.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                mAdapter.scheduleWindowUpdate(recyclerView);
            }
        });
    }

    /** 文件浏览入口（hiker://explore 路由用）：path 可为空，空则从根目录开始。 */
    public static void start(Activity activity, String path) {
        Intent intent = new Intent(activity, FileActivity.class);
        if (!TextUtils.isEmpty(path)) intent.putExtra("path", path);
        activity.startActivity(intent);
    }

    private void checkPermission() {
        String startPath = getIntent().getStringExtra("path");
        File startDir = !TextUtils.isEmpty(startPath) ? new File(startPath) : Path.root();
        if (!startDir.isDirectory()) startDir = Path.root();
        File finalStartDir = startDir;
        PermissionUtil.requestFile(this, allGranted -> update(finalStartDir));
    }

    private void update(File dir) {
        mBinding.recycler.scrollToPosition(0);
        mAdapter.addAll(this.dir = dir, list(dir), selectDir);
        // 顶栏文案按态（B 稿 12）：素白＝标题当前文件夹名＋副行完整路径；
        // 磨砂＝改前本形（标题只挂完整路径，subtitle 在老布局为 GONE 占位、不写）。
        if (com.xingchen.tv.theme.SkinSwap.isSubai()) {
            String name = dir.getName();
            mBinding.title.setText(TextUtils.isEmpty(name) ? dir.getAbsolutePath() : name);
            mBinding.subtitle.setText(dir.getAbsolutePath());
        } else {
            mBinding.title.setText(dir.getAbsolutePath());
        }
        mBinding.progressLayout.showContent(true, mAdapter.getItemCount());
    }

    private List<File> list(File dir) {
        if (!selectDir) return Path.list(dir);
        File[] files = dir.listFiles(File::isDirectory);
        if (files == null) return new ArrayList<>();
        Path.sort(files);
        return Arrays.asList(files);
    }

    @Override
    public void onItemClick(File file) {
        if (file.isDirectory()) {
            update(file);
        } else {
            setResult(RESULT_OK, new Intent().setData(Uri.fromFile(file)));
            finish();
        }
    }

    @Override
    public void onCurrentDirClick(File dir) {
        if (dir == null) return;
        setResult(RESULT_OK, new Intent().setData(Uri.fromFile(dir)));
        finish();
    }

    @Override
    protected void onBackInvoked() {
        if (isRoot()) {
            super.onBackInvoked();
        } else {
            update(dir.getParentFile());
        }
    }
}
