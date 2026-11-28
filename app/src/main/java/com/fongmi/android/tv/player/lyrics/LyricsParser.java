package com.fongmi.android.tv.player.lyrics;

import android.text.TextUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class LyricsParser {

    // 时间标签两种写法都要认：[mm:ss(.x/xx/xxx)] 与纯秒 [ss(.x/xx/xxx)]（部分音源的 LRC 是秒制，
    // 如 [50.87]无言地我在走——漏认会让整份词被当纯文本、标签原样上屏，或在混合格式里把该行吞掉）
    private static final Pattern TIME = Pattern.compile("\\[(?:(\\d{1,3}):(\\d{2})|(\\d{1,3}))(?:[.:](\\d{1,3}))?]");
    private static final Pattern WORD_TIME = Pattern.compile("<\\d+,-?\\d+(?:,-?\\d+)?>");
    private static final Pattern WORD_TOKEN = Pattern.compile("<(\\d+),(-?\\d+)(?:,-?\\d+)?>([^<]*)");
    private static final Pattern BRACKET_LINE = Pattern.compile("^\\[(\\d+),(\\d+)](.*)$");
    private static final Pattern PAREN_TIME = Pattern.compile("\\((\\d+),(\\d+)(?:,\\d+)?\\)");
    private static final Pattern ANGLE_TIME = Pattern.compile("<(\\d+),(-?\\d+)(?:,-?\\d+)?>");
    // jk4 格式判据三正则（与 LyricFormatDetect 同源同式，两处不许漂移；本类在 main 源集、
    // LyricFormatDetect 在 mobile 源集够不着，故在此另置一份）：a＝LRC 时间戳形（find）、
    // b＝[键:值] 元数据行（整行 matches）；c 与 BRACKET_LINE 同式、直接复用。
    private static final Pattern FMT_A = Pattern.compile("\\[(\\d{1,2}):(\\d{1,2})(?:[.:](\\d{1,3}))?(?:-(\\d+))?]");
    private static final Pattern FMT_B = Pattern.compile("^\\[([A-Za-z]+):([^\\]]*)]$");
    // jk4.l 内联三正则：行首时间戳形／行首 [毫秒,时长] 形（均 MULTILINE find）、尖括号词时标形（find）
    private static final Pattern FMT_L_TIME = Pattern.compile("^\\[\\d{1,2}:\\d{1,2}(?:[.:]\\d{1,3})?(?:-\\d+)?]", Pattern.MULTILINE);
    private static final Pattern FMT_L_BRACKET = Pattern.compile("^\\[\\d+,\\d+]", Pattern.MULTILINE);
    private static final Pattern FMT_L_ANGLE = Pattern.compile("<\\d+,-?\\d+>");
    // 辅助行（译/音）挂行容差：与 RichLyrics 同照瓜子 jk4.p 接受门 2000ms（jk4.smali:13871 0x7d0）
    private static final long AUX_TOLERANCE_MS = 2000;
    private static final List<String> CREDIT_BLOCKED_LABELS = List.of(
            "词", "曲", "作词", "作曲",
            "企划", "策划", "监制", "制作", "制作人", "出品", "发行", "统筹", "项目", "宣发", "推广", "营销", "文案", "封面", "设计", "摄影", "版权",
            "演唱", "原唱", "翻唱", "歌手", "艺人",
            "编曲", "配器", "和声", "和音", "合音", "伴唱", "配唱", "声乐指导", "音乐总监", "录音", "混音", "母带", "母带工程", "音频编辑", "调音", "缩混",
            "钢琴", "吉他", "鼓", "鼓手", "贝斯", "键盘", "弦乐", "管弦", "管乐", "小提琴", "大提琴", "萨克斯", "长笛", "短笛", "笛子", "古琴", "二胡",
            "op", "sp", "cp", "publisher", "copyright", "producer", "production", "arranger", "arrangement", "mix", "mixing", "master", "mastering", "recording", "vocal", "chorus", "artist", "singer",
            "piano", "guitar", "drum", "drums", "bass", "keyboard", "strings", "violin", "cello", "sax", "flute"
    );

    private static class Mark {

        private final long time;
        private final int start;
        private final int end;

        private Mark(long time, int start, int end) {
            this.time = time;
            this.start = start;
            this.end = end;
        }
    }

    private static class Content {

        private final String text;
        private final List<LyricsWord> words;

        private Content(String text, List<LyricsWord> words) {
            this.text = text;
            this.words = words;
        }
    }

    private static class AuxLine {

        private final long time;
        private final String text;

        private AuxLine(long time, String text) {
            this.time = time;
            this.text = text;
        }
    }

    public static boolean hasTimedLine(String text) {
        if (TextUtils.isEmpty(text)) return false;
        if (TIME.matcher(text).find()) return true;
        // 括号逐字行头（KRC／QRC／YRC 的 [行首毫秒,时长]）：parseWordLyric 本就
        // 按 BRACKET_LINE 支路解析这类文本，定时判定必须同认——此前 TIME 只认
        // [mm:ss] 与 [秒] 两种行头，括号行头恒判无定时，逐字文本在采用门处被丢。
        for (String raw : text.replace("\r", "").split("\n")) {
            if (BRACKET_LINE.matcher(raw.trim()).matches()) return true;
        }
        return false;
    }

    public static String mergeTimedText(String primary, String... auxiliaries) {
        if (TextUtils.isEmpty(primary) || auxiliaries == null || auxiliaries.length == 0) return primary;
        List<AuxLine> auxLines = new ArrayList<>();
        for (String auxiliary : auxiliaries) collectAuxLines(auxLines, auxiliary);
        if (auxLines.isEmpty()) return primary;
        auxLines.sort(Comparator.comparingLong(item -> item.time));

        StringBuilder builder = new StringBuilder();
        Set<Integer> used = new HashSet<>();
        for (String raw : primary.replace("\r", "").split("\n")) {
            long time = firstTime(raw);
            if (time < 0) {
                builder.append(raw).append('\n');
                continue;
            }
            String auxiliary = findAuxLine(raw, time, auxLines, used);
            builder.append(raw);
            if (!TextUtils.isEmpty(auxiliary)) builder.append("\\n").append(auxiliary);
            builder.append('\n');
        }
        return builder.toString();
    }

    /** 边车元数据（M-05）：TtmlClient.toEnhancedLrc 在定时行前写一行 {@code @@LYRICMETA …}，
     * 旧解析器无时间标签会直接跳过该行；新解析器把它当作下一行的 songPart／agent／isBG／isDuet。
     * 格式：{@code @@LYRICMETA part=副歌|agent=A|bg=0|duet=0|end=12345}（值内竖线已由生产侧替换为空格；
     * end 为生产侧 jl7.h 修正后的行尾绝对毫秒，仅 TTML 路写出，旧解析器不识该键自动忽略）。 */
    public static final String META_PREFIX = "@@LYRICMETA ";

    private static class Meta {
        String songPart = "";
        String agent = "";
        boolean bg;
        boolean duet;
        long end;
        boolean hasEnd;
    }

    private static Meta parseMetaLine(String line) {
        Meta meta = new Meta();
        String body = line.substring(META_PREFIX.length()).trim();
        for (String item : body.split("\\|")) {
            int eq = item.indexOf('=');
            if (eq <= 0) continue;
            String key = item.substring(0, eq).trim();
            String value = item.substring(eq + 1).trim();
            if ("part".equals(key)) meta.songPart = value;
            else if ("agent".equals(key)) meta.agent = value;
            else if ("bg".equals(key)) meta.bg = "1".equals(value);
            else if ("duet".equals(key)) meta.duet = "1".equals(value);
            else if ("end".equals(key)) {
                meta.end = parseLong(value);
                meta.hasEnd = true;
            }
        }
        return meta;
    }

    /**
     * 行时长换算（原包 jl7.h 词极值修首尾＋qf8→LyricLine 的 max(尾−首, 0)）：
     * 词非空时——行首为 0、或首词始落在 (0, 行首) 内，行首改取首词始；
     * 行尾为 0、或末词尾越过行尾，行尾改取末词尾；时长＝max(尾−首, 0)。
     * 咱家词偏移相对行首，绝对值＝行首＋偏移（偏移恒 ≥0，故首词始不早于行首，
     * 行首修正支只在行首为 0 时可达）。end＝0 表示源未给行尾（普通 LRC 只有行首）。
     */
    private static long lineDurationMs(long begin, long end, List<LyricsWord> words) {
        long start = begin;
        long finish = end;
        if (words != null && !words.isEmpty()) {
            long minWordStart = Long.MAX_VALUE;
            long maxWordEnd = Long.MIN_VALUE;
            for (LyricsWord word : words) {
                minWordStart = Math.min(minWordStart, begin + word.getStartOffsetMs());
                maxWordEnd = Math.max(maxWordEnd, begin + word.getEndOffsetMs());
            }
            if (begin == 0 || (minWordStart > 0 && minWordStart < begin)) start = minWordStart;
            if (end == 0 || maxWordEnd > end) finish = maxWordEnd;
        }
        return Math.max(finish - start, 0);
    }

    /** 定时行构造：LRC 源只给行首（行尾＝0），时长全靠词极值支（无词行恒 0）。 */
    private static LyricsLine timedLine(long time, Content content) {
        return timedLine(time, content, false, 0);
    }

    /** 边车带 end 时（TTML 路）：生产侧已用全词池（含伴唱词）做完 jl7.h 修正，
     * 行首即修正后行首、end 即修正后行尾，时长直取 max(尾−首, 0)（原包 qf8→LyricLine 口径），
     * 不再用本行子集词池二次修正。 */
    private static LyricsLine timedLine(long time, Content content, boolean hasEnd, long end) {
        LyricsLine line = new LyricsLine(time, content.text, content.words);
        line.setDurationMs(hasEnd ? Math.max(end - time, 0) : lineDurationMs(time, 0, content.words));
        return line;
    }

    private static void applyMeta(LyricsLine line, Meta meta) {
        if (line == null || meta == null) return;
        line.setSongPart(meta.songPart);
        line.setAgentName(meta.agent);
        line.setBG(meta.bg);
        line.setDuet(meta.duet);
    }

    public static List<LyricsLine> parseTimed(String text) {
        List<LyricsLine> lines = new ArrayList<>();
        if (TextUtils.isEmpty(text)) return lines;
        Meta pending = null;
        for (String raw : text.replace("\r", "").split("\n")) {
            String trimmed = raw.trim();
            if (trimmed.startsWith(META_PREFIX)) {
                pending = parseMetaLine(trimmed);
                continue;
            }
            Matcher matcher = TIME.matcher(raw);
            List<Mark> marks = new ArrayList<>();
            while (matcher.find()) {
                marks.add(new Mark(parseTime(matcher), matcher.start(), matcher.end()));
            }
            if (marks.isEmpty()) {
                pending = null;
                continue;
            }
            int before = lines.size();
            addLine(lines, raw, marks, pending == null ? "" : pending.songPart,
                    pending != null && pending.hasEnd, pending == null ? 0 : pending.end);
            if (pending != null) {
                for (int i = before; i < lines.size(); i++) applyMeta(lines.get(i), pending);
                pending = null;
            }
        }
        lines.sort(Comparator.comparingLong(LyricsLine::getTimeMs));
        return compact(lines);
    }

    /**
     * 逐字歌词统一入口（只做加法，parseTimed 旧行为不变）：
     * QRC / YRC / KRC 这类「[绝对毫秒,时长] 行头」格式走括号/尖括号逐词解析，
     * 词时间一律换成相对行首的偏移；其余文本（普通 LRC、lxlyric 的
     * [mm:ss.xx]&lt;off,dur&gt; 形态等）原样走 parseTimed。
     * 入参若是原始 QRC XML（带 LyricContent 包裹），先解出内容再解析。
     */
    public static List<LyricsLine> parseWordLyric(String text) {
        List<LyricsLine> lines = new ArrayList<>();
        if (TextUtils.isEmpty(text)) return lines;
        String content = extractLyricContent(text);
        boolean bracket = false;
        for (String raw : content.replace("\r", "").split("\n")) {
            if (BRACKET_LINE.matcher(raw.trim()).matches()) {
                bracket = true;
                break;
            }
        }
        if (!bracket) {
            List<LyricsLine> timed = parseTimed(content);
            if (!timed.isEmpty()) return synthesizeWholeLineWords(mergeSameTimeContinuation(timed));
            // 无任何定时行但有纯文本歌词：按无时间轴整行词出（空态只许真无词时出现）
            return parsePlainFallback(content);
        }
        Meta pending = null;
        for (String raw : content.replace("\r", "").split("\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            if (line.startsWith(META_PREFIX)) {
                pending = parseMetaLine(line);
                continue;
            }
            Matcher lineMatcher = BRACKET_LINE.matcher(line);
            if (!lineMatcher.matches()) {
                // 混排的普通 LRC 行按老路解析，不丢行
                lines.addAll(parseTimed(line));
                pending = null;
                continue;
            }
            long lineStart = parseLong(lineMatcher.group(1));
            // 行头第二元即源给的行时长（[行首,时长]），行尾＝行首＋时长
            long lineEnd = lineStart + parseLong(lineMatcher.group(2));
            String rest = lineMatcher.group(3) == null ? "" : lineMatcher.group(3);
            List<LyricsWord> words = new ArrayList<>();
            StringBuilder textBuilder = new StringBuilder();
            parseBracketWords(rest, lineStart, words, textBuilder);
            String lineText = textBuilder.toString().trim();
            if (words.isEmpty()) {
                // 逐字标记损坏/不可识别（一对括号里没逗号等）：剥掉标记残渣按整行词收，
                // 不许把带定时头的正文行整行吞掉或带着标记垃圾上屏。
                // 只剥时间标记形状（见 stripWordMarkers），正文里的括号内容不许动
                String salvaged = stripWordMarkers(rest).trim();
                if (!salvaged.isEmpty()) lineText = salvaged;
            }
            if (lineText.isEmpty()) {
                pending = null;
                continue;
            }
            // M-05 收窄：带 songPart 的行不丢制作标签规则。
            if ((pending == null || pending.songPart.isEmpty()) && shouldDropCreditLine(lineText)) {
                pending = null;
                continue;
            }
            LyricsLine created = new LyricsLine(lineStart, lineText, words);
            created.setDurationMs(lineDurationMs(lineStart, lineEnd, words));
            applyMeta(created, pending);
            pending = null;
            lines.add(created);
        }
        lines.sort(Comparator.comparingLong(LyricsLine::getTimeMs));
        List<LyricsLine> result = compact(lines);
        if (!result.isEmpty()) return synthesizeWholeLineWords(result);
        // 逐字支路整体产 0 行：同文本再走 plain 定时行解析，仍无定时行再按纯文本整行出
        List<LyricsLine> timed = parseTimed(content);
        if (!timed.isEmpty()) return synthesizeWholeLineWords(mergeSameTimeContinuation(timed));
        return parsePlainFallback(content);
    }

    /**
     * 同戳续行直带（原包 jk4.s，jk4.java:916/:1009-1024）：同一 LRC 串内，
     * 与上一行 timeMs 完全相等的续行不新建行——第二行直写上一行
     * translation、第三行直写 romanization，第四行起才新建行。这是
     * 「一行原文＋同戳译文行＋同戳音译行」合并串（网易合并格式等）的
     * 原包收法；旧形把续行当独立正文行上屏、译文另走最近邻对齐，
     * 漂移超 2000ms 时整行译文落空。只对无词行生效：带词的同戳行是
     * 对唱/伴唱组（同刻组语义），不许折。parseTimed 的多标签行与
     * TTML 转换行（带词）天然不进本支。
     */
    private static List<LyricsLine> mergeSameTimeContinuation(List<LyricsLine> lines) {
        List<LyricsLine> output = new ArrayList<>();
        LyricsLine lastKept = null;
        boolean changed = false;
        for (LyricsLine line : lines) {
            if (lastKept != null && !line.hasWords() && !lastKept.hasWords()
                    && line.getTimeMs() == lastKept.getTimeMs() && !line.getText().isEmpty()) {
                if (lastKept.getTranslation() == null) {
                    lastKept.setTranslation(line.getText());
                    changed = true;
                    continue;
                }
                if (lastKept.getRomanization() == null) {
                    lastKept.setRomanization(line.getText());
                    changed = true;
                    continue;
                }
            }
            output.add(line);
            lastKept = line;
        }
        return changed ? output : lines;
    }

    /**
     * 整行词合成（原包 jk4.q 后处理，jk4.java:696-697）：全表任一行带词时，
     * 无词但有文本的行补一只整行词——始＝行首、尾＝max(行首+1,
     * (下一行行首，无下一行取行首+4000)−80)；咱家词为相对偏移形
     * （始偏移 0、时长＝尾−行首）。旧形无此合成：混排表里无词行在逐字
     * 席位只能整行瞬显、与原包整行扫光形态不符。q() 对所有解析支一律
     * 后处理，本壳在 parseWordLyric 的定时返回点同位接入（parseTimed
     * 本体不动，视频侧口径不跟着变）。
     */
    private static List<LyricsLine> synthesizeWholeLineWords(List<LyricsLine> lines) {
        boolean anyWords = false;
        for (LyricsLine line : lines) {
            if (line.hasWords()) {
                anyWords = true;
                break;
            }
        }
        if (!anyWords) return lines;
        List<LyricsLine> output = new ArrayList<>(lines.size());
        boolean changed = false;
        for (int i = 0; i < lines.size(); i++) {
            LyricsLine line = lines.get(i);
            if (!line.hasWords() && !line.getText().isEmpty()) {
                long start = line.getTimeMs();
                long next = i + 1 < lines.size() ? lines.get(i + 1).getTimeMs() : start + 4000;
                long end = Math.max(start + 1, next - 80);
                List<LyricsWord> words = new ArrayList<>();
                words.add(new LyricsWord(0, end - start, line.getText()));
                output.add(copyLineWithWords(line, words));
                changed = true;
            } else {
                output.add(line);
            }
        }
        return changed ? output : lines;
    }

    /** 词表替换用整行拷贝（LyricsLine.words 为终态字段，只能重建）：其余字段逐个搬，不许丢。 */
    private static LyricsLine copyLineWithWords(LyricsLine line, List<LyricsWord> words) {
        LyricsLine copy = new LyricsLine(line.getTimeMs(), line.getText(), words);
        copy.setDurationMs(line.getDurationMs());
        copy.setSongPart(line.getSongPart());
        copy.setAgentName(line.getAgentName());
        copy.setBG(line.isBG());
        copy.setDuet(line.isDuet());
        copy.setTranslation(line.getTranslation());
        copy.setRomanization(line.getRomanization());
        copy.setTranslationWords(line.getTranslationWords());
        copy.setRomanizationWords(line.getRomanizationWords());
        return copy;
    }

    /**
     * 五槽整包解析（原包 jk4.r 分发同式：r() 的返回行表就是胜出支的行表，
     * 不是永远解析 lrc 槽）：TTML 门（与 LyricFormatDetect ① 同判据）过后
     * 转增强 LRC 解析；yrc 槽逐字解析任一行带词即以 yrc 行表为正文
     * （jk4.z 同式）、klyric 槽同理；余支解析 lrc 槽。行表为空时照
     * sq4.w PLAIN 尾支取三槽首个非空白串成行。旧形结算点恒解析 rawLrc：
     * detect 认出的 YRC/KLYRIC 格式，正文却来自 lrc 行级串——徽标与
     * 正文两张皮、逐字整支进不来，本轮照 r() 分发改掉。判据与
     * LyricFormatDetect.detect 同源（槽解析任一行带词），两处不许漂移。
     */
    public static List<LyricsLine> parseBundle(String rawLrc, String yrc, String klyric) {
        return parseBundle(rawLrc, yrc, klyric, false);
    }

    /**
     * 带 LRC 先行旗的整包解析（jk4.r 末参 z2 支，smali cond_31–cond_92）：
     * plainLrcFirst 真时，TTML 门之后、yrc/klyric 之前多一支——lrc 槽
     * 非空白、trim 后不以 "<?xml"/"<tt " 起头、三判据（¬l 纯文本／¬m 十六
     * 进制密文／¬i Base64 密文）全过，即以 lrc 槽为正文先行（jk4.t 支）；
     * t 解析为空落回常序（与 r() 落 cond_92 同）。旗的来源（2026-11-28
     * 收尾批定性）：原包 x() 末参在播放加载路（PlayerViewModel.loadLyrics
     * →toLyricPriority→ha→sq4.w）恒为 aq4==LINE_BY_LINE，即用户歌词优先
     * 级设置；咱家同设置 MusicStore.getLyricPriority，结算点以
     * lineByLine 传旗（detect 与本函数同旗）。t 的非空判定照
     * LyricFormatDetect ② 的既定等价用 parseTimed，返回行表照本函数
     * 其余支同式走 parseWordLyric（与常序尾支解析同一槽、同一解析器，
     * 本旗只改分发序、不改行形）。
     */
    public static List<LyricsLine> parseBundle(String rawLrc, String yrc, String klyric, boolean plainLrcFirst) {
        if (!TextUtils.isEmpty(rawLrc)) {
            String trimmed = rawLrc.trim();
            if (trimmed.startsWith("<?xml") || rawLrc.contains("<tt ")) {
                String enhanced = TtmlClient.toEnhancedLrc(rawLrc);
                if (!enhanced.isEmpty()) return parseWordLyric(enhanced);
            }
        }
        if (plainLrcFirst && !TextUtils.isEmpty(rawLrc) && !rawLrc.trim().isEmpty()) {
            String trimmed = rawLrc.trim();
            if (!trimmed.startsWith("<?xml") && !trimmed.startsWith("<tt ")
                    && !isPlainTextLyric(rawLrc) && !isHexCipherText(rawLrc) && !isBase64CipherText(rawLrc)) {
                if (!parseTimed(rawLrc).isEmpty()) return parseWordLyric(rawLrc);
            }
        }
        if (!TextUtils.isEmpty(yrc)) {
            List<LyricsLine> fromYrc = parseWordLyric(yrc);
            if (hasAnyWords(fromYrc)) return fromYrc;
        }
        if (!TextUtils.isEmpty(klyric)) {
            List<LyricsLine> fromKlyric = parseWordLyric(klyric);
            if (hasAnyWords(fromKlyric)) return fromKlyric;
        }
        List<LyricsLine> main = parseWordLyric(rawLrc);
        if (!main.isEmpty()) return main;
        String candidate = firstNonBlank(rawLrc, yrc, klyric);
        if (candidate != null && candidate != rawLrc) return parseWordLyric(candidate);
        return main;
    }

    /**
     * jk4.l 纯文本判据（真＝无时间轴纯文本）：与 LyricFormatDetect.isPlainText
     * 同式，两处不许漂移。空白假；trim 后以 "<?xml"/"<tt "/"[format:yrc]"/
     * "[format:qrc]" 起头假；m/i 任一真假；三只时间形正则任一 find 到假；
     * 余下逐行（trim 后非空行）有一行不全匹配 FMT_B 元数据行式才真。
     */
    private static boolean isPlainTextLyric(String s) {
        if (s == null || s.trim().isEmpty()) return false;
        String trimmed = s.trim();
        if (trimmed.startsWith("<?xml") || trimmed.startsWith("<tt ")) return false;
        if (trimmed.startsWith("[format:yrc]") || trimmed.startsWith("[format:qrc]")) return false;
        if (isHexCipherText(s)) return false;
        if (isBase64CipherText(s)) return false;
        if (FMT_L_TIME.matcher(s).find()) return false;
        if (FMT_L_BRACKET.matcher(s).find()) return false;
        if (FMT_L_ANGLE.matcher(s).find()) return false;
        for (String raw : s.split("\n")) {
            String line = raw.trim();
            if (!line.isEmpty() && !FMT_B.matcher(line).matches()) return true;
        }
        return false;
    }

    /**
     * jk4.m 十六进制密文判据：取前 200 字 trim 后，含 FMT_A／BRACKET_LINE
     * 任一形（find）即假；全字符 ∈[0-9A-Fa-f] 且长度 >100 才真。
     * 与 LyricFormatDetect.isHexCipher 同式，两处不许漂移。
     */
    private static boolean isHexCipherText(String s) {
        String head = (s.length() > 200 ? s.substring(0, 200) : s).trim();
        if (FMT_A.matcher(head).find()) return false;
        if (BRACKET_LINE.matcher(head).find()) return false;
        for (int i = 0; i < head.length(); i++) {
            char c = head.charAt(i);
            if (!((c >= '0' && c <= '9') || (c >= 'A' && c <= 'F') || (c >= 'a' && c <= 'f'))) return false;
        }
        return head.length() > 100;
    }

    /**
     * jk4.i Base64 密文判据：取前 200 字 trim 后，含 FMT_A／BRACKET_LINE
     * 任一形（find）即假；m（对全串）真亦假；全字符 ∈[A-Za-z0-9+/=] 且
     * 长度 >50 才真。与 LyricFormatDetect.isBase64Cipher 同式，两处不许漂移。
     */
    private static boolean isBase64CipherText(String s) {
        String head = (s.length() > 200 ? s.substring(0, 200) : s).trim();
        if (FMT_A.matcher(head).find()) return false;
        if (BRACKET_LINE.matcher(head).find()) return false;
        if (isHexCipherText(s)) return false;
        for (int i = 0; i < head.length(); i++) {
            char c = head.charAt(i);
            if (!((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')
                    || c == '+' || c == '/' || c == '=')) return false;
        }
        return head.length() > 50;
    }

    private static boolean hasAnyWords(List<LyricsLine> lines) {
        if (lines == null) return false;
        for (LyricsLine line : lines) {
            if (line != null && line.hasWords()) return true;
        }
        return false;
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (!TextUtils.isEmpty(value) && !value.trim().isEmpty()) return value;
        }
        return null;
    }

    /**
     * 只剥逐字时间标记本身：括号标记 (偏移,时长[,标志]) 与尖括号时间戳
     * &lt;mm:ss.xx&gt;/&lt;偏移,时长&gt;。正文里的括号/尖括号内容（如和声段
     * (oh oh)、注记）是歌词的一部分，不许整段剥掉——此前两处都用
     * \([^)]*\) 与 &lt;[^&gt;]*&gt; 整段删，纯文本歌词的括号内容会被吃掉。
     */
    private static String stripWordMarkers(String s) {
        return s.replaceAll("\\(\\d+\\s*,\\s*\\d+(\\s*,\\s*\\d+)?\\)", "")
                .replaceAll("<\\d[^>]*>", "");
    }

    /**
     * 无时间轴纯文本回落（GZ untimed 口径：显示、但不滚动、不均分）：
     * 每行 timeMs 一律 0（不是按 5 秒均分的假时间）；findLine 见首末时间相同即判无当前行（-1），
     * 歌词视图只作静态浏览（手滑可看、松手不回锚到假行）。旧实现经 parsePlain(cleaned, 0) 按 5000ms
     * 步进造假时间，等于给无时间轴文本编了滚动节奏——本轮改掉，视频侧 LyricsResult 的 parsePlain
     * （带真实时长均分）不动，不属音乐链。
     * 行过滤与旧 parsePlain 口径一致：空行、首尾方括号标签行、元数据行、制作行一律丢。
     */
    private static List<LyricsLine> parsePlainFallback(String content) {
        List<LyricsLine> lines = new ArrayList<>();
        if (TextUtils.isEmpty(content)) return lines;
        for (String raw : content.replace("\r", "").split("\n")) {
            String line = stripWordMarkers(raw.trim()
                    .replaceAll("^\\[\\d+,\\d+]", ""))
                    .trim();
            if (line.isEmpty()) continue;
            if (line.startsWith("[") && line.endsWith("]")) continue;
            if (line.startsWith(META_PREFIX)) continue;
            if (shouldDropCreditLine(line)) continue;
            lines.add(new LyricsLine(0, line));
        }
        return lines;
    }

    /** 无时间轴判定（GZ rememberFrameLyricIndex 口径）：2 行以上且首末行时间相同＝无时间变化＝无当前行 */
    public static boolean isUntimed(List<LyricsLine> lines) {
        return lines != null && lines.size() >= 2
                && lines.get(0).getTimeMs() == lines.get(lines.size() - 1).getTimeMs();
    }

    /** 括号行词的原始三元（归一前）：kind 0＝词前括号（YRC/KLYRIC）、1＝词后括号（QRC）、2＝尖括号（KRC）。 */
    private static class RawWord {
        final int kind;
        final long start;
        final long duration;
        final String text;

        RawWord(int kind, long start, long duration, String text) {
            this.kind = kind;
            this.start = start;
            this.duration = duration;
            this.text = text;
        }
    }

    /**
     * 一行 [start,dur] 后的词序列，三种词时间形态混扫：
     * QRC 词在括号前「词(abs,dur)」、YRC 括号在词前「(值,时长,0)词」、
     * KRC 尖括号在词前「&lt;相对off,dur,0&gt;词」（off 本就是相对行首，不再减行首）。
     * 词前括号的值相对/绝对两形并存（原包 jk4.z 存原值、jk4.q 后处理归一，
     * jk4.java:703-722）：先按原值收词，整行收完再归一——词按始排序，
     * 末词尾 ≤ 行首判相对（全体加行首）、否则绝对；随后逐词单调钳制
     * （start＝max(max(start,0), 前词尾)、end＝max(end, start+1)）。
     * 旧形在扫描点直接减行首并钳 0：相对形数据（网易 YRC 本形）整行词
     * 偏移被钳成全 0、逐字扫光全挤在行首——本轮照 q() 改掉。QRC 词后
     * 括号恒绝对、KRC 尖括号恒相对，各按本形换算、不进归一判据。
     */
    private static void parseBracketWords(String rest, long lineStart, List<LyricsWord> words, StringBuilder textBuilder) {
        List<RawWord> raw = new ArrayList<>();
        int i = 0;
        int length = rest.length();
        while (i < length) {
            char c = rest.charAt(i);
            if (c == '(') {
                Matcher m = PAREN_TIME.matcher(rest);
                m.region(i, length);
                if (!m.lookingAt()) {
                    i++;
                    continue;
                }
                long start = parseLong(m.group(1));
                long duration = Math.max(0, parseLong(m.group(2)));
                int wordStart = m.end();
                int wordEnd = nextTokenStart(rest, wordStart);
                String word = rest.substring(wordStart, wordEnd);
                if (!word.isEmpty()) {
                    raw.add(new RawWord(0, start, duration, word));
                    textBuilder.append(word);
                }
                i = wordEnd;
            } else if (c == '<') {
                Matcher m = ANGLE_TIME.matcher(rest);
                m.region(i, length);
                if (!m.lookingAt()) {
                    i++;
                    continue;
                }
                long offset = Math.max(0, parseLong(m.group(1)));
                long duration = Math.max(0, parseLong(m.group(2)));
                int wordStart = m.end();
                int wordEnd = nextTokenStart(rest, wordStart);
                String word = rest.substring(wordStart, wordEnd);
                if (!word.isEmpty()) {
                    raw.add(new RawWord(2, offset, duration, word));
                    textBuilder.append(word);
                }
                i = wordEnd;
            } else {
                int paren = rest.indexOf('(', i);
                int angle = rest.indexOf('<', i);
                int token = paren < 0 ? angle : (angle < 0 ? paren : Math.min(paren, angle));
                if (token < 0) {
                    // 行尾无时间标记的裸文本：只进整行文本，不造词
                    textBuilder.append(rest.substring(i));
                    break;
                }
                if (token != paren) {
                    // 下一个 token 是尖括号（KRC 式），中间文本无归属时间，只进整行文本
                    textBuilder.append(rest, i, token);
                    i = token;
                    continue;
                }
                String word = rest.substring(i, token);
                Matcher m = PAREN_TIME.matcher(rest);
                m.region(token, length);
                if (!m.lookingAt()) {
                    textBuilder.append(word);
                    i = token + 1;
                    continue;
                }
                long start = parseLong(m.group(1));
                long duration = Math.max(0, parseLong(m.group(2)));
                if (!word.isEmpty()) {
                    raw.add(new RawWord(1, start, duration, word));
                    textBuilder.append(word);
                }
                i = m.end();
            }
        }
        buildBracketWords(raw, lineStart, words);
    }

    /** 收完一行词后的换算：整行全是词前括号形才走 jk4.q 归一，混形逐词按本形换算（保持扫描序）。 */
    private static void buildBracketWords(List<RawWord> raw, long lineStart, List<LyricsWord> out) {
        if (raw.isEmpty()) return;
        boolean allParen = true;
        for (RawWord word : raw) {
            if (word.kind != 0) {
                allParen = false;
                break;
            }
        }
        if (!allParen) {
            for (RawWord word : raw) {
                long offset = word.kind == 2
                        ? Math.max(0, word.start)
                        : Math.max(0, word.start - lineStart);
                out.add(new LyricsWord(offset, word.duration, word.text));
            }
            return;
        }
        List<RawWord> sorted = new ArrayList<>(raw);
        sorted.sort(Comparator.comparingLong(word -> word.start));
        RawWord last = sorted.get(sorted.size() - 1);
        boolean relative = last.start + last.duration <= lineStart;
        // 单调钳的 prevEnd 初值＝行首（原包 jk4.q 同式：钳制游标以行首起步，
        // 首词 start 钳到 ≥lineTimeMs）——初值 0 时绝对形首词早于行首的脏
        // 数据会出负偏移，原包出 0（2026-11-28 复核收尾）。
        long prevEnd = lineStart;
        for (RawWord word : sorted) {
            long absStart = relative ? lineStart + word.start : word.start;
            long absEnd = absStart + word.duration;
            absStart = Math.max(Math.max(absStart, 0), prevEnd);
            absEnd = Math.max(absEnd, absStart + 1);
            prevEnd = absEnd;
            out.add(new LyricsWord(absStart - lineStart, absEnd - absStart, word.text));
        }
    }

    private static int nextTokenStart(String rest, int from) {
        int paren = rest.indexOf('(', from);
        int angle = rest.indexOf('<', from);
        if (paren < 0) return angle < 0 ? rest.length() : angle;
        if (angle < 0) return paren;
        return Math.min(paren, angle);
    }

    /** 原始 QRC XML 解包：取出 LyricContent 属性内容并解 XML 转义；非 XML 入参原样返回 */
    private static String extractLyricContent(String qrc) {
        if (TextUtils.isEmpty(qrc) || !qrc.contains("LyricContent")) return qrc == null ? "" : qrc;
        Matcher greedy = Pattern.compile("LyricContent\\s*=\\s*\"([\\s\\S]*)\"\\s*/?>").matcher(qrc);
        if (greedy.find() && !Pattern.compile("\\s+\\w+\\s*=\\s*\"").matcher(greedy.group(1)).find()) return decodeXmlEntities(greedy.group(1));
        Matcher normal = Pattern.compile("LyricContent\\s*=\\s*\"([^\"]*)\"").matcher(qrc);
        return decodeXmlEntities(normal.find() ? normal.group(1) : qrc);
    }

    private static String decodeXmlEntities(String text) {
        return (text == null ? "" : text)
                .replace("&quot;", "\"")
                .replace("&apos;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&amp;", "&");
    }

    public static List<LyricsLine> parsePlain(String text, long durationMs) {
        List<String> texts = new ArrayList<>();
        if (!TextUtils.isEmpty(text)) {
            for (String raw : text.replace("\r", "").split("\n")) {
                String line = raw.trim();
                if (line.isEmpty() || line.startsWith("[") && line.endsWith("]")) continue;
                if (line.startsWith(META_PREFIX)) continue;
                if (shouldDropCreditLine(line)) continue;
                texts.add(line);
            }
        }
        List<LyricsLine> lines = new ArrayList<>();
        if (texts.isEmpty()) return lines;
        long step = durationMs > 0 ? Math.max(3000, durationMs / Math.max(1, texts.size())) : 5000;
        for (int i = 0; i < texts.size(); i++) lines.add(new LyricsLine(i * step, texts.get(i)));
        return lines;
    }

    public static int findLine(List<LyricsLine> lines, long positionMs) {
        if (lines == null || lines.isEmpty()) return -1;
        // 无时间轴不推进当前行（见 isUntimed）：不许按假时间指到末行
        if (isUntimed(lines)) return -1;
        int low = 0;
        int high = lines.size() - 1;
        int result = 0;
        while (low <= high) {
            int mid = (low + high) >>> 1;
            if (lines.get(mid).getTimeMs() <= positionMs) {
                result = mid;
                low = mid + 1;
            } else {
                high = mid - 1;
            }
        }
        return result;
    }

    public static List<LyricsLine> filterMetadataLines(List<LyricsLine> lines, String title, String artist) {
        if (lines == null || lines.isEmpty()) return lines;
        List<LyricsLine> output = new ArrayList<>();
        boolean changed = false;
        for (int i = 0; i < lines.size(); i++) {
            LyricsLine line = lines.get(i);
            // M-05 收窄：带 songPart 的行豁免前 4 行身份行丢弃规则。
            // 时刻界照原包 jk4.j 本体（jk4.java:512：行起 ≤1000ms 且文本
            // 同含歌名与歌手才丢）：旧界 10_000ms 比原包宽一个量级，
            // 1–10 秒窗内含歌名歌手的真歌词行会被误杀（2026-11-28 歌词
            // 整套修复按 j() 收回 1000ms；前 4 行与 songPart 豁免是咱家
            // 既有收窄、只缩不扩，保留）。
            if (i < 4 && line.getTimeMs() <= 1_000 && line.getSongPart().isEmpty()
                    && shouldDropIdentityLine(line.getText(), title, artist)) {
                changed = true;
                continue;
            }
            output.add(line);
        }
        return changed ? output : lines;
    }

    private static long parseTime(Matcher matcher) {
        // group1/2 = [mm:ss] 的分/秒；group3 = 纯秒 [ss] 的秒；group4 = 两种写法共用的小数段
        long minute = 0;
        long second;
        if (matcher.group(1) != null) {
            minute = parseLong(matcher.group(1));
            second = parseLong(matcher.group(2));
        } else {
            second = parseLong(matcher.group(3));
        }
        String fraction = matcher.group(4);
        long millis = 0;
        if (!TextUtils.isEmpty(fraction)) {
            if (fraction.length() == 1) millis = parseLong(fraction) * 100;
            else if (fraction.length() == 2) millis = parseLong(fraction) * 10;
            else millis = parseLong(fraction.substring(0, 3));
        }
        return minute * 60_000 + second * 1000 + millis;
    }

    private static long parseLong(String value) {
        try {
            return Long.parseLong(value);
        } catch (Exception e) {
            return 0;
        }
    }

    private static void addLine(List<LyricsLine> lines, String raw, List<Mark> marks, String songPart, boolean hasEnd, long end) {
        boolean hasPart = songPart != null && !songPart.isEmpty();
        if (isPrefixTimed(raw, marks)) {
            Content content = parseContent(raw.substring(marks.get(marks.size() - 1).end));
            if (content.text.isEmpty()) return;
            // M-05 收窄：带 songPart 的段落标签行不丢（即使形似制作标签）。
            if (!hasPart && shouldDropCreditLine(content.text)) return;
            for (Mark mark : marks) lines.add(timedLine(mark.time, content, hasEnd, end));
            return;
        }
        List<Long> pending = new ArrayList<>();
        for (int i = 0; i < marks.size(); i++) {
            Mark mark = marks.get(i);
            int next = i + 1 < marks.size() ? marks.get(i + 1).start : raw.length();
            Content content = parseContent(raw.substring(mark.end, next));
            pending.add(mark.time);
            if (content.text.isEmpty()) continue;
            if (!hasPart && shouldDropCreditLine(content.text)) {
                pending.clear();
                continue;
            }
            for (long time : pending) lines.add(timedLine(time, content, hasEnd, end));
            pending.clear();
        }
    }

    private static boolean isPrefixTimed(String raw, List<Mark> marks) {
        int cursor = 0;
        for (Mark mark : marks) {
            if (!raw.substring(cursor, mark.start).trim().isEmpty()) return false;
            cursor = mark.end;
        }
        return true;
    }

    private static String cleanLyric(String text) {
        return WORD_TIME.matcher(text == null ? "" : text).replaceAll("").replace("\\n", "\n").trim();
    }

    private static Content parseContent(String raw) {
        String source = raw == null ? "" : raw;
        List<LyricsWord> words = parseWords(source);
        return new Content(cleanLyric(source), words);
    }

    private static List<LyricsWord> parseWords(String raw) {
        List<LyricsWord> words = new ArrayList<>();
        Matcher matcher = WORD_TOKEN.matcher(raw == null ? "" : raw);
        while (matcher.find()) {
            String text = matcher.group(3);
            if (TextUtils.isEmpty(text)) continue;
            words.add(new LyricsWord(parseLong(matcher.group(1)), parseLong(matcher.group(2)), text));
        }
        return words;
    }

    private static List<LyricsLine> compact(List<LyricsLine> input) {
        List<LyricsLine> output = new ArrayList<>();
        String last = null;
        long lastTime = -1;
        for (LyricsLine line : input) {
            if (line.getText().equals(last) && line.getTimeMs() == lastTime && sameWords(line, output) && sameMeta(line, output)) continue;
            output.add(line);
            last = line.getText();
            lastTime = line.getTimeMs();
        }
        return output;
    }

    private static boolean sameWords(LyricsLine line, List<LyricsLine> output) {
        return !output.isEmpty() && line.getWords().equals(output.get(output.size() - 1).getWords());
    }

    /** 去重不许把主行与同文本同时间的伴唱／段落行合并（M-03／M-05）。 */
    private static boolean sameMeta(LyricsLine line, List<LyricsLine> output) {
        if (output.isEmpty()) return false;
        LyricsLine prev = output.get(output.size() - 1);
        return line.isBG() == prev.isBG() && line.isDuet() == prev.isDuet()
                && line.getSongPart().equals(prev.getSongPart()) && line.getAgentName().equals(prev.getAgentName());
    }

    private static void collectAuxLines(List<AuxLine> output, String text) {
        if (TextUtils.isEmpty(text)) return;
        for (String raw : text.replace("\r", "").split("\n")) {
            List<Mark> marks = new ArrayList<>();
            Matcher matcher = TIME.matcher(raw);
            while (matcher.find()) marks.add(new Mark(parseTime(matcher), matcher.start(), matcher.end()));
            if (marks.isEmpty()) continue;
            Content content = parseContent(raw.substring(marks.get(marks.size() - 1).end));
            if (content.text.isEmpty()) continue;
            if (shouldDropCreditLine(content.text)) continue;
            for (Mark mark : marks) output.add(new AuxLine(mark.time, content.text));
        }
    }

    private static long firstTime(String raw) {
        Matcher matcher = TIME.matcher(raw == null ? "" : raw);
        return matcher.find() ? parseTime(matcher) : -1;
    }

    private static String findAuxLine(String raw, long time, List<AuxLine> auxLines, Set<Integer> used) {
        List<String> texts = new ArrayList<>();
        String primary = LyricsMatcher.normalize(cleanTimedLyric(raw));
        for (int i = 0; i < auxLines.size(); i++) {
            if (used.contains(i)) continue;
            AuxLine line = auxLines.get(i);
            long delta = Math.abs(line.time - time);
            if (delta > AUX_TOLERANCE_MS) continue;
            if (LyricsMatcher.normalize(line.text).equals(primary)) {
                used.add(i);
                continue;
            }
            if (!containsNormalized(texts, line.text)) texts.add(line.text);
            used.add(i);
        }
        return TextUtils.join(" / ", texts);
    }

    private static boolean containsNormalized(List<String> texts, String text) {
        String target = LyricsMatcher.normalize(text);
        for (String item : texts) if (LyricsMatcher.normalize(item).equals(target)) return true;
        return false;
    }

    private static String cleanTimedLyric(String text) {
        return cleanLyric(TIME.matcher(text == null ? "" : text).replaceAll(""));
    }

    private static boolean shouldDropCreditLine(String text) {
        String value = text == null ? "" : text.trim();
        if (value.isEmpty()) return false;
        int index = firstCreditDelimiter(value);
        if (index <= 0 || index > 24) return false;
        String label = normalizeCreditLabel(value.substring(0, index));
        if (label.isEmpty()) return false;
        return isBlockedCreditLabel(label);
    }

    private static boolean shouldDropIdentityLine(String text, String title, String artist) {
        String value = LyricsMatcher.normalize(text);
        String song = LyricsMatcher.normalize(title);
        String singer = LyricsMatcher.normalize(artist);
        if (value.isEmpty() || song.isEmpty() || singer.isEmpty()) return false;
        return value.contains(song) && value.contains(singer);
    }

    private static int firstCreditDelimiter(String text) {
        int colon = text.indexOf(':');
        int full = text.indexOf('：');
        if (colon < 0) return full;
        if (full < 0) return colon;
        return Math.min(colon, full);
    }

    private static String normalizeCreditLabel(String label) {
        return label.replaceAll("[\\s　\\[\\]【】()（）《》〈〉「」『』·•_\\-/|｜]+", "").toLowerCase();
    }

    private static boolean isBlockedCreditLabel(String label) {
        for (String item : CREDIT_BLOCKED_LABELS) if (label.equals(item) || label.contains(item)) return true;
        return false;
    }

}
