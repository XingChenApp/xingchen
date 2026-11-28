package com.fongmi.android.tv.setting;

import android.graphics.Color;
import android.text.TextUtils;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.cloud.SecurePrefs;
import com.github.catvod.utils.Prefers;

/**
 * 星辰字幕设置后端：字幕设置的唯一真实来源（default SharedPreferences）。
 * 设置页只读写这里；播放器在 setPlayerView / applySubtitleStyle / 字幕延迟应用时从这里取值。
 * 字号/位置会同步写入 PlayerSetting，保证 Exo 与 MPV 的现有应用路径生效。
 */
public class SubtitleSetting {

    public static boolean isEnabled() {
        return Prefers.getBoolean("subtitle_enabled", true);
    }

    public static void putEnabled(boolean value) {
        Prefers.put("subtitle_enabled", value);
    }

    public static String getSizeMode() {
        return Prefers.getString("subtitle_size_mode", "medium");
    }

    public static void putSizeMode(String mode) {
        if (mode == null) mode = "medium";
        Prefers.put("subtitle_size_mode", mode);
        PlayerSetting.putSubtitleTextSize(toTextSize(mode));
    }

    /**
     * 播放器面板连续微调字号时调用：mode 记为 custom，保证设置页不再显示错误的分段选中，
     * 同时把真实浮点值同步进 PlayerSetting（播放引擎读取的唯一来源）。
     */
    public static void putCustomTextSize(float size) {
        Prefers.put("subtitle_size_mode", "custom");
        PlayerSetting.putSubtitleTextSize(size);
    }

    public static boolean isCustomSize() {
        return "custom".equals(getSizeMode());
    }

    public static float toTextSize(String mode) {
        if ("custom".equals(mode)) return PlayerSetting.getSubtitleTextSize();
        if ("small".equals(mode)) return 0.04f;
        if ("large".equals(mode)) return 0.07f;
        return 0.0533f;
    }

    public static boolean hasCustomColor() {
        return Prefers.getBoolean("subtitle_color_custom", false);
    }

    public static int getColor() {
        return Prefers.getInt("subtitle_color", Color.WHITE);
    }

    public static void putColor(int color) {
        Prefers.put("subtitle_color_custom", true);
        Prefers.put("subtitle_color", color);
    }

    public static String getPositionMode() {
        return Prefers.getString("subtitle_pos_mode", "bottom");
    }

    public static void putPositionMode(String mode) {
        if (mode == null) mode = "bottom";
        Prefers.put("subtitle_pos_mode", mode);
        PlayerSetting.putSubtitlePosition(toPosition(mode));
    }

    /**
     * 播放器面板连续微调位置时调用：mode 记为 custom，保证设置页不再显示错误的分段选中，
     * 同时把真实浮点值同步进 PlayerSetting（播放引擎读取的唯一来源）。
     */
    public static void putCustomPosition(float position) {
        Prefers.put("subtitle_pos_mode", "custom");
        PlayerSetting.putSubtitlePosition(position);
    }

    public static boolean isCustomPosition() {
        return "custom".equals(getPositionMode());
    }

    public static float toPosition(String mode) {
        if ("custom".equals(mode)) return PlayerSetting.getSubtitlePosition();
        if ("top".equals(mode)) return 1.0f;
        if ("middle".equals(mode)) return 0.5f;
        return 0.0f;
    }

    public static long getDelayMs() {
        return Prefers.getLong("subtitle_delay_ms", 0L);
    }

    public static void putDelayMs(long ms) {
        Prefers.put("subtitle_delay_ms", ms);
    }

    public static boolean isAutoMatch() {
        return Prefers.getBoolean("subtitle_automatch", true);
    }

    public static void putAutoMatch(boolean value) {
        Prefers.put("subtitle_automatch", value);
    }

    public static String getLang() {
        return Prefers.getString("subtitle_lang", "cn_first");
    }

    public static void putLang(String lang) {
        Prefers.put("subtitle_lang", lang == null ? "cn_first" : lang);
    }

    public static boolean isSrcEnabled(String src) {
        return Prefers.getBoolean("subtitle_src_" + src, true);
    }

    public static void putSrcEnabled(String src, boolean value) {
        Prefers.put("subtitle_src_" + src, value);
    }

    // OpenSubtitles API Key 是凭证：准存储走加密轨 SecurePrefs（2026-11-22 明文
    // 凭证同型补账，件4 ASSRT 同形），默认 SP 里的旧明文经迁移形收口
    // （写加密→回读校验→删明文，校验不过保留明文并留痕）。
    private static final String KEY_OPENSUBTITLES_KEY = "subtitle_opensubtitles_key";

    public static String getOpenSubtitlesKey() {
        return SecurePrefs.readMigrated(App.get(), SecurePrefs.FILE_CREDENTIALS, Prefers.getPrefers(), KEY_OPENSUBTITLES_KEY);
    }

    public static void putOpenSubtitlesKey(String key) {
        SecurePrefs.writeMigrated(App.get(), SecurePrefs.FILE_CREDENTIALS, Prefers.getPrefers(), KEY_OPENSUBTITLES_KEY, key == null ? "" : key.trim());
    }

    // ASSRT token 是凭证：准存储走加密轨 SecurePrefs（2026-11-22 结构账件4），
    // 默认 SP 里的旧明文经迁移形收口（写加密→回读校验→删明文）。
    private static final String KEY_ASSRT_TOKEN = "subtitle_assrt_token";

    public static String getAssrtToken() {
        return SecurePrefs.readMigrated(App.get(), SecurePrefs.FILE_CREDENTIALS, Prefers.getPrefers(), KEY_ASSRT_TOKEN);
    }

    /** 生效 token（照 FongMi 口径）：用户自填的优先，没填就用当前配置顶层 assrt 字段带的。 */
    public static String getEffectiveToken() {
        String userToken = getAssrtToken();
        return TextUtils.isEmpty(userToken) ? VodConfig.get().getConfig().getAssrt() : userToken;
    }

    public static void putAssrtToken(String token) {
        SecurePrefs.writeMigrated(App.get(), SecurePrefs.FILE_CREDENTIALS, Prefers.getPrefers(), KEY_ASSRT_TOKEN, token == null ? "" : token.trim());
    }
}
