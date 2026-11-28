package com.fongmi.android.tv.api.hk;

import android.app.Activity;
import android.content.Context;
import android.net.http.SslError;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.webkit.JsPromptResult;
import android.webkit.JsResult;
import android.webkit.SslErrorHandler;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import com.fongmi.android.tv.App;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;

/**
 * WebView 后台抓取（8.83 WebkitFetcher/WebkitExecutor 的简化移植）。
 * 8.83 原文：WebkitFetcher.smali（1082 行）+ WebkitExecutor.smali（895 行）+ WebkitRunner.smali（603 行）
 * 8.83 语义：
 *   fetchCodeByWebView(url, options)：WebView 后台加载 url，取 JS 渲染后的页面源码；
 *     options.timeout（1000-30000ms，默认 30000ms）；同步等待 CountDownLatch；返回源码字符串。
 *   executeWebRule(url, rule, options)：WebView 里执行另一条 web 规则；同上超时机制。
 * 星辰实现：在主线程创建 WebView（WebView 必须在主线程），用 CountDownLatch 同步等待。
 * 承载配置补齐（2026-11-27 多多影视批，工单 duoduo-playback-dig-20261127 增补）：
 *   WebView 装配照官 ArticleWebkitHolder.initWebView 对齐——上下文取当前 Activity
 *   （官 homeActivity 口径；无 Activity 在位时回落应用上下文，官无此回落支、点名口径）、
 *   initWebSettings 十项全表、options.js/jsLoadingInject 注入两拍、SSL proceed、
 *   非 http 址吞下、JS 弹窗三件走官「宿主不在位」cancel 支。官无的自加项两件已摘：
 *   BlockNetworkImage、onReceivedError 提前收口（错误收口归闩＋超时，与官同）。
 */
public class HkWebkitFetcher {

    // 切后台静默（账 bg-silence-land-20261114 #7）：在册登记——本类
    // 的 WebView 每调现建、错误/完成路自毁，但纯超时路不毁、残件
    // 会续载。登记带每发一只收口旗（等待线程离闩时由该发自己置真）。
    // 切后台只毁已收口的残件并摘册；在飞取码（闩未裁决）不进销毁
    // 名单——官 fetcher 无切后台销毁机制，在飞件在后台照常跑完、
    // 靠自身完成/异常/轮询耗尽路自毁（与官同）。旧形全毁在册且毁后
    // 不放闩：在飞那发 onPageFinished 永不来、回调永不达，注定回空
    // 且耗满整闩（duoduo-182-dig 两轮钉死、真机日志坐实触发），改此形。
    private static final Map<WebView, AtomicBoolean> LIVE_VIEWS =
            Collections.synchronizedMap(new WeakHashMap<>());

    private static void registerLive(WebView webView, AtomicBoolean fetchDone) {
        if (webView != null) LIVE_VIEWS.put(webView, fetchDone);
    }

    /** 切后台调用（须主线程，BackgroundSilence 分发点即主线程）：
     * 只 destroy 已收口（等待线程已离闩）的在册残件并摘册；在飞
     * 取码跳过、留册待其自毁后下轮清。新调用只来自前台流，后台
     * 不新起，本口无需回前台恢复。 */
    public static void destroyLiveOnBackground() {
        List<WebView> snapshot = new ArrayList<>();
        synchronized (LIVE_VIEWS) {
            Iterator<Map.Entry<WebView, AtomicBoolean>> it = LIVE_VIEWS.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<WebView, AtomicBoolean> entry = it.next();
                if (entry.getValue().get()) {
                    snapshot.add(entry.getKey());
                    it.remove();
                }
            }
        }
        for (WebView webView : snapshot) {
            try { webView.destroy(); } catch (Throwable ignored) { /* 可忽略：WebView 已弃置、结果与闩锁已定，destroy 失败无后续影响 */ }
        }
    }

    private static final int DEFAULT_TIMEOUT = 30000;
    private static final int MIN_TIMEOUT = 1000;
    private static final int MAX_TIMEOUT = 30000;

    /**
     * 官 WebView 上下文＝Application.getHomeActivity()（规则宿主 Activity）。
     * 咱家同位取 App.activity()（当前前台 Activity）；不在位时回落应用上下文——
     * 官此处无回落支（取不到即构造失败），咱家取码有后台发起的调用方（引擎桥），
     * 全灭不如降级跑，此回落是点名口径、待复核。
     */
    private static Context webContext() {
        Activity activity = App.activity();
        return activity != null ? activity : App.get();
    }

    /** 官 ArticleWebkitHolder.initWebView 头段：多进程时才给 WebView 数据目录加后缀；主进程恒不触发。 */
    private static void applyDataDirectorySuffix(Context ctx) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            String processName = android.app.Application.getProcessName();
            if (processName != null && !ctx.getPackageName().equals(processName)) {
                WebView.setDataDirectorySuffix(processName);
            }
        }
    }

    /**
     * 官 ArticleWebkitHolder.initWebSettings 全表（官包 smali 亲读，与 GitHub 源码
     * 快照的两处出入听官包：无 setAppCacheEnabled、混合内容无 SDK 门直接置 0）。
     * 官尾部的 WebViewHelper.addServiceWorkerClient(holder) 是浏览子系统登记，
     * 取码承载不接（浏览面 HkWebkitHolder 已有同位登记）。
     */
    private static void initWebSettings(WebSettings settings) {
        settings.setJavaScriptEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setAllowUniversalAccessFromFileURLs(true);
        settings.setDefaultTextEncodingName("UTF-8");
        settings.setUseWideViewPort(true);
        settings.setDomStorageEnabled(true);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
    }

    /** 官 op["js"]（check-cast String）：缺/空回 null，异型照官抛 ClassCastException。 */
    private static String extraJsOf(Map<String, Object> options) {
        if (options == null) return null;
        Object js = options.get("js");
        if (js != null && !(js instanceof String)) {
            throw new ClassCastException("js: " + js.getClass().getName() + " cannot be cast to String");
        }
        String s = (String) js;
        return s == null || s.isEmpty() ? null : s;
    }

    /** 官 op["jsLoadingInject"]（check-cast Boolean）：缺/空回 false，异型照官抛 ClassCastException。 */
    private static boolean jsLoadingInjectOf(Map<String, Object> options) {
        if (options == null) return false;
        Object v = options.get("jsLoadingInject");
        if (v == null) return false;
        if (!(v instanceof Boolean)) {
            throw new ClassCastException("jsLoadingInject: " + v.getClass().getName() + " cannot be cast to Boolean");
        }
        return (Boolean) v;
    }

    /**
     * 官 $1 WebChromeClient 的取码形：弹窗三件（onJsAlert/onJsConfirm/onJsPrompt）
     * 在官是 XPopup 对话框、宿主（reference）不在位或 finishing 时一律 result.cancel()
     * 收口。取码由后台 JS 线程发起、宿主页面不定，给后台取码弹真对话框不取，
     * 恒走官的「不在位」支：cancel＋返回 true（不落系统默认处理，避免页面 JS
     * 卡在未决的 alert/confirm 上）。onProgressChanged 官只转发 progressListener，
     * fetcher 无监听，不覆写。
     */
    private static final WebChromeClient HEADLESS_CHROME_CLIENT = new WebChromeClient() {
        @Override
        public boolean onJsAlert(WebView view, String url, String message, JsResult result) {
            result.cancel();
            return true;
        }

        @Override
        public boolean onJsConfirm(WebView view, String url, String message, JsResult result) {
            result.cancel();
            return true;
        }

        @Override
        public boolean onJsPrompt(WebView view, String url, String message, String defaultValue, JsPromptResult result) {
            result.cancel();
            return true;
        }
    };

    /** 8.83 fetchCodeByWebView 语义：返回 JS 渲染后的页面源码 */
    public static String fetchCodeByWebView(String url, Map<String, Object> options) {
        int timeout = getTimeout(options);
        // 8.83：options 的 checkJs（String，WebkitFetcher.smali:449 区 check-cast
        // 亲读）——页面 finish 后须轮询至该脚本求值非 null 才取码（G16）；空/缺＝无。
        // 环 24-7（硬门审计 B）：旧形 String.valueOf 把任意类型字符串化顶过去，与官
        // check-cast 分叉——非 null 非 String 官抛 ClassCastException、由上层
        // putFunction 的 catch 压成 ""（官失败形）；照官改真 check-cast 穿出本函数。
        final String checkJs;
        {
            Object cj = options == null ? null : options.get("checkJs");
            if (cj != null && !(cj instanceof String)) {
                throw new ClassCastException("checkJs: " + cj.getClass().getName() + " cannot be cast to String");
            }
            String s = (String) cj;
            checkJs = s == null || s.isEmpty() ? null : s;
        }
        // 官 X5Extra 组装同位：op["js"]（check-cast String）与 op["jsLoadingInject"]
        // （check-cast Boolean，缺省 false）——holder 在 onPageStarted（仅
        // jsLoadingInject 时）与 onPageFinished（恒）两拍注入 js。异型照官抛
        // ClassCastException、由上层 putFunction 的 catch 压成 ""（与 checkJs 同口径）。
        final String extraJs = extraJsOf(options);
        final boolean jsLoadingInject = jsLoadingInjectOf(options);
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> result = new AtomicReference<>("");
        // 本发收口旗：等待线程离闩（取回/超时/中断任一）时置真，
        // 切后台销毁名单只认已收口的残件（见 LIVE_VIEWS 注）。
        final AtomicBoolean fetchDone = new AtomicBoolean(false);
        Handler mainHandler = new Handler(Looper.getMainLooper());

        mainHandler.post(() -> {
            WebView webView = null;
            try {
                Context ctx = webContext();
                applyDataDirectorySuffix(ctx);
                webView = new WebView(ctx);
                registerLive(webView, fetchDone);
                initWebSettings(webView.getSettings());
                applyUa(webView, options);
                webView.setWebChromeClient(HEADLESS_CHROME_CLIENT);
                List<?> rules = blockRulesOf(options);
                WebView finalWv = webView;
                webView.setWebViewClient(new WebViewClient() {
                    @Override
                    public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                        if (rules != null && request != null && request.getUrl() != null
                                && blocked(request.getUrl().toString(), rules)) {
                            return new WebResourceResponse(null, null, null);
                        }
                        return super.shouldInterceptRequest(view, request);
                    }

                    @Override
                    public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                        // 官 $2.onPageStarted 支：x5Extra.js 非空且 jsLoadingInject 时先注一拍
                        if (extraJs != null && jsLoadingInject) {
                            view.evaluateJavascript(extraJs, null);
                        }
                        super.onPageStarted(view, url, favicon);
                    }

                    @Override
                    public void onPageFinished(WebView view, String url) {
                        // 官序：x5Extra.js 恒注在 finishPageConsumer（取码）之前
                        if (extraJs != null) {
                            view.evaluateJavascript(extraJs, null);
                        }
                        if (checkJs != null) {
                            // 带 checkJs：走官轮询段（条件未成不取码），不走固定延迟
                            pollCheckJs(view, checkJs, 120, result, latch, finalWv);
                            return;
                        }
                        // 官形当场取码：官 finishPageConsumer 在 onPageFinished
                        // 内当场落 fetchCode→fetchCode0 取 outerHTML，零延时
                        // （官包 WebkitFetcher.smali fetchCode/fetchCode0 亲读）。
                        // 旧形 postDelayed 固定 1 秒是咱家独有损耗：闩的截止线
                        // 卡「取回完成」一刻，页内慢回话拖到 29.x 秒才 finish
                        // 的压线局必过闩回空（duoduo-182-dig2 钉死），摘除。
                        fetchOuterHtml(view, result, latch, finalWv);
                    }

                    @Override
                    public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
                        // 官 $2 同支：无条件 proceed
                        handler.proceed();
                    }

                    @Override
                    public void onReceivedHttpAuthRequest(WebView view, android.webkit.HttpAuthHandler handler, String host, String realm) {
                        // 官 $2 支的前半：有存档凭据直接 proceed；弹窗支取码承载不落，无凭据 cancel（官无 Activity 支同形）
                        String username = null;
                        String password = null;
                        if (handler.useHttpAuthUsernamePassword() && view != null) {
                            String[] credentials = view.getHttpAuthUsernamePassword(host, realm);
                            if (credentials != null && credentials.length == 2) {
                                username = credentials[0];
                                password = credentials[1];
                            }
                        }
                        if (username != null && password != null) {
                            handler.proceed(username, password);
                        } else {
                            handler.cancel();
                        }
                    }

                    @Override
                    public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                        // 官 $2：http 放行（false）；非 http 经 dealLoadUrl 吞下（true）。
                        // 取码承载无路由面，吞下即其在取码语境的等价形。
                        String target = request == null || request.getUrl() == null ? "" : request.getUrl().toString();
                        if (target.startsWith("http")) return false;
                        return true;
                    }
                });
                Map<String, String> hdrs = headersOf(options);
                if (hdrs != null) webView.loadUrl(url, hdrs); else webView.loadUrl(url);
            } catch (Throwable t) {
                latch.countDown();
                if (webView != null) {
                    try { webView.destroy(); } catch (Throwable ignored) { /* 可忽略：WebView 已弃置、结果与闩锁已定，destroy 失败无后续影响 */ }
                }
            }
        });

        try {
            latch.await(timeout, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            fetchDone.set(true);
        }
        String html = result.get();
        return html != null ? html : "";
    }

    /**
     * 8.83 WebkitFetcher.fetchCode 的 checkJs 轮询（官包 WebkitFetcher.smali 的
     * FinishPageConsumer＋fetchCode 段亲读）：包装脚本原文
     * (function(){ try { return eval('<checkJs 转义>')!= null? 'ok': 'no'; }
     * catch(e) { return 'no'; } })()，回调值 "ok"/"\"ok\"" 才取码定稿；
     * 否则 250ms 后重试，retry 自 120 递减、耗尽回 "" 并 destroy；异常同 ""。
     */
    private static void pollCheckJs(WebView view, String checkJs, int retry,
                                    AtomicReference<String> result, CountDownLatch latch, WebView wv) {
        String script = "(function(){ \ntry { \n return eval('" + escapeJsString(checkJs) + "')!= null? 'ok': 'no'; \n} catch(e) { \n return 'no'; \n}\n})()";
        try {
            view.evaluateJavascript(script, value -> {
                if ("ok".equals(value) || "\"ok\"".equals(value)) {
                    fetchOuterHtml(view, result, latch, wv);
                } else if (retry > 0) {
                    view.postDelayed(() -> pollCheckJs(view, checkJs, retry - 1, result, latch, wv), 250);
                } else {
                    latch.countDown();
                    try { wv.destroy(); } catch (Throwable ignored) { /* 可忽略：WebView 已弃置、结果与闩锁已定，destroy 失败无后续影响 */ }
                }
            });
        } catch (Throwable t) {
            latch.countDown();
            try { wv.destroy(); } catch (Throwable ignored) { /* 可忽略：WebView 已弃置、结果与闩锁已定，destroy 失败无后续影响 */ }
        }
    }

    /** 取 document.documentElement.outerHTML 定稿（fetchCodeByWebView 取码段）。 */
    private static void fetchOuterHtml(WebView view, AtomicReference<String> result, CountDownLatch latch, WebView wv) {
        try {
            view.evaluateJavascript(
                "(function(){return document.documentElement.outerHTML;})();",
                html -> {
                    if (html != null) {
                        // evaluateJavascript 返回 JSON 转义字符串，去引号
                        if (html.length() >= 2 && html.startsWith("\"") && html.endsWith("\"")) {
                            try {
                                html = new org.json.JSONTokener(html).nextString('"');
                            } catch (Exception e) {
                                html = html.substring(1, html.length() - 1);
                            }
                        }
                        result.set(html);
                    }
                    latch.countDown();
                    try { wv.destroy(); } catch (Throwable ignored) { /* 可忽略：WebView 已弃置、结果与闩锁已定，destroy 失败无后续影响 */ }
                });
        } catch (Throwable t) {
            latch.countDown();
            try { wv.destroy(); } catch (Throwable ignored) { /* 可忽略：WebView 已弃置、结果与闩锁已定，destroy 失败无后续影响 */ }
        }
    }

    /** 8.83 executeWebRule 语义：在 WebView 里加载 url 后执行 JS 规则，返回执行结果 */
    public static String executeWebRule(String url, String ruleJs, Map<String, Object> options) {
        int timeout = getTimeout(options);
        // 官 WebkitExecutor 同装配：X5Extra 亦读 js/jsLoadingInject（check-cast 同 fetch 支）
        final String extraJs = extraJsOf(options);
        final boolean jsLoadingInject = jsLoadingInjectOf(options);
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> result = new AtomicReference<>("");
        // 本发收口旗：同 fetchCodeByWebView（见 LIVE_VIEWS 注）。
        final AtomicBoolean fetchDone = new AtomicBoolean(false);
        Handler mainHandler = new Handler(Looper.getMainLooper());

        mainHandler.post(() -> {
            WebView webView = null;
            try {
                Context ctx = webContext();
                applyDataDirectorySuffix(ctx);
                webView = new WebView(ctx);
                registerLive(webView, fetchDone);
                initWebSettings(webView.getSettings());
                applyUa(webView, options);
                webView.setWebChromeClient(HEADLESS_CHROME_CLIENT);
                List<?> rules = blockRulesOf(options);
                WebView finalWv = webView;
                webView.setWebViewClient(new WebViewClient() {
                    @Override
                    public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                        if (rules != null && request != null && request.getUrl() != null
                                && blocked(request.getUrl().toString(), rules)) {
                            return new WebResourceResponse(null, null, null);
                        }
                        return super.shouldInterceptRequest(view, request);
                    }

                    @Override
                    public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                        if (extraJs != null && jsLoadingInject) {
                            view.evaluateJavascript(extraJs, null);
                        }
                        super.onPageStarted(view, url, favicon);
                    }

                    @Override
                    public void onPageFinished(WebView view, String url) {
                        // 官序：x5Extra.js 恒注在 finish 后执行段之前
                        if (extraJs != null) {
                            view.evaluateJavascript(extraJs, null);
                        }
                        // 官形当场执行：官 WebkitExecutor 把 rule 经
                        // generateExtraJS 包装进 x5Extra.js、由 holder 在
                        // onPageFinished 当场注入执行、桥回结果即 accept＋
                        // destroy，全程零延时（官包 WebkitExecutor.smali 亲读）。
                        // 旧形 postDelayed 固定 1 秒与 fetch 支同病，摘除。
                        try {
                            view.evaluateJavascript(ruleJs, value -> {
                                result.set(value != null ? value : "");
                                latch.countDown();
                                try { finalWv.destroy(); } catch (Throwable ignored) { /* 可忽略：WebView 已弃置、结果与闩锁已定，destroy 失败无后续影响 */ }
                            });
                        } catch (Throwable t) {
                            latch.countDown();
                            try { finalWv.destroy(); } catch (Throwable ignored) { /* 可忽略：WebView 已弃置、结果与闩锁已定，destroy 失败无后续影响 */ }
                        }
                    }

                    @Override
                    public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
                        handler.proceed();
                    }

                    @Override
                    public void onReceivedHttpAuthRequest(WebView view, android.webkit.HttpAuthHandler handler, String host, String realm) {
                        String username = null;
                        String password = null;
                        if (handler.useHttpAuthUsernamePassword() && view != null) {
                            String[] credentials = view.getHttpAuthUsernamePassword(host, realm);
                            if (credentials != null && credentials.length == 2) {
                                username = credentials[0];
                                password = credentials[1];
                            }
                        }
                        if (username != null && password != null) {
                            handler.proceed(username, password);
                        } else {
                            handler.cancel();
                        }
                    }

                    @Override
                    public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                        String target = request == null || request.getUrl() == null ? "" : request.getUrl().toString();
                        if (target.startsWith("http")) return false;
                        return true;
                    }
                });
                Map<String, String> hdrs = headersOf(options);
                if (hdrs != null) webView.loadUrl(url, hdrs); else webView.loadUrl(url);
            } catch (Throwable t) {
                latch.countDown();
                if (webView != null) {
                    try { webView.destroy(); } catch (Throwable ignored) { /* 可忽略：WebView 已弃置、结果与闩锁已定，destroy 失败无后续影响 */ }
                }
            }
        });

        try {
            latch.await(timeout, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            fetchDone.set(true);
        }
        String r = result.get();
        return r != null ? r : "";
    }

    // 嗅探（webRule:// / x5Rule://）已收归（2026-11-11 双承载收归）：旧 parseWebRule
    // 自建裸 WebView（只有 finishParse 一法、无 loadAllJs/全桥、type 写死 "webkit"）
    // 整支摘除；Router 播放路改走 HkIWebViewParser.parseSync，与 UI 点击路共用
    // 解析器＋HkWebkitHolder 全承载。本类只余 fetchCodeByWebView / executeWebRule
    // 两件 WebkitFetcher 本职（取渲染源码 / 执行 web 规则），形态不动。

    /**
     * 嵌入 eval('...') 单引号串的转义。环 24-7（硬门审计 B）：照官 adblockplus
     * Utils.escapeJavaScriptString 逐字重写（官 smali 亲读）——逐字扫：'\n'→"\\n"、
     * '\r'→"\\r"（转义、不删除）、'"'/'\''/'\\'→反斜杠＋原字、其余原样；扫完再把
     * U+2028/U+2029 字符替换成 "\\u2028"/"\\u2029" 转义文本。旧形把 '\r' 直接吞掉、
     * 不转 '"'、无 U+2028/2029 段，含回车的 checkJs 会被改义。
     */
    private static String escapeJsString(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '"': sb.append("\\\""); break;
                case '\'': sb.append("\\'"); break;
                case '\\': sb.append("\\\\"); break;
                default: sb.append(c);
            }
        }
        return sb.toString()
                .replace("\u2028", "\\u2028")
                .replace("\u2029", "\\u2029");
    }

    private static int getTimeout(Map<String, Object> options) {
        if (options != null) {
            try {
                Object t = options.get("timeout");
                if (t != null) {
                    // JS 数字到 Java 是 Double（"5000.0"），Integer.parseInt 会失败掉回默认 30 秒
                    int timeout = (int) Double.parseDouble(String.valueOf(t));
                    if (timeout < MIN_TIMEOUT) return MIN_TIMEOUT;
                    if (timeout > MAX_TIMEOUT) return MAX_TIMEOUT;
                    return timeout;
                }
            } catch (Throwable ignored) {
                // 可忽略：timeout 选项畸形时按既有口径回默认 30 秒（DEFAULT_TIMEOUT），不影响取数主链。
            }
        }
        return DEFAULT_TIMEOUT;
    }

    /** 8.83 X5Extra.blockRules：命中任一条（正则 find，编译失败退化为包含匹配）即拦截、回空响应。 */
    private static boolean blocked(String url, List<?> rules) {
        if (url == null || rules == null) return false;
        for (Object r : rules) {
            if (r == null) continue;
            String rule = String.valueOf(r);
            if (rule.isEmpty()) continue;
            try {
                if (Pattern.compile(rule).matcher(url).find()) return true;
            } catch (Throwable e) {
                if (url.contains(rule)) return true;
            }
        }
        return false;
    }

    private static List<?> blockRulesOf(Map<String, Object> options) {
        if (options == null) return null;
        Object b = options.get("blockRules");
        return b instanceof List ? (List<?>) b : null;
    }

    private static Map<String, String> headersOf(Map<String, Object> options) {
        if (options == null) return null;
        Map<String, String> out = new HashMap<>();
        Object h = options.get("headers");
        if (h instanceof Map) {
            for (Map.Entry<?, ?> e : ((Map<?, ?>) h).entrySet()) {
                if (e.getKey() != null && e.getValue() != null) out.put(String.valueOf(e.getKey()), String.valueOf(e.getValue()));
            }
        }
        Object ua = options.get("ua");
        if (ua != null && !String.valueOf(ua).isEmpty()) out.put("User-Agent", String.valueOf(ua));
        return out.isEmpty() ? null : out;
    }

    /**
     * 照官 WebkitFetcher 的 UA 段（smali 源行 32-37）：ua 先取 options["ua"]，
     * headers 含 "User-Agent" 时以其覆写（官原文是后写覆盖、非互斥回落），
     * 结果非空才 setUserAgentString 设为 WebView 的设置 UA——navigator.userAgent
     * 与全部子请求同此值。旧形只读 options["ua"]：headers 的 UA 只经 headersOf
     * 进 loadUrl 请求头表、只盖首个主请求，设置 UA 恒手机默认（bad.news 五抠 §9.5）。
     */
    private static void applyUa(WebView webView, Map<String, Object> options) {
        if (options == null) return;
        String ua = null;
        Object o = options.get("ua");
        if (o != null) ua = String.valueOf(o);
        Object h = options.get("headers");
        if (h instanceof Map) {
            Object huv = ((Map<?, ?>) h).get("User-Agent");
            if (huv != null) ua = String.valueOf(huv);
        }
        if (ua != null && !ua.isEmpty()) {
            webView.getSettings().setUserAgentString(ua);
        }
    }
}
