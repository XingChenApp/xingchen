package com.fongmi.android.tv.event;

import android.app.Activity;

import com.example.hikerview.ui.setting.model.VersionInfo;

/**
 * 检查更新结果定向事件（G1 结构改法）：MoreSettingOfficer 的网络检查完成后，
 * 以投递当时 ActivityManager 的当前页为目标投出；mobile BaseActivity 统一订阅，
 * 只有目标页本尊接收出面——页已销毁即已注销、事件到不了，不判活；
 * 无人接收即丢弃（检查更新结果是提示性信息，丢弃无契约损失）。
 */
public class CheckUpdateEvent {

    public final Activity target;
    public final VersionInfo info;
    public final boolean silence;

    public CheckUpdateEvent(Activity target, VersionInfo info, boolean silence) {
        this.target = target;
        this.info = info;
        this.silence = silence;
    }
}
