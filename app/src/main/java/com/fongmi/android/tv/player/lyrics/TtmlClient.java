package com.fongmi.android.tv.player.lyrics;

import android.net.Uri;
import android.text.TextUtils;

import com.github.catvod.crawler.SpiderDebug;
import com.github.catvod.net.OkHttp;

import org.json.JSONArray;
import org.json.JSONObject;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import javax.xml.parsers.DocumentBuilderFactory;

import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

public class TtmlClient {

    private static final String TAG = "lyrics";
    private static final String USER_AGENT = "Mozilla/5.0 (Linux; Android 10) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36";
    private static final String TTML_PARAMETER_NS = "http://www.w3.org/ns/ttml#parameter";
    private static final String TTML_METADATA_NS = "http://www.w3.org/ns/ttml#metadata";
    private static final int MIN_SCORE = 58;
    private static final String[] AMLL_URLS = {
            "https://amlldb.bikonoo.com/ncm-lyrics/%s.ttml",
            "https://amll-ttml-db.stevexmh.net/ncm/%s",
            "https://amll.mirror.dimeta.top/api/db/ncm-lyrics/%s.ttml",
            "https://cdn.jsdmirror.cn/gh/Steve-xmh/amll-ttml-db@main/ncm-lyrics/%s.ttml",
            "https://raw.githubusercontent.com/Steve-xmh/amll-ttml-db/refs/heads/main/ncm-lyrics/%s.ttml"
    };
    private static final OkHttpClient CLIENT = OkHttp.client()
            .newBuilder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build();

    public LyricsResult find(LyricsRequest request) {
        Entry best = best(request, search(request));
        if (best == null) return null;
        String ttml = ttml(best.id);
        String text = toEnhancedLrc(ttml);
        if (!LyricsParser.hasTimedLine(text)) return null;
        LyricsResult result = new LyricsResult("AMLL TTML", best.name, best.artist, best.album, text, best.durationSec * 1000L, true, best.score + 4);
        // 翻译边轨随结果带出：正词转换按既有口径跳过 x-translation span，翻译若不在此
        // 单独收轨，AMLL 条目自带的译文就整份丢失（音乐侧实测无翻译行）。
        String translation = toTranslationLrc(ttml);
        if (!TextUtils.isEmpty(translation)) result.setTranslation(translation);
        return result;
    }

    private List<Entry> search(LyricsRequest request) {
        List<Entry> entries = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        for (String keyword : keywords(request)) search(entries, seen, request, keyword);
        return entries;
    }

    private void search(List<Entry> entries, Set<Long> seen, LyricsRequest request, String keyword) {
        int before = entries.size();
        searchUrl(entries, seen, request, keyword, cloudSearchUrl(keyword));
        if (entries.size() == before) searchUrl(entries, seen, request, keyword, legacySearchUrl(keyword));
    }

    private HttpUrl cloudSearchUrl(String keyword) {
        return HttpUrl.parse("https://music.163.com/api/cloudsearch/pc").newBuilder()
                .addQueryParameter("s", keyword)
                .addQueryParameter("type", "1")
                .addQueryParameter("limit", "8")
                .addQueryParameter("offset", "0")
                .addQueryParameter("total", "true")
                .build();
    }

    private HttpUrl legacySearchUrl(String keyword) {
        return HttpUrl.parse("https://music.163.com/api/search/get/web").newBuilder()
                .addQueryParameter("s", keyword)
                .addQueryParameter("type", "1")
                .addQueryParameter("limit", "8")
                .addQueryParameter("offset", "0")
                .build();
    }

    private void searchUrl(List<Entry> entries, Set<Long> seen, LyricsRequest request, String keyword, HttpUrl url) {
        try {
            JSONObject object = new JSONObject(get(url.toString()));
            JSONObject result = object.optJSONObject("result");
            JSONArray array = result == null ? null : result.optJSONArray("songs");
            if (array == null) return;
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.optJSONObject(i);
                if (item == null) continue;
                Entry entry = new Entry();
                entry.id = item.optLong("id");
                entry.name = clean(item.optString("name"));
                JSONArray artistsArray = item.optJSONArray("artists");
                if (artistsArray == null) artistsArray = item.optJSONArray("ar");
                entry.artist = artists(artistsArray);
                JSONObject album = item.optJSONObject("album");
                if (album == null) album = item.optJSONObject("al");
                entry.album = album == null ? "" : clean(album.optString("name"));
                long durationMs = item.optLong("duration", 0);
                if (durationMs <= 0) durationMs = item.optLong("dt", 0);
                entry.durationSec = Math.round(durationMs / 1000f);
                if (entry.id > 0 && !TextUtils.isEmpty(entry.name) && seen.add(entry.id)) entries.add(entry);
            }
        } catch (Exception e) {
            if (SpiderDebug.isEnabled()) SpiderDebug.log(TAG, "ttml search failed title=%s error=%s", request.getTitle(), e.getMessage());
        }
    }

    private Entry best(LyricsRequest request, List<Entry> entries) {
        Entry best = null;
        int bestScore = Integer.MIN_VALUE;
        for (Entry entry : entries) {
            int score = score(request, entry);
            if (score <= bestScore) continue;
            entry.score = score;
            best = entry;
            bestScore = score;
        }
        return best != null && bestScore >= MIN_SCORE ? best : null;
    }

    private int score(LyricsRequest request, Entry entry) {
        return LyricsMatcher.matchScore(request, entry.name, entry.artist, entry.durationSec);
    }

    private String ttml(long id) {
        for (String pattern : AMLL_URLS) {
            try {
                String text = get(String.format(Locale.US, pattern, id));
                if (!TextUtils.isEmpty(text) && text.contains("<tt")) return text;
            } catch (Exception e) {
                if (SpiderDebug.isEnabled()) SpiderDebug.log(TAG, "ttml request failed id=%s error=%s", id, e.getMessage());
            }
        }
        return "";
    }

    public static String toEnhancedLrc(String ttml) {
        if (TextUtils.isEmpty(ttml)) return "";
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            setFeature(factory, "http://apache.org/xml/features/disallow-doctype-decl", true);
            setFeature(factory, "http://xml.org/sax/features/external-general-entities", false);
            setFeature(factory, "http://xml.org/sax/features/external-parameter-entities", false);
            setFeature(factory, "http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            try {
                factory.setXIncludeAware(false);
                factory.setExpandEntityReferences(false);
            } catch (Exception ignored) {
            }
            Document document = factory.newDocumentBuilder().parse(new InputSource(new StringReader(ttml)));
            NodeList paragraphs = document.getElementsByTagNameNS("*", "p");
            long globalOffset = readGlobalOffset(document);
            StringBuilder builder = new StringBuilder();
            // M-03／M-05：songPart／agent 用边车映射（见 LyricsParser.META_PREFIX），不改增强 LRC 定时行本身；
            // 对唱＝agent 与上一行不同，伴唱＝x-bg span 另起一行（isBG），不做左右两栏并排。
            String prevAgent = "";
            for (int i = 0; i < paragraphs.getLength(); i++) {
                Node node = paragraphs.item(i);
                if (!(node instanceof Element)) continue;
                Element p = (Element) node;
                // RawLine 生产（照瓜子 jl7.v／jl7.h）：起止对＝<p begin/end> 经 x 解析
                // （缺失／空／不可解析一律 0，不读 dur），无 begin 不回退 span begin、不丢行，
                // 行首行尾再经词极值修正（主行修正池＝主词＋伴唱词），修正行首作时间戳、
                // 修正行尾经边车 end 带给解析器。
                long rawBegin = applyOffset(parseTimeX(timingAttribute(p, "begin")), globalOffset);
                long rawEnd = applyOffset(parseTimeX(timingAttribute(p, "end")), globalOffset);
                String songPart = songPartOf(p);
                String agent = attribute(p, "agent");
                boolean duet = !agent.isEmpty() && !prevAgent.isEmpty() && !agent.equals(prevAgent);
                if (!agent.isEmpty()) prevAgent = agent;
                Collected main = new Collected();
                collectChildren(p, globalOffset, main, false);
                BgData bg = collectBg(p, globalOffset);
                List<WordSpan> pool = new ArrayList<>(main.words);
                if (bg != null) pool.addAll(bg.collected.words);
                long[] pair = correctPair(rawBegin, rawEnd, pool);
                String line = main.render(pair[0]);
                // 合成词（原包 jl7.v 定稿段）：主词表为空、行文本非空、且 <p> 的 begin／end
                // 属性串至少一串非空（门 v28，判原文字符串）→ 整行补一颗词，起止取原始对
                // 中 >0 者、否则取修正对；补词在修正之后、不回喂行尾（边车 end 仍为修正尾）。
                if (main.words.isEmpty() && line.trim().length() > 0
                        && (!timingAttribute(p, "begin").isEmpty() || !timingAttribute(p, "end").isEmpty())) {
                    long synBegin = rawBegin > 0 ? rawBegin : pair[0];
                    long synEnd = rawEnd > 0 ? rawEnd : pair[1];
                    line = "<" + Math.max(0, synBegin - pair[0]) + "," + (synEnd - synBegin) + ">" + line;
                }
                if (line.length() > 0) {
                    appendMeta(builder, songPart, agent, false, duet, pair[1]);
                    builder.append(formatTime(pair[0])).append(line).append('\n');
                }
                if (bg != null) {
                    long[] bgPair = correctPair(bg.groupBegin, bg.groupEnd, bg.collected.words);
                    String bgLine = bg.collected.render(bgPair[0]);
                    if (bgLine.length() > 0) {
                        appendMeta(builder, songPart, agent, true, duet, bgPair[1]);
                        builder.append(formatTime(bgPair[0])).append(bgLine).append('\n');
                    }
                }
            }
            return builder.toString();
        } catch (Exception e) {
            if (SpiderDebug.isEnabled()) SpiderDebug.log(TAG, "ttml parse failed error=%s", e.getMessage());
            return "";
        }
    }

    /** TTML 翻译边轨 → 逐行 LRC：逐段取 x-translation span 文本，挂段落行首时间
     * （与正词同一 RawLine 生产：x 解析＋词池修正行首），供播放侧按时间戳最近邻配对到正词行。
     * 无翻译 span 返回空串，不留空行。 */
    public static String toTranslationLrc(String ttml) {
        if (TextUtils.isEmpty(ttml)) return "";
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            setFeature(factory, "http://apache.org/xml/features/disallow-doctype-decl", true);
            setFeature(factory, "http://xml.org/sax/features/external-general-entities", false);
            setFeature(factory, "http://xml.org/sax/features/external-parameter-entities", false);
            setFeature(factory, "http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            try {
                factory.setXIncludeAware(false);
                factory.setExpandEntityReferences(false);
            } catch (Exception ignored) {
            }
            Document document = factory.newDocumentBuilder().parse(new InputSource(new StringReader(ttml)));
            NodeList paragraphs = document.getElementsByTagNameNS("*", "p");
            long globalOffset = readGlobalOffset(document);
            StringBuilder builder = new StringBuilder();
            for (int i = 0; i < paragraphs.getLength(); i++) {
                Node node = paragraphs.item(i);
                if (!(node instanceof Element)) continue;
                Element p = (Element) node;
                // 行首与正词同一 RawLine 生产（原包 jl7.v／h）：begin/end 经 x 解析＋
                // 全局 offset，再经主词＋伴唱词池修正取行首——原包译文挂同一行、
                // 时间戳即修正行首，无 span 回退、无缺 begin 丢行。发射点钳 0 为
                // 载体卫生（同文件 appendMeta 的 end 钳先例）。
                long rawBegin = applyOffset(parseTimeX(timingAttribute(p, "begin")), globalOffset);
                long rawEnd = applyOffset(parseTimeX(timingAttribute(p, "end")), globalOffset);
                Collected main = new Collected();
                collectChildren(p, globalOffset, main, false);
                BgData bg = collectBg(p, globalOffset);
                List<WordSpan> pool = new ArrayList<>(main.words);
                if (bg != null) pool.addAll(bg.collected.words);
                long lineStart = Math.max(0, correctPair(rawBegin, rawEnd, pool)[0]);
                StringBuilder text = new StringBuilder();
                collectTranslation(p, text);
                String line = text.toString().trim();
                if (!line.isEmpty()) builder.append(formatTime(lineStart)).append(line).append('\n');
            }
            return builder.toString();
        } catch (Exception e) {
            if (SpiderDebug.isEnabled()) SpiderDebug.log(TAG, "ttml translation parse failed error=%s", e.getMessage());
            return "";
        }
    }

    /** 递归收 x-translation span 的整段文本（命中即不再下钻，避免嵌套 span 重复计入）；
     * x-roman 与正词 span 不收。 */
    private static void collectTranslation(Element parent, StringBuilder out) {
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if (!(child instanceof Element)) continue;
            Element element = (Element) child;
            if ("x-translation".equals(attribute(element, "role"))) {
                String text = element.getTextContent();
                if (!TextUtils.isEmpty(text)) out.append(text.trim());
                continue;
            }
            if (hasElementChild(element)) collectTranslation(element, out);
        }
    }

    private static long readGlobalOffset(Document document) {
        NodeList audios = document.getElementsByTagNameNS("*", "audio");
        for (int i = 0; i < audios.getLength(); i++) {
            Node node = audios.item(i);
            if (node instanceof Element) return parseOffset(attribute((Element) node, "lyricOffset"));
        }
        return 0;
    }

    /** 段落回退链（M-05，照瓜子 jl7：itunes:song-part → itunes:songPart → song-part → songPart；
     * attribute() 已按直接名／命名空间／后缀匹配，song-part 一次查找即覆盖 itunes 前缀情形）。 */
    private static String songPartOf(Element p) {
        String value = attribute(p, "song-part");
        if (!TextUtils.isEmpty(value)) return value;
        return attribute(p, "songPart");
    }

    /** 边车行：每行都写（end 恒有值，旧解析器不识 end 键自动忽略，其余字段为空亦无害）。 */
    private static void appendMeta(StringBuilder builder, String songPart, String agent, boolean bg, boolean duet, long end) {
        builder.append(LyricsParser.META_PREFIX)
                .append("part=").append(escapeMeta(songPart))
                .append("|agent=").append(escapeMeta(agent))
                .append("|bg=").append(bg ? "1" : "0")
                .append("|duet=").append(duet ? "1" : "0")
                .append("|end=").append(Math.max(0, end))
                .append('\n');
    }

    private static String escapeMeta(String value) {
        if (value == null) return "";
        return value.replace("|", " ").replace("\n", " ").replace("\r", " ").trim();
    }

    /** 一颗词的绝对起止（毫秒，已加全局 offset、未经行级修正）与文本。 */
    private static class WordSpan {
        final long begin;
        final long end;
        final String text;

        WordSpan(long begin, long end, String text) {
            this.begin = begin;
            this.end = end;
            this.text = text;
        }
    }

    /** 一行的收集结果：items 是文档序的纯文本段（String）与词（WordSpan）混合序列，
     * words 是其中全部词（供行级修正池用）；渲染时词偏移相对给定行首计算。 */
    private static class Collected {
        final List<Object> items = new ArrayList<>();
        final List<WordSpan> words = new ArrayList<>();

        String render(long base) {
            StringBuilder builder = new StringBuilder();
            for (Object item : items) {
                if (item instanceof WordSpan) {
                    WordSpan word = (WordSpan) item;
                    builder.append('<')
                            .append(Math.max(0, word.begin - base))
                            .append(',')
                            .append(word.end - word.begin)
                            .append('>')
                            .append(word.text);
                } else {
                    builder.append((String) item);
                }
            }
            return builder.toString();
        }
    }

    private static class BgData {
        Collected collected;
        long groupBegin;
        long groupEnd;
    }

    /** 行级修正（原包 jl7.h）：词池空 → (B, E) 原样；非空 → 行首为 0、或首词始落在 (0, 行首) 内，
     * 行首改取首词始；行尾为 0、或末词尾越过行尾，行尾改取末词尾。 */
    private static long[] correctPair(long begin, long end, List<WordSpan> words) {
        if (words == null || words.isEmpty()) return new long[]{begin, end};
        long minWordStart = Long.MAX_VALUE;
        long maxWordEnd = Long.MIN_VALUE;
        for (WordSpan word : words) {
            minWordStart = Math.min(minWordStart, word.begin);
            maxWordEnd = Math.max(maxWordEnd, word.end);
        }
        if (begin == 0 || (minWordStart > 0 && minWordStart < begin)) begin = minWordStart;
        if (end == 0 || maxWordEnd > end) end = maxWordEnd;
        return new long[]{begin, end};
    }

    /** jl7.x 直译：null／空／trim 后空 → 0；以 "s" 结尾（大小写敏感）→ 去尾 1 字符
     * 作 double×1000 取整，不可解析即 0（不落穿冒号支）；否则按 ":" 切（上限 6 段），
     * 1 段＝秒、2 段＝分:秒、3 段＝时:分:秒（合成序照原文：分×60 先加时×3600），
     * 段内不可解析按 0.0 独立兜底，4 段以上 → 0。无 ms/m/h 后缀支，负值直返。 */
    private static long parseTimeX(String raw) {
        if (raw == null || raw.length() == 0) return 0;
        String value = raw.trim();
        if (value.length() == 0) return 0;
        if (value.endsWith("s")) {
            Double seconds = parseDoubleOrNull(value.substring(0, value.length() - 1));
            if (seconds == null) return 0;
            return Math.round(seconds * 1000.0);
        }
        String[] parts = value.split(":", 6);
        if (parts.length == 1) return Math.round(partOrZero(parts[0]) * 1000.0);
        if (parts.length == 2) return Math.round((partOrZero(parts[0]) * 60.0 + partOrZero(parts[1])) * 1000.0);
        if (parts.length == 3) return Math.round((partOrZero(parts[1]) * 60.0 + partOrZero(parts[0]) * 3600.0 + partOrZero(parts[2])) * 1000.0);
        return 0;
    }

    private static double partOrZero(String part) {
        Double value = parseDoubleOrNull(part);
        return value == null ? 0.0 : value;
    }

    private static Double parseDoubleOrNull(String value) {
        try {
            return Double.parseDouble(value);
        } catch (Exception e) {
            return null;
        }
    }

    /** 全局 offset 只平移正时间，0 保持 0（行首为 0 还要走词极值修正，不能被 offset 顶掉）。 */
    private static long applyOffset(long time, long globalOffset) {
        return time > 0 ? Math.max(0, time + globalOffset) : time;
    }

    /** 收集 parent 的子节点为一行内容。bgContext=false 是主行（x-bg 子树整棵跳过，伴唱另行收）；
     * bgContext=true 是伴唱组内部（x-bg 不再特殊）。 */
    private static void collectChildren(Element parent, long globalOffset, Collected out, boolean bgContext) {
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if (child.getNodeType() == Node.TEXT_NODE) {
                out.items.add(child.getTextContent());
                continue;
            }
            if (!(child instanceof Element)) continue;
            Element span = (Element) child;
            if (!bgContext && "x-bg".equals(attribute(span, "role"))) continue;
            processSpan(span, globalOffset, out, bgContext);
        }
    }

    private static void processSpan(Element span, long globalOffset, Collected out, boolean bgContext) {
        String role = attribute(span, "role");
        if ("x-translation".equals(role) || "x-roman".equals(role)) return;
        // ruby 分发（原包 jl7.z 逐指令形）：ruby＝m("tts:ruby")，缺则 m("ruby")；
        // "text"／"textContainer" → 整棵丢弃（读尽子树、不入文本、不出词）；
        // "container" → 容器支；其余（缺失或他值）→ 叶子支。
        String ruby = attribute(span, "ruby");
        if ("text".equals(ruby) || "textContainer".equals(ruby)) return;
        String beginRaw = timingAttribute(span, "begin");
        String endRaw = timingAttribute(span, "end");
        String text = span.getTextContent();
        if ("container".equals(ruby)) {
            // 容器支：读自身 begin/end，后代词池修正自身起止，修正后始或尾 >0 才出
            // 一颗容器词（后代词不单独进池）；文本恒入行，空文本整支不出。
            if (TextUtils.isEmpty(text)) return;
            long begin = applyOffset(parseTimeX(beginRaw), globalOffset);
            long end = applyOffset(parseTimeX(endRaw), globalOffset);
            Collected sub = new Collected();
            collectChildren(span, globalOffset, sub, bgContext);
            long[] pair = correctPair(begin, end, sub.words);
            if (pair[0] > 0 || pair[1] > 0) {
                WordSpan word = new WordSpan(pair[0], pair[1], text);
                out.items.add(word);
                out.words.add(word);
            } else {
                out.items.add(text);
            }
            return;
        }
        // 叶子支：不下钻、不收后代词；begin、end 两属性串都非空且裁剪后文本非空，
        // 才以自身 x() 原值出词（不做池修正、无 ≤0 丢词）；文本恒入行。
        if (!beginRaw.isEmpty() && !endRaw.isEmpty() && !text.trim().isEmpty()) {
            long begin = applyOffset(parseTimeX(beginRaw), globalOffset);
            long end = applyOffset(parseTimeX(endRaw), globalOffset);
            WordSpan word = new WordSpan(begin, end, text);
            out.items.add(word);
            out.words.add(word);
        } else if (!TextUtils.isEmpty(text)) {
            out.items.add(text);
        }
    }

    /** 伴唱收集：找出全部 x-bg 组（可隔着无角色包装层），组起止取第一组的 begin/end 属性
     * （原包 jl7.v 伴唱组自带起止对、经其词池修正）；各组内部词文本汇成一行。 */
    private static BgData collectBg(Element p, long globalOffset) {
        List<Element> groups = new ArrayList<>();
        findBgGroups(p, groups);
        if (groups.isEmpty()) return null;
        BgData data = new BgData();
        data.collected = new Collected();
        Element first = groups.get(0);
        data.groupBegin = applyOffset(parseTimeX(timingAttribute(first, "begin")), globalOffset);
        data.groupEnd = applyOffset(parseTimeX(timingAttribute(first, "end")), globalOffset);
        for (Element group : groups) collectChildren(group, globalOffset, data.collected, true);
        return data;
    }

    private static void findBgGroups(Element parent, List<Element> out) {
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if (!(child instanceof Element)) continue;
            Element element = (Element) child;
            if ("x-bg".equals(attribute(element, "role"))) out.add(element);
            else if (hasElementChild(element)) findBgGroups(element, out);
        }
    }

    private static void setFeature(DocumentBuilderFactory factory, String name, boolean value) {
        try {
            factory.setFeature(name, value);
        } catch (Exception ignored) {
        }
    }

    private static boolean hasElementChild(Element parent) {
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) if (children.item(i) instanceof Element) return true;
        return false;
    }

    private static String timingAttribute(Element element, String localName) {
        return attribute(element, localName, TTML_PARAMETER_NS);
    }

    private static String attribute(Element element, String localName, String... namespaces) {
        if (element == null || TextUtils.isEmpty(localName)) return "";
        String direct = element.getAttribute(localName);
        if (!TextUtils.isEmpty(direct)) return direct;
        if (namespaces != null) {
            for (String namespace : namespaces) {
                String value = element.getAttributeNS(namespace, localName);
                if (!TextUtils.isEmpty(value)) return value;
            }
        }
        String metadata = element.getAttributeNS(TTML_METADATA_NS, localName);
        if (!TextUtils.isEmpty(metadata)) return metadata;
        NamedNodeMap attributes = element.getAttributes();
        for (int i = 0; i < attributes.getLength(); i++) {
            Node node = attributes.item(i);
            if (node == null) continue;
            String name = node.getLocalName();
            if (TextUtils.isEmpty(name)) name = node.getNodeName();
            if (localName.equals(name) || node.getNodeName().endsWith(":" + localName)) return node.getNodeValue();
        }
        return "";
    }

    private static String localName(Element element) {
        String name = element.getLocalName();
        return TextUtils.isEmpty(name) ? element.getNodeName().replaceFirst("^.*:", "") : name;
    }

    private static long parseOffset(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty()) return 0;
        boolean negative = value.startsWith("-");
        if (negative || value.startsWith("+")) value = value.substring(1).trim();
        long parsed = parseTime(value);
        return parsed < 0 ? 0 : negative ? -parsed : parsed;
    }

    private static long parseTime(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty()) return -1;
        try {
            String lower = value.toLowerCase(Locale.ROOT);
            if (lower.endsWith("ms")) return Math.round(parseDouble(value.substring(0, value.length() - 2)));
            if (lower.endsWith("s")) return Math.round(parseDouble(value.substring(0, value.length() - 1)) * 1000);
            if (lower.endsWith("m")) return Math.round(parseDouble(value.substring(0, value.length() - 1)) * 60_000);
            if (lower.endsWith("h")) return Math.round(parseDouble(value.substring(0, value.length() - 1)) * 3_600_000);
            String[] parts = value.split(":");
            double seconds;
            if (parts.length == 3) {
                seconds = parseDouble(parts[0]) * 3600 + parseDouble(parts[1]) * 60 + parseDouble(parts[2]);
            } else if (parts.length == 2) {
                seconds = parseDouble(parts[0]) * 60 + parseDouble(parts[1]);
            } else {
                seconds = parseDouble(value);
            }
            return seconds < 0 ? -1 : Math.round(seconds * 1000);
        } catch (Exception e) {
            return -1;
        }
    }

    private List<String> keywords(LyricsRequest request) {
        return request.searchKeywords();
    }

    private int textScore(String wanted, String actual, int exact, int contains, int mismatch) {
        String a = LyricsMatcher.normalize(wanted);
        String b = LyricsMatcher.normalize(actual);
        if (TextUtils.isEmpty(a)) return 0;
        if (TextUtils.isEmpty(b)) return mismatch / 2;
        if (a.equals(b)) return exact;
        if (a.contains(b) || b.contains(a)) return contains;
        return mismatch;
    }

    private int durationScore(int wantedSec, int actualSec) {
        if (wantedSec <= 0 || actualSec <= 0) return 0;
        int delta = Math.abs(wantedSec - actualSec);
        if (delta <= 2) return 24;
        if (delta <= 5) return 20;
        if (delta <= 10) return 14;
        if (delta <= 20) return 4;
        if (delta <= 40) return -18;
        return -40;
    }

    private String get(String url) throws Exception {
        Request request = new Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Referer", "https://music.163.com/")
                .build();
        try (Response response = CLIENT.newCall(request).execute()) {
            if (!response.isSuccessful() || response.body() == null) return "";
            return response.body().string();
        }
    }

    private String artists(JSONArray array) {
        List<String> names = new ArrayList<>();
        if (array != null) {
            for (int i = 0; i < array.length(); i++) {
                JSONObject artist = array.optJSONObject(i);
                String name = artist == null ? "" : clean(artist.optString("name"));
                if (!TextUtils.isEmpty(name)) names.add(name);
            }
        }
        return TextUtils.join(" / ", names);
    }

    private String clean(String text) {
        return Uri.decode(text == null ? "" : text)
                .replace("&nbsp;", " ")
                .replaceAll("<[^>]+>", "")
                .trim();
    }

    private static double parseDouble(String value) {
        return Double.parseDouble(value.trim());
    }

    private static String formatTime(long timeMs) {
        long minute = timeMs / 60000;
        long second = timeMs % 60000;
        return String.format(Locale.US, "[%02d:%02d.%03d]", minute, second / 1000, second % 1000);
    }

    private static class Entry {
        private long id;
        private String name;
        private String artist;
        private String album;
        private int durationSec;
        private int score;
    }
}
