package com.fongmi.android.tv.cloud;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

/**
 * 网盘账号加密存储
 */
public class CloudAccountStore {

    private static final String PREF = "cloud_account";
    private static final String KEY_PLAIN_FALLBACK = "plain_fallback";

    /** 本进程账号存储是否不可用（加密存储创建失败）：写全丢弃、读全为空，
     *  调用方一律走未登录态。旧口径的 isPlainFallback 已随明文降级一并摘除。 */
    public static boolean isStorageUnavailable(Context context) {
        prefs(context);
        return sUnavailable;
    }

    /**
     * EncryptedSharedPreferences 单例：原来每次读写都 new MasterKey（走 Android Keystore）
     * 再 create 一次 EncryptedSharedPreferences，DrivePikPak 构造一次就触发约 7 次，
     * 在主线程直接卡死 UI。缓存后只做一次。
     * 建店机械（MasterKey＋EncryptedSharedPreferences＋失败回只读空存储、绝不
     * 降级明文）已抽到共用入口 SecurePrefs（2026-11-22 结构账件4），本类只管
     * 自己的文件名、历史明文清除与账号键口径。
     */
    private static volatile SharedPreferences sPrefs;
    private static volatile boolean sUnavailable;

    private static SharedPreferences prefs(Context context) {
        SharedPreferences p = sPrefs;
        if (p == null) {
            synchronized (CloudAccountStore.class) {
                p = sPrefs;
                if (p == null) {
                    Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
                    purgeLegacyPlaintext(app);
                    p = SecurePrefs.get(app, PREF);
                    sUnavailable = SecurePrefs.isUnavailable(PREF);
                    sPrefs = p;
                }
            }
        }
        return p;
    }

    /**
     * 历史明文降级文件整表清除：旧形降级时在同名文件里打过 plain_fallback
     * 标记且凭证是明文。建加密存储之前先探一眼明文标记（健康加密文件的键
     * 是密文，探不到此标记，不会误伤），探到就清空整表并删文件，不让已经
     * 落盘的明文 cookie/token 继续留存。探/删失败只留痕，不挡建存储。
     */
    private static void purgeLegacyPlaintext(Context app) {
        try {
            SharedPreferences plain = app.getSharedPreferences(PREF, Context.MODE_PRIVATE);
            if (!plain.getBoolean(KEY_PLAIN_FALLBACK, false)) return;
            plain.edit().clear().commit();
            boolean deleted = app.deleteSharedPreferences(PREF);
            Log.e("CloudAccountStore", "历史明文降级存储已整表清除 deleted=" + deleted);
        } catch (Exception e) {
            Log.e("CloudAccountStore", "历史明文存储清除失败", e);
        }
    }

    public static void saveCookie(Context context, String driveId, String cookie) {
        prefs(context).edit().putString("cookie_" + driveId, cookie == null ? "" : cookie).apply();
    }

    public static String getCookie(Context context, String driveId) {
        return prefs(context).getString("cookie_" + driveId, "");
    }

    public static void saveUserName(Context context, String driveId, String name) {
        prefs(context).edit().putString("user_" + driveId, name == null ? "" : name).apply();
    }

    public static String getUserName(Context context, String driveId) {
        return prefs(context).getString("user_" + driveId, "");
    }

    public static void clear(Context context, String driveId) {
        prefs(context).edit()
                .remove("cookie_" + driveId)
                .remove("user_" + driveId)
                .remove("token_" + driveId)
                .apply();
    }

    /** 通用键值存储（用于 access_token / refresh_token / device_id 等） */
    public static void saveValue(Context context, String driveId, String key, String value) {
        prefs(context).edit().putString(key + "_" + driveId, value == null ? "" : value).apply();
    }

    public static String getValue(Context context, String driveId, String key) {
        return prefs(context).getString(key + "_" + driveId, "");
    }

    public static void saveLong(Context context, String driveId, String key, long value) {
        prefs(context).edit().putLong(key + "_" + driveId, value).apply();
    }

    public static long getLong(Context context, String driveId, String key) {
        return prefs(context).getLong(key + "_" + driveId, 0);
    }
}
