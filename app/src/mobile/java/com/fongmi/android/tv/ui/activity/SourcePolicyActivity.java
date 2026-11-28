package com.fongmi.android.tv.ui.activity;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.api.hk.HkRule;
import com.fongmi.android.tv.api.hk.HkRuleManager;
import com.fongmi.android.tv.bean.PluginKinds;
import com.fongmi.android.tv.bean.Site;
import com.fongmi.android.tv.clash.SourceProxyPolicy;
import com.fongmi.android.tv.databinding.ActivitySourcePolicyBinding;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.fongmi.android.tv.utils.Notify;

import java.util.ArrayList;
import java.util.List;

/** 按源定向：顶部六切换（PY / JS / HTML / 点播 / 海阔 / 书源），点哪个只看哪个；默认全部直连。 */
public class SourcePolicyActivity extends BaseActivity {

    private ActivitySourcePolicyBinding binding;
    private String currentTab = SourceProxyPolicy.KIND_PY;
    private int countPy;
    private int countJs;
    private int countHtml;
    private int countVod;
    private int countHk;
    private int countBook;
    /** 插件目录枚举失败只报一次（三组共用一处提示，不连弹）。 */
    private boolean pluginEnumFailed;

    public static void start(Activity activity) {
        activity.startActivity(new Intent(activity, SourcePolicyActivity.class));
    }

    // 现行支底 #0B0E14 深色用白色图标（原形不变）；素白底浅、用深色图标（BaseActivity 默认口径）。
    @Override
    protected boolean useDarkSystemIcons() {
        return com.xingchen.tv.theme.SkinSwap.isSubai();
    }

    protected ViewBinding getBinding() {
        // 两套主题彻底分开（双布局，照 HistoryActivity 模板）：素白＝现行 activity_source_policy
        // （顶栏亮面＋六签胶囊＋平铺名单）；磨砂/现行＝activity_source_policy_old（赛博朋克自有皮
        // 改前逐字存＋toolbar GONE 占位）。两布局 id/类型逐个全等，同一 binding 通用。
        binding = com.xingchen.tv.theme.SkinSwap.isSubai() ? ActivitySourcePolicyBinding.inflate(getLayoutInflater()) : ActivitySourcePolicyBinding.bind(getLayoutInflater().inflate(R.layout.activity_source_policy_old, null, false));
        return binding;
    }

    /** 本页皮面按当前皮重绘：页面底走 SkinSwap.pageBackground（素白 xc_home_page_bg／现行清底）。 */
    private void applySkin() {
        com.xingchen.tv.theme.SkinSwap.pageBackground(binding.getRoot());
    }

    @Override
    protected void onResume() {
        super.onResume();
        applySkin();
    }

    @Override
    protected void initView(Bundle savedInstanceState) {
        applySkin();
        // 顶栏配套只限素白（照 HistoryActivity）：根顶垫摘掉、顶栏亮面吃状态栏区；现行支无顶栏、不动。
        if (com.xingchen.tv.theme.SkinSwap.isSubai()) {
            setSupportActionBar(binding.toolbar);
            com.xingchen.tv.theme.SkinSwap.rootTopToBar(binding.getRoot());
            com.xingchen.tv.theme.SkinSwap.barEatsStatusArea(binding.toolbar);
        }
        binding.tabPy.setOnClickListener(v -> {
            currentTab = SourceProxyPolicy.KIND_PY;
            applyTab();
        });
        binding.tabJs.setOnClickListener(v -> {
            currentTab = SourceProxyPolicy.KIND_JS;
            applyTab();
        });
        binding.tabHtml.setOnClickListener(v -> {
            currentTab = SourceProxyPolicy.KIND_HTML;
            applyTab();
        });
        binding.tabVod.setOnClickListener(v -> {
            currentTab = SourceProxyPolicy.KIND_VOD;
            applyTab();
        });
        binding.tabHk.setOnClickListener(v -> {
            currentTab = SourceProxyPolicy.KIND_HK;
            applyTab();
        });
        binding.tabBook.setOnClickListener(v -> {
            currentTab = SourceProxyPolicy.KIND_BOOK;
            applyTab();
        });
        countHk = fillHk();
        countBook = fillBook();
        countPy = fillSites(SourceProxyPolicy.KIND_PY, binding.groupPy, binding.tvTitlePy);
        countJs = fillSites(SourceProxyPolicy.KIND_JS, binding.groupJs, binding.tvTitleJs);
        countHtml = fillSites(SourceProxyPolicy.KIND_HTML, binding.groupHtml, binding.tvTitleHtml);
        countVod = fillVod();
        // 默认看 PY；PY 一个都没有时落到第一个有货的组
        if (countPy == 0) {
            if (countJs > 0) currentTab = SourceProxyPolicy.KIND_JS;
            else if (countHtml > 0) currentTab = SourceProxyPolicy.KIND_HTML;
            else if (countVod > 0) currentTab = SourceProxyPolicy.KIND_VOD;
            else if (countHk > 0) currentTab = SourceProxyPolicy.KIND_HK;
            else if (countBook > 0) currentTab = SourceProxyPolicy.KIND_BOOK;
        }
        applyTab();
    }

    private void applyTab() {
        boolean py = SourceProxyPolicy.KIND_PY.equals(currentTab);
        boolean js = SourceProxyPolicy.KIND_JS.equals(currentTab);
        boolean html = SourceProxyPolicy.KIND_HTML.equals(currentTab);
        boolean vod = SourceProxyPolicy.KIND_VOD.equals(currentTab);
        boolean book = SourceProxyPolicy.KIND_BOOK.equals(currentTab);
        boolean hk = !py && !js && !html && !vod && !book;
        binding.tvTitlePy.setVisibility(py ? View.VISIBLE : View.GONE);
        binding.groupPy.setVisibility(py ? View.VISIBLE : View.GONE);
        binding.tvTitleJs.setVisibility(js ? View.VISIBLE : View.GONE);
        binding.groupJs.setVisibility(js ? View.VISIBLE : View.GONE);
        binding.tvTitleHtml.setVisibility(html ? View.VISIBLE : View.GONE);
        binding.groupHtml.setVisibility(html ? View.VISIBLE : View.GONE);
        binding.tvTitleVod.setVisibility(vod ? View.VISIBLE : View.GONE);
        binding.groupVod.setVisibility(vod ? View.VISIBLE : View.GONE);
        binding.tvTitleHk.setVisibility(hk ? View.VISIBLE : View.GONE);
        binding.groupHk.setVisibility(hk ? View.VISIBLE : View.GONE);
        binding.tvTitleBook.setVisibility(book ? View.VISIBLE : View.GONE);
        binding.groupBook.setVisibility(book ? View.VISIBLE : View.GONE);
        int count = py ? countPy : (js ? countJs : (html ? countHtml : (vod ? countVod : (book ? countBook : countHk))));
        binding.tvNone.setVisibility(count == 0 ? View.VISIBLE : View.GONE);
        styleTab(binding.tabPy, py);
        styleTab(binding.tabJs, js);
        styleTab(binding.tabHtml, html);
        styleTab(binding.tabVod, vod);
        styleTab(binding.tabHk, hk);
        styleTab(binding.tabBook, book);
    }

    /** 点播源组：配置站点里 api 不是 .py/.js/.html 的全部（jar 蜘蛛、接口站等），id=站点 key（与打点一致）。 */
    private int fillVod() {
        List<Site> sites;
        try {
            sites = VodConfig.get().getSites();
        } catch (Throwable t) {
            sites = new ArrayList<>();
        }
        int n = 0;
        if (sites != null) {
            for (Site s : sites) {
                String api = s.getApi();
                if (api == null) continue;
                String a = api.toLowerCase();
                if (a.endsWith(".py") || a.endsWith(".js") || a.endsWith(".html")) continue;
                String name = s.getName();
                if (name == null || name.isEmpty()) name = s.getKey();
                addRow(binding.groupVod, name, SourceProxyPolicy.KIND_VOD, s.getKey());
                n++;
            }
        }
        return n;
    }

    private void styleTab(TextView tab, boolean selected) {
        if (com.xingchen.tv.theme.SkinSwap.isSubai()) {
            // 素白照稿 .ptabs：选中＝白面＋墨字 800、未选＝无面＋#5F6267 600（字重以 Typeface 落）。
            tab.setBackgroundResource(selected ? R.drawable.xc_policy_tab_on_subai : 0);
            tab.setTextColor(selected ? 0xFF191A1D : 0xFF5F6267);
            tab.setTypeface(null, selected ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
            return;
        }
        float d = getResources().getDisplayMetrics().density;
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setCornerRadius(10 * d);
        if (selected) {
            bg.setColor(0xFFF0A400);
            tab.setTextColor(0xFF1B2431);
        } else {
            bg.setColor(0xFF141A26);
            bg.setStroke((int) d, 0xFF2A3242);
            tab.setTextColor(0xFFD7DEE8);
        }
        tab.setBackground(bg);
    }

    private int fillHk() {
        List<HkRule> rules;
        try {
            rules = HkRuleManager.get().getRules();
        } catch (Throwable t) {
            rules = new ArrayList<>();
        }
        if (rules == null || rules.isEmpty()) return 0;
        int n = 0;
        for (HkRule rule : rules) {
            String title = rule.getTitle();
            if (title == null || title.isEmpty()) continue;
            addRow(binding.groupHk, title, SourceProxyPolicy.KIND_HK, title);
            n++;
        }
        return n;
    }

    private int fillSites(String kind, LinearLayout group, TextView title) {
        String suffix = PluginKinds.extOf(kind);
        // 两路来源，id 口径与 SiteApi 打点一致（id=site key）：
        // 一是配置里的站点（api 以该类后缀结尾）；二是插件目录里的脚本文件——
        // 这类源不在配置站点表里（是动态站点，key 固定 py_/js_/html_+文件名，见 VodFragment/CollectFragment），
        // 只读配置表会整组漏掉（2026-10-15 他真机实证：PY/JS 两组都没上）。
        java.util.LinkedHashMap<String, String> entries = new java.util.LinkedHashMap<>();
        List<Site> sites;
        try {
            sites = VodConfig.get().getSites();
        } catch (Throwable t) {
            sites = new ArrayList<>();
        }
        if (sites != null) {
            for (Site s : sites) {
                String api = s.getApi();
                if (api == null || !api.toLowerCase().endsWith(suffix)) continue;
                String name = s.getName();
                if (name == null || name.isEmpty()) name = s.getKey();
                entries.put(s.getKey(), name);
            }
        }
        try {
            java.io.File dir = new java.io.File(getFilesDir(), PluginKinds.dirOf(kind));
            java.io.File[] files = dir.listFiles((d, n) -> n.toLowerCase().endsWith(suffix));
            if (files != null) {
                java.util.Arrays.sort(files, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
                for (java.io.File f : files) {
                    String base = f.getName().substring(0, f.getName().length() - suffix.length());
                    String id = PluginKinds.keyPrefixOf(kind) + base;
                    if (!entries.containsKey(id)) entries.put(id, base);
                }
            }
        } catch (Throwable ignored) {
            // 插件目录读不到时该组只剩配置站点、动态源整组缺席：明示一次，不许静默缺项。
            if (!pluginEnumFailed) {
                pluginEnumFailed = true;
                Notify.show("插件文件读取失败，列表可能不完整");
            }
        }
        for (java.util.Map.Entry<String, String> e : entries.entrySet()) {
            addRow(group, e.getValue(), kind, e.getKey());
        }
        return entries.size();
    }

    /**
     * 书源分区：列书源仓库里启用的书源（id=bookSourceUrl），开关走框架表 book: 前缀。
     * 阅读取数（正文/图片/音频/章节缓存/更新检查）按此归属走节点。
     */
    private int fillBook() {
        List<com.fongmi.android.tv.legado.LegadoStore.Entry> entries;
        try {
            entries = com.fongmi.android.tv.legado.LegadoStore.all();
        } catch (Throwable t) {
            entries = new ArrayList<>();
        }
        int n = 0;
        if (entries != null) {
            for (com.fongmi.android.tv.legado.LegadoStore.Entry e : entries) {
                if (e == null || !e.enabled) continue;
                String key = null;
                String name = null;
                try {
                    com.fongmi.android.tv.legado.LegadoSource src =
                            com.fongmi.android.tv.legado.LegadoStore.get(sourceKeyOf(e));
                    if (src != null) {
                        key = src.bookSourceUrl;
                        name = src.bookSourceName;
                    }
                } catch (Throwable ignored) {
                    android.util.Log.e("SourcePolicyActivity", "SourcePolicyActivity.fillBook failed", ignored);
                }
                if (key == null || key.isEmpty()) continue;
                if (name == null || name.isEmpty()) name = key;
                addRow(binding.groupBook, name, SourceProxyPolicy.KIND_BOOK, key);
                n++;
            }
        }
        return n;
    }

    /** 书源条目的 key：先解析 json 取 bookSourceUrl（免得逐条走 get 的解析缓存）。 */
    private static String sourceKeyOf(com.fongmi.android.tv.legado.LegadoStore.Entry e) {
        try {
            com.fongmi.android.tv.legado.LegadoSource src =
                    com.fongmi.android.tv.legado.LegadoStore.parse(e.json);
            return src == null ? "" : src.bookSourceUrl;
        } catch (Throwable ignored) {
            // 静默可忽略：单条书源 JSON 解析失败回空 key，该条不入策略列表、无数据写入（批G处置）

            return "";
        }
    }

    private void addRow(LinearLayout group, String label, String kind, String id) {
        float d = getResources().getDisplayMetrics().density;
        boolean subai = com.xingchen.tv.theme.SkinSwap.isSubai();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        if (subai) {
            // 素白支（B 稿 17 .srow）：平铺无卡、底发丝线、padding 13/20、无行距。
            row.setBackgroundResource(R.drawable.xc_row_hairline_b);
            row.setPadding((int) (20 * d), (int) (13 * d), (int) (20 * d), (int) (13 * d));
        } else {
            // 现行支原形一字不动：xc_cyber_card 卡行＋12dp 内垫＋8dp 行距。
            row.setMinimumHeight((int) (56 * d));
            row.setBackgroundResource(R.drawable.xc_cyber_card);
            int pad = (int) (12 * d);
            row.setPadding(pad, pad, pad, pad);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        if (!subai) lp.bottomMargin = (int) (8 * d);
        row.setLayoutParams(lp);

        TextView tv = new TextView(this);
        tv.setText(label);
        if (subai) {
            // 素白行题照稿 .sl：15.5sp/600/#191A1D。
            tv.setTextColor(0xFF191A1D);
            tv.setTextSize(15.5f);
            tv.setTypeface(null, android.graphics.Typeface.BOLD);
        } else {
            tv.setTextColor(0xFFFFFFFF);
            tv.setTextSize(15);
        }
        tv.setSingleLine(true);
        tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tv.setLayoutParams(tlp);

        Switch sw = new Switch(this);
        if (subai) {
            // 素白开关照稿 .switch（47×28、金轨 xc_ui_switch_track／白钮 xc_ui_switch_thumb）。
            sw.setShowText(false);
            sw.setSwitchMinWidth((int) (47 * d));
            sw.setThumbResource(R.drawable.xc_ui_switch_thumb);
            sw.setTrackResource(R.drawable.xc_ui_switch_track);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams((int) (47 * d), (int) (28 * d));
            sw.setLayoutParams(slp);
        } else {
            sw.setThumbResource(R.drawable.xc_switch_thumb);
        }
        sw.setChecked(SourceProxyPolicy.isEnabled(this, kind, id));
        sw.setOnCheckedChangeListener((btn, checked) -> SourceProxyPolicy.setEnabled(this, kind, id, checked));

        row.addView(tv);
        row.addView(sw);
        group.addView(row);
    }
}
