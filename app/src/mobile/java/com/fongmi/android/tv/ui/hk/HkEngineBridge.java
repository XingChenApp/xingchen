package com.fongmi.android.tv.ui.hk;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;

import com.fongmi.android.tv.api.hk.HkCommonParser;
import com.fongmi.android.tv.api.hk.HkFindDelivery;
import com.fongmi.android.tv.api.hk.HkHttpParser;
import com.fongmi.android.tv.api.hk.HkItem;
import com.fongmi.android.tv.api.hk.HkJsRuntime;
import com.fongmi.android.tv.api.hk.HkLazyRuleParser;
import com.fongmi.android.tv.api.hk.HkRule;
import com.fongmi.android.tv.api.hk.HkWebkitFetcher;
import com.github.catvod.crawler.SpiderDebug;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import android.util.Log;

/**
 * HkArticleListModel.EngineBridge 的真绑定（引擎阶段）：
 * 运行时走 HkEngineManager 单例化（A1）；preRule 每规则只跑一次（原版 preCalled 语义，成功才标记）；
 * findList 走 HkHomeParser（HTML 路照抄 HomeParser、js 路走运行时 setListContext + parseList）；
 * lazy 走 HkLazyRuleParser（其 JsRuntime 接缝在此绑到单例运行时）；
 * #memoryPage# 存 SharedPreferences（原版为引擎内记忆，等价实现）。
 */
public final class HkEngineBridge implements HkArticleListModel.EngineBridge {
    private static final String TAG = "HkEngineBridge";

    /** HkLazyRuleParser.parse 需要 Activity（错误弹窗/加载弹窗），由宿主注入当前列表页。 */
    public static volatile Supplier<Activity> activityProvider;

    /**
     * HkHttpParser 的 JS 桥（对应 8.83 HttpParser 直调 JSEngine 单例的那条路）：
     * 移植时 HkHttpParser 把单例直调改成了可注入静态桥却从未注入，桥恒 null，
     * `.js:` 三支（URL 本体/查询参数/请求头）与 webview:// 取数支全程空转——
     * 容器子规则首页地址恒是 `.js:` 形（indexUrl 取数时现算真地址、现读分类
     * 选择），桥不通则每次取数只打站点根页，分类/翻页永不变（账
     * heji-subrule-category-20261114）。在此与其它引擎接缝同处装配。
     */
    private static final HkHttpParser.JsBridge HTTP_JS_BRIDGE = new HkHttpParser.JsBridge() {
        @Override
        public String evalJs(String js, String input) {
            // 官形钉死（8.83 HttpParser.smali 三处调用点 2318/2839/2967）：
            // 取数线程直调 JSEngine.evalJS(js, input) 两参形（decode=true），
            // 引擎在调用线程现开 Context 求值——不进运行时 submit 串行段
            // （那是 parseList/parseSearch 等全装配入口的面，官 evalJS 不在其列；
            // 且取数发生在模型 IO 线程/懒解析调用线程，提交串行段再 .get()
            // 只会平添死等）。当前规则经 HkEngineManager 的 ThreadLocal 通道
            // 定位：模型取数前已在同线程把指针置到本页规则（列表/搜索模型
            // parse 入口），懒解析路 parseLazyRule 入口同置。
            HkRule rule = HkEngineManager.currentRule();
            HkJsRuntime rt = rule != null ? HkEngineManager.runtimeFor(rule)
                    : HkJsRuntime.sharedBridge();
            if (rt == null) {
                // 进程内还没有任何规则加载过（无从求值）：回 input 原样，
                // 与桥未接时「段不求值」的退化同级，不把脚本尾巴漏进地址/头。
                return input;
            }
            try {
                HkEngineManager.ensureInit(rt);
            } catch (Exception e) {
                // 与运行时 evalJS 自身的失败形对齐（"error:"+msg），不回 null
                // 让调用方把 null 拼进地址。
                Log.e(TAG, "HkHttpParser.evalJs 引擎初始化失败", e);
                return "error:" + e.getMessage();
            }
            return rt.evalJS(js, input);
        }

        @Override
        public String fetchCodeByWebView(String url, Map<String, Object> options) {
            // 现成件：运行时自身的 fetchCodeByWebView API 同走这一份。
            return HkWebkitFetcher.fetchCodeByWebView(url, options);
        }

        @Override
        public boolean canWebViewParse(String url) {
            // 8.83 WebkitFetcher.Companion.canParse 原文（官包 smali 亲读）：
            // 非空且以 "webview://" 开头（大小写敏感）。
            return url != null && !url.isEmpty() && url.startsWith("webview://");
        }
    };

    private final Context appContext;

    public HkEngineBridge(Context context) {
        appContext = context.getApplicationContext();
        HkHttpParser.setJsBridge(HTTP_JS_BRIDGE);
        HkUrlDetector.init(appContext);
        HkHomeParser.jsListParser = HkEngineBridge::parseHomeJs;
        HkHomeParser.errorLogger = (msg, rule) -> log(msg, rule);
        HkSearchParser.jsSearchParser = HkEngineBridge::parseSearchJs;
        HkSearchParser.errorLogger = (msg, rule) -> log(msg, rule);
        HkSearchModel.bridge = new HkSearchModel.SearchBridge() {
            @Override
            public void parsePreRule(com.fongmi.android.tv.api.hk.HkSearchEngine engine) throws Exception {
                HkRule rule = engine.toRule();
                HkJsRuntime rt = HkEngineManager.runtimeFor(rule);
                HkEngineManager.ensureInit(rt);
                rt.parsePreEngineRule(rule);
            }

            @Override
            public String proxyUrl(String url, String proxy) {
                return HkJsRuntime.proxyUrl(url, proxy);
            }

            @Override
            public void log(Object msg, Object rule) {
                HkEngineBridge.this.log(msg, rule);
            }
        };
        HkLazyRuleParser.setJsRuntime(new HkLazyRuleParser.JsRuntime() {
            @Override
            public String evalLazyRule(Object rule, String myCode, String jsRule) {
                if (!(rule instanceof HkRule)) throw new IllegalArgumentException("rule is not HkRule: " + (rule == null ? "null" : rule.getClass().getName()));
                HkRule hkRule = (HkRule) rule;
                HkJsRuntime rt = HkEngineManager.runtimeFor(hkRule);
                try {
                    HkEngineManager.ensureInit(rt);
                } catch (Exception e) {
                    // 初始化失败不许在未初始化的运行时上继续求值装出空结果
                    // （残项处置 2026-11-14）：抛给 HkLazyRuleParser 既有
                    // catch → callback.error 失败出口。
                    Log.e(TAG, "evalLazyRule 引擎初始化失败", e);
                    throw new RuntimeException("引擎初始化失败：" + e.getMessage(), e);
                }
                return rt.evalLazyRule(rule, myCode, jsRule);
            }

            @Override
            public Object evalJSForObj(String script, Object input) {
                HkRule rule = HkEngineManager.currentRule();
                if (rule == null) return null;
                HkJsRuntime rt = HkEngineManager.runtimeFor(rule);
                try {
                    HkEngineManager.ensureInit(rt);
                } catch (Exception e) {
                    // 同 evalLazyRule：初始化失败抛给调用方既有错误回调，
                    // 不许回 null 与「求值无结果」同形（残项处置 2026-11-14）。
                    Log.e(TAG, "evalJSForObj 引擎初始化失败", e);
                    throw new RuntimeException("引擎初始化失败：" + e.getMessage(), e);
                }
                return rt.evalJSForObj(script, input);
            }

            @Override
            public String getMyRule(Object rule) {
                return HkJsRuntime.getMyRule(rule);
            }
        });
    }

    /**
     * 对应 JsEngineBridge.parseCallBack 的搜索 JS 路：预取正文进 resCode、
     * 注入 MY_KEYWORD/MY_PAGE 后走运行时 parseSearch（setResult 式），与 HkEngine.search 同链。
     */
    private static List<com.fongmi.android.tv.api.hk.SearchResult> parseSearchJs(
            String url, com.fongmi.android.tv.api.hk.HkSearchEngine engine, String html,
            Map<String, Object> options) throws Exception {
        HkRule rule = engine.toRule();
        HkJsRuntime rt = HkEngineManager.runtimeFor(rule);
        HkEngineManager.ensureInit(rt);
        Object keywordObj = options == null ? null : options.get("MY_KEYWORD");
        Object pageObj = options == null ? null : options.get("MY_PAGE");
        String keyword = keywordObj == null ? "" : String.valueOf(keywordObj);
        int page = pageObj instanceof Number ? ((Number) pageObj).intValue() : 1;
        rt.setListContext("search", "", "", "", "", "", "");
        rt.setEvalResCodeBody(html);
        // 环 25-1：搜索路 onUpdate 通道——HkSearchParser 把 SearchCallback.onUpdate
        // 以 BiConsumer 放进 options（ON_UPDATE），此处转成运行时 bindObject 监听
        // （条目仅 title=value → 回调 onUpdate(key, title)），求值毕清除。搜索路
        // 既有真回调（HkSearchModel 侧）不动、只是补上运行时到它的线。
        Object onUpdate = options == null ? null : options.get("ON_UPDATE");
        if (onUpdate instanceof java.util.function.BiConsumer) {
            @SuppressWarnings("unchecked")
            java.util.function.BiConsumer<String, String> consumer =
                    (java.util.function.BiConsumer<String, String>) onUpdate;
            rt.setBindObjectToViewListener((key, item) ->
                    consumer.accept(key, item == null ? null : item.getTitle()));
        }
        try {
            // 走第①块备好的带规则重载：求值前按当前页规则重绑（与 runtimeFor 的重绑同口径，双保险）
            List<com.fongmi.android.tv.api.hk.SearchResult> results =
                    rt.parseSearch(rule, engine.getFindRule(), url, keyword, page);
            // 成功收口补呈面（账 hk-one-error-box-fix3，复核 fix2 不过点）：与
            // 首页路同形——规则 JS 自行 catch＋setError 后正常返回时，错误被
            // 抑投只存不用，此前按成功交回上层、源被标成功、错误无呈面。搜
            // 索路既有错误出口只有抛异常一形（上层 callBackError 标源失败、
            // 不弹框，他亲定口径），故在此判 rt.getError() 非空即按抛异常路
            // 同形上抛，由下方 catch 统一以 rt.getError() 为消息收口，与 JS
            // 未 catch 时的终态一致；搜索通道成功/失败二选、无结果与错误并
            // 存形，部分结果不交。box 无错时原样返回、一字不惊动。
            String settledError = rt.getError();
            if (settledError != null && !settledError.isEmpty()) {
                throw new Exception(settledError);
            }
            return results;
        } catch (Exception e) {
            String err = rt.getError();
            throw new Exception(err != null && !err.isEmpty() ? err : e.getMessage(), e);
        } finally {
            rt.setEvalResCodeBody(null);
            rt.setBindObjectToViewListener(null);
        }
    }

    /** 对应 JsEngineBridge.parseHomeCallBack 的 JS 路：注入列表上下文后走运行时 parseList。 */
    private static void parseHomeJs(String key, String colType, HkRule rule, String findRule,
                                    Map<String, Object> options, String html, String url,
                                    HkHomeParser.Callback callback) {
        HkJsRuntime rt = null;
        try {
            rt = HkEngineManager.runtimeFor(rule);
            HkEngineManager.ensureInit(rt);
            int page = 1;
            Object myPage = options == null ? null : options.get("MY_PAGE");
            if (myPage instanceof Number) page = ((Number) myPage).intValue();
            rt.setListContext("home", rule.getClassUrl(), rule.getClassName(), rule.getParams(),
                    rule.getAreaUrl(), rule.getYearUrl(), rule.getSortUrl());
            // 环 25-1：主路 onUpdate 通道——页面 Callback 的 bindObjectToView 置入
            // 运行时监听，求值毕（下方外层收口）清除；addListener 的 onUpdate 经
            // armCallbackKey 装配的真回调绑回页面按 key 分发。
            rt.setBindObjectToViewListener(callback::bindObjectToView);
            // S3 求值中途回页通道（官 callbackHomeResult 的 onSuccess 分段同位）：
            // PRE 段在求值中途以本载 key 落替换路先上屏（占位得见、删除事件有
            // 活表可删），正式段以 AFTER key 落追加路；分段收口后不再整表重绑
            // ——合成表含已删占位、重绑会令占位复活。
            // 2026-11-20 补 phase=null 支（账 hk-bookmark-search-magnet-logdig）：
            // 无 PRE 的正式交付官形同样是 setResult 当场 onSuccess 落表——先
            // 落占位条、再在同一次求值里靠 batchExecute＋addItem 按锚流式回
            // 填的规则（书签UI 聚合搜索）靠这一支在求值堵住期间上屏；落上即
            // 置 segmented 摘掉求值后整表重绑（活表已随事件流演进、与官终态
            // 同），未落上保持旧路：求值后按合成表整表重绑。
            // 递交改本发直挂（双圆点案，账 hk-loading-dots §一.7 RACE 钉根）：
            // 监听只活在本发局部、随下方 parseList 入参递进运行时挂本发汇点；
            // 旧形写运行时共享字段＋finally 清场，同规则另一发的清场能落进
            // 「已写未捕获」缝把本发监听清成 null（PRE 只记账不上屏、收口合
            // 成表焊死占位）。监听回报落表与否：PRE 未落由交付层当场作废本发。
            java.util.concurrent.atomic.AtomicBoolean segmented =
                    new java.util.concurrent.atomic.AtomicBoolean(false);
            HkFindDelivery.SegmentListener segListener = (phase, segItems) -> {
                if (HkFindDelivery.PHASE_AFTER.equals(phase)) {
                    segmented.set(true);
                    return callback.bindArrayToView(HkFindDelivery.PHASE_AFTER, segItems);
                }
                if (phase == null) {
                    boolean landed = callback.bindArrayToView(key, segItems);
                    if (landed) segmented.set(true);
                    return landed;
                }
                return callback.bindArrayToView(key, segItems);
            };
            // 预抓正文必须递进运行时：getResCode() 靠它取首页 HTML。搜索路（parseSearchJs）
            // 与 HkEngine.home 都设了，唯独首页这条漏了——靠 getResCode 的规则（如漫小肆）
            // 拿到的恒是空正文，列表解析全空、轮播类脚本直接崩（item.img of undefined）。
            rt.setEvalResCodeBody(html);
            List<HkItem> list;
            try {
                // 走第①块备好的带规则重载：求值前按当前页规则重绑（与 runtimeFor 的重绑同口径，双保险）
                // 顶替身份随 options 自模型递入：顶替只在本页面的新发之间（账 hk-import-firstload-empty-dig §六.1）；
                // 无身份时自成一个新身份（与旧四参重载内部 new Object() 同义）。
                // 分段监听随本发入参直递（见上方 segListener 注），finally 无清场。
                Object evalScope = options == null ? null : options.get(HkArticleListModel.KEY_LIST_EVAL_SCOPE);
                list = rt.parseList(rule, findRule, url, page,
                        evalScope != null ? evalScope : new Object(), segListener);
            } finally {
                rt.setEvalResCodeBody(null);
                rt.setBindObjectToViewListener(null);
            }
            if (!segmented.get()) callback.bindArrayToView(key, list);
            // 成功收口补呈面（账 hk-one-error-box-fix3，复核 fix2 不过点）：规则
            // JS 自己 catch 住错误、调 setError 后正常返回（空/部分结果）时，
            // setError 已被运行时抑投、box().error 只存不用——抛异常路有下方
            // 泛型 catch 呈面，正常返回路此前无任何呈面（页面只剩空/残列表，
            // 比改前还差）。在此按官形补：结果照交（上方已整表绑/分段已落），
            // 错误另走本页既有 callback.error 出口，msg 拼法与泛型 catch 同形
            // （规则名＋解析失败！＋明细，明细即 rt.getError()），落点仍是壳子
            // 框、标题恒定，不新造第二种呈面；box 无错时一字不惊动。
            String settledError = rt.getError();
            if (settledError != null && !settledError.isEmpty()) {
                SpiderDebug.log("hk", "hk: home findList settled-with-error rule=%s err=%s",
                        rule.getTitle(), settledError);
                callback.error("JS解析失败", rule.getTitle() + "解析失败！" + settledError, "404", null);
            }
        } catch (HkJsRuntime.DeliveryVoidedException voided) {
            // 分段作废（双圆点案，账 hk-loading-dots §一.5/§一.7）：PRE 段没
            // 真落到活表上、本发已在交付层作废——不回合成表（内含没上屏的
            // 占位段、绑上即焊死），走本页失败出口让这一发显式失败，不装成功。
            SpiderDebug.log("hk", "hk: home findList delivery voided rule=%s", rule.getTitle());
            callback.error("JS解析失败", rule.getTitle() + "解析失败！分段数据未能上屏，本次加载作废", "404", null);
        } catch (HkJsRuntime.ListEvalSupersededException cancelled) {
            // 本发已被同页面更新的加载顶替（取消语义）：静默丢弃——不回空表、
            // 不报解析失败，继任发的回调自会落页（官形：结果真假与上屏分离）。
            SpiderDebug.log("hk", "hk: home findList superseded rule=%s", rule.getTitle());
        } catch (Exception e) {
            // 诊断：新链 findList 内层求值失败（旧 home failed 已不可达），只记日志不改行为；
            // getError 带来源/代码行/详情口径，与旧链对齐
            String detail = rt != null ? rt.getError() : null;
            SpiderDebug.log("hk", "hk: home findList failed rule=%s err=%s",
                    rule.getTitle(),
                    detail != null && !detail.isEmpty() ? detail : String.valueOf(e));
            Log.e(TAG, "hk error", e);
            // 照官链：JSEngine.parseHome catch 后不把原异常上抛——转 setError
            // （"运行出错：" + e.getMessage()），JsEngineBridge.showErr 再以
            // callback.error("JS解析失败", msg, "404", null) 落页（throwable
            // 恒 null、msg = 规则名 + "解析失败！" + 明细）。旧形直传
            // e.toString()＋原异常，详情窗里就是整页 Java 堆栈（2026-11-15
            // 他真机第二张截图），此处按官拼法：ExecutionException 先解包
            // 到根因再取 message。
            Throwable cause = e instanceof java.util.concurrent.ExecutionException
                    && e.getCause() != null ? e.getCause() : e;
            // 本发已由 setError 报过（明细存 rt.getError()、求值内已抑投
            // ToastEvent）时优先用它拼 msg：与 setError 原拼法同形（规则名＋
            // 解析失败！＋来源/代码/行数/详情），明细随壳子框进详情；为空才
            // 回落「运行出错：」拼法（JS 没接住的真 Java 层失败）。
            String msg = detail != null && !detail.isEmpty()
                    ? rule.getTitle() + "解析失败！" + detail
                    : rule.getTitle() + "解析失败！运行出错：" + cause.getMessage();
            callback.error("JS解析失败", msg, "404", null);
        }
    }

    @Override
    public void parsePreRule(HkRule rule) throws Exception {
        // G35：官上层每调一次跑一次、引擎内外无次数闸——桥侧旧规则级
        // 次数闩已摘（与 HkJsRuntime init 一次性闩同批），HkArticleListModel
        // 第一页加载调一次就真跑一次，与搜索侧 parsePreEngineRule 无闩同口径。
        HkJsRuntime rt = HkEngineManager.runtimeFor(rule);
        HkEngineManager.ensureInit(rt);
        // 环11 对官：官模型层调 parsePreRule(rule) 单参＝不抛形——preRule 的
        // JS 错误在引擎内被 setError 吞成 Toast、find_rule 照常继续跑；旧形
        // 传 true（抛形）使 HkArticleListModel 的 catch 整页报错中止，与官
        // 失败语义整条相反。模型层 catch 随之成官形死支（只兜拼装期异常）。
        rt.parsePreRule(rule);
    }

    @Override
    public String proxyUrl(String url, String proxyConfig) {
        return HkJsRuntime.proxyUrl(url, proxyConfig);
    }

    @Override
    public void log(Object msg, Object extra) {
        try {
            SpiderDebug.log("hk", "%s", String.valueOf(msg));
        } catch (Throwable ignored) {
        }
    }

    @Override
    public String parsePageClassUrl(String url, int page, HkRule rule, Map<String, Object> options) {
        return HkCommonParser.parsePageClassUrl(url, page, rule, options);
    }

    @Override
    public void findList(String url, String actionType, HkRule rule, String findRule, String html,
                         int page, Map<String, Object> injectMap, HkArticleListModel.Callback callback) {
        HkHomeParser.findList(actionType, url, rule, findRule, html, page, injectMap,
                new HkHomeParser.Callback() {
                    @Override
                    public boolean bindArrayToView(String key, List<HkItem> list) {
                        // 落表回报原样透传（分段 PRE 确认链的一环，账
                        // hk-loading-dots §一.7）。
                        return callback.bindArrayToView(key, list);
                    }

                    @Override
                    public void bindObjectToView(String key, HkItem item) {
                        // 环 25-1：运行时 onUpdate 真回调的页面落点（模型 Callback
                        // 的 bindObjectToView → Fragment 按 key 分发）。
                        callback.bindObjectToView(key, item);
                    }

                    @Override
                    public void error(String title, String msg, String code, Exception e) {
                        callback.error(title, msg, code, e);
                    }
                });
    }

    @Override
    public int getMemoryPage(String url, String title) {
        return prefs().getInt(memoryKey(url, title), 1);
    }

    @Override
    public void updateMemoryPage(String url, String title, int page) {
        SharedPreferences.Editor editor = prefs().edit();
        if (page == -1) {
            editor.remove(memoryKey(url, title));
        } else {
            editor.putInt(memoryKey(url, title), page);
        }
        editor.apply();
    }

    private SharedPreferences prefs() {
        return appContext.getSharedPreferences("hk_memory_page", Context.MODE_PRIVATE);
    }

    private static String memoryKey(String url, String title) {
        return (url == null ? "" : url) + "\n" + (title == null ? "" : title);
    }

    @Override
    public String evalWithRule(HkRule rule, String js, String input) {
        try {
            HkJsRuntime rt = HkEngineManager.runtimeFor(rule);
            HkEngineManager.ensureInit(rt);
            return rt.evalJS(HkJsRuntime.getMyRule(rule) + js, input);
        } catch (Exception e) {
            Log.e(TAG, "hk error", e);
            return null;
        }
    }

    /**
     * 照原版 $5 lambda$onLongClick$3 的拼装：getMyRule + generateMY("MY_URL", 本页
     * url) + js——evalJS 每次开全新作用域、解析域 scope 上的 MY_URL 属性不进新
     * 作用域，附加项 JS 读裸 MY_URL 必须靠本段注入（账 hk-longpress-cover-native
     * MY_URL 分案）；只补这一条求值的拼装，evalJS 通用口与其它求值路不动。
     */
    @Override
    public String evalWithRule(HkRule rule, String js, String input, String myUrl) {
        try {
            HkJsRuntime rt = HkEngineManager.runtimeFor(rule);
            HkEngineManager.ensureInit(rt);
            String script = HkJsRuntime.getMyRule(rule)
                    + HkLazyRuleParser.generateMY("MY_URL", myUrl)
                    + js;
            return rt.evalJS(script, input);
        } catch (Exception e) {
            Log.e(TAG, "hk error", e);
            return null;
        }
    }

    /**
     * 照原版 lambda$initData$11（ArticleListFragment.smali）：先 evalJS(getMyRule+code, url)
     * 原样求值（putVar 等副作用与原版同一时机发生），结果是 JSON 数组串时再经运行时
     * setResult 通道转条目——走 collectResult 原装映射（img&gt;pic&gt;pic_url、extra 语义），
     * 不另写第二份 JSON→条目映射。任一步失败/无产出返回 null，调用方回落缓存 data。
     */
    @Override
    public List<HkItem> evalCacheCode(HkRule rule, String code, String url) {
        try {
            String result = evalWithRule(rule, code, url);
            if (result == null) return null;
            result = result.trim();
            if (!result.startsWith("[") || !result.endsWith("]")) return null;
            HkJsRuntime rt = HkEngineManager.runtimeFor(rule);
            HkEngineManager.ensureInit(rt);
            // 走 Unmarked 入口：这是缓存代码重建、不是列表加载，不许顶掉在跑的列表
            // 求值（列表求值的顶替机制只认 parseList 两入口，见 HkJsRuntime.ListEvalMark）
            List<HkItem> items = rt.parseListUnmarked(rule, "setResult(" + result + ")", url, 1);
            return items == null || items.isEmpty() ? null : items;
        } catch (Exception e) {
            Log.e(TAG, "hk evalCacheCode", e);
            return null;
        }
    }

    @Override
    public String evalFileSelect(HkRule rule, String js, String input, String myUrl, String myPath) {
        try {
            HkJsRuntime rt = HkEngineManager.runtimeFor(rule);
            HkEngineManager.ensureInit(rt);
            String script = HkJsRuntime.getMyRule(rule)
                    + HkLazyRuleParser.generateMY("MY_URL", myUrl)
                    + HkLazyRuleParser.generateMY("MY_PATH", myPath)
                    + js;
            return rt.evalJS(script, input);
        } catch (Exception e) {
            // 文件选择求值失败不再与无结果同形静默（残项处置 2026-11-14）：
            // 回 null 不变（调用方按无结果收口），但失败经既有提示形态显形。
            Log.e(TAG, "evalFileSelect 文件选择求值失败", e);
            Activity act = activityProvider == null ? null : activityProvider.get();
            com.fongmi.android.tv.utils.ToastUtil.show(act != null ? act : appContext,
                    "文件选择处理失败", android.widget.Toast.LENGTH_SHORT);
            return null;
        }
    }

    @Override
    public String pageParserGetUrl(String url, String extraJson) {
        return HkStringUtil.pageParserGetUrl(url, extraJson);
    }

    @Override
    public void parseLazyRule(HkRule rule, String[] lazyParts, int position, String codeAndHeader,
                              String myUrl, HkArticleListModel.LazyCallback callback) {
        Activity activity = activityProvider == null ? null : activityProvider.get();
        HkEngineManager.setCurrentRule(rule);
        HkLazyRuleParser.parse(null, activity, rule, lazyParts, position, myUrl, codeAndHeader,
                new HkLazyRuleParser.BaseParseCallback<String>() {
                    @Override
                    public void start() {
                        callback.start();
                    }

                    @Override
                    public void success(String result) {
                        callback.success(result);
                    }

                    @Override
                    public void error(String msg) {
                        callback.error(msg);
                    }
                });
    }
}
