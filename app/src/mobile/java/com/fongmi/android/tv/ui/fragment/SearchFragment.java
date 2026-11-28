package com.fongmi.android.tv.ui.fragment;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewbinding.ViewBinding;


import com.fongmi.android.tv.App;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.ai.AiSearchParser;
import com.fongmi.android.tv.ai.AiStore;
import com.fongmi.android.tv.bean.Word;
import com.fongmi.android.tv.databinding.FragmentSearchBinding;
import com.fongmi.android.tv.impl.Callback;
import com.fongmi.android.tv.ui.adapter.RecordAdapter;
import com.fongmi.android.tv.ui.adapter.WordAdapter;
import com.fongmi.android.tv.ui.base.BaseFragment;
import com.fongmi.android.tv.ui.custom.CustomTextListener;
import com.fongmi.android.tv.ui.dialog.SearchSourceDialog;
import com.fongmi.android.tv.utils.SearchSuggest;
import com.fongmi.android.tv.utils.Util;
import com.github.catvod.net.OkHttp;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import okhttp3.Call;
import okhttp3.Response;

public class SearchFragment extends BaseFragment implements WordAdapter.OnClickListener, RecordAdapter.OnClickListener {

    private FragmentSearchBinding mBinding;
    private RecordAdapter mRecordAdapter;
    private WordAdapter mWordAdapter;
    private List<Word.Data> mIqiyiWords = new ArrayList<>();
    private List<Word.Data> mTencentWords = new ArrayList<>();
    private int mSuggestSeq;
    private boolean mAiParsing;

    public static SearchFragment newInstance(String keyword) {
        return newInstance(keyword, null);
    }

    public static SearchFragment newInstance(String keyword, String siteKey) {
        return newInstance(keyword, siteKey, null, null);
    }

    public static SearchFragment newInstance(String keyword, String siteKey, String pic, String wallPic) {
        Bundle args = new Bundle();
        args.putString("keyword", keyword);
        args.putString("siteKey", siteKey);
        args.putString("pic", pic);
        args.putString("wallPic", wallPic);
        SearchFragment fragment = new SearchFragment();
        fragment.setArguments(args);
        return fragment;
    }

    private String getKeyword() {
        return getArguments().getString("keyword");
    }

    private String getSiteKey() {
        return getArguments().getString("siteKey");
    }

    private String getPic() {
        return getArguments().getString("pic");
    }

    private String getWallPic() {
        return getArguments().getString("wallPic");
    }

    private boolean empty() {
        return mBinding.keyword.getText().toString().trim().isEmpty();
    }

    @Override
    protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
        return mBinding = com.xingchen.tv.theme.SkinSwap.isSubai() ? FragmentSearchBinding.inflate(getLayoutInflater()) : FragmentSearchBinding.bind(inflater.inflate(R.layout.fragment_search_old, container, false));
    }

    @Override
    protected void initView() {
        setRecyclerView();
        refreshAiHint();
        checkKeyword();
        applySkin();
        // 顶栏面连满状态栏区只限素白（他 2026-11-23 定版：状态栏跟顶栏面走）：
        // 宿主 activity_search 已摘 fits（片段铺满整窗），素白顶行面由本行自己
        // 吃掉顶部占用、亮面一直顶到屏幕上沿。磨砂没有顶栏、全壁纸：宿主顶垫
        // 由 SearchActivity 在磨砂下恢复（177 本形），本行不吃占用（他同日
        // 10:08 亲裁：只撤磨砂侧）。
        if (com.xingchen.tv.theme.SkinSwap.isSubai()) com.xingchen.tv.theme.SkinSwap.barEatsStatusArea(mBinding.searchHeader);
    }

    /** 本页皮面按当前皮（磨砂／素白）重绘：页面底（SkinSwap 统一口径，触发点照 VodFragment：initView／onResume／切回可见）。 */
    private void applySkin() {
        com.xingchen.tv.theme.SkinSwap.pageBackground(mBinding.getRoot());
    }

    @Override
    public void onResume() {
        super.onResume();
        applySkin();
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!hidden) applySkin();
    }

    /** AI 提示行：仅配置了智能搜片服务商时显示 */
    private void refreshAiHint() {
        boolean show = AiStore.resolveForFeature(requireContext(), AiStore.FEATURE_SMART_SEARCH) != null;
        mBinding.aiHint.setVisibility(show ? View.VISIBLE : View.GONE);
        if (show && !mAiParsing) {
            mBinding.aiHint.setText("✨ 试试说：周星驰的喜剧电影");
            // 字色按皮分清、与各自布局同值：素白＝稿金 #B8862E（fragment_search 布局），
            // 磨砂＝它自己的原值深灰 #464B53（fragment_search_old 布局）。原写法无分皮
            // 写死深灰，运行时把素白布局的金盖回深灰、素白下没真落（第五轮修复件 1）。
            mBinding.aiHint.setTextColor(com.xingchen.tv.theme.SkinSwap.isSubai() ? 0xFFB8862E : 0xFF464B53);
        }
    }

    private void setRecyclerView() {
        mBinding.wordRecycler.setHasFixedSize(false);
        mBinding.wordRecycler.setAdapter(mWordAdapter = new WordAdapter(this));
        mBinding.wordRecycler.setLayoutManager(new androidx.recyclerview.widget.LinearLayoutManager(getContext()));
        mBinding.recordRecycler.setHasFixedSize(false);
        mBinding.recordRecycler.setAdapter(mRecordAdapter = new RecordAdapter(this));
        mBinding.recordRecycler.setLayoutManager(new com.google.android.flexbox.FlexboxLayoutManager(getContext(), com.google.android.flexbox.FlexDirection.ROW));
    }

    @Override
    protected void initEvent() {
        mBinding.sourceSettings.setOnClickListener(v -> onSourceSettings());
        mBinding.clearHistory.setOnClickListener(v -> onClearHistory());
        mBinding.keyword.setOnEditorActionListener((textView, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) search();
            return true;
        });
        mBinding.keyword.addTextChangedListener(new CustomTextListener() {
            @Override
            public void afterTextChanged(Editable s) {
                getWord(s.toString());
            }
        });
    }

    private void onSourceSettings() {
        Util.hideKeyboard(mBinding.keyword);
        SearchSourceDialog.show(this);
    }

    private void onClearHistory() {
        // 清空先确认（S6-2）：与历史/收藏页清空同形——居中确认框、宽 320dp 在代码写死
        // （全 App 居中框口径，L6-1/K6-1 同款）；旧形垃圾桶一点即清全部搜索词、无确认
        androidx.appcompat.app.AlertDialog dialog = new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext(), R.style.ThemeOverlay_WebHTV_LightDialog)
                .setTitle(R.string.dialog_delete_record)
                .setMessage(R.string.dialog_delete_search_history)
                .setNegativeButton(R.string.dialog_negative, null)
                .setPositiveButton(R.string.dialog_positive, (d, which) -> mRecordAdapter.clear())
                .create();
        // 定版时机与高（W6 补漏 2026-11-24 口径）：原先 .show() 之后才钉宽、高留
        // WRAP_CONTENT——现改 show 之前一次落定：宽 320dp 写死；高按终宽实测
        // 窗面后写死为该实测值（文案恒定＝短框定高）；居中显式落。
        if (dialog.getWindow() != null) {
            android.view.WindowManager.LayoutParams lp = dialog.getWindow().getAttributes();
            lp.width = com.fongmi.android.tv.utils.ResUtil.dp2px(320);
            android.view.View decor = dialog.getWindow().getDecorView();
            decor.measure(android.view.View.MeasureSpec.makeMeasureSpec(lp.width, android.view.View.MeasureSpec.EXACTLY),
                    android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED));
            lp.height = decor.getMeasuredHeight();
            lp.gravity = android.view.Gravity.CENTER;
            dialog.getWindow().setAttributes(lp);
        }
        dialog.show();
    }

    @Override
    public void onDestroy() {
        // 搜索源选择只在本搜索页会话内有效：离页清掉，避免旧选择静默限制之后从
        // 历史/收藏/语音等其它入口进来的搜索（进程级静态量从不清理是深挖 F-01）。
        SearchSourceDialog.clearSelection();
        super.onDestroy();
    }

    private void checkKeyword() {
        boolean visible = requireActivity().getSupportFragmentManager().findFragmentByTag(CollectFragment.class.getSimpleName()) != null;
        if (TextUtils.isEmpty(getKeyword()) && !visible) Util.showKeyboard(mBinding.keyword);
        setKeyword(getKeyword());
        getWord(getKeyword());
        // AI 搜片：有关键词直接执行搜索，不停在搜索界面
        if (!TextUtils.isEmpty(getKeyword())) {
            mBinding.keyword.post(() -> doSearch(getKeyword()));
        }
    }

    private void setKeyword(String text) {
        mBinding.keyword.setText(text);
        if (text != null) mBinding.keyword.setSelection(text.length());
    }

    private void search() {
        if (empty()) return;
        String keyword = mBinding.keyword.getText().toString().trim();
        if (shouldAiParse(keyword)) {
            runAiSearch(keyword);
        } else {
            doSearch(keyword);
        }
    }

    private boolean shouldAiParse(String keyword) {
        if (mAiParsing) return false;
        if (AiStore.resolveForFeature(requireContext(), AiStore.FEATURE_SMART_SEARCH) == null) return false;
        return AiSearchParser.isNaturalLanguage(keyword);
    }

    /** AI 智能搜片：自然语言 → 意图 → 用解析出的 keyword 走正常搜索链路 */
    private void runAiSearch(String original) {
        mAiParsing = true;
        mBinding.aiHint.setVisibility(View.VISIBLE);
        mBinding.aiHint.setText("✨ AI 正在理解…");
        mBinding.aiHint.setTextColor(0xFFE8A33D);
        mBinding.keyword.setEnabled(false);
        Util.hideKeyboard(mBinding.keyword);
        AiSearchParser.parse(requireContext(), original, intent -> {
            if (!isAdded()) return;
            mAiParsing = false;
            mBinding.keyword.setEnabled(true);
            refreshAiHint();
            if (intent != null && !TextUtils.isEmpty(intent.keyword)) {
                setKeyword(intent.keyword);
                doSearch(intent.keyword);
            } else {
                doSearch(original);
            }
        });
    }

    private void doSearch(String keyword) {
        App.post(() -> mRecordAdapter.add(keyword), 250);
        Util.hideKeyboard(mBinding.keyword);
        collect(keyword);
    }

    private void collect(String keyword) {
        FragmentManager fm = requireActivity().getSupportFragmentManager();
        String collectTag = CollectFragment.class.getSimpleName();
        if (fm.findFragmentByTag(collectTag) != null) return;
        String searchTag = SearchFragment.class.getSimpleName();
        FragmentTransaction ft = fm.beginTransaction().setCustomAnimations(R.anim.xc_frag_fade_in, R.anim.xc_frag_fade_out, R.anim.xc_frag_fade_in, R.anim.xc_frag_fade_out);
        ft.add(R.id.container, CollectFragment.newInstance(keyword, getSiteKey(), getPic(), getWallPic()), collectTag);
        Optional.ofNullable(fm.findFragmentByTag(searchTag)).ifPresent(ft::hide);
        ft.setReorderingAllowed(true).addToBackStack(null).commit();
    }

    private void getWord(String text) {
        if (text == null) text = "";
        if (text.isEmpty()) {
            showSuggest(false);
        } else {
            getSuggest(text);
        }
    }

    private void getSuggest(String text) {
        showSuggest(true);
        int seq = ++mSuggestSeq;
        mIqiyiWords = new ArrayList<>();
        mTencentWords = new ArrayList<>();
        OkHttp.newCall(SearchSuggest.iqiyiUrl(text)).enqueue(getSuggestCallback(seq, false));
        OkHttp.newCall(SearchSuggest.tencentUrl(text)).enqueue(getSuggestCallback(seq, true));
    }

    private void showSuggest(boolean show) {
        mBinding.word.setVisibility(show ? View.VISIBLE : View.GONE);
        mBinding.wordRecycler.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private Callback getSuggestCallback(int seq, boolean tencent) {
        return new Callback() {
            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                String result = response.body().string();
                if (TextUtils.isEmpty(result)) return;
                App.post(() -> setSuggestAdapter(seq, result, tencent));
            }
        };
    }

    private void setSuggestAdapter(int seq, String result, boolean tencent) {
        if (seq != mSuggestSeq || mBinding.keyword.getText().toString().trim().isEmpty()) return;
        if (tencent) mTencentWords = SearchSuggest.parseTencent(result);
        else mIqiyiWords = SearchSuggest.parseIqiyi(result);
        mWordAdapter.setItems(SearchSuggest.merge(mIqiyiWords, mTencentWords));
    }

    @Override
    public void onItemClick(String text) {
        setKeyword(text);
        search();
    }

    @Override
    public void onDataChanged(int size) {
        boolean has = size > 0;
        mBinding.record.setVisibility(has ? View.VISIBLE : View.GONE);
        mBinding.clearHistory.setVisibility(has ? View.VISIBLE : View.GONE);
        mBinding.recordRecycler.setVisibility(has ? View.VISIBLE : View.GONE);
    }
}
