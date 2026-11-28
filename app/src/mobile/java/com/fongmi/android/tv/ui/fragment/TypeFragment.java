package com.fongmi.android.tv.ui.fragment;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.Product;
import com.fongmi.android.tv.api.SiteApi;
import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.bean.Result;
import com.fongmi.android.tv.ui.ActionResult;
import com.fongmi.android.tv.bean.Site;
import com.fongmi.android.tv.bean.Style;
import com.fongmi.android.tv.bean.Value;
import com.fongmi.android.tv.bean.Vod;
import com.fongmi.android.tv.databinding.FragmentTypeBinding;
import com.fongmi.android.tv.model.SiteViewModel;
import com.fongmi.android.tv.ui.activity.SearchActivity;
import com.fongmi.android.tv.utils.CoverRatioCache;
import com.fongmi.android.tv.utils.ShortDramaHelper;
import com.fongmi.android.tv.ui.activity.VideoActivity;
import com.fongmi.android.tv.ui.adapter.VodAdapter;
import com.fongmi.android.tv.ui.base.BaseFragment;
import com.fongmi.android.tv.ui.custom.CustomScroller;
import com.fongmi.android.tv.ui.custom.VodPreloader;
import com.fongmi.android.tv.utils.ResUtil;

import java.util.HashMap;

public class TypeFragment extends BaseFragment implements CustomScroller.Callback, VodAdapter.OnClickListener, SwipeRefreshLayout.OnRefreshListener, ActionResult.Host {

    private HashMap<String, String> mExtends;
    private long mCoverGen = -1;
    private FragmentTypeBinding mBinding;
    private CustomScroller mScroller;
    private SiteViewModel mViewModel;
    private VodAdapter mAdapter;

    public static TypeFragment newInstance(String key, String typeId, Style style, HashMap<String, String> extend, boolean folder, int y) {
        Bundle args = new Bundle();
        args.putInt("y", y);
        args.putString("key", key);
        args.putString("typeId", typeId);
        args.putBoolean("folder", folder);
        args.putParcelable("style", style);
        args.putSerializable("extend", extend);
        TypeFragment fragment = new TypeFragment();
        fragment.setArguments(args);
        return fragment;
    }

    private String getKey() {
        return getArguments().getString("key");
    }

    private String getTypeId() {
        return getArguments().getString("typeId");
    }

    private String getTypeName() {
        try {
            com.fongmi.android.tv.bean.Class type = getParent().getType();
            return type == null ? "" : type.getTypeName();
        } catch (Exception e) {
            return "";
        }
    }

    private Style getStyle() {
        if (isFolder()) return Style.list();
        Style siteStyle = getSite().getStyle(getArguments().getParcelable("style"));
        return applyUserCoverStyle(siteStyle);
    }

    private Style applyUserCoverStyle(Style siteStyle) {
        try {
            android.content.SharedPreferences sp = requireActivity().getSharedPreferences("xingchen", android.content.Context.MODE_PRIVATE);
            String orient = sp.getString("cover_orient", "portrait");
            String ratioStr = sp.getString("cover_ratio", "2:3");
            float ratio = parseRatio(ratioStr);
            if ("landscape".equals(orient)) {
                // Landscape: ratio > 1.0, use 16:9 or inverse of portrait ratio
                float landRatio = ratio > 0 && ratio < 1.0f ? 1.0f / ratio : 1.33f;
                return new Style("rect", landRatio);
            } else {
                // Portrait: use user's ratio, never OVAL
                return new Style("rect", ratio > 0 ? ratio : 0.75f);
            }
        } catch (Exception e) {
            return siteStyle;
        }
    }

    private float parseRatio(String ratioStr) {
        try {
            if (ratioStr == null) return 0.75f;
            String[] parts = ratioStr.split(":");
            if (parts.length == 2) {
                float w = Float.parseFloat(parts[0].trim());
                float h = Float.parseFloat(parts[1].trim());
                if (h > 0) return w / h;
            }
        } catch (Exception e) { /* ignore */ }
        return 0.75f;
    }

    private HashMap<String, String> getExtend() {
        return (HashMap<String, String>) getArguments().getSerializable("extend");
    }

    private int getY() {
        return getArguments().getInt("y");
    }

    private boolean isFolder() {
        return getArguments().getBoolean("folder");
    }

    private boolean isHome() {
        return "home".equals(getTypeId());
    }

    private Site getSite() {
        return VodConfig.get().getSite(getKey());
    }

    private FolderFragment getParent() {
        return (FolderFragment) getParentFragment();
    }

    @Override
    protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
        return mBinding = FragmentTypeBinding.inflate(inflater, container, false);
    }

    @Override
    protected void initView() {
        mBinding.progressLayout.setEmptySubText(getString(com.fongmi.android.tv.R.string.empty_sub_type));
        mBinding.progressLayout.showProgress();
        mScroller = new CustomScroller(this);
        mExtends = getExtend();
        mCoverGen = readCoverGen();
        setRecyclerView();
        setViewModel();
        getVideo();
    }

    @Override
    protected void initEvent() {
        mBinding.swipeLayout.setOnRefreshListener(this);
        mBinding.recycler.addOnScrollListener(mScroller);
        mBinding.recycler.addOnScrollListener(new VodPreloader());
    }

    private void setRecyclerView() {
        mBinding.recycler.setTranslationY(-ResUtil.dp2px(getY()));
        mBinding.recycler.setHasFixedSize(true);
        mBinding.recycler.setItemViewCacheSize(8);
        setStyle(getStyle());
    }

    private void setStyle(Style style) {
        mBinding.recycler.setAdapter(mAdapter = new VodAdapter(this, style, Product.getSpec(requireActivity(), style)));
        mAdapter.setSiteKey(getKey());
        mBinding.recycler.setLayoutManager(style.isList() ? new LinearLayoutManager(requireActivity()) : new GridLayoutManager(getContext(), Product.getColumn(requireActivity(), style)));
        if (mBinding.recycler.getLayoutManager() instanceof GridLayoutManager) {
            ((GridLayoutManager) mBinding.recycler.getLayoutManager()).setInitialPrefetchItemCount(6);
        }
    }

    private void setViewModel() {
        mViewModel = new ViewModelProvider(this).get(SiteViewModel.class);
        mViewModel.getResult().observe(getViewLifecycleOwner(), this::setAdapter);
        mViewModel.getAction().observe(getViewLifecycleOwner(), result -> ActionResult.consume(getActivity(), result, this));
    }

    private void getVideo() {
        mScroller.reset();
        mAdapter.clear(() -> {
            if (!mBinding.swipeLayout.isRefreshing()) mBinding.progressLayout.showProgress();
            if (isHome()) {
                // 独立托管（父不是 VodFragment）时 getResult() 返 null：无数据可设就不设，
                // 不许把 null 喂给 setAdapter（它会直解 getList() 崩）
                Result result = getParent().getResult();
                if (result != null) setAdapter(result);
            }
            else getVideo(getTypeId(), "1");
        });
    }

    private void getVideo(String typeId, String page) {
        mViewModel.categoryContent(getKey(), typeId, page, true, mExtends);
    }

    private void setAdapter(Result result) {
        boolean first = mScroller.first();
        int size = result.getList().size();
        mBinding.progressLayout.showContent(first, size);
        mBinding.swipeLayout.setRefreshing(false);
        mScroller.endLoading(result);
        // 到达侧断代（2026-11-21 抠账第二轮第六节形态甲）：第一面结果到达
        // 即整表替换，空结果也替换——旧形「有数据才 addVideo」让空结果不碰
        // 适配器，清表只在发请求侧，旧源数据因此能赖在新源页里。续页仍走
        // addVideo 追加（翻页语义不变）。整表替换同时让 LiveData 重投递
        // 幂等：同一发第一面结果重投只会替换，不再追加出重复行。
        if (first) setFirstPage(result);
        else if (size > 0) addVideo(result);
    }

    public boolean isHomePage() {
        return isHome();
    }

    // 父级首页取数（VodFragment.homeContent）的完成点递交：新一发首页结果
    // 落到本页签收口——下拉圈是本页签自己开的，只能由本页签在收到结果时
    // 收（setAdapter 内含 setRefreshing(false) 与第一面整表替换）。旧形
    // onRefresh 委托父级取数后寄望「本页随 pager 重建被替换、圈随旧页一
    // 同结束」，2026-11-13 适配器改终身一个、同源同分类页又按身份保页
    // （切源断代 POSITION_UNCHANGED），页不再死、结果也不回本页签，圈
    // 就永远挂着。滚动状态先 reset 与 getVideo 发起侧同口径：本页签
    // onLoadMore 恒 false、页码恒 1，结果恒走第一面整表替换。
    public void onHomeResult(Result result) {
        mScroller.reset();
        setAdapter(result);
    }

    private void addVideo(Result result) {
        Style style = result.getVod().getStyle(getStyle());
        if (!style.equals(mAdapter.getStyle())) setStyle(style);
        mAdapter.addAll(result.getList(), this::checkMore);
    }

    // 第一面整表替换：样式跟随只在有数据时做（空表时 getVod 是占位对象，
    // 不拿它的样式改适配器），名单本体无论空不空都换成这一发的结果。
    private void setFirstPage(Result result) {
        if (!result.getList().isEmpty()) {
            Style style = result.getVod().getStyle(getStyle());
            if (!style.equals(mAdapter.getStyle())) setStyle(style);
        }
        mAdapter.setItems(result.getList(), this::checkMore);
    }

    // 动作回的整页（协议 E2：原样呈现）：整页替换本页条目。与分类页分工——
    // 分类走 addVideo 续页追加，动作页是一次成页的替换。
    private void setActionPage(Result result) {
        mBinding.progressLayout.showContent(true, result.getList().size());
        mBinding.swipeLayout.setRefreshing(false);
        mScroller.reset();
        mScroller.endLoading(result);
        Style style = result.getVod().getStyle(getStyle());
        if (!style.equals(mAdapter.getStyle())) setStyle(style);
        mAdapter.setItems(result.getList());
    }

    @Override
    public void onActionPage(Result result) {
        setActionPage(result);
    }

    @Override
    public void onActionRefresh() {
        onRefresh();
    }

    @Override
    public void onActionSubmit(String action) {
        mViewModel.action(getKey(), action);
    }

    private void checkMore() {
        mBinding.recycler.post(() -> {
            if (isHome()) return;
            mScroller.checkMore(mBinding.recycler);
        });
    }

    public void scrollToTop() {
        mBinding.recycler.smoothScrollToPosition(0);
    }

    public void setFilter(String key, Value value) {
        if (value.isSelected()) mExtends.put(key, value.getV());
        else mExtends.remove(key);
        onRefresh();
    }

    @Override
    public void onRefresh() {
        // 「首页」页签不自己拉首页：回列表页那一发统一刷新（页签栏与列表同源更新）；
        // 结果由父级在完成点经 onHomeResult 递回本页签收口（名单与下拉圈都在本页签）。
        if (isHome()) getParent().refreshHome();
        else getVideo();
    }

    @Override
    public boolean onLoadMore(String page) {
        if (isHome()) return false;
        getVideo(getTypeId(), page);
        return true;
    }

    @Override
    public void onItemClick(Vod item, android.view.View coverView) {
        if (item.isAction()) {
            if (!ActionResult.handleCard(requireActivity(), item, json -> mViewModel.action(getKey(), json)))
                mViewModel.action(getKey(), item.getAction().isEmpty() ? item.getId() : item.getAction());
        } else if (item.isFolder()) {
            getParent().openFolder(item.getId(), mExtends);
        } else {
            if (getSite().isIndex()) SearchActivity.start(requireActivity(), item.getName());
            else if (ShortDramaHelper.shouldDirectPlay(getKey(), getTypeId(), getTypeName())) VideoActivity.startShortDrama(requireActivity(), getKey(), item.getId(), item.getName(), item.getPic());
            else if (ShortDramaHelper.isLiveShortDramaCover(coverView, item.getPic())) VideoActivity.startShortDrama(requireActivity(), getKey(), item.getId(), item.getName(), item.getPic());
            else VideoActivity.start(requireActivity(), getKey(), item.getId(), item.getName(), item.getPic(), isFolder() ? item.getName() : null);
        }
    }

    @Override
    public boolean onLongClick(Vod item) {
        if (item.isAction() || item.isFolder()) return false;
        SearchActivity.start(requireActivity(), item.getName());
        return true;
    }

    @Override
    public void onResume() {
        super.onResume();
        checkCoverChanged();
        // 旧代 jar 动作条目在自有 UI 里改了状态（域名／cookie 等）：回列表时消费 dirty 标刷新一次。
        if (SiteApi.consumeStubDirty(getKey())) onRefresh();
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!hidden) checkCoverChanged();
    }

    private long readCoverGen() {
        try {
            return requireActivity().getSharedPreferences("xingchen", android.content.Context.MODE_PRIVATE).getLong("cover_gen", 0);
        } catch (Exception e) {
            return mCoverGen;
        }
    }

    public void checkCoverChanged() {
        try {
            // 按代次比对而非消费一次性标志：每个碎片各自记住已应用的代次，
            // 先 resume 的碎片不再把变更吞掉，其余页签也能各自刷新到新样式。
            long gen = readCoverGen();
            if (gen != mCoverGen) {
                refreshCoverStyle();
                mCoverGen = gen;
            }
        } catch (Exception e) { e.printStackTrace(); }
    }

    private void refreshCoverStyle() {
        try {
            if (mAdapter == null || mAdapter.getItemCount() == 0) {
                // 数据为空时也先纠正列数（原地改 span，不换 LayoutManager）
                try {
                    Style ns = getStyle();
                    if (!ns.isList()) {
                        int nc = Product.getColumn(requireActivity(), ns);
                        androidx.recyclerview.widget.RecyclerView.LayoutManager l = mBinding.recycler.getLayoutManager();
                        if (l instanceof GridLayoutManager glm && glm.getSpanCount() != nc) glm.setSpanCount(nc);
                    }
                } catch (Exception ignored) { }
                onRefresh();
                return;
            }
            Style newStyle = getStyle();
            int newColumn = com.fongmi.android.tv.Product.getColumn(requireActivity(), newStyle);
            int[] newSpec = com.fongmi.android.tv.Product.getSpec(requireActivity(), newStyle);
            androidx.recyclerview.widget.RecyclerView.LayoutManager lm = mBinding.recycler.getLayoutManager();
            int curColumn = (lm instanceof androidx.recyclerview.widget.GridLayoutManager)
                    ? ((androidx.recyclerview.widget.GridLayoutManager) lm).getSpanCount() : -1;
            boolean styleChanged = !newStyle.equals(mAdapter.getStyle());
            boolean specChanged = !java.util.Arrays.equals(newSpec, mAdapter.getSize());
            boolean columnChanged = !newStyle.isList() && curColumn != newColumn;
            if (!styleChanged && !specChanged && !columnChanged) return;
            // 原地变更（他 2026-11-16 令：封面切换不回顶不重排）：adapter 与
            // LayoutManager 都不换，滚动锚点由 LM 按位置保住；列数用
            // setSpanCount 原地改；样式/规格换到同一 adapter 上，全量重绑
            // 让每行按新比例重套尺寸。原先整表换 adapter＋换 LM 必然回顶。
            mAdapter.applyStyle(newStyle, newSpec);
            if (newStyle.isList()) {
                if (!(lm instanceof androidx.recyclerview.widget.LinearLayoutManager)
                        || lm instanceof androidx.recyclerview.widget.GridLayoutManager) {
                    swapLayoutManagerKeepingScroll(new androidx.recyclerview.widget.LinearLayoutManager(requireActivity()));
                }
            } else if (lm instanceof androidx.recyclerview.widget.GridLayoutManager glm) {
                if (glm.getSpanCount() != newColumn) glm.setSpanCount(newColumn);
            } else {
                swapLayoutManagerKeepingScroll(new androidx.recyclerview.widget.GridLayoutManager(getContext(), newColumn));
            }
            mAdapter.notifyItemRangeChanged(0, mAdapter.getItemCount());
        } catch (Exception e) {
            e.printStackTrace();
            onRefresh();
        }
    }

    /** 万一切换列表/网格形态必须换 LayoutManager 时，保住首个可见条目位置与偏移，不回顶。 */
    private void swapLayoutManagerKeepingScroll(androidx.recyclerview.widget.RecyclerView.LayoutManager newLm) {
        androidx.recyclerview.widget.RecyclerView.LayoutManager old = mBinding.recycler.getLayoutManager();
        int pos = -1;
        int offset = 0;
        if (old instanceof androidx.recyclerview.widget.LinearLayoutManager llm) {
            pos = llm.findFirstVisibleItemPosition();
            android.view.View first = pos >= 0 ? llm.findViewByPosition(pos) : null;
            if (first != null) offset = first.getTop() - mBinding.recycler.getPaddingTop();
        }
        mBinding.recycler.setLayoutManager(newLm);
        if (pos >= 0 && newLm instanceof androidx.recyclerview.widget.LinearLayoutManager nllm) {
            nllm.scrollToPositionWithOffset(pos, offset);
        }
    }

    private String getUserOrient() {
        try {
            return requireActivity().getSharedPreferences("xingchen", android.content.Context.MODE_PRIVATE)
                .getString("cover_orient", "portrait");
        } catch (Exception e) {
            return "portrait";
        }
    }


}