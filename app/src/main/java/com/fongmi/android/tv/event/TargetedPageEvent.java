package com.fongmi.android.tv.event;

import org.greenrobot.eventbus.EventBus;

/**
 * 定向页面事件（G1 结构改法，全变体共用）：异步产生方把「回到页面要做的事」
 * 投给发起页本尊，页面 @Subscribe(MAIN) 接收——页面已销毁即已注销，事件
 * 到不了，不判活。target 只作路由（是不是投给本页），不是生死判据。
 */
public class TargetedPageEvent {

    public final Object target;
    public final Runnable action;

    public TargetedPageEvent(Object target, Runnable action) {
        this.target = target;
        this.action = action;
    }

    public static void post(Object target, Runnable action) {
        EventBus.getDefault().post(new TargetedPageEvent(target, action));
    }
}
