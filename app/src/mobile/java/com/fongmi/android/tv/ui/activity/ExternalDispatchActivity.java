package com.fongmi.android.tv.ui.activity;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;

import androidx.appcompat.app.AppCompatActivity;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.api.hk.HkRuleManager;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.PermissionUtil;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.util.Locale;

/**
 * 外部文件/链接的唯一分发入口（2026-11-21 入口拆分）。
 *
 * 来历：2026-11-20 收口（b82288847）把全应用外部认领并到 HkPageActivity
 * 一家，达成了「打开名单里只有一个星辰入口」，但那扇门同时是海阔小程序
 * 首页宿主——它先把整页渲染出来、initView 最后一行才分发文件，于是外部
 * 打开 .py 必然先闪一遍小程序页、导入完又落回那张页。本类把「门」从页面
 * 里拆出来：清单上全部 intent-filter 随认领一起移登记到本类（打开名单里
 * 仍只有星辰一个入口），本类透明、无布局、不渲染任何页面，只做分发，
 * 分发完即 finish，任何外部打开都不再经过小程序页的启动序
 * （ensureStatics 开库／refreshRules 一概不触发）。
 *
 * 判型口径与原 HkPageActivity.handleOpenFileIntent/handleExternalUri
 * 一字不改：不看命中的是哪份 filter、不看 MIME，进门按显示名后缀判、
 * .txt/.m3u 看内容。去向分两类——
 * ①转走型在本类直达原目标后 finish：本地音视频→VideoActivity.startLocal
 * （经 HomeActivity 既有认领口径，本批只换承接者、落点不变）、.py→
 * ImportActivity、电子书→LocalBookOpenActivity、.lab→LabInstallActivity、
 * .torrent→VideoActivity.push、.txt/.m3u 的混合链接→VideoActivity.startTxt、
 * 直播清单→HomeActivity 旧链；
 * ②目的地是海阔页的类型（规则文件页内导入、magnet/ed2k 与 thunder/
 * jianpian/smb/rtmp/rtsp 链、.js 官链、媒体/网页尾判、分享文本）把原始
 * Uri/文本经内部 extra 交 HkPageActivity 的接件口（EXTRA_EXTERNAL_URI /
 * EXTRA_EXTERNAL_TEXT），由它原样走既有 handleExternalUri /
 * handleSharedText，页内导入语义不变。
 * 本地媒体那条支不在本批改动范围：判据与落点仍用 HomeActivity 同一份
 * 代码（isLocalMediaIntent/dispatchLocalMedia），本类只是承接者。
 */
public class ExternalDispatchActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Intent intent = getIntent();
        if (intent == null) {
            finish();
            return;
        }
        String action = intent.getAction();
        if (Intent.ACTION_SEND.equals(action)) {
            Uri stream = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            String text = intent.getStringExtra(Intent.EXTRA_TEXT);
            setIntent(new Intent()); // 消费掉，避免重建时重复分发
            if (stream != null) {
                // SEND 的 EXTRA_STREAM 与官口径同汇后缀分发（无本地媒体先行分流，照旧）
                dispatchUri(stream);
                return;
            }
            if (!TextUtils.isEmpty(text)) {
                handTextToHkPage(text);
                return;
            }
            finish();
            return;
        }
        if (!Intent.ACTION_VIEW.equals(action)) {
            finish();
            return;
        }
        Uri uri = intent.getData();
        if (uri == null) {
            finish();
            return;
        }
        setIntent(new Intent()); // 消费掉，避免重建时重复分发
        // 本地音视频先行分流（口径与落点照 HomeActivity 既有代码，本批不改）：
        // 先经文件授权口，回调里直达 VideoActivity.startLocal。
        if (HomeActivity.isLocalMediaIntent(this, intent)) {
            PermissionUtil.requestFile(this, allGranted -> {
                if (isFinishing() || isDestroyed()) return;
                HomeActivity.dispatchLocalMedia(this, intent);
                finish();
            });
            return;
        }
        dispatchUri(uri);
    }

    /**
     * 单个外部 Uri 的分发（判型序照原 handleExternalUri）：
     * magnet/ed2k 与收口 scheme 链归海阔页承接；.lab/.py/电子书/.torrent
     * 直达；.txt/.m3u 看内容四分；.js、规则文件、媒体/网页尾判归海阔页承接。
     */
    private void dispatchUri(Uri uri) {
        String url = uri.toString();
        if (url.startsWith("magnet:") || url.startsWith("ed2k:")
                || url.startsWith("thunder:") || url.startsWith("jianpian:")
                || url.startsWith("smb:") || url.startsWith("rtmp:") || url.startsWith("rtsp:")) {
            handUriToHkPage(uri);
            return;
        }
        String displayName = getDisplayName(uri);
        String lower = displayName == null ? "" : displayName.toLowerCase(Locale.ROOT);
        // 官各文件支全带「非 http」守卫：http(s) 递送只剩尾判，归海阔页承接
        boolean http = url.startsWith("http://") || url.startsWith("https://");
        if (!http && lower.endsWith(".lab")) {
            com.fongmi.android.tv.ui.lab.LabInstallActivity.startWithUri(this, uri);
            finish();
            return;
        }
        if (!http && lower.endsWith(".py")) {
            forwardToImport(uri);
            return;
        }
        if (!http && (lower.endsWith(".txt") || lower.endsWith(".m3u"))) {
            handleTextFile(uri, displayName, lower);
            return;
        }
        if (!http && isBookFileName(lower)) {
            forwardToLocalBook(uri);
            return;
        }
        if (!http && lower.endsWith(".torrent")) {
            VideoActivity.push(this, uri.toString());
            finish();
            return;
        }
        // .js 官链、规则文件页内导入、其余媒体/网页尾判：目的地是海阔页，整件转交
        handUriToHkPage(uri);
    }

    /** 转交海阔页：原始 Uri 经内部 extra 交接件口，本页随即退场。 */
    private void handUriToHkPage(Uri uri) {
        try {
            Intent it = new Intent(this, HkPageActivity.class);
            it.putExtra(HkPageActivity.EXTRA_EXTERNAL_URI, uri.toString());
            it.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(it);
        } catch (Exception e) {
            Notify.show("无法打开此文件");
        }
        finish();
    }

    /** 转交海阔页：分享文本经内部 extra 交接件口，本页随即退场。 */
    private void handTextToHkPage(String text) {
        try {
            Intent it = new Intent(this, HkPageActivity.class);
            it.putExtra(HkPageActivity.EXTRA_EXTERNAL_TEXT, text);
            startActivity(it);
        } catch (Exception e) {
            Notify.show("无法打开此文件");
        }
        finish();
    }

    /** 转交：脚本/阅读类文件交 ImportActivity（显式意图，承接口径同其旧外部门）。 */
    private void forwardToImport(Uri uri) {
        try {
            Intent it = new Intent(Intent.ACTION_VIEW, uri);
            it.setClass(this, ImportActivity.class);
            it.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(it);
        } catch (Exception e) {
            Notify.show("无法打开此文件");
        }
        finish();
    }

    /** 转交：电子书交 LocalBookOpenActivity（显式意图，形同原 .epub 支）。 */
    private void forwardToLocalBook(Uri uri) {
        try {
            Intent it = new Intent(Intent.ACTION_VIEW, uri);
            it.setClass(this, com.fongmi.android.tv.localbook.LocalBookOpenActivity.class);
            it.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(it);
        } catch (Exception e) {
            Notify.show("无法打开此文件");
        }
        finish();
    }

    /** 转交：直播清单交 HomeActivity（其 checkType/loadLive 旧链原样承接）。 */
    private void forwardToHome(Uri uri) {
        try {
            Intent it = new Intent(Intent.ACTION_VIEW, uri);
            it.setClass(this, HomeActivity.class);
            it.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(it);
        } catch (Exception e) {
            Notify.show("无法打开此文件");
        }
        finish();
    }

    /**
     * 外部 .txt/.m3u 按内容分发（判型与原 HkPageActivity.handleExternalTextFile
     * 一字不改）：①含 magnet/ed2k/thunder/ftp 混合链接→拼选集播放；
     * ②直播清单形→转交 HomeActivity 旧链；③规则文本→转交海阔页走既有
     * 页内导入；④其余（书源 JSON、小说正文等）→转交 ImportActivity 阅读
     * 分发。读不到内容时同样转交海阔页，由其既有导入路如实收尾。
     * 本类在判型完成前不退场（透明无呈现，与原透明导入门同形态）。
     */
    private void handleTextFile(Uri uri, String displayName, String lower) {
        new Thread(() -> {
            String text = readUriText(uri);
            App.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (text == null) {
                    handUriToHkPage(uri);
                    return;
                }
                if (com.fongmi.android.tv.utils.TxtParser.isMixedLinks(text)) {
                    playTxtLinks(displayName, text);
                    finish();
                    return;
                }
                String trimmed = text.trim();
                if (lower.endsWith(".m3u") || trimmed.startsWith("#EXTM3U")
                        || text.contains("#genre#") || isLiveListText(text)) {
                    forwardToHome(uri);
                    return;
                }
                if (HkRuleManager.isJsRuleText(trimmed) || trimmed.contains("home_rule")
                        || trimmed.contains("\"find_rule\"")) {
                    handUriToHkPage(uri);
                    return;
                }
                forwardToImport(uri);
            });
        }).start();
    }

    /** 读外部文本（口径同 HomeActivity.readText：内容解析器直读、上限 512KB）。 */
    private String readUriText(Uri uri) {
        try (InputStream in = getContentResolver().openInputStream(uri);
             java.io.BufferedReader br = new java.io.BufferedReader(
                     new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                if (sb.length() > 512 * 1024) break;
                sb.append(line).append('\n');
            }
            return sb.toString();
        } catch (Exception e) {
            android.util.Log.e("ExternalDispatchActivity", "ExternalDispatchActivity.readUriText failed", e);
            return null;
        }
    }

    /** 直播 txt 清单形：存在「名,http/rtmp/rtsp 地址」频道行（只看头部 200 行）。 */
    private static boolean isLiveListText(String text) {
        int checked = 0;
        for (String line : text.split("\n")) {
            if (++checked > 200) break;
            String t = line.trim();
            int comma = t.indexOf(',');
            if (comma > 0) {
                String tail = t.substring(comma + 1).trim();
                if (tail.startsWith("http://") || tail.startsWith("https://")
                        || tail.startsWith("rtmp://") || tail.startsWith("rtsp://")) return true;
            }
        }
        return false;
    }

    /** 混合链接 txt 播放（照 HomeActivity.playTxtLinks 同形：拼选集交 startTxt）。 */
    private void playTxtLinks(String displayName, String text) {
        try {
            java.util.List<com.fongmi.android.tv.utils.TxtParser.Link> links =
                    com.fongmi.android.tv.utils.TxtParser.parse(text);
            if (links.isEmpty()) {
                Notify.show("未找到可播放链接");
                return;
            }
            JSONArray arr = new JSONArray();
            for (com.fongmi.android.tv.utils.TxtParser.Link link : links) {
                JSONObject obj = new JSONObject();
                obj.put("name", link.name);
                obj.put("url", link.url);
                arr.put(obj);
            }
            String name = displayName == null || displayName.isEmpty() ? "TXT播放列表" : displayName;
            VideoActivity.startTxt(this, name, arr.toString());
        } catch (Exception e) {
            Notify.show("解析失败");
        }
    }

    /** 电子书后缀集（LocalBookOpenActivity 旧认领面）。 */
    private static boolean isBookFileName(String lower) {
        String[] suffixes = {".epub", ".pdf", ".mobi", ".cbz", ".cbr", ".cb7"};
        for (String s : suffixes) if (lower.endsWith(s)) return true;
        return false;
    }

    /** 取 content uri 的显示文件名（可能为 null；口径同原 HkPageActivity.getDisplayName）。 */
    private String getDisplayName(Uri uri) {
        try (android.database.Cursor c = getContentResolver().query(
                uri, new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) return c.getString(0);
        } catch (Exception ignored) {
            android.util.Log.e("ExternalDispatchActivity", "ExternalDispatchActivity.getDisplayName failed", ignored);
        }
        // DISPLAY_NAME 取不到时以路径末段兜底（file:// 递送常见）
        String segment = uri == null ? null : uri.getLastPathSegment();
        if (segment != null) {
            int slash = segment.lastIndexOf('/');
            if (slash >= 0) segment = segment.substring(slash + 1);
        }
        return segment;
    }
}
