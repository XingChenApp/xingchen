package com.fongmi.android.tv.ui.fragment;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.FragmentSettingDanmakuBinding;
import com.fongmi.android.tv.impl.DanmakuListener;
import com.fongmi.android.tv.setting.DanmakuSetting;
import com.fongmi.android.tv.ui.base.BaseFragment;
import com.fongmi.android.tv.ui.dialog.DanmakuApiDialog;

public class SettingDanmakuFragment extends BaseFragment implements DanmakuListener {

    private FragmentSettingDanmakuBinding mBinding;
    /** 素白顶栏的让位监听是否已在本视图上注册（initView 经 onHiddenChanged 反复重入，重复注册会把已吃进的顶垫当基线叠加，只许注册一次；视图销毁时复位）。照 SettingPlayerFragment 同款。 */
    private boolean topBarArmed;

    public static SettingDanmakuFragment newInstance() {
        return new SettingDanmakuFragment();
    }

    private String getSwitch(boolean value) {
        return getString(value ? R.string.setting_on : R.string.setting_off);
    }

    private String getApiStatus() {
        return getString(DanmakuSetting.hasValidApiUrl() ? R.string.yes : R.string.none);
    }

    /**
     * 两套主题彻底分开（双布局）：素白（新样子整套）走现行 fragment_setting_danmaku（顶栏亮面＋
     * 全幅平铺行，照 SettingPlayerFragment 素白同族定式）；磨砂（老样子整套）手工 inflate
     * fragment_setting_danmaku_old（原布局逐字转存，仅顶栏补了绑定所需的 id）＋bind。
     * 两布局 id 逐个同名同类型（toolbar／danmakuLoad／danmakuLoadText／danmakuApi／danmakuApiText／
     * danmakuAuto／danmakuAutoText／danmakuSpider／danmakuSpiderText），同一份 binding 与同一套
     * 接线通用；本方法之外不按皮分叉——行值回填、弹窗接线、显隐两皮共用原逻辑。
     */
    @Override
    protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
        if (com.xingchen.tv.theme.SkinSwap.isSubai()) {
            return mBinding = FragmentSettingDanmakuBinding.inflate(inflater, container, false);
        }
        View root = inflater.inflate(R.layout.fragment_setting_danmaku_old, container, false);
        return mBinding = FragmentSettingDanmakuBinding.bind(root);
    }

    /**
     * 素白顶栏吃状态栏区＋宿主让位在本面内闭环（照 SettingPlayerFragment 同款落法）：
     * 本面承载在 HomeActivity 的页签容器里（底栏第 4 签、位 3）——容器顶垫由
     * WebHomeChromeController 按「设置各页在前」统一写成状态栏高，那是给无顶栏页
     * 让位的；本面顶栏（亮面 xc_bar_face_top）自吃状态栏区后（barEatsStatusArea），
     * 容器再垫同高就是双算。故本面在根的 insets 派发里收回容器顶垫——派发顺序
     * 祖先在前，宿主监听先写、本面后收，每次派发都闭环；只收顶垫，左右／底垫
     * （导航区让位）照宿主原样。磨砂档一律不注册、不收垫。
     * 注：HomeActivity 侧 applySettingHostTop 判据已含位 2（播放设置签）与位 3（本签）
     * ——currentPosition == 2 与 == 3 时宿主侧同口径收回容器顶垫，位 3 的收尾已落；
     * 本面 insets 派发收垫与宿主同口径，每次派发都闭环。
     */
    private void armTopBar() {
        if (topBarArmed) return;
        topBarArmed = true;
        com.xingchen.tv.theme.SkinSwap.barEatsStatusArea(mBinding.toolbar);
        View root = mBinding.getRoot();
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            eatHostTopPadding();
            return insets;
        });
        ViewCompat.requestApplyInsets(root);
    }

    /** 把宿主容器顶垫收回 0（仅本面可见且素白时；被其它页签盖住时不许动容器，顶垫归当面页）。 */
    private void eatHostTopPadding() {
        if (!com.xingchen.tv.theme.SkinSwap.isSubai() || isHidden() || mBinding == null) return;
        View root = mBinding.getRoot();
        if (root.getParent() instanceof View parent && parent.getPaddingTop() != 0) {
            parent.setPadding(parent.getPaddingLeft(), 0, parent.getPaddingRight(), parent.getPaddingBottom());
        }
    }

    @Override
    public void onDestroyView() {
        topBarArmed = false;
        super.onDestroyView();
    }

    @Override
    protected void initView() {
        if (com.xingchen.tv.theme.SkinSwap.isSubai()) armTopBar();
        mBinding.danmakuApiText.setText(getApiStatus());
        mBinding.danmakuAutoText.setText(getSwitch(DanmakuSetting.isAuto()));
        mBinding.danmakuLoadText.setText(getSwitch(DanmakuSetting.isLoad()));
        mBinding.danmakuSpiderText.setText(getSwitch(DanmakuSetting.isSpiderFirst()));
        updateApiVisibility();
    }

    @Override
    protected void initEvent() {
        mBinding.danmakuApi.setOnClickListener(this::onDanmakuApi);
        mBinding.danmakuAuto.setOnClickListener(this::setDanmakuAuto);
        mBinding.danmakuLoad.setOnClickListener(this::setDanmakuLoad);
        mBinding.danmakuSpider.setOnClickListener(this::setDanmakuSpider);
    }

    private void setDanmakuLoad(View view) {
        DanmakuSetting.putLoad(!DanmakuSetting.isLoad());
        mBinding.danmakuLoadText.setText(getSwitch(DanmakuSetting.isLoad()));
        updateApiVisibility();
    }

    private void updateApiVisibility() {
        boolean load = DanmakuSetting.isLoad();
        mBinding.danmakuApi.setVisibility(load ? View.VISIBLE : View.GONE);
        updateAutoVisibility();
    }

    private void updateAutoVisibility() {
        boolean show = DanmakuSetting.isLoad() && DanmakuSetting.hasValidApiUrl();
        mBinding.danmakuAuto.setVisibility(show ? View.VISIBLE : View.GONE);
        updateSpiderVisibility();
    }

    private void updateSpiderVisibility() {
        boolean show = DanmakuSetting.isLoad() && DanmakuSetting.hasValidApiUrl() && DanmakuSetting.isAuto();
        mBinding.danmakuSpider.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private void onDanmakuApi(View view) {
        DanmakuApiDialog.show(this);
    }

    @Override
    public void setDanmakuApi(String url) {
        DanmakuSetting.putApiUrl(url);
        mBinding.danmakuApiText.setText(getApiStatus());
        updateAutoVisibility();
    }

    private void setDanmakuAuto(View view) {
        DanmakuSetting.putAuto(!DanmakuSetting.isAuto());
        mBinding.danmakuAutoText.setText(getSwitch(DanmakuSetting.isAuto()));
        updateSpiderVisibility();
    }

    private void setDanmakuSpider(View view) {
        DanmakuSetting.putSpiderFirst(!DanmakuSetting.isSpiderFirst());
        mBinding.danmakuSpiderText.setText(getSwitch(DanmakuSetting.isSpiderFirst()));
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        if (!hidden) {
            initView();
            // 切回本面当刻先把容器顶垫收回（与 SettingPlayerFragment 同口径）。
            eatHostTopPadding();
        }
    }
}
