package com.fongmi.android.tv.ui.activity;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.Toolbar;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.bean.Class;
import com.fongmi.android.tv.bean.Result;
import com.fongmi.android.tv.databinding.ActivityFolderBinding;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.fongmi.android.tv.ui.fragment.FolderFragment;

public class FolderActivity extends BaseActivity {

    private ActivityFolderBinding mBinding;

    public static void start(Activity activity, String key, Result result) {
        if (result == null || result.getTypes().isEmpty()) return;
        Intent intent = new Intent(activity, FolderActivity.class);
        intent.putExtra("key", key);
        intent.putExtra("result", result);
        activity.startActivity(intent);
    }

    private String getKey() {
        return getIntent().getStringExtra("key");
    }

    private Result getResult() {
        return getIntent().getParcelableExtra("result");
    }

    @Override
    protected ViewBinding getBinding() {
        // 两套主题彻底分开（双布局，照 HistoryActivity 模板）：素白＝现行 activity_folder
        // （顶栏亮面＋右下筛选 FAB）；磨砂＝activity_folder_old（改前形态逐字存＋filterFab
        // GONE 同类型占位）。两布局 id/类型逐个全等，同一 binding 通用。
        return mBinding = com.xingchen.tv.theme.SkinSwap.isSubai() ? ActivityFolderBinding.inflate(getLayoutInflater()) : ActivityFolderBinding.bind(getLayoutInflater().inflate(R.layout.activity_folder_old, null, false));
    }

    /** 本页皮面按当前皮重绘：页面底走 SkinSwap.pageBackground（素白 xc_home_page_bg／磨砂清底）。 */
    private void applySkin() {
        com.xingchen.tv.theme.SkinSwap.pageBackground(mBinding.getRoot());
    }

    private boolean hasFilters() {
        Result result = getResult();
        Class type = result == null || result.getTypes().isEmpty() ? null : result.getTypes().get(0);
        return type != null && type.getFilters() != null && !type.getFilters().isEmpty();
    }

    @Override
    public void setSupportActionBar(@Nullable Toolbar toolbar) {
        super.setSupportActionBar(toolbar);
    }

    @Override
    protected void initView(Bundle savedInstanceState) {
        setSupportActionBar(mBinding.toolbar);
        applySkin();
        // 顶栏配套＋筛选入口只限素白（照 HistoryActivity）：根顶垫摘掉、顶栏亮面吃
        // 状态栏区；筛选入口照 B 稿 13 换右下圆角方形钮（与分类页同形，SkinSwap.fab
        // 落 tint/圆角），显隐口径与改前顶栏菜单同（本分类无筛选定义时不露钮），
        // 点击走 FolderFragment.showFilter→与分类页共用的 FilterDialog（已落、不重做）。
        // 磨砂支一字不动：入口仍是顶栏菜单（onCreateOptionsMenu 磨砂支）。
        if (com.xingchen.tv.theme.SkinSwap.isSubai()) {
            com.xingchen.tv.theme.SkinSwap.rootTopToBar(mBinding.getRoot());
            com.xingchen.tv.theme.SkinSwap.barEatsStatusArea(mBinding.toolbar);
            com.xingchen.tv.theme.SkinSwap.fabTwin(mBinding.filterFab);
            mBinding.filterFab.setVisibility(hasFilters() ? android.view.View.VISIBLE : android.view.View.GONE);
            mBinding.filterFab.setOnClickListener(v -> {
                FolderFragment fragment = getFragment();
                if (fragment != null) fragment.showFilter();
            });
        }
        Result result = getResult();
        if (result == null || result.getTypes().isEmpty()) {
            finish();
            return;
        }
        Class type = result.getTypes().get(0);
        setTitle(type.getTypeName());
        getSupportFragmentManager().beginTransaction().replace(R.id.container, FolderFragment.newInstance(getKey(), type, 8), "0").commit();
    }

    @Override
    protected void onResume() {
        super.onResume();
        applySkin();
    }

    private FolderFragment getFragment() {
        return (FolderFragment) getSupportFragmentManager().findFragmentByTag("0");
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        // 素白筛选入口在右下 FAB（initView 素白支），顶栏不再出菜单；磨砂照改前本形。
        if (com.xingchen.tv.theme.SkinSwap.isSubai()) return false;
        getMenuInflater().inflate(R.menu.menu_folder, menu);
        return true;
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        // 页内筛选入口（Tp-23）：本分类无筛选定义时不露钮，与首页筛选 FAB 的显隐口径一致；
        // 显隐只读 intent 里的入口分类，不依赖碎片挂载时机
        MenuItem filter = menu.findItem(R.id.filter);
        if (filter != null) {
            Result result = getResult();
            Class type = result == null || result.getTypes().isEmpty() ? null : result.getTypes().get(0);
            filter.setVisible(type != null && type.getFilters() != null && !type.getFilters().isEmpty());
        }
        return super.onPrepareOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.filter) {
            FolderFragment fragment = getFragment();
            if (fragment != null) fragment.showFilter();
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    protected void onBackInvoked() {
        FolderFragment fragment = getFragment();
        if (fragment != null && fragment.canBack()) fragment.goBack();
        else super.onBackInvoked();
    }
}
