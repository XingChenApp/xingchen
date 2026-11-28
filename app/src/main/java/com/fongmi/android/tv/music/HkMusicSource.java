package com.fongmi.android.tv.music;

import com.fongmi.android.tv.api.SiteApi;
import com.fongmi.android.tv.service.MusicPlaybackService;
import com.fongmi.android.tv.api.hk.HkDetailBridge;
import com.fongmi.android.tv.bean.Result;
import com.fongmi.android.tv.bean.music.MusicChart;
import com.fongmi.android.tv.bean.music.MusicSite;
import com.fongmi.android.tv.bean.music.MusicTrack;
import com.fongmi.android.tv.utils.LocalTrackMeta;
import com.fongmi.android.tv.utils.Task;
import com.github.catvod.crawler.SpiderDebug;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 海阔音乐路由桥：海阔小程序里被识别为音乐的条目进音乐播放器时用。
 * 不进音乐侧源列表（sites 为空），只供视频侧路由建的曲目取链：
 * 走 SiteApi.playerContent 的 hk_ 拦截（HkRouter.play），与视频侧直接播放同一解析。
 * 歌词返回空，走播放器现有按歌名兜底链。
 */
public class HkMusicSource implements MusicSource {

    public static final String PLATFORM = "hk";

    /**
     * 海阔来源曲目判定。2026-11-20 17:52 他亲口撤旧口径后，此判只剩收藏面在用
     * （收藏跟出身走、他亲定未动）；队列断点、最近播放、歌单三写口（加歌单/
     * 换源/导入）已一视同仁地收，不许再拿它拦这几处。
     */
    public static boolean isHkTrack(MusicTrack track) {
        return track != null && PLATFORM.equals(track.platform);
    }

    /** 曲目自带 rawJson 里的海阔集址（trackFor 造数时写死的三件套之一）。 */
    public static String episodeUrlOf(MusicTrack track) {
        return str(raw(track), "episodeUrl");
    }

    /** 曲目自带 rawJson 里的线路名（trackFor 造数时写死的三件套之一）。 */
    public static String lineOf(MusicTrack track) {
        return str(raw(track), "line");
    }

    @Override
    public String platform() {
        return PLATFORM;
    }

    @Override
    public List<MusicSite> sites() {
        return new ArrayList<>();
    }

    @Override
    public List<MusicTrack> search(String keyword) {
        return new ArrayList<>();
    }

    @Override
    public List<MusicTrack> tracks(MusicSite site) {
        return new ArrayList<>();
    }

    @Override
    public List<MusicChart> charts(MusicSite site) {
        return new ArrayList<>();
    }

    @Override
    public List<MusicTrack> chartTracks(MusicChart chart) {
        return new ArrayList<>();
    }

    @Override
    public String lyric(MusicTrack track) {
        return null;
    }

    @Override
    public String playUrl(MusicTrack track, int quality) throws Exception {
        JsonObject raw = raw(track);
        String rule = str(raw, "rule");
        String line = str(raw, "line");
        String episodeUrl = str(raw, "episodeUrl");
        if (rule.isEmpty() || episodeUrl.isEmpty()) throw new Exception("歌曲缺少来源信息");
        Result play = SiteApi.playerContentParseOnly(HkDetailBridge.siteKey(rule), line, episodeUrl);
        String url = play.getUrl() == null ? "" : play.getUrl().v();
        if (url == null || url.isEmpty()) throw new Exception("解析不到播放地址");
        return url;
    }

    /**
     * 视频侧海阔路由建曲目：rule＝规则名，line＝线路名，episodeUrl＝条目播放地址。
     * 标题契约（A28 对齐，2026-11-20）：海阔曲目的 title/cover 在此唯一建曲点
     * 归一为非 null——下游（播放页收藏写 HkFavorite 等）凭此不再写空串顶替。
     * 非空保证归摄入层：集名为空时由各摄入路按 routeHkDetail 既有口径回落
     * 条目名（hkQueueFromJson／VideoActivity 音乐支同口径）；源数据在条目与
     * 集两级都无名时 title 为 ""——无更真值可填，不许在此编名。
     * 歌手补全（2026-11-28）：海阔条目模型没有歌手字段，歌手只能从集名里来
     * ——集名是「歌手 - 歌名」合体形时在此唯一建曲点拆开填 artist（拆分口径
     * LocalTrackMeta.splitArtistTitle），拆不动的歌手留空、不编造；下游取词
     * 对歌对结构性无歌手来源另有歌名全等判据（MusicRepository.strictGatePass），
     * 不靠占位歌手过关。
     */
    public static MusicTrack trackFor(String rule, String line, String episodeUrl, String name, String pic) {
        MusicTrack t = new MusicTrack();
        t.id = PLATFORM + ":" + rule + ":" + episodeUrl;
        String title = name == null ? "" : name;
        String artist = "";
        String[] split = LocalTrackMeta.splitArtistTitle(title);
        if (split != null) {
            title = split[0];
            artist = split[1];
        }
        t.title = title;
        t.artist = artist;
        t.cover = pic == null ? "" : pic;
        t.platform = PLATFORM;
        JsonObject raw = new JsonObject();
        raw.addProperty("rule", rule == null ? "" : rule);
        raw.addProperty("line", line == null ? "" : line);
        raw.addProperty("episodeUrl", episodeUrl == null ? "" : episodeUrl);
        t.rawJson = raw.toString();
        return t;
    }

    /** 单次补图上限（同 py 列表补图口径）：onlineCover 每首要逐级搜在线源，整队无图时不许拖死，超限记日志如实记数 */
    private static final int COVER_FILL_MAX = 10;

    /** 补图在途守卫（同 LocalCoverFill 口径）：同一首歌同时只补一次，反复起播不重复发搜 */
    private static final Set<String> COVER_FILL_IN_FLIGHT = ConcurrentHashMap.newKeySet();

    /**
     * 海阔队列在线补图（起播路）：海阔条目常无 pic、摄入即空封面，此前全树
     * 没有任何一环给 hk 曲补图。按 py 列表补图同款接法——起播交接后异步逐首
     * 走 MusicRepository.onlineCover（按歌名对歌、命中同歌才回填，对不上不填、
     * 不拿别首的图冒充），命中写回队列里的同一曲目对象（与 py 取链回填歌手
     * 同一形态：服务持的就是这批对象引用）。起播曲优先、其余按队序，封顶
     * COVER_FILL_MAX 首。本方法只登记后台任务、立即返回，不挡起播。
     */
    public static void fillMissingCoversAsync(List<MusicTrack> queue, int startIndex) {
        if (queue == null || queue.isEmpty()) return;
        List<MusicTrack> ordered = new ArrayList<>();
        if (startIndex >= 0 && startIndex < queue.size()) ordered.add(queue.get(startIndex));
        for (MusicTrack t : queue) if (!ordered.contains(t)) ordered.add(t);
        List<MusicTrack> todo = new ArrayList<>();
        int missing = 0;
        for (MusicTrack t : ordered) {
            if (!isCoverCandidate(t)) continue;
            missing++;
            if (todo.size() >= COVER_FILL_MAX) continue;
            if (COVER_FILL_IN_FLIGHT.add(t.id)) todo.add(t);
        }
        if (missing > COVER_FILL_MAX) {
            SpiderDebug.log("music", "hk cover fill capped missing=%d filled up to %d", missing, COVER_FILL_MAX);
        }
        if (todo.isEmpty()) return;
        Task.execute(() -> {
            for (MusicTrack t : todo) {
                try {
                    if (t.cover != null && !t.cover.isEmpty()) continue;
                    String cover = MusicRepository.onlineCover(t);
                    if (cover != null && !cover.isEmpty()) {
                        t.cover = cover;
                        // 封面晚到单一出口：补的若是队列当前曲，服务换项＋戳三面
                        MusicPlaybackService.notifyCoverWritten(t);
                    }
                } catch (Throwable e) {
                    SpiderDebug.log("music", "hk cover fill error id=%s %s", t.id, e.getMessage());
                } finally {
                    COVER_FILL_IN_FLIGHT.remove(t.id);
                }
            }
        });
    }

    /** 只补海阔曲且确无封面者；标题为空的没有对歌可用词，跳过 */
    private static boolean isCoverCandidate(MusicTrack t) {
        if (t == null || t.id == null || t.id.isEmpty()) return false;
        if (!PLATFORM.equals(t.platform)) return false;
        if (t.cover != null && !t.cover.isEmpty()) return false;
        return t.title != null && !t.title.trim().isEmpty();
    }

    /** 播放页来源标签用：按 rawJson 的规则名返回 */
    public static String siteNameOf(MusicTrack track) {
        return str(raw(track), "rule");
    }

    private static JsonObject raw(MusicTrack track) {
        try {
            if (track == null || track.rawJson == null || track.rawJson.isEmpty()) return new JsonObject();
            return JsonParser.parseString(track.rawJson).getAsJsonObject();
        } catch (Throwable t) {
            return new JsonObject();
        }
    }

    private static String str(JsonObject o, String key) {
        try {
            return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : "";
        } catch (Throwable t) {
            return "";
        }
    }
}
