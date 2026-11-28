package com.fongmi.android.tv.cloud;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKey;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 加密 SharedPreferences 共用入口（2026-11-22 结构账件4）：建店机械（MasterKey
 * AES256_GCM 托管于 Android Keystore、键 AES256_SIV、值 AES256_GCM）从
 * CloudAccountStore 抽出共用，全树凭证类存储一律走这条轨，不许再各自明文落盘。
 *
 * 建不起来绝不降级明文（批3 口径）：回只读空存储 NullPrefs——写全丢弃、读全
 * 缺省，调用方自然走未登录/未配置态；进程重启后重新尝试建店。
 *
 * 明文迁移三件套照 PanAuth 迁移形：写加密→回读校验→删明文。校验不过保留
 * 明文并留痕（下次读还会重试迁移），绝不假装迁完、绝不让凭证两头落空。
 */
public final class SecurePrefs {

    private static final String TAG = "SecurePrefs";

    /** 单值凭证收口共用的加密文件名（各点位键名互不相撞：原键名/自带前缀）。 */
    public static final String FILE_CREDENTIALS = "secure_credentials";

    private static final Map<String, SharedPreferences> CACHE = new ConcurrentHashMap<>();
    private static final Set<String> UNAVAILABLE = ConcurrentHashMap.newKeySet();

    private SecurePrefs() {
    }

    /** 按文件名取加密存储（进程内缓存，一名一店）。 */
    public static SharedPreferences get(Context context, String name) {
        SharedPreferences p = CACHE.get(name);
        if (p != null) return p;
        synchronized (SecurePrefs.class) {
            p = CACHE.get(name);
            if (p == null) {
                Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
                try {
                    MasterKey masterKey = new MasterKey.Builder(app)
                            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                            .build();
                    p = EncryptedSharedPreferences.create(
                            app, name, masterKey,
                            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM);
                } catch (Exception e) {
                    Log.e(TAG, "加密存储创建失败 name=" + name + "，本进程停用该存储（不降级明文）", e);
                    UNAVAILABLE.add(name);
                    p = new NullPrefs();
                }
                CACHE.put(name, p);
            }
        }
        return p;
    }

    /** 该名加密存储本进程是否不可用（创建失败、已回只读空存储）。 */
    public static boolean isUnavailable(String name) {
        return UNAVAILABLE.contains(name);
    }

    /**
     * 迁移读：加密轨有值直接返回；加密轨空而旧明文还在，则写加密→回读校验→
     * 删明文，返回旧明文（本次应读到的值不许吞）；校验不过保留明文并留痕。
     * 整体抛错按 PanAuth 形：留痕并回空，不把异常抛给调用方。
     */
    public static String readMigrated(Context context, String name, SharedPreferences legacy, String key) {
        try {
            String v = get(context, name).getString(key, "");
            if (v != null && !v.isEmpty()) return v;
            String old = legacy == null ? null : legacy.getString(key, "");
            if (old == null || old.isEmpty()) return "";
            get(context, name).edit().putString(key, old).apply();
            String back = null;
            try {
                back = get(context, name).getString(key, "");
            } catch (Throwable ignored) {
            }
            if (old.equals(back)) {
                legacy.edit().remove(key).apply();
            } else {
                Log.e(TAG, "migrate verify failed key=" + key + ", keep legacy plaintext");
            }
            return old;
        } catch (Throwable t) {
            Log.e(TAG, "migrated read failed key=" + key, t);
            return "";
        }
    }

    /**
     * 迁移写：写加密→回读校验→删旧明文键；校验不过保留明文并留痕，
     * 不许新值两头落空（加密轨写失败时旧明文至少还在）。
     */
    public static void writeMigrated(Context context, String name, SharedPreferences legacy, String key, String value) {
        String v = value == null ? "" : value;
        try {
            get(context, name).edit().putString(key, v).apply();
            String back = get(context, name).getString(key, "");
            if (v.equals(back)) {
                if (legacy != null) legacy.edit().remove(key).apply();
            } else {
                Log.e(TAG, "save verify failed key=" + key + ", keep legacy plaintext");
            }
        } catch (Throwable t) {
            Log.e(TAG, "migrated write failed key=" + key, t);
        }
    }

    /** 双轨删除：加密轨与旧明文键一并删（退出登录/清 Cookie/清 token 用）。 */
    public static void removeMigrated(Context context, String name, SharedPreferences legacy, String key) {
        try {
            get(context, name).edit().remove(key).apply();
        } catch (Throwable t) {
            Log.e(TAG, "secure remove failed key=" + key, t);
        }
        if (legacy != null) {
            try {
                legacy.edit().remove(key).apply();
            } catch (Throwable t) {
                Log.e(TAG, "legacy remove failed key=" + key, t);
            }
        }
    }

    /** 只读空存储：加密存储不可用时的落点。写全丢弃、读全返回缺省值。 */
    static final class NullPrefs implements SharedPreferences {

        @Override
        public java.util.Map<String, ?> getAll() {
            return java.util.Collections.emptyMap();
        }

        @Override
        public String getString(String key, String defValue) {
            return defValue;
        }

        @Override
        public java.util.Set<String> getStringSet(String key, java.util.Set<String> defValues) {
            return defValues;
        }

        @Override
        public int getInt(String key, int defValue) {
            return defValue;
        }

        @Override
        public long getLong(String key, long defValue) {
            return defValue;
        }

        @Override
        public float getFloat(String key, float defValue) {
            return defValue;
        }

        @Override
        public boolean getBoolean(String key, boolean defValue) {
            return defValue;
        }

        @Override
        public boolean contains(String key) {
            return false;
        }

        @Override
        public Editor edit() {
            return new Editor() {
                @Override
                public Editor putString(String key, String value) {
                    return this;
                }

                @Override
                public Editor putStringSet(String key, java.util.Set<String> values) {
                    return this;
                }

                @Override
                public Editor putInt(String key, int value) {
                    return this;
                }

                @Override
                public Editor putLong(String key, long value) {
                    return this;
                }

                @Override
                public Editor putFloat(String key, float value) {
                    return this;
                }

                @Override
                public Editor putBoolean(String key, boolean value) {
                    return this;
                }

                @Override
                public Editor remove(String key) {
                    return this;
                }

                @Override
                public Editor clear() {
                    return this;
                }

                @Override
                public boolean commit() {
                    return false;
                }

                @Override
                public void apply() {
                }
            };
        }

        @Override
        public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener listener) {
        }

        @Override
        public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener listener) {
        }
    }
}
