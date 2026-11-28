package com.fongmi.android.tv.utils;

import android.app.ActivityManager;
import android.app.Application;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.os.Build;

import androidx.annotation.RequiresApi;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 上次崩溃真栈取证（诊断件，2026-11-27 为「设置页切磨砂/素白闪退」补）：
 * PreviousProcessExitLogger 只落死因摘要，真栈一直没人取。本件冷启动时把系统
 * 保存的最近一条主进程崩溃（REASON_CRASH）的完整栈读出，落 App 私有文件
 * previous_crash_trace.txt（覆盖写），设置页「上次退出」行点开可看全文。
 * 皮肤切换标记 skin_switch_pending：UiSettingsActivity.setSkin 落盘前写（目标皮
 * ＋时间戳）、本页 onResume 正常回到时清；冷启动时标记若还在且时间不晚于该次
 * 崩溃，把「上次退出前有未完成的皮肤切换：目标 X」拼进栈文件头部并消费标记。
 * 诊断全程自守：每个入口异常全吞，诊断自身不许成为新崩源；不参与任何业务逻辑。
 */
public final class PreviousCrashTrace {

    private static final String TRACE_FILE = "previous_crash_trace.txt";
    private static final String MARKER_FILE = "skin_switch_pending";
    /** 取回记录上限：与 PreviousProcessExitLogger 同口径，多取才够筛主进程。 */
    private static final int MAX_FETCH = 16;
    /** 栈文本落盘上限：防异常大的系统 trace 撑爆私有文件，超限截断并注明。 */
    private static final int MAX_TRACE_BYTES = 1024 * 1024;

    private PreviousCrashTrace() {
    }

    // ================= 冷启动捕获 =================

    /** App 冷启动早期调用（紧挨 PreviousProcessExitLogger.log 的调用点）。API<30 静默不做。 */
    public static void capture(Context context) {
        try {
            if (context == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return;
            Context app = context.getApplicationContext();
            Task.execute(() -> {
                try {
                    captureApi30(app);
                } catch (Throwable ignored) {
                    // 诊断自守：取证失败只丢本次证据，不许影响启动链。
                }
            });
        } catch (Throwable ignored) {
            // 诊断自守：同上。
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private static void captureApi30(Context context) throws Exception {
        // 只在主进程写：多进程同写一个文件会互相踩；子进程死因也不归本件管。
        if (!context.getPackageName().equals(Application.getProcessName())) return;
        ActivityManager manager = context.getSystemService(ActivityManager.class);
        if (manager == null) return;
        List<ApplicationExitInfo> exits = manager.getHistoricalProcessExitReasons(context.getPackageName(), 0, MAX_FETCH);
        if (exits == null) return;
        // 返回序新→旧，进程名精确筛主进程（子进程带 :后缀），取最近一条崩溃。
        ApplicationExitInfo crash = null;
        for (ApplicationExitInfo exit : exits) {
            if (!context.getPackageName().equals(exit.getProcessName())) continue;
            if (exit.getReason() == ApplicationExitInfo.REASON_CRASH) {
                crash = exit;
                break;
            }
        }
        if (crash == null) return;
        File traceFile = new File(context.getFilesDir(), TRACE_FILE);
        // 同一条崩溃只落一次：文件已含该次崩溃时间就跳过，防多次冷启动重写时
        // 把首落时拼好的标记事实行冲掉。
        String head = readHead(traceFile);
        if (head != null && head.contains("崩溃时间：" + formatTime(crash.getTimestamp()))) return;
        StringBuilder out = new StringBuilder();
        // 标记事实行（头部）：标记时间不晚于崩溃时间才归因；拼入后消费标记，
        // 防旧标记串到再下一次无关崩溃上。归因不成立时标记原样留着（归 onResume 清）。
        File marker = new File(context.getFilesDir(), MARKER_FILE);
        String[] pending = readMarker(marker);
        if (pending != null) {
            try {
                long markerTs = Long.parseLong(pending[1]);
                if (markerTs <= crash.getTimestamp()) {
                    out.append("上次退出前有未完成的皮肤切换：目标 ").append(skinDisplayName(pending[0])).append('\n');
                    marker.delete();
                }
            } catch (Throwable ignored) {
                // 标记内容异常只丢归因行，栈本体照落。
            }
        }
        out.append("崩溃时间：").append(formatTime(crash.getTimestamp()))
                .append(" · 进程：").append(crash.getProcessName())
                .append(" · 说明：").append(crash.getDescription() == null ? "" : crash.getDescription())
                .append("\n\n");
        String trace = readTrace(crash);
        out.append(trace != null ? trace : "（系统未提供该次崩溃的栈文本）");
        writeText(traceFile, out.toString());
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private static String readTrace(ApplicationExitInfo crash) {
        try (InputStream input = crash.getTraceInputStream()) {
            if (input == null) return null;
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] part = new byte[8192];
            int read;
            while (bytes.size() < MAX_TRACE_BYTES && (read = input.read(part, 0, Math.min(part.length, MAX_TRACE_BYTES - bytes.size()))) > 0) {
                bytes.write(part, 0, read);
            }
            if (bytes.size() == 0) return null;
            String text = new String(bytes.toByteArray(), StandardCharsets.UTF_8);
            if (bytes.size() >= MAX_TRACE_BYTES) text += "\n（栈文本过长，已截断）";
            return text;
        } catch (Throwable ignored) {
            return null;
        }
    }

    // ================= 皮肤切换标记 =================

    /** 切换落盘前调用：记下要切去哪。只记不用，不参与切换逻辑本身。 */
    public static void markSkinSwitchPending(Context context, String skin) {
        try {
            if (context == null || skin == null) return;
            writeText(new File(context.getFilesDir(), MARKER_FILE), skin + "\n" + System.currentTimeMillis());
        } catch (Throwable ignored) {
            // 诊断自守：标记写失败不许拦切换。
        }
    }

    /** 正常回到界面设置页时调用：切换已走完，标记作废。 */
    public static void clearSkinSwitchPending(Context context) {
        try {
            if (context == null) return;
            new File(context.getFilesDir(), MARKER_FILE).delete();
        } catch (Throwable ignored) {
            // 诊断自守：清不掉也无后果，下次冷启动归因时还有时间戳把关。
        }
    }

    /** 读标记：返回 [皮名, 时间戳字符串]，无标记或内容坏了返 null。 */
    private static String[] readMarker(File marker) {
        try {
            if (!marker.isFile()) return null;
            String text = readText(marker);
            if (text == null) return null;
            String[] lines = text.split("\n");
            if (lines.length < 2) return null;
            return new String[]{lines[0].trim(), lines[1].trim()};
        } catch (Throwable ignored) {
            return null;
        }
    }

    // ================= 设置页读取 =================

    public static boolean hasTrace(Context context) {
        try {
            if (context == null) return false;
            File file = new File(context.getFilesDir(), TRACE_FILE);
            return file.isFile() && file.length() > 0;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 栈全文；无文件或读失败返 null。 */
    public static String readTrace(Context context) {
        try {
            if (context == null) return null;
            return readText(new File(context.getFilesDir(), TRACE_FILE));
        } catch (Throwable ignored) {
            return null;
        }
    }

    // ================= 文件小件 =================

    private static void writeText(File file, String text) throws Exception {
        try (FileOutputStream out = new FileOutputStream(file, false)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static String readText(File file) {
        try {
            if (!file.isFile()) return null;
            try (InputStream input = new FileInputStream(file)) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                byte[] part = new byte[8192];
                int read;
                while ((read = input.read(part)) > 0) bytes.write(part, 0, read);
                return new String(bytes.toByteArray(), StandardCharsets.UTF_8);
            }
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** 只读文件头部一小段，供「同一条崩溃已落过」的判重用。 */
    private static String readHead(File file) {
        try {
            if (!file.isFile()) return null;
            try (InputStream input = new FileInputStream(file)) {
                byte[] buf = new byte[512];
                int read = input.read(buf);
                if (read <= 0) return null;
                return new String(buf, 0, read, StandardCharsets.UTF_8);
            }
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String formatTime(long timestamp) {
        return new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.ROOT).format(new java.util.Date(timestamp));
    }

    /** 皮名落盘值（XingChenTheme 的 mosha/subai）翻人话；主源集不能引 mobile 的主题类，只对字面值。 */
    private static String skinDisplayName(String skin) {
        if ("subai".equals(skin)) return "素白";
        if ("mosha".equals(skin)) return "磨砂";
        return skin;
    }
}
