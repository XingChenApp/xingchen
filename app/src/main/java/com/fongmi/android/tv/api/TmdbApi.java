package com.fongmi.android.tv.api;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.cloud.SecurePrefs;
import com.github.catvod.net.OkHttp;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * TMDB 年份/评分：按片名搜索 TMDB，取首个 movie/tv 结果的年份与评分。
 * 两级缓存：内存 + SharedPreferences（30 天有效，最多 500 条）。
 * 所有网络在后台线程执行，结果回调到主线程。
 * 应答但无结果＝权威空（回调空条目、可落盘缓存）；传输失败/无应答＝未知（回调 null、不写缓存，
 * 仅进程内短时负缓存挡重复请求）。另有 peekCached 同步读口供绑定时直接回填已缓存评分。
 */
public class TmdbApi {

    public static final String PREFS = "xingchen";
    public static final String KEY_API_KEY = "xingchen.tmdb_api_key";
    private static final String CACHE_PREFS = "tmdb_cache";
    private static final String KEY_PURGED_EMPTY_V1 = "purged_empty_v1";
    private static final String[] HOSTS = {"https://api.themoviedb.org/3", "https://api.tmdb.org/3"};
    private static final long TTL_MS = 30L * 24 * 60 * 60 * 1000;
    private static final int MAX_CACHE = 500;
    // 传输失败的进程内短时负缓存窗口：只挡窗口内重复打网络，不落盘、不进权威缓存
    private static final long FAIL_RETRY_MS = 60_000L;

    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(3);
    // 落盘写专用单线程：putCached 的读-改-写整表必须串行，否则并发互相覆盖丢写
    private static final ExecutorService CACHE_WRITER = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ConcurrentHashMap<String, TmdbInfo> MEM = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, List<Callback>> INFLIGHT = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, Long> FAIL_MEM = new ConcurrentHashMap<>();
    private static volatile boolean diskLoaded = false;

    public static class TmdbInfo {
        public String year = "";
        public double rating = 0;
        public long ts = 0;

        public TmdbInfo() {
        }

        TmdbInfo(String year, double rating, long ts) {
            this.year = year == null ? "" : year;
            this.rating = rating;
            this.ts = ts;
        }

        boolean expired() {
            return System.currentTimeMillis() - ts > TTL_MS;
        }
    }

    public interface Callback {
        void onResult(TmdbInfo info);
    }

    // API key 是凭证：准存储走加密轨 SecurePrefs（2026-11-22 结构账件4），
    // 读/写都经迁移形（写加密→回读校验→删「xingchen」里的旧明文键）。
    public static String getApiKey(Context context) {
        return SecurePrefs.readMigrated(context, SecurePrefs.FILE_CREDENTIALS,
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE), KEY_API_KEY);
    }

    public static void putApiKey(Context context, String key) {
        SecurePrefs.writeMigrated(context, SecurePrefs.FILE_CREDENTIALS,
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE), KEY_API_KEY,
                key == null ? "" : key.trim());
    }

    public static boolean isConfigured(Context context) {
        return !TextUtils.isEmpty(getApiKey(context));
    }

    /** 同步读缓存（内存＋已加载落盘表）：命中返回条目、未命中返回 null；不发起网络、不读负缓存。 */
    public static TmdbInfo peekCached(Context context, String title) {
        String key = title == null ? "" : title.trim();
        if (key.isEmpty()) return null;
        return getCached(context, key);
    }

    public static void fetch(Context context, String title, Callback cb) {
        String key = title == null ? "" : title.trim();
        if (key.isEmpty()) {
            post(cb, null);
            return;
        }
        TmdbInfo hit = getCached(context, key);
        if (hit != null && !hit.expired()) {
            post(cb, hit);
            return;
        }
        if (!isConfigured(context)) {
            post(cb, null);
            return;
        }
        Long failTs = FAIL_MEM.get(key);
        if (failTs != null && System.currentTimeMillis() - failTs < FAIL_RETRY_MS) {
            post(cb, null);
            return;
        }
        final Context appCtx = context.getApplicationContext();
        INFLIGHT.compute(key, (k, list) -> {
            if (list == null) {
                List<Callback> nl = new CopyOnWriteArrayList<>();
                nl.add(cb);
                EXECUTOR.execute(() -> doFetch(appCtx, k));
                return nl;
            }
            list.add(cb);
            return list;
        });
    }

    private static void doFetch(Context context, String title) {
        String apiKey = getApiKey(context);
        TmdbInfo info = null;
        if (!TextUtils.isEmpty(apiKey)) {
            for (String host : HOSTS) {
                TmdbInfo parsed;
                try {
                    String url = host + "/search/multi?api_key=" + apiKey + "&query=" + Uri.encode(title) + "&language=zh-CN&page=1&include_adult=false";
                    parsed = parse(OkHttp.string(url));
                } catch (Exception ignored) {
                    continue;
                }
                // parsed==null＝这一跳没拿到 search 应答（空体/错误体），不算数，换下一个 host
                if (parsed == null) continue;
                if (info == null) info = parsed;
                if (!parsed.year.isEmpty() || parsed.rating > 0) {
                    info = parsed;
                    break;
                }
            }
        }
        List<Callback> cbs = INFLIGHT.remove(title);
        if (info == null) {
            // 传输失败/全程无应答：未知，不许落盘成权威空；只记进程内短时负缓存，回调 null
            FAIL_MEM.put(title, System.currentTimeMillis());
            if (cbs != null) {
                for (Callback cb : cbs) post(cb, null);
            }
            return;
        }
        FAIL_MEM.remove(title);
        putCached(context, title, info);
        if (cbs != null) {
            for (Callback cb : cbs) post(cb, info);
        }
    }

    // 返回 null＝这不是一份 search 应答（空体/坏 JSON/错误体无 results），调用方按「无应答」处理；
    // results 在但无可用条目＝应答成立的权威空，返回空 TmdbInfo。
    private static TmdbInfo parse(String json) {
        if (TextUtils.isEmpty(json)) return null;
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            JsonArray results = root.getAsJsonArray("results");
            if (results == null) return null;
            for (JsonElement el : results) {
                JsonObject o = el.getAsJsonObject();
                String type = opt(o, "media_type");
                if (!"movie".equals(type) && !"tv".equals(type)) continue;
                String date = "movie".equals(type) ? opt(o, "release_date") : opt(o, "first_air_date");
                String year = date.length() >= 4 ? date.substring(0, 4) : "";
                double rating = 0;
                try {
                    if (o.has("vote_average") && !o.get("vote_average").isJsonNull()) {
                        rating = o.get("vote_average").getAsDouble();
                    }
                } catch (Exception ignored) {
                }
                return new TmdbInfo(year, rating, System.currentTimeMillis());
            }
            return new TmdbInfo("", 0, System.currentTimeMillis());
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String opt(JsonObject o, String k) {
        try {
            return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
        } catch (Exception e) {
            return "";
        }
    }

    private static TmdbInfo getCached(Context context, String title) {
        TmdbInfo m = MEM.get(title);
        if (m != null) return m;
        ensureDiskLoaded(context);
        return MEM.get(title);
    }

    private static synchronized void ensureDiskLoaded(Context context) {
        if (diskLoaded) return;
        diskLoaded = true;
        try {
            SharedPreferences sp = context.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE);
            boolean purgePending = !sp.getBoolean(KEY_PURGED_EMPTY_V1, false);
            String json = sp.getString("data", null);
            if (TextUtils.isEmpty(json)) {
                if (purgePending) sp.edit().putBoolean(KEY_PURGED_EMPTY_V1, true).apply();
                return;
            }
            Type type = new TypeToken<LinkedHashMap<String, TmdbInfo>>() {
            }.getType();
            LinkedHashMap<String, TmdbInfo> map = App.gson().fromJson(json, type);
            if (map == null) return;
            if (purgePending) {
                // 一次性清理存量空条目：旧版把传输失败也落盘成空条目（新时间戳、30 天内当权威空命中），
                // 与「TMDB 确实无结果」的权威空字段全等、逐条辨认不出，只能整类清掉（权威空只多付一次重查）。
                // 标志位置位后新写的权威空正常留存、不再清。
                Iterator<Map.Entry<String, TmdbInfo>> it = map.entrySet().iterator();
                while (it.hasNext()) {
                    TmdbInfo v = it.next().getValue();
                    if (v == null || ((v.year == null || v.year.isEmpty()) && v.rating <= 0)) it.remove();
                }
                sp.edit().putString("data", App.gson().toJson(map)).putBoolean(KEY_PURGED_EMPTY_V1, true).apply();
            }
            for (Map.Entry<String, TmdbInfo> e : map.entrySet()) {
                if (e.getValue() != null && !e.getValue().expired()) MEM.putIfAbsent(e.getKey(), e.getValue());
            }
        } catch (Exception ignored) {
            android.util.Log.e("TmdbApi", "disk cache load failed, start with empty memory cache", ignored);
        }
    }

    private static void putCached(Context context, String title, TmdbInfo info) {
        MEM.put(title, info);
        // 落盘走专用单线程串行：读-改-写整表不可并发；任务体再与 ensureDiskLoaded 共用类锁，
        // 防一次性清理回写与在途落盘互相覆盖。
        CACHE_WRITER.execute(() -> {
            synchronized (TmdbApi.class) {
                try {
                    SharedPreferences sp = context.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE);
                    String json = sp.getString("data", null);
                    Type type = new TypeToken<LinkedHashMap<String, TmdbInfo>>() {
                    }.getType();
                    LinkedHashMap<String, TmdbInfo> map;
                    try {
                        map = TextUtils.isEmpty(json) ? new LinkedHashMap<>() : App.gson().fromJson(json, type);
                    } catch (Exception parseError) {
                        // 缓存已损坏：旧写法整笔吞掉、新查到的信息永远存不下；缓存是可再生数据，弃损坏缓存从空表重建并留痕，不动其他数据
                        android.util.Log.e("TmdbApi", "cached data corrupted, rebuild cache", parseError);
                        map = new LinkedHashMap<>();
                    }
                    if (map == null) map = new LinkedHashMap<>();
                    map.put(title, info);
                    while (map.size() > MAX_CACHE) {
                        String oldest = null;
                        long oldestTs = Long.MAX_VALUE;
                        for (Map.Entry<String, TmdbInfo> e : map.entrySet()) {
                            if (e.getValue() != null && e.getValue().ts < oldestTs) {
                                oldestTs = e.getValue().ts;
                                oldest = e.getKey();
                            }
                        }
                        if (oldest == null) break;
                        map.remove(oldest);
                    }
                    sp.edit().putString("data", App.gson().toJson(map)).apply();
                } catch (Exception e) {
                    android.util.Log.e("TmdbApi", "persist cache failed", e);
                }
            }
        });
    }

    private static void post(Callback cb, TmdbInfo info) {
        MAIN.post(() -> {
            try {
                cb.onResult(info);
            } catch (Exception ignored) {
            }
        });
    }
}
