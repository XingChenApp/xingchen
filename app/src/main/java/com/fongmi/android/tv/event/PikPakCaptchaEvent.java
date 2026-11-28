package com.fongmi.android.tv.event;

import com.fongmi.android.tv.cloud.drivepikpak.DrivePikPak;

/**
 * PikPak 人机验证定向事件（G1 结构改法）：登录线程撞 CaptchaRequired 后投出，
 * PanLoginActivity 本页 @Subscribe(MAIN) 接收出验证面——页已销毁即已注销、
 * 事件到不了，不判活。
 */
public class PikPakCaptchaEvent {

    public final String user;
    public final String pass;
    public final DrivePikPak.CaptchaRequiredException error;
    public final int attempt;

    public PikPakCaptchaEvent(String user, String pass, DrivePikPak.CaptchaRequiredException error, int attempt) {
        this.user = user;
        this.pass = pass;
        this.error = error;
        this.attempt = attempt;
    }
}
