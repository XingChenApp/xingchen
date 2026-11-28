package com.fongmi.android.tv.api.hk;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 列表/搜索交付记账——8.83 JSEngine 的一次性回调＋PRE/AFTER phase 记账同构
 * （callbackHomeResult JSEngine.smali:918-1168、setPreResult :24850、
 * setHomeResult :24534、callbackSearchResult :1170）。
 *
 * 官形：每个 callbackKey 在回调表里只登记一个回调；setPreResult 交付打
 * phase=ARTICLE_LIST_PRE、把 key 记进 preCalled、**不摘回调**；正式交付时
 * key 在 preCalled 里则摘记并打 phase=ARTICLE_LIST_AFTER、否则 phase=null，
 * 交付后**摘除回调**——同 key 的第二次正式交付无回调可达，在引擎侧被丢，
 * 结构上不可能重复交付。咱家旧形是共享 results 累加器＋preResultActive 标志，
 * PRE/AFTER 被压成一表、迟到异步交付还能往下一发的表里写（账 G51 三环口子）。
 *
 * 本类只管记账与分段，不做条目转换、不碰宿主呈现：parseList/parseSearch 入口
 * 按本发 CALLBACK_KEY 登记 Sink，setResult 一族经 deliver/deliverPre 交付，
 * 入口在求值结束后摘 Sink 并按交付序合成返回表（PRE 段在前、AFTER 段追加，
 * 与官消费端 ArticleListFragment.onSuccess 的分段口径一致）。
 *
 * 求值中途回页通道（S3 补面，账 juyue-subrule-full-gap S3 钉根）：官
 * callbackHomeResult 在求值中途就调注册回调 onSuccess(phase, list)——PRE
 * 段当场回页上屏，随后脚本的 deleteItemByCls 才有活表可删，正式交付再以
 * AFTER 段追加。咱家旧形只有记账、求值期间没有回页通道，占位条目躺在汇点
 * 里、删除事件到页面时无对象可删（占位永不撤）。故 Sink 可挂一只分段监听：
 * deliverPre 记账后、deliver 打出 AFTER 段时，同步（求值线程）把该段递给
 * 监听——与官回调同位同时机；无监听时行为与旧形逐字一致（合成返回表）。
 * 2026-11-20 补：无 PRE 的 phase=null 正式交付同经此口（官 onSuccess 对
 * 正式交付同样是 setResult 当场同步回调，旧形独漏这一支）——先 setResult
 * 占位、再按锚流式回填的规则在求值堵住时全靠它，见 SegmentListener 注。
 *
 * 落表确认与作废（双圆点案 §一.5/§一.7，账 hk-loading-dots-dig-20261118）：
 * 官不变量是 PRE 段先落在活表上、求值才继续。监听 onSegment 回报本段是否
 * 真落表；PRE 段回报未落（如页面落表等待超时）时本发当场作废：汇点记
 * voided、deliverPre 抛 SegmentVoidedException 断掉本发求值——不许带着没
 * 上屏的 PRE 继续跑到删令与正式交付（继续跑的终态是删令撞空表被丢、合成
 * 表重绑把占位焊进正文）。作废后本汇点不再递任何段；parse 入口见 voided
 * 改抛 HkJsRuntime.DeliveryVoidedException，不回合成表。
 */
public final class HkFindDelivery {

    public static final String PHASE_PRE = "ARTICLE_LIST_PRE";
    public static final String PHASE_AFTER = "ARTICLE_LIST_AFTER";

    /**
     * 分段交付监听（官 callbackHomeResult 注册回调的 onSuccess 同位）：PRE 段
     * 在求值中途触发、AFTER 段与 phase=null 单段正式交付在正式交付触发，均在
     * 求值线程同步回调；载荷为该段条目的副本。phase=null 正式交付同经此口
     * （2026-11-20 订正，账 hk-bookmark-search-magnet-logdig）：官 setResult 一
     * 调用即同步回调 onSuccess 落表（JSEngine.callbackHomeResult 原文），先
     * setResult 占位条、再靠 addItem/updateItem 按 extra.id 锚流式回填的规则
     * （书签UI 聚合搜索为实证）全靠这一口——旧形只记账、等求值结束才由调用
     * 方整表绑页，求值若堵在 batchExecute 里（慢网分钟级），页面一直停在求
     * 值前的旧表上、锚不在活表里，流式事件被页面逐条丢弃（161 真机日志实
     * 证：620+ 条 onItemModify 锚未命中全丢）。返回值＝本段是否真落到页面
     * 活表上（落表确认，账 hk-loading-dots §一.7）：PRE 段回 false 触发本
     * 发作废（见类头注）；AFTER 与 phase=null 段的返回值只经 notifySegment
     * 透出、deliver 不据此改记账（phase=null 未落时调用方仍走求值后合成表
     * 重绑旧路兜底）。
     */
    public interface SegmentListener {
        boolean onSegment(String phase, List<HkItem> items);
    }

    /**
     * PRE 段落表确认失败、本发作废的断求值信号（运行时异常：须穿过 Rhino
     * 交付口回到求值控制流，脚本侧 try/catch 接住与否都不改作废事实——汇点
     * 已记 voided，parse 入口据此改抛 DeliveryVoidedException 收口）。
     */
    public static final class SegmentVoidedException extends RuntimeException {
        SegmentVoidedException(String key) {
            super("hk find segment PRE not landed, delivery voided (key=" + key + ")");
        }
    }

    /** 一次交付：phase 标记（PRE/AFTER/null）＋本段条目。 */
    public static final class Delivery {
        public final String phase;
        public final List<HkItem> items;

        Delivery(String phase, List<HkItem> items) {
            this.phase = phase;
            this.items = items;
        }
    }

    /** 一个 callbackKey 的交付汇点：登记后可收 PRE 多记，最终正式交付一记即关。 */
    public static final class Sink {
        private final String key;
        private final String type;
        private final List<Delivery> deliveries = new ArrayList<>();
        private final List<HkItem> items = new ArrayList<>();
        private boolean closed;
        private volatile boolean voided;
        private volatile SegmentListener segmentListener;

        Sink(String key, String type) {
            this.key = key;
            this.type = type;
        }

        /** 挂分段监听（parse 入口在本发登记后挂、随汇点摘除失效）；null 即无通道。 */
        public void setSegmentListener(SegmentListener listener) {
            this.segmentListener = listener;
        }

        /**
         * 把一段交付同步递给监听（求值线程），回报是否真落表：无监听/空载荷
         * （记账形）不递、恒报 true（无通道即无确认义务，旧形）；本汇点已
         * 作废时不再递任何段、报 false。监听自身回什么报什么。
         */
        boolean notifySegment(String phase, List<HkItem> payload) {
            if (voided) return false;
            SegmentListener listener = segmentListener;
            if (listener == null || payload == null) return true;
            return listener.onSegment(phase, new ArrayList<>(payload));
        }

        /** 本发是否已因 PRE 落空作废（parse 入口据此改抛作废异常、不回合成表）。 */
        public boolean isVoided() {
            return voided;
        }

        /** 记作废（deliverPre 在 PRE 落表确认失败时调，此后本汇点不再递段）。 */
        void markVoided() {
            voided = true;
        }

        public String key() {
            return key;
        }

        /** 本发类型（"home"/"search"——官包装层按本发 MY_TYPE 覆写 typeKey 的同源值）。 */
        public String type() {
            return type;
        }

        /** 本发全部交付（按交付序，含 phase 标记）。 */
        public synchronized List<Delivery> deliveries() {
            return new ArrayList<>(deliveries);
        }

        /** 已交付条目按交付序合成的活表（条目修改面在求值期就地改这一张；外部成表时自带同步）。 */
        public List<HkItem> items() {
            return items;
        }

        public synchronized boolean isClosed() {
            return closed;
        }

        synchronized void add(String phase, List<HkItem> payload) {
            List<HkItem> seg = payload == null ? new ArrayList<>() : new ArrayList<>(payload);
            deliveries.add(new Delivery(phase, seg));
            items.addAll(seg);
        }

        synchronized void close() {
            closed = true;
        }
    }

    private final Map<String, Sink> sinks = new ConcurrentHashMap<>();
    private final Set<String> preCalled = ConcurrentHashMap.newKeySet();

    /** parse 入口登记本发汇点（官：parseHome 每次求值 genUUID 新键＋登记回调表）。 */
    public Sink register(String key, String type) {
        Sink sink = new Sink(key, type);
        if (key != null) sinks.put(key, sink);
        return sink;
    }

    /** 按 key 取汇点；未登记/已摘除回 null（官：callbackMap.get 无此键）。 */
    public Sink sink(String key) {
        return key == null ? null : sinks.get(key);
    }

    /** parse 入口收尾摘除（交付已摘时为空操作），连带清本键的 phase 记账。 */
    public void unregister(Sink sink) {
        if (sink == null) return;
        sinks.remove(sink.key(), sink);
        preCalled.remove(sink.key());
    }

    /**
     * PRE 交付（官 setPreResult→callbackHomeResult p5=true）：打 ARTICLE_LIST_PRE、
     * preCalled 记键、不摘汇点。汇点已关闭回 false。
     */
    public boolean deliverPre(Sink sink, List<HkItem> payload) {
        if (sink == null || sink.isClosed()) return false;
        preCalled.add(sink.key());
        sink.add(PHASE_PRE, payload);
        // 求值中途回页（官 onSuccess(PRE) 同位）：占位段先上屏，后续条目修改
        // 事件才有活表可删（S3）。监听回调在求值线程同步跑完才继续求值。
        // 落表确认（账 hk-loading-dots §一.5/§一.7）：PRE 没真落到活表上即
        // 本发作废——记 voided 并抛断求值，不许继续跑到删令（删令只会撞空
        // 表被丢）与正式交付（合成表重绑会把占位焊进正文）。
        if (!sink.notifySegment(PHASE_PRE, payload)) {
            sink.markVoided();
            throw new SegmentVoidedException(sink.key());
        }
        return true;
    }

    /**
     * 正式交付·home 支（官 setResult/setHomeResult/setSearchResult→callbackHomeResult）：
     * key 在 preCalled 里则摘记并打 ARTICLE_LIST_AFTER、否则 phase=null；
     * 交付后摘除汇点——同 key 二次交付回 false 被丢（官 :942-944 回调不存在即 return）。
     */
    public boolean deliver(Sink sink, List<HkItem> payload) {
        if (sink == null || sink.isClosed()) return false;
        String phase = preCalled.remove(sink.key()) ? PHASE_AFTER : null;
        sink.add(phase, payload);
        sink.close();
        sinks.remove(sink.key(), sink);
        // 分段收口（官 onSuccess 同位）：本发有 PRE 段时正式段经通道追加回
        // 页，调用方不再整表重绑（合成表含已删占位、重绑会令其复活）。
        if (PHASE_AFTER.equals(phase)) sink.notifySegment(phase, payload);
        // 无 PRE 的单段正式交付同经此口求值中途回页（官 setResult 同步回调
        // onSuccess 的时机，见 SegmentListener 注）：占位条先落活表，后续
        // addItem/updateItem 的锚才命中；未落表不作废——调用方求值后仍按
        // 合成表整表重绑（旧路），回报只透出不改记账。
        else if (phase == null) sink.notifySegment(null, payload);
        return true;
    }

    /**
     * 坏载荷正式交付的摘汇点（官 callbackHomeResult 非对象支：showErr 后只
     * remove 回调、不记 phase 账、不产生交付段）：关闭并摘除汇点，preCalled
     * 不动（官该支在 preCalled 记账代码之前 return）。环23 补入的官 remove
     * 语义，既有交付记账语义不变。
     */
    public boolean drop(Sink sink) {
        if (sink == null || sink.isClosed()) return false;
        sink.close();
        sinks.remove(sink.key(), sink);
        return true;
    }

    /**
     * 正式交付·search 支（官 callbackSearchResult，JE:1170 起）：同为一次性交付、
     * 交付后摘除汇点，但不消费 phase 记账——preCalled 只在 callbackHomeResult
     * （JE:918-1168）内被查/摘，search 支全程不碰；phase 恒 null。
     * （G27：setResult/setHomeResult 的 typeKey="search" 与 setSearchResult 的
     * 非 "home" 都落此支。）
     */
    public boolean deliverSearch(Sink sink, List<HkItem> payload) {
        if (sink == null || sink.isClosed()) return false;
        sink.add(null, payload);
        sink.close();
        sinks.remove(sink.key(), sink);
        return true;
    }
}
