package com.fongmi.android.tv.api.hk;

import android.content.Context;
import android.content.SharedPreferences;

import com.fongmi.android.tv.cloud.SecurePrefs;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import okhttp3.Cookie;
import okhttp3.CookieJar;
import okhttp3.HttpUrl;

/**
 * 移植自 8.83: com.lzy.okgo.cookie.CookieJarImpl（Application.getCookieJar()）
 * 持久化 Cookie 存储，海阔规则很多站需要 Cookie 才能出图/出数据。
 * 持久化准存储是加密轨 SecurePrefs 独立文件（2026-11-22 结构账件4）：规则站
 * Cookie 是登录态，不再明文躺在 hiker_cookie 里，旧明文经迁移形收口。
 * loadForRequest 热路仍先走内存表，restore 只在内存未命中时读盘——解密
 * 不上热路。
 */
public class HkCookieJar implements CookieJar {

    private static final String PREF = "hiker_cookie";
    private static final String SECURE_FILE = "hk_cookies_secure";
    private static volatile HkCookieJar instance;

    private final SharedPreferences prefs;
    private final Context appContext;
    private final Map<String, List<Cookie>> memory = new HashMap<>();

    private HkCookieJar(Context context) {
        appContext = context.getApplicationContext();
        prefs = appContext.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static HkCookieJar get(Context context) {
        if (instance == null) {
            synchronized (HkCookieJar.class) {
                if (instance == null) instance = new HkCookieJar(context);
            }
        }
        return instance;
    }

    @Override
    public synchronized void saveFromResponse(HttpUrl url, List<Cookie> cookies) {
        String host = url.host();
        List<Cookie> list = memory.get(host);
        if (list == null) {
            list = new ArrayList<>();
            memory.put(host, list);
        }
        for (Cookie nc : cookies) {
            for (int i = 0; i < list.size(); i++) {
                Cookie oc = list.get(i);
                if (oc.name().equals(nc.name()) && oc.domain().equals(nc.domain()) && oc.path().equals(nc.path())) {
                    list.remove(i);
                    break;
                }
            }
            list.add(nc);
        }
        persist(host, list);
    }

    @Override
    public synchronized List<Cookie> loadForRequest(HttpUrl url) {
        String host = url.host();
        List<Cookie> list = memory.get(host);
        if (list == null) {
            list = restore(host);
            if (!list.isEmpty()) memory.put(host, list);
        }
        if (list == null || list.isEmpty()) return Collections.emptyList();
        List<Cookie> valid = new ArrayList<>();
        long now = System.currentTimeMillis();
        for (Cookie c : list) {
            if (c.expiresAt() >= now && c.matches(url)) valid.add(c);
        }
        return valid;
    }

    /** 清空全部 Cookie（内存 + 持久化），供壳子"清除海阔 Cookie"入口调用。 */
    public synchronized void clear() {
        memory.clear();
        try {
            // 加密文件是 Cookie 专用文件，整表清只清 Cookie、不碰别的凭证。
            SecurePrefs.get(appContext, SECURE_FILE).edit().clear().apply();
            prefs.edit().clear().apply();
        } catch (Throwable t) {
            // 内存已清、持久化没清成：下次启动旧 Cookie 会复活，失败必须留痕可查，不许无痕。
            android.util.Log.e("HkCookieJar", "clear persisted cookies failed", t);
        }
    }

    /** 清空指定 host 的 Cookie：加密轨与旧明文双轨一并删。 */
    public synchronized void clearHost(String host) {
        if (host == null || host.isEmpty()) return;
        memory.remove(host);
        try {
            SecurePrefs.removeMigrated(appContext, SECURE_FILE, prefs, host);
        } catch (Throwable t) {
            android.util.Log.e("HkCookieJar", "clearHost persisted cookies failed host=" + host, t);
        }
    }

    private void persist(String host, List<Cookie> list) {
        try {
            StringBuilder sb = new StringBuilder();
            for (Cookie c : list) {
                if (sb.length() > 0) sb.append("\n");
                sb.append(c.name()).append("\t").append(c.value()).append("\t")
                        .append(c.domain()).append("\t").append(c.path()).append("\t")
                        .append(c.expiresAt()).append("\t").append(c.secure()).append("\t")
                        .append(c.httpOnly()).append("\t").append(c.hostOnly());
            }
            SecurePrefs.writeMigrated(appContext, SECURE_FILE, prefs, host, sb.toString());
        } catch (Exception e) {
            // 内存里仍有效、仅跨重启丢失；CookieJar 接口无抛错通道，失败走 logcat 留痕。
            android.util.Log.e("HkCookieJar", "persist cookies failed host=" + host, e);
        }
    }

    private List<Cookie> restore(String host) {
        List<Cookie> list = new ArrayList<>();
        try {
            // 只在 loadForRequest 内存未命中时走到：加密轨读＋旧明文迁移读，
            // 网络热路（内存命中）不经此处、不付解密成本。
            String s = SecurePrefs.readMigrated(appContext, SECURE_FILE, prefs, host);
            if (s == null || s.isEmpty()) return list;
            for (String line : s.split("\n")) {
                String[] p = line.split("\t", -1);
                if (p.length < 8) continue;
                Cookie.Builder b = new Cookie.Builder()
                        .name(p[0]).value(p[1])
                        .expiresAt(Long.parseLong(p[4]))
                        .path(p[3]);
                if (Boolean.parseBoolean(p[7])) b.hostOnlyDomain(p[2]);
                else b.domain(p[2]);
                if (Boolean.parseBoolean(p[5])) b.secure();
                if (Boolean.parseBoolean(p[6])) b.httpOnly();
                list.add(b.build());
            }
        } catch (Exception e) {
            // 损坏数据只回已解析出的部分（不整表丢弃），失败留痕便于定位是哪家站的存档坏了。
            android.util.Log.e("HkCookieJar", "restore cookies failed host=" + host, e);
        }
        return list;
    }
}
