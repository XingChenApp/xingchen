package com.fongmi.android.tv.read;

import android.text.TextUtils;

import com.fongmi.android.tv.api.hk.HkHttp;
import com.fongmi.android.tv.api.hk.HkItem;
import com.fongmi.android.tv.api.hk.HkRule;
import com.fongmi.android.tv.api.hk.HkRuleManager;
import com.fongmi.android.tv.ui.hk.HkHomeParser;
import com.github.catvod.crawler.SpiderDebug;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * 海阔小说正文抓取（阶段二）：复用与文章页同一套解析器
 * {@link HkHomeParser#findList}，无头驱动后抽正文行拼纯文本。
 * <p>
 * 接缝说明：数据从规则的 findRule 进（与文章页同规则）、章节 URL 的 HTML 来，
 * 经 HkHomeParser（文章页同一静态解析器）出 HkItem 列表，取 long_text /
 * rich_text / text_* 行的 title 拼纯文本，喂文字阅读器。
 * <p>
 * 断了会怎样：规则未安装 / 取页失败 / 解析无正文行 → 返回空串，阅读器显示
 * "正文抓取失败"，不崩；章节解析器报错或超时未回调 → 返回 null 作失败信号
 * （与空章节的空串区分，既有调用方按空处理、终态不变）。js: 规则依赖引擎
 * 绑定（海阔页打开过即绑定），未绑定时同样走失败分支。
 */
public class HkNovelFetcher {

    private HkNovelFetcher() {
    }

    /** 同步抓取章节正文（调用方保证在后台线程；按标题从规则库取规则）。 */
    public static String fetchText(String ruleTitle, String chapterUrl) {
        if (TextUtils.isEmpty(ruleTitle) || TextUtils.isEmpty(chapterUrl)) return "";
        HkRule rule = HkRuleManager.get().getRule(ruleTitle);
        if (rule == null) {
            SpiderDebug.log("reading", "novel fetch no rule: %s", ruleTitle);
            return "";
        }
        return fetchText(rule, chapterUrl);
    }

    /**
     * 会话版：会话带子规则全文（容器劫持子规则不在规则库里）时按全文建
     * 规则对象抓正文；无全文回落按标题查库的旧口。
     */
    public static String fetchText(ReadingSession session, String chapterUrl) {
        if (session != null && session.hkRuleJson != null && !session.hkRuleJson.isEmpty()) {
            try {
                HkRule rule = new com.google.gson.Gson().fromJson(session.hkRuleJson, HkRule.class);
                if (rule != null) return fetchText(rule, chapterUrl);
            } catch (Throwable ignored) {
                android.util.Log.e("HkNovelFetcher", "HkNovelFetcher.fetchText failed", ignored);
            }
        }
        return fetchText(session == null ? "" : session.ruleTitle, chapterUrl);
    }

    /** 同步抓取章节正文（规则对象版；容器子规则与独立规则共用本体）。 */
    public static String fetchText(HkRule rule, String chapterUrl) {
        if (rule == null || TextUtils.isEmpty(chapterUrl)) return "";
        String ruleTitle = rule.getTitle() == null ? "" : rule.getTitle();
        try {
            // 节点打点：归属当前规则（kind=hk、id=规则名），与「按源定向」海阔栏一致。
            com.github.catvod.net.SourceGate.Mark prevMark =
                    com.github.catvod.net.SourceGate.push(
                            com.fongmi.android.tv.clash.SourceProxyPolicy.KIND_HK, ruleTitle);
            String html;
            try {
                html = HkHttp.get(chapterUrl, rule.resolvedUa());
            } finally {
                com.github.catvod.net.SourceGate.pop(prevMark);
            }
            if (TextUtils.isEmpty(html)) {
                SpiderDebug.log("reading", "novel fetch empty html");
                return "";
            }
            List<HkItem> items = parseItems(chapterUrl, rule, html);
            // 解析失败回 null 与「章节本身无正文行」的空列表区分：失败时回 null
            // 作失败信号（既有调用方按 TextUtils.isEmpty 处理、终态不变），
            // 不许拿空列表冒充空章节（残项处置 2026-11-14）。
            if (items == null) return null;
            String text = extractText(items);
            SpiderDebug.log("reading", "novel fetch rule=%s items=%d chars=%d",
                    ruleTitle, items.size(), text.length());
            return text;
        } catch (Throwable t) {
            SpiderDebug.log("reading", "novel fetch failed: %s", t.getMessage());
            return "";
        }
    }

    /** 解析成功回条目表（可为空表＝章节无正文行）；解析失败/超时未回调回 null 作失败信号。 */
    private static List<HkItem> parseItems(String chapterUrl, HkRule rule, String html) {
        List<HkItem> out = new ArrayList<>();
        CountDownLatch latch = new CountDownLatch(1);
        boolean[] failed = {false};
        boolean[] bound = {false};
        try {
            HkHomeParser.findList("novel", chapterUrl, rule, rule.getFindRule(), html, 1,
                    new HashMap<>(), new HkHomeParser.Callback() {
                        @Override
                        public boolean bindArrayToView(String key, List<HkItem> list) {
                            // 同步收下整表即落表（接口口径，账 hk-loading-dots §一.7）。
                            if (list != null) out.addAll(list);
                            bound[0] = true;
                            latch.countDown();
                            return true;
                        }

                        @Override
                        public void error(String title, String msg, String code, Exception e) {
                            SpiderDebug.log("reading", "novel parse error: %s",
                                    e == null ? msg : e.getMessage());
                            failed[0] = true;
                            latch.countDown();
                        }
                    });
            latch.await(30, TimeUnit.SECONDS);
        } catch (Throwable t) {
            SpiderDebug.log("reading", "novel parseItems failed: %s", t.getMessage());
            return null;
        }
        if (failed[0] || !bound[0]) return null;
        return out;
    }

    /** 抽正文行：long_text / rich_text / text_* 取 title（文章页同字段渲染）。 */
    private static String extractText(List<HkItem> items) {
        StringBuilder sb = new StringBuilder();
        for (HkItem item : items) {
            if (item == null) continue;
            String type = item.getType();
            if (type == null) continue;
            if (!("long_text".equals(type) || "rich_text".equals(type) || type.startsWith("text_"))) {
                continue;
            }
            String t = item.getTitle();
            if (TextUtils.isEmpty(t)) t = item.getDesc();
            if (TextUtils.isEmpty(t)) continue;
            // 去残留标签（纯文本阅读器不做富文本）
            t = t.replaceAll("<[^>]+>", "").trim();
            if (t.isEmpty()) continue;
            if (sb.length() > 0) sb.append("\n\n");
            sb.append(t);
        }
        return sb.toString().trim();
    }
}
