package com.fongmi.android.tv.ui.base;

import org.greenrobot.eventbus.EventBus;

/**
 * 定向页事件：音乐域异步结果改投 EventBus 的统一载体（G1 结构改法，机制＝BaseActivity
 * 注册/注销配对）。事件只带「目标页＋到达后要做的事」：由 MusicBaseActivity 统一订阅，
 * 目标页还注册着（活着）才执行；页已销毁＝onDestroy 已注销，事件根本到不了，
 * 不需要到达后判活。同一事件会被其它在世音乐页收到，非目标页按身份忽略——
 * 那是投递路由（同 RefreshEvent 按 Type 分发），不是判活。
 */
public final class PageEvent {

    public final Object target;
    public final Runnable action;

    private PageEvent(Object target, Runnable action) {
        this.target = target;
        this.action = action;
    }

    public static void post(Object target, Runnable action) {
        if (target == null || action == null) return;
        EventBus.getDefault().post(new PageEvent(target, action));
    }
}
