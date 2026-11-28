package com.fongmi.android.tv.ui.custom;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.net.Uri;
import android.net.http.SslError;
import android.text.TextUtils;
import android.view.ViewGroup;
import android.webkit.ConsoleMessage;
import android.webkit.CookieManager;
import android.webkit.SslErrorHandler;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.annotation.NonNull;
import androidx.webkit.ProxyConfig;
import androidx.webkit.ProxyController;
import androidx.webkit.WebViewFeature;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.Constant;
import com.fongmi.android.tv.api.SiteApi;
import com.fongmi.android.tv.api.config.RuleConfig;
import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.clash.ClashGate;
import com.fongmi.android.tv.impl.ParseCallback;
import com.fongmi.android.tv.setting.Setting;
import com.fongmi.android.tv.ui.dialog.WebDialog;
import com.fongmi.android.tv.utils.WebSniffHeaders;
import com.fongmi.android.tv.utils.WebViewUtil;
import com.fongmi.android.tv.utils.Sniffer;
import com.github.catvod.crawler.Spider;
import com.github.catvod.crawler.SpiderDebug;
import com.github.catvod.utils.Util;
import com.google.common.net.HttpHeaders;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.regex.Pattern;

public class CustomWebView extends WebView implements DialogInterface.OnDismissListener {

    private static final String TAG = CustomWebView.class.getSimpleName();

    private static final Pattern PLAYER = Pattern.compile("player.*https?://");
    private static final String BLANK = "about:blank";
    private static final int MAX_URLS = 5;

    // 嗅探会话的节点路由：WebView 不经 OkHttp 的 SourceGate 选择器，嗅探加载
    // 若恒直连，目标站在直连路径上被重置时桥链再通也嗅不到（1.4.124 真机实证：
    // 接管后主帧 0.6 秒 ERR_CONNECTION_RESET）。
    // 会话开始时按 ClashGate.proxyPortFor 的嗅探专用裁决问一次（内核在跑且总
    // 开关开、或该源逐源表命中 → 走节点；与取数侧逐源表的口径分工见该方法注释：
    // 逐源表默认关，嗅探与取数同口径会在真机上恒直连、等于没装，125 实证）。
    // 命中走节点就在装载前用 ProxyController 把本进程 WebView 流量改走
    // 127.0.0.1 混合口，等 listener 确认生效后才 loadUrl；会话结束（stop 唯一
    // 出口）释放，计数归零才清覆盖。
    // 覆盖是进程级的：窗口随会话存续（嗅探计时 30 秒为限；CF 挑战弹窗在场时计时
    // 被摘、窗口随之延长，属存量行为），窗口内其它 WebView 与未命中源的嗅探会话
    // 的流量也会经用户自己的节点出去——与这类源作者预设的「整壳走用户路线」处境
    // 一致。回环/localhost 子资源走 Chromium 隐含回环绕行（平台文档明示），与
    // SourceGate「回环恒直连」同口径。set/clear 都是平台异步操作，状态机把两者
    // 严格串行：clear 在飞时新会话排队等它落地再 set；两次回调都带代次与看门狗，
    // 回调丢失强制收口，防状态机全进程中毒（独立复核必改项）。看门狗是例外路径：
    // 它强制 flush 后装载不保证已走节点（平台回调可能只是迟到），该会话按直连成败自理。
    private static final Object PROXY_LOCK = new Object();
    private static final List<Runnable> PROXY_APPLY_WAITERS = new ArrayList<>();
    private static final List<PendingAcquire> PROXY_CLEAR_WAITERS = new ArrayList<>();
    private static final long PROXY_CALLBACK_WATCHDOG_MS = 5_000;
    private static int proxyHolds;
    private static int proxyAppliedPort;
    private static int proxyApplyGen;
    private static int proxyClearGen;
    private static boolean proxyApplying;
    private static boolean proxyClearing;
    private static boolean proxyClearPending;

    /** clear 在飞期间到达的 acquire：未计持有数，等 clear 落地后按原样重走 acquire；带属主，落地时属主已 stop 的跳过，防幻影持有把计数打穿（复核二轮必改项）。 */
    private static final class PendingAcquire {
        final CustomWebView owner;
        final int port;
        final Runnable ready;

        PendingAcquire(CustomWebView owner, int port, Runnable ready) {
            this.owner = owner;
            this.port = port;
            this.ready = ready;
        }
    }

    private final AtomicReference<ParseCallback> callbackRef = new AtomicReference<>();
    /** 调用方指定的嗅探正则（猫源 /msg 的 sniff 会带 rule）；为空时用默认判定。 */
    private Pattern sniff;
    private int pageGeneration;
    private LinkedHashSet<String> urls;
    private WebResourceResponse empty;
    private WebDialog dialog;
    /** challenge 建窗投递（提为字段：宿主销毁时由 ON_DESTROY 观察者摘除）。 */
    private final Runnable dialogStarter = () -> showDialog();
    /** 已绑 ON_DESTROY 观察者的宿主（只绑一次，非判活旗）。 */
    private android.app.Activity boundHost;
    private Runnable timer;
    private boolean stopped;
    /** 实例一次性：start 只许调一次（全文 stopped 终局语义与代理持有计数都按此定义）。 */
    private boolean started;
    private boolean detect;
    private String click;
    private String from;
    private String key;
    private String url;
    private Map<String, String> pageHeaders;
    private int mediaProbeCount;
    /** 本会话是否持有节点路由覆盖（stop 时按它释放，防重复释放把计数打穿）。 */
    private boolean proxyHeld;
    /** detect 支已派生子视图：父帧此后成败不再由父视图收口（多跳嗅探留子视图定胜负）。
     *  写在 WebView 工作线程（shouldInterceptRequest 内）、读在主线程，须 volatile 保可见性。 */
    private volatile boolean spawnedParseChild;

    public static CustomWebView create(@NonNull Context context) {
        return new CustomWebView(context);
    }

    private CustomWebView(@NonNull Context context) {
        super(context);
        initSettings();
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void initSettings() {
        timer = () -> stop(true);
        urls = new LinkedHashSet<>();
        empty = new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream("".getBytes()));
        WebViewUtil.configureBase(this, "parse");
        WebSettings setting = getSettings();
        setting.setSupportZoom(true);
        setting.setUseWideViewPort(true);
        setting.setDatabaseEnabled(true);
        setting.setDomStorageEnabled(true);
        setting.setJavaScriptEnabled(true);
        setting.setBuiltInZoomControls(true);
        setting.setDisplayZoomControls(false);
        setting.setLoadWithOverviewMode(true);
        setting.setUserAgentString(Setting.getUa());
        setting.setMediaPlaybackRequiresUserGesture(false);
        setting.setJavaScriptCanOpenWindowsAutomatically(false);
        setting.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        setWebChromeClient(webChromeClient());
        setWebViewClient(webViewClient());
    }

    public CustomWebView start(String key, String from, Map<String, String> headers, String url, String click, ParseCallback callback, boolean detect) {
        // 一次性强制：重复 start 会让代理持有计数叠加而布尔旗只兜一笔，漏掉的持有
        // 永不清、进程级覆盖永不撤；stop 后再 start 同理（stopped 终局不复位）。
        // 现网调用方全为新建实例，此处把既有生命周期定义落成代码并留痕，不改现行行为。
        if (started) {
            SpiderDebug.log(TAG, "start ignored: single-use instance key=%s", key);
            return this;
        }
        started = true;
        SpiderDebug.log(TAG, "key=%s, from=%s, click=%s, url=%s, headers=%s", key, from, click, url, headers);
        App.post(timer, Constant.TIMEOUT_PARSE_WEB);
        callbackRef.set(callback);
        this.detect = detect;
        this.click = click;
        this.from = from;
        this.key = key;
        this.url = url;
        this.mediaProbeCount = 0;
        WebViewClicker.ensureViewport(this);
        startViaSniffRoute(headers);
        return this;
    }

    /** 本会话的源在 SourceGate 裁决下要走节点时，先装进程级代理覆盖、生效后才装载；否则照旧直连装载。 */
    private void startViaSniffRoute(Map<String, String> headers) {
        int port = sniffProxyPort();
        if (port <= 0) {
            start(headers);
            return;
        }
        // proxyHeld 不在这里先置：acquire 若因 clear 在飞被排队、本会话并未计入
        // 持有数，此时先置旗会让 stop() 替别人释放一笔，把计数打穿（排队项的旗
        // 由 acquire 真正计入持有时在计入点置，见 acquireSniffProxy）。
        SpiderDebug.log("webview-parse", "sniff route via node key=%s host=%s port=%s", key, Uri.parse(url).getHost(), port);
        acquireSniffProxy(this, port, () -> {
            if (!stopped) start(headers);
        });
    }

    /** 嗅探专用裁决（ClashGate.proxyPortFor）：kind 按站点 key 归类、id 就是站点 key；不命中走节点就直连（0）。 */
    private int sniffProxyPort() {
        try {
            if (TextUtils.isEmpty(key) || TextUtils.isEmpty(url)) return 0;
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) return 0;
            return ClashGate.proxyPortFor(App.get(), SiteApi.proxyKindForKey(key), key);
        } catch (Throwable ignored) {
            // 可忽略：嗅探代理裁决探针，异常回 0 即直连（设计默认路），无状态可丢。
            return 0;
        }
    }

    private static void acquireSniffProxy(CustomWebView owner, int port, Runnable ready) {
        boolean launchApply = false;
        boolean runNow = false;
        int gen = 0;
        int driftPort = 0;
        synchronized (PROXY_LOCK) {
            if (proxyClearing) {
                // clear 没落地就 set，迟到的 clear 会把新覆盖抹掉（复核必改项）：先排队，不计持有数。
                PROXY_CLEAR_WAITERS.add(new PendingAcquire(owner, port, ready));
                return;
            }
            proxyHolds++;
            owner.proxyHeld = true; // 计入点置旗：排队未计入的会话 stop 时不许替别人释放
            if (proxyApplying) {
                PROXY_APPLY_WAITERS.add(ready);
                if (port != proxyAppliedPort) driftPort = port;
            } else if (proxyHolds > 1) {
                runNow = true; // 覆盖已生效，直接装载
                if (port != proxyAppliedPort) driftPort = port;
            } else {
                proxyApplying = true;
                proxyAppliedPort = port;
                gen = ++proxyApplyGen;
                PROXY_APPLY_WAITERS.add(ready);
                launchApply = true;
            }
        }
        if (driftPort > 0) {
            SpiderDebug.log("webview-parse", "sniff route port drift covered=%s want=%s keep-first", proxyAppliedPort, driftPort);
        }
        if (runNow) {
            try {
                ready.run();
            } catch (Throwable ignored) {
                SpiderDebug.log("webview-parse", "sniff ready load failed error=%s", ignored.getClass().getSimpleName());
            }
            return;
        }
        if (!launchApply) return;
        final int applyGen = gen;
        try {
            ProxyConfig config = new ProxyConfig.Builder().addProxyRule("127.0.0.1:" + port).build();
            ProxyController.getInstance().setProxyOverride(config, command -> App.post(command), () -> onSniffProxyApplied(applyGen));
        } catch (Throwable ignored) {
            // 覆盖装不上就放行直连装载，行为退回改前，不许把会话挂死在等回调上。
            SpiderDebug.log("webview-parse", "sniff proxy override failed, load direct error=%s", ignored.getClass().getSimpleName());
            onSniffProxyApplied(applyGen);
            return;
        }
        // 看门狗：平台回调丢失时强制收口（代次不符/已收口自动空转），防状态机全进程中毒（复核必改项）。
        App.post(() -> onSniffProxyApplied(applyGen), PROXY_CALLBACK_WATCHDOG_MS);
    }

    private static void onSniffProxyApplied(int gen) {
        List<Runnable> waiters;
        boolean clear;
        synchronized (PROXY_LOCK) {
            if (!proxyApplying || gen != proxyApplyGen) return;
            proxyApplying = false;
            waiters = new ArrayList<>(PROXY_APPLY_WAITERS);
            PROXY_APPLY_WAITERS.clear();
            // 待清旗在本次 flush 一律消费：计数非零说明已有会话在持，它的 release 会负责清。
            clear = proxyClearPending && proxyHolds == 0;
            proxyClearPending = false;
        }
        for (Runnable ready : waiters) {
            try {
                ready.run();
            } catch (Throwable ignored) {
                SpiderDebug.log("webview-parse", "sniff waiter load failed error=%s", ignored.getClass().getSimpleName());
            }
        }
        if (clear) beginClearSniffProxy();
    }

    private static void releaseSniffProxy() {
        boolean clear = false;
        synchronized (PROXY_LOCK) {
            if (proxyHolds > 0) proxyHolds--;
            if (proxyHolds == 0) {
                if (proxyApplying) proxyClearPending = true;
                else if (!proxyClearing) clear = true;
            }
        }
        if (clear) beginClearSniffProxy();
    }

    private static void beginClearSniffProxy() {
        int gen;
        synchronized (PROXY_LOCK) {
            if (proxyClearing) return;
            proxyClearing = true;
            gen = ++proxyClearGen;
        }
        final int clearGen = gen;
        try {
            ProxyController.getInstance().clearProxyOverride(command -> App.post(command), () -> onSniffProxyCleared(clearGen));
        } catch (Throwable ignored) {
            SpiderDebug.log("webview-parse", "sniff proxy clear failed, continue as cleared error=%s", ignored.getClass().getSimpleName());
            onSniffProxyCleared(clearGen);
            return;
        }
        // 同 apply：clear 回调丢失也要有上界，否则后续命中会话永远排队。
        App.post(() -> onSniffProxyCleared(clearGen), PROXY_CALLBACK_WATCHDOG_MS);
    }

    private static void onSniffProxyCleared(int gen) {
        List<PendingAcquire> waiters;
        synchronized (PROXY_LOCK) {
            if (!proxyClearing || gen != proxyClearGen) return;
            proxyClearing = false;
            proxyAppliedPort = 0;
            waiters = new ArrayList<>(PROXY_CLEAR_WAITERS);
            PROXY_CLEAR_WAITERS.clear();
        }
        for (PendingAcquire waiter : waiters) {
            // 属主已 stop 的等待项直接弃：它 stop 时计数未计、release 是空转，照常重走
            // acquire 会留下一笔无人释放的幻影持有（复核二轮必改项）。
            if (waiter.owner.stopped) continue;
            try {
                acquireSniffProxy(waiter.owner, waiter.port, waiter.ready);
            } catch (Throwable error) {
                // 重新领取失败不许让等待者永远等不到装载：照 acquire 自家的放行口径
                // 直接跑 ready 装载（代理没装上就直连，行为退回改前），并留痕。
                SpiderDebug.log("webview-parse", "sniff proxy re-acquire failed, load anyway error=%s", error.getClass().getSimpleName());
                try {
                    waiter.ready.run();
                } catch (Throwable ignored) {
                    SpiderDebug.log("webview-parse", "sniff re-acquire ready load failed error=%s", ignored.getClass().getSimpleName());
                }
            }
        }
    }

    private void start(Map<String, String> headers) {
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true);
        Map<String, String> pageHeaders = WebSniffHeaders.forPage(headers, getSettings().getUserAgentString());
        this.pageHeaders = new HashMap<>(pageHeaders);
        if (!this.pageHeaders.containsKey(HttpHeaders.REFERER)) this.pageHeaders.put(HttpHeaders.REFERER, url);
        checkHeader(url, pageHeaders);
        SpiderDebug.log("webview-parse", "page headers input=%s applied=%s ua=%s", headers == null ? "[]" : headers.keySet(), pageHeaders.keySet(), getSettings().getUserAgentString());
        loadUrl(url, pageHeaders);
    }

    private void checkHeader(String url, Map<String, String> headers) {
        for (String key : headers.keySet()) {
            if (HttpHeaders.USER_AGENT.equalsIgnoreCase(key)) getSettings().setUserAgentString(headers.get(key));
            else if (HttpHeaders.COOKIE.equalsIgnoreCase(key)) CookieManager.getInstance().setCookie(url, headers.get(key));
        }
    }

    private WebViewClient webViewClient() {
        return new WebViewClient() {
            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                super.onPageStarted(view, url, favicon);
                pageGeneration++;
                if (needsWasmSignShim(url)) view.evaluateJavascript(WASM_SIGN_SHIM, null);
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                String url = request.getUrl().toString();
                String host = request.getUrl().getHost();
                if (TextUtils.isEmpty(host) || isAd(host)) return empty;
                Map<String, String> headers = request.getRequestHeaders();
                if (url.contains("/cdn-cgi/challenge-platform/")) post(dialogStarter);
                boolean player = PLAYER.matcher(url).find();
                boolean video = isVideoFormat(url) && !isPlaceholderVideoUrl(url);
                if (SpiderDebug.isEnabled() && (player || video || host.contains("hls") || url.contains("m3u8") || url.contains("mp4") || url.contains("video"))) {
                    SpiderDebug.log("webview-sniff", "from=%s host=%s path=%s player=%s video=%s", from, host, request.getUrl().getPath(), player, video);
                }
                if (detect && player && addUrl(url)) onParseAdd(headers, url);
                else if (video) onParseSuccess(headers, url);
                return super.shouldInterceptRequest(view, request);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                if (url.equals(BLANK)) return;
                SpiderDebug.log("webview-parse", "page finished key=%s from=%s url=%s title=%s", key, from, url, view.getTitle());
                int generation = pageGeneration;
                BooleanSupplier current = () -> !stopped && generation == pageGeneration;
                evaluate(getScript(url), 0, () -> WebViewClicker.click(CustomWebView.this, Sniffer.getClick(Uri.parse(url)), current));
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, android.webkit.WebResourceError error) {
                super.onReceivedError(view, request, error);
                SpiderDebug.log("webview-parse", "resource error main=%s code=%s desc=%s url=%s", request.isForMainFrame(), error.getErrorCode(), error.getDescription(), request.getUrl());
                // 主帧真网络失败＝页面已成错误页，再等满 30 秒超时也嗅不到东西，当场按失败收口。
                // 只认真网络失败码（复核必改项）：跳转 App 协议头、重定向环、被新导航顶替这类
                // 以前能活着继续嗅的形态不许误杀；已派生子视图的多跳嗅探父帧错误不收口，
                // 留子视图定胜负；已成功会话先把 callbackRef 置了空，也不会误伤。
                // 收口在 post 的 runnable 里再复检一次（复核二轮必改项）：本回调读旗到 runnable
                // 执行之间，工作线程可能刚走完 onParseAdd 派生了子视图，只查一次会差一拍抢先判负。
                if (request.isForMainFrame() && !spawnedParseChild && callbackRef.get() != null && isNetworkDead(error.getErrorCode())) {
                    // 投递走 App 主线程通道，不用 View.post：接管视图（HomeWebController
                    // 以 App 上下文新建）从不 attach，View.post 的任务永不执行、错误
                    // 收口落不了地（成功路同病，见 onParseSuccess）。
                    App.post(() -> {
                        if (!spawnedParseChild && callbackRef.get() != null) stop(true);
                    });
                }
            }

            @Override
            public void onReceivedHttpError(WebView view, WebResourceRequest request, WebResourceResponse errorResponse) {
                super.onReceivedHttpError(view, request, errorResponse);
                // 列表类请求的浏览器侧成败见证（135，鉴黄师子列表 403 定根观测）：
                // shouldInterceptRequest 只记请求发出、不记响应成败，网关腿吃
                // 403 时无从对出「浏览器自己取没取到」。这里把播放列表/分片类
                // 请求的 HTTP 错误状态落进同一诊断通道（host＋path＋状态码，
                // 不记正文）：有此行＝浏览器也没取到（站对谁都不给）；只有
                // webview-sniff 的请求行而无此行＝浏览器取到了（非错误状态）。
                try {
                    android.net.Uri u = request.getUrl();
                    String p = u == null ? "" : String.valueOf(u.getPath());
                    String l = p.toLowerCase();
                    if (l.contains("m3u8") || l.endsWith(".ts") || l.endsWith(".m4s")
                            || l.endsWith(".aac") || l.endsWith(".mp4")) {
                        SpiderDebug.log("webview-sniff", "http-error host=%s path=%s status=%d",
                                u == null ? "" : u.getHost(), p,
                                errorResponse == null ? -1 : errorResponse.getStatusCode());
                    }
                } catch (Throwable ignored) {
                    // 可忽略：此处包住的本身就是诊断留痕（SpiderDebug 打点），留痕
                    // 失败无处再留痕，且不许反噬页面错误处理主链。
                }
            }

            @Override
            @SuppressLint("WebViewClientOnReceivedSslError")
            public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
                handler.proceed();
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return false;
            }
        };
    }

    private WebChromeClient webChromeClient() {
        return new WebChromeClient() {
            @Override
            public boolean onConsoleMessage(ConsoleMessage message) {
                if (message != null) SpiderDebug.log("webview-console", "%s %s:%s %s", message.messageLevel(), message.sourceId(), message.lineNumber(), message.message());
                return super.onConsoleMessage(message);
            }
        };
    }

    /**
     * 部分解析站（虾米/jx.m3u8.tv/jx.hls.one 等同源引擎）的签名脚本依赖
     * WebAssembly reference-types 与多值返回，只有 Chrome 96+ 的 WebView 才能实例化。
     * 老模拟器 WebView（如 91）实例化失败后签名不会生成，解析接口根本不会被调用，
     * 表现为“打开解析页后一直嗅探不到地址”。
     *
     * 这里在页面脚本执行前注入同样的签名兜底实现：
     * 先按原样调用 WebAssembly.instantiate，成功则完全走原逻辑；只有失败时才回退到
     * 等价的 JS HMAC-SHA256（sign = HMAC(key, be64(tm) || url)），
     * 让解析页自己完成后续的请求、解密与播放器构建。
     */
    private static final String WASM_SIGN_SHIM = """
(function () {
  if (window.__whWasmShim) return;
  window.__whWasmShim = 1;
  if (typeof WebAssembly === 'undefined' || typeof WebAssembly.instantiate !== 'function') return;
  var KEY = ']QAK[I]DGUHp4$%,145"0$3&3%4';
  var K0 = [0x6a09e667,0xbb67ae85,0x3c6ef372,0xa54ff53a,0x510e527f,0x9b05688c,0x1f83d9ab,0x5be0cd19];
  var KT = [0x428a2f98,0x71374491,0xb5c0fbcf,0xe9b5dba5,0x3956c25b,0x59f111f1,0x923f82a4,0xab1c5ed5,
            0xd807aa98,0x12835b01,0x243185be,0x550c7dc3,0x72be5d74,0x80deb1fe,0x9bdc06a7,0xc19bf174,
            0xe49b69c1,0xefbe4786,0x0fc19dc6,0x240ca1cc,0x2de92c6f,0x4a7484aa,0x5cb0a9dc,0x76f988da,
            0x983e5152,0xa831c66d,0xb00327c8,0xbf597fc7,0xc6e00bf3,0xd5a79147,0x06ca6351,0x14292967,
            0x27b70a85,0x2e1b2138,0x4d2c6dfc,0x53380d13,0x650a7354,0x766a0abb,0x81c2c92e,0x92722c85,
            0xa2bfe8a1,0xa81a664b,0xc24b8b70,0xc76c51a3,0xd192e819,0xd6990624,0xf40e3585,0x106aa070,
            0x19a4c116,0x1e376c08,0x2748774c,0x34b0bcb5,0x391c0cb3,0x4ed8aa4a,0x5b9cca4f,0x682e6ff3,
            0x748f82ee,0x78a5636f,0x84c87814,0x8cc70208,0x90befffa,0xa4506ceb,0xbef9a3f7,0xc67178f2];

  function rotr(x, n) { return ((x >>> n) | (x << (32 - n))) >>> 0; }

  function sha256(bytes) {
    var len = bytes.length;
    var withPad = new Uint8Array(((len + 9 + 63) >> 6) << 6);
    withPad.set(bytes, 0);
    withPad[len] = 0x80;
    var bitLenHi = Math.floor(len / 0x20000000);
    var bitLenLo = (len << 3) >>> 0;
    var dv = new DataView(withPad.buffer);
    dv.setUint32(withPad.length - 8, bitLenHi);
    dv.setUint32(withPad.length - 4, bitLenLo);
    var h = K0.slice(0), w = new Array(64);
    for (var off = 0; off < withPad.length; off += 64) {
      for (var i = 0; i < 16; i++) w[i] = dv.getUint32(off + i * 4);
      for (i = 16; i < 64; i++) {
        var s0 = rotr(w[i - 15], 7) ^ rotr(w[i - 15], 18) ^ (w[i - 15] >>> 3);
        var s1 = rotr(w[i - 2], 17) ^ rotr(w[i - 2], 19) ^ (w[i - 2] >>> 10);
        w[i] = (w[i - 16] + s0 + w[i - 7] + s1) >>> 0;
      }
      var a = h[0], b = h[1], c = h[2], d = h[3], e = h[4], f = h[5], g = h[6], hh = h[7];
      for (i = 0; i < 64; i++) {
        var S1 = rotr(e, 6) ^ rotr(e, 11) ^ rotr(e, 25);
        var ch = (e & f) ^ (~e & g);
        var t1 = (hh + S1 + ch + KT[i] + w[i]) >>> 0;
        var S0 = rotr(a, 2) ^ rotr(a, 13) ^ rotr(a, 22);
        var mj = (a & b) ^ (a & c) ^ (b & c);
        var t2 = (S0 + mj) >>> 0;
        hh = g; g = f; f = e; e = (d + t1) >>> 0;
        d = c; c = b; b = a; a = (t1 + t2) >>> 0;
      }
      h[0] = (h[0] + a) >>> 0; h[1] = (h[1] + b) >>> 0; h[2] = (h[2] + c) >>> 0; h[3] = (h[3] + d) >>> 0;
      h[4] = (h[4] + e) >>> 0; h[5] = (h[5] + f) >>> 0; h[6] = (h[6] + g) >>> 0; h[7] = (h[7] + hh) >>> 0;
    }
    var out = new Uint8Array(32);
    var odv = new DataView(out.buffer);
    for (i = 0; i < 8; i++) odv.setUint32(i * 4, h[i]);
    return out;
  }

  function hmacSha256(keyBytes, msgBytes) {
    var block = new Uint8Array(64);
    var k = keyBytes.length > 64 ? sha256(keyBytes) : keyBytes;
    block.set(k, 0);
    var ipad = new Uint8Array(64), opad = new Uint8Array(64);
    for (var i = 0; i < 64; i++) { ipad[i] = block[i] ^ 0x36; opad[i] = block[i] ^ 0x5c; }
    var inner = new Uint8Array(64 + msgBytes.length);
    inner.set(ipad, 0); inner.set(msgBytes, 64);
    var ih = sha256(inner);
    var outer = new Uint8Array(96);
    outer.set(opad, 0); outer.set(ih, 64);
    return sha256(outer);
  }

  var encoder = typeof TextEncoder !== 'undefined' ? new TextEncoder() : null;
  function utf8Bytes(str) {
    if (encoder) return encoder.encode(str);
    var s = unescape(encodeURIComponent(str)), b = new Uint8Array(s.length);
    for (var i = 0; i < s.length; i++) b[i] = s.charCodeAt(i);
    return b;
  }

  function hex64(tm, url) {
    var msg = new Uint8Array(8 + utf8Bytes(url).length);
    var v = tm;
    for (var i = 7; i >= 0; i--) { msg[i] = Number(v & BigInt(0xff)); v = v >> BigInt(8); }
    msg.set(utf8Bytes(url), 8);
    return hmacSha256(Uint8Array.from(KEY.split('').map(function (c) { return c.charCodeAt(0); })), msg);
  }

  function fallbackInstance() {
    var buffer = new ArrayBuffer(1 << 20);
    var heap = new Uint8Array(buffer);
    var next = 4096;
    return {
      instance: {
        exports: {
          memory: { buffer: buffer },
          alloc: function (size) { var p = next; next = (next + size + 15) & ~15; return p; },
          free: function () { },
          gen_sign: function (tm, ptr, len, out) {
            var url = '';
            for (var i = 0; i < len; i++) url += String.fromCharCode(heap[ptr + i]);
            url = decodeURIComponent(escape(url));
            var sig = hex64(tm, url);
            heap.set(sig, out);
            return 0;
          }
        }
      }
    };
  }

  var real = WebAssembly.instantiate;
  WebAssembly.instantiate = function () {
    var args = arguments;
    var p;
    try { p = real.apply(WebAssembly, args); } catch (e) { p = Promise.reject(e); }
    return Promise.resolve(p).then(function (r) { return r; }, function () {
      try { console.log('[wh-wasm] wasm unavailable, using JS HMAC shim'); } catch (e) { }
      return fallbackInstance();
    });
  };
})();
""";

    /** 只有这几个解析站需要 WASM 签名兜底，避免影响其它解析/嗅探站点。 */
    private static boolean needsWasmSignShim(String url) {
        if (TextUtils.isEmpty(url)) return false;
        String lower = url.toLowerCase(java.util.Locale.ROOT);
        return lower.contains("xmflv.com") || lower.contains("m3u8.tv") || lower.contains("hls.one");
    }

    private boolean addUrl(String url) {
        if (urls.size() > MAX_URLS) urls.clear();
        return urls.add(url);
    }

    private void showDialog() {
        if (dialog != null || App.activity() == null) return;
        bindHostDestroy();
        if (getParent() != null) ((ViewGroup) getParent()).removeView(this);
        dialog = WebDialog.create(this).show();
        App.removeCallbacks(timer);
    }

    /**
     * 宿主生死绑定（G1 结构改法，机制＝弹窗侧 ON_DESTROY 观察者）：建窗前给
     * 宿主挂观察者，宿主销毁即摘未达的 challenge 投递、关窗并销毁本 WebView
     * ——投递随宿主同灭，showDialog 不再在到达点判活。
     */
    private void bindHostDestroy() {
        android.app.Activity activity = App.activity();
        if (activity == null || activity == boundHost) return;
        if (!(activity instanceof androidx.lifecycle.LifecycleOwner)) return;
        boundHost = activity;
        ((androidx.lifecycle.LifecycleOwner) activity).getLifecycle().addObserver(new androidx.lifecycle.DefaultLifecycleObserver() {
            @Override
            public void onDestroy(@NonNull androidx.lifecycle.LifecycleOwner owner) {
                removeCallbacks(dialogStarter);
                hideDialog();
                destroy();
            }
        });
    }

    private void hideDialog() {
        if (dialog != null) dialog.dismiss();
        dialog = null;
    }

    @Override
    public void onDismiss(DialogInterface dialog) {
        stop(true);
    }

    private List<String> getScript(String url) {
        List<String> script = new ArrayList<>(Sniffer.getScript(Uri.parse(url)));
        if (TextUtils.isEmpty(click) || script.contains(click)) return script;
        script.add(0, click);
        return script;
    }

    private void evaluate(List<String> script, int index, Runnable complete) {
        if (index >= script.size()) {
            probeDomMedia(0);
            complete.run();
            return;
        }
        String js = script.get(index);
        if (TextUtils.isEmpty(js)) {
            evaluate(script, index + 1, complete);
        } else {
            evaluateJavascript(js, value -> evaluate(script, index + 1, complete));
        }
    }

    /**
     * 部分解析页给 video/src 分配的是没有 .m3u8/.mp4 后缀的签名地址，
     * 这类地址不会经过 URL 正则嗅探；从 DOM/performance 资源中补采一次。
     */
    private void probeDomMedia(int attempt) {
        if (stopped || attempt > 6 || mediaProbeCount++ > 12) return;
        String js = "(function(){var a=[];var seen=[];function walk(d){if(!d||seen.indexOf(d)>=0)return;seen.push(d);try{d.querySelectorAll('video,audio,video source,audio source').forEach(function(v){var u=v.currentSrc||v.src;if(u)a.push({u:u,k:'video'});});d.querySelectorAll('iframe,frame').forEach(function(f){try{walk(f.contentDocument);}catch(e){}});try{d.defaultView.performance.getEntriesByType('resource').forEach(function(e){if(e.initiatorType==='video'||e.initiatorType==='audio')a.push({u:e.name,k:'resource'});});}catch(e){}}catch(e){}}walk(document);return JSON.stringify(a);})()";
        evaluateJavascript(js, value -> {
            try {
                String payload = value == null ? "" : new org.json.JSONTokener(value).nextValue().toString();
                org.json.JSONArray array = new org.json.JSONArray(payload);
                if (SpiderDebug.isEnabled() && array.length() > 0) SpiderDebug.log("webview-probe", "from=%s attempt=%d candidates=%s", from, attempt, payload);
                for (int i = 0; i < array.length(); i++) {
                    org.json.JSONObject item = array.optJSONObject(i);
                    if (item == null) continue;
                    String candidate = item.optString("u", "");
                    String kind = item.optString("k", "");
                    if (("video".equals(kind) || "resource".equals(kind)) && isHttpMediaCandidate(candidate)) {
                        onParseSuccess(pageHeaders == null ? new HashMap<>() : new HashMap<>(pageHeaders), candidate);
                        return;
                    }
                }
            } catch (Throwable error) {
                SpiderDebug.log("webview-probe", "dom media parse failed from=%s attempt=%d error=%s", from, attempt, error.getClass().getSimpleName());
            }
            if (!stopped) postDelayed(() -> probeDomMedia(attempt + 1), 1000);
        });
    }

    private boolean isHttpMediaCandidate(String candidate) {
        if (TextUtils.isEmpty(candidate) || !candidate.regionMatches(true, 0, "http", 0, 4)) return false;
        if (candidate.equals(url) || candidate.contains("/favicon")) return false;
        return !isPlaceholderVideoUrl(candidate) && (Sniffer.isVideoFormat(candidate) || !candidate.contains(".js") && !candidate.contains(".css") && !candidate.contains(".html"));
    }

    private boolean isPlaceholderVideoUrl(String candidate) {
        String lower = candidate == null ? "" : candidate.toLowerCase(java.util.Locale.ROOT);
        return lower.contains("/404_") || lower.contains("/404.mp4") || lower.contains("/error.mp4");
    }

    private boolean isAd(String host) {
        for (String ad : RuleConfig.get().getAds()) if (Util.containOrMatch(host, ad)) return true;
        return false;
    }

    /** 指定自定义嗅探正则，需在 start() 之前调用。 */
    public CustomWebView sniff(Pattern pattern) {
        this.sniff = pattern;
        return this;
    }

    private boolean isVideoFormat(String url) {
        try {
            if (!detect && url.equals(this.url)) return false;
            if (sniff != null) return sniff.matcher(url).find();
            Spider spider = VodConfig.get().getSite(key).spider();
            if (spider.manualVideoCheck()) return spider.isVideoFormat(url);
            return Sniffer.isVideoFormat(url);
        } catch (Exception ignored) {
            return Sniffer.isVideoFormat(url);
        }
    }

    private void onParseAdd(Map<String, String> headers, String url) {
        // 先置旗再取回调：取回调与置旗之间被主线程抢先收口，子视图会成孤儿（复核三轮可议项，顺手收紧）。
        // 回调已为空＝会话已收口，旗置了也无人读，无副作用。
        spawnedParseChild = true;
        ParseCallback cb = callbackRef.get();
        if (cb == null) return;
        post(() -> CustomWebView.create(App.get()).start(key, from, headers, url, click, cb, false));
    }

    /** 主帧错误里算「页面真死了」的网络级失败码（常量在 WebViewClient 上）；其余（协议头跳转/重定向环等）页面还能继续嗅。 */
    private static boolean isNetworkDead(int code) {
        return code == WebViewClient.ERROR_HOST_LOOKUP
                || code == WebViewClient.ERROR_CONNECT
                || code == WebViewClient.ERROR_IO
                || code == WebViewClient.ERROR_TIMEOUT;
    }

    private void onParseSuccess(Map<String, String> headers, String url) {
        ParseCallback cb = callbackRef.getAndSet(null);
        if (cb != null) cb.onParseSuccess(headers, url, from);
        // 停必须必达，照 ParseJob 的收口形态走 App 主线程通道：接管视图从不
        // attach，View.post 的任务永远排队不执行，成功后只能等 30 秒会话计时
        // 收尾，承载页白活、进程级代理覆盖跟着多挂满 30 秒。改走 App.post 后
        // 成功即停即撤，30 秒计时回归会话超时本职。
        App.post(() -> stop(false));
    }

    private void onParseError() {
        ParseCallback cb = callbackRef.getAndSet(null);
        if (cb != null) cb.onParseError();
    }

    public void stop(boolean error) {
        if (stopped) return;
        stopped = true;
        if (proxyHeld) {
            proxyHeld = false;
            releaseSniffProxy();
        }
        hideDialog();
        stopLoading();
        loadUrl(BLANK);
        App.removeCallbacks(timer);
        if (error) onParseError();
        else callbackRef.set(null);
    }
}
