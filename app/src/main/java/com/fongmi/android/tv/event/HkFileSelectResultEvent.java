package com.fongmi.android.tv.event;

/**
 * 海阔 fileSelect 求值结果定向事件（G1 结构改法）：引擎后台 evalFileSelect
 * 回结果后投出，HkPageActivity 本页 @Subscribe(MAIN) 接收回灌——页已销毁
 * 即已注销、事件到不了，不判活。target 为发起页本尊（路由，非判活）。
 */
public class HkFileSelectResultEvent {

    public final Object target;
    public final int position;
    public final String result;

    public HkFileSelectResultEvent(Object target, int position, String result) {
        this.target = target;
        this.position = position;
        this.result = result;
    }
}
