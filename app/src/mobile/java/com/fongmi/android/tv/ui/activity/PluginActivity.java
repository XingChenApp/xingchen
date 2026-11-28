package com.fongmi.android.tv.ui.activity;
import com.fongmi.android.tv.utils.ToastUtil;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;
import androidx.viewbinding.ViewBinding;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.fongmi.android.tv.api.loader.BaseLoader;
import com.fongmi.android.tv.databinding.ActivityPluginBinding;
import com.fongmi.android.tv.event.RefreshEvent;
import com.fongmi.android.tv.ui.adapter.PluginAdapter;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.fongmi.android.tv.bean.Plugin;
import com.fongmi.android.tv.bean.PluginHealth;
import com.fongmi.android.tv.bean.PluginKinds;
import com.github.catvod.crawler.Spider;
import com.github.catvod.crawler.SpiderNull;
import com.github.catvod.net.SourceGate;
import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public class PluginActivity extends BaseActivity {
    private ActivityPluginBinding binding;
    private PluginAdapter adapter;
    /** 当前页签种类（PluginKinds.PY／JS／HTML 三态，替代旧 isPy 二分）。 */
    private String kind = PluginKinds.PY;
    private List<Plugin> plugins = new ArrayList<>();
    /** 健康检测进行中标记（防重入）；结果逐行回刷，退出重进只看持久化的上次结果。 */
    private boolean testing = false;
    private final Set<String> testingPaths = new HashSet<>();

    public static void start(Activity activity) {
        activity.startActivity(new Intent(activity, PluginActivity.class));
    }

    @Override
    protected ViewBinding getBinding() {
        // 两套主题彻底分开（双布局，照 HistoryActivity 模板）：素白＝现行 activity_plugin
        // （顶栏亮面＋三签平铺）；磨砂＝activity_plugin_old（改前形态逐字存）。
        // 两布局 id/类型逐个全等（top_bar 在老布局为 GONE 同类型占位），同一 binding 通用。
        binding = com.xingchen.tv.theme.SkinSwap.isSubai()
                ? ActivityPluginBinding.inflate(getLayoutInflater())
                : ActivityPluginBinding.bind(getLayoutInflater().inflate(com.fongmi.android.tv.R.layout.activity_plugin_old, null, false));
        return binding;
    }

    /** 本页皮面按当前皮重绘：页面底走 SkinSwap.pageBackground（素白 xc_home_page_bg／磨砂清底透壁纸）。 */
    private void applySkin() {
        com.xingchen.tv.theme.SkinSwap.pageBackground(binding.getRoot());
    }

    /** 稿面计数口径（只管素白侧）：计数行首个数字（插件数）染深金 #B8862E＋粗体（稿计数行 b）。磨砂侧不落 span。 */
    private void styleCountNumber() {
        if (!com.xingchen.tv.theme.SkinSwap.isSubai()) return;
        String text = binding.tvCount.getText() == null ? "" : binding.tvCount.getText().toString();
        android.text.SpannableString ss = new android.text.SpannableString(text);
        for (int i = 0; i < text.length(); i++) {
            if (!Character.isDigit(text.charAt(i))) continue;
            int j = i;
            while (j < text.length() && Character.isDigit(text.charAt(j))) j++;
            ss.setSpan(new android.text.style.ForegroundColorSpan(0xFFB8862E), i, j, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            ss.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), i, j, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            break;
        }
        binding.tvCount.setText(ss);
    }

    /** 素白管理模式（B 稿 04：条目长按进入——全选＋删除选中出行、行上露勾选框）；磨砂无此形态、永不进入。 */
    private boolean manageMode = false;

    @Override
    protected void initView(Bundle savedInstanceState) {
        applySkin();
        // 顶栏配套只限素白（照 HistoryActivity）：根顶垫摘掉、顶栏面吃状态栏区。
        if (com.xingchen.tv.theme.SkinSwap.isSubai()) {
            com.xingchen.tv.theme.SkinSwap.rootTopToBar(binding.getRoot());
            com.xingchen.tv.theme.SkinSwap.barEatsStatusArea(binding.topBar);
        }
        binding.tabPy.setOnClickListener(v -> switchTab(PluginKinds.PY));
        binding.tabJs.setOnClickListener(v -> switchTab(PluginKinds.JS));
        binding.tabHtml.setOnClickListener(v -> switchTab(PluginKinds.HTML));
        binding.btnImport.setOnClickListener(v -> importPlugins());
        binding.btnHealth.setOnClickListener(v -> runHealthCheck());
        binding.btnDeleteSelected.setOnClickListener(v -> deleteSelected());
        binding.cbSelectAll.setOnCheckedChangeListener((btn, checked) -> {
            if (adapter != null) adapter.selectAll(checked);
        });
        
        binding.rvPlugins.setLayoutManager(new LinearLayoutManager(this));
        adapter = new PluginAdapter(plugins, this::onPluginChanged);
        adapter.setOnManageRequest(() -> setManageMode(true));
        binding.rvPlugins.setAdapter(adapter);

        switchTab(PluginKinds.PY);
    }

    /** 管理模式开关（素白专用，调用方已判皮）：出行/收起全选与删除选中，行上勾选框由 Adapter 同步；退出清选中。 */
    private void setManageMode(boolean manage) {
        manageMode = manage;
        binding.cbSelectAll.setVisibility(manage ? View.VISIBLE : View.GONE);
        binding.btnDeleteSelected.setVisibility(manage ? View.VISIBLE : View.GONE);
        if (adapter != null) adapter.setManageMode(manage);
        if (!manage) binding.cbSelectAll.setChecked(false);
    }

    @Override
    protected void onBackInvoked() {
        if (manageMode) setManageMode(false);
        else super.onBackInvoked();
    }

    @Override
    protected void onResume() {
        super.onResume();
        applySkin();
        // L-15：从子页/外部文件管理器回来重拉当前页签列表（照各管理页的 onResume 口径）。
        // 未加载过（adapter 未建）不刷；健康检测进行中不刷，防列表被换打断逐行回刷。
        if (adapter != null && !testing) loadPlugins();
    }

    private void switchTab(String tabKind) {
        kind = tabKind;
        // Update tab UI
        styleTab(binding.tabPy, PluginKinds.PY.equals(kind));
        styleTab(binding.tabJs, PluginKinds.JS.equals(kind));
        styleTab(binding.tabHtml, PluginKinds.HTML.equals(kind));
        // 检测钮三签恒显：页头布局三签全等、切签零位移；HTML 有自己的检测（见 probeHtml）。
        binding.tvImportSub.setText("支持多选，一次可选多个 " + PluginKinds.extOf(kind) + " 文件导入");
        loadPlugins();
    }

    private void styleTab(android.widget.TextView tab, boolean selected) {
        if (com.xingchen.tv.theme.SkinSwap.isSubai()) {
            // 素白照稿 .ptabs：选中＝白面＋墨字 800、未选＝无面＋#5F6267 600（字重以 Typeface 落）
            tab.setBackgroundResource(selected ? com.fongmi.android.tv.R.drawable.xc_plugin_tab_on_subai : 0);
            tab.setTextColor(selected ? 0xFF191A1D : 0xFF5F6267);
            tab.setTypeface(null, selected ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
            return;
        }
        tab.setBackgroundResource(selected ? com.fongmi.android.tv.R.drawable.seg_selected : 0);
        tab.setTextColor(selected ? 0xFFFFFFFF : 0xFF5A5F69);
    }

    private void loadPlugins() {
        plugins.clear();
        File dir = new File(getFilesDir(), PluginKinds.dirOf(kind));
        String ext = PluginKinds.extOf(kind);
        if (dir.exists()) {
            File[] files = dir.listFiles((d, name) -> name.endsWith(ext));
            if (files != null) {
                for (File f : files) {
                    plugins.add(new Plugin(f.getName(), f.getAbsolutePath(), kind));
                }
            }
        }
        adapter.notifyDataSetChanged();
        updateCount();
    }

    /** 计数行：共 N 个插件 · 上次检测时间（结果持久，进页直接看上次，不自动重测）。 */
    private void updateCount() {
        String s = "共 " + plugins.size() + " 个插件";
        long last = PluginHealth.lastCheck(this, kind);
        if (last > 0) s += " · 上次检测" + humanTime(last);
        binding.tvCount.setText(s);
        styleCountNumber();
    }

    /** 人话时间：刚刚 / X 分钟前 / X 小时前 / X 天前。 */
    private static String humanTime(long ts) {
        long d = System.currentTimeMillis() - ts;
        long min = d / 60000;
        if (min < 1) return "刚刚";
        if (min < 60) return min + "分钟前";
        long h = min / 60;
        if (h < 24) return h + "小时前";
        return (h / 24) + "天前";
    }

    private void importPlugins() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(intent, 1001);
    }

    private void deleteSelected() {
        // 素白照 B 稿 04 弹窗组：删除选中先出同一副居中确认框（320dp 写死），确认才删、删完退出管理模式；
        // 磨砂维持基线即时删除、一字不动。本法只由删除钮点击监听调用、皮判定在此现取当前值
        // （W5 项19：点击时取，不用列表绑定时的捕获值），与 PluginAdapter 单条删除同口径。
        if (com.xingchen.tv.theme.SkinSwap.isSubai()) {
            List<Plugin> toDelete = adapter.getSelected();
            if (toDelete.isEmpty()) {
                ToastUtil.show(this, "请先勾选要删除的插件", Toast.LENGTH_SHORT);
                return;
            }
            showDeleteSelectedConfirm(toDelete.size());
            return;
        }
        performDeleteSelected();
    }

    private void performDeleteSelected() {
        List<Plugin> toDelete = adapter.getSelected();
        List<String> deleted = new ArrayList<>();
        for (Plugin p : toDelete) {
            if (new File(p.getPath()).delete()) deleted.add(p.getPath());
        }
        invalidateFiles(deleted);
        loadPlugins();
    }

    /** 删除选中确认框（素白专用）：与单条删除同一副 dialog_plugin_delete_confirm，文案换选中数；居中、宽写死 320dp。 */
    private void showDeleteSelectedConfirm(int count) {
        View dialogView = getLayoutInflater().inflate(com.fongmi.android.tv.R.layout.dialog_plugin_delete_confirm, null);
        com.xingchen.tv.theme.SkinSwap.dialogFrame(dialogView);
        android.widget.TextView tvMessage = dialogView.findViewById(com.fongmi.android.tv.R.id.tv_message);
        if (tvMessage != null) tvMessage.setText("确定删除选中的 " + count + " 个插件吗？");
        android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(this).setView(dialogView).create();
        dialogView.findViewById(com.fongmi.android.tv.R.id.btn_cancel).setOnClickListener(v -> dialog.dismiss());
        dialogView.findViewById(com.fongmi.android.tv.R.id.btn_delete).setOnClickListener(v -> {
            dialog.dismiss();
            performDeleteSelected();
            setManageMode(false);
        });
        // 摆位在 show 之前落定（全应用居中框口径：宽 320dp 写死、居中）
        android.view.Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
            android.view.WindowManager.LayoutParams params = window.getAttributes();
            params.gravity = android.view.Gravity.CENTER;
            params.width = (int) (320 * getResources().getDisplayMetrics().density);
            params.height = android.view.WindowManager.LayoutParams.WRAP_CONTENT;
            window.setAttributes(params);
        }
        dialog.show();
    }

    // 插件文件被删/覆盖后：只清这些文件对应的蜘蛛＋首页缓存并让首页立刻重载，
    // 否则首页还挂着已删插件的旧内容、覆盖的新版也不生效。
    // 旧写法是删／导一个插件就全清全部 py 蜘蛛——源一多，下次首页全量重建。
    // py 走按文件单清；js 沿用原有全清（js 加载无 Python 初始化成本，不在本次范围）。
    // html 无蜘蛛可清：失效语义＝摘动态源——各枚举面（脚本面板／预热／定向）都是
    // 现场扫目录拼源，文件没了自然不再成源；再加下面这发 RefreshEvent.home 让正挂着
    // 该页的首页按新签名重走加载，不留旧画面。
    private void invalidateFiles(List<String> absolutePaths) {
        try {
            boolean js = false;
            for (String path : absolutePaths) {
                if (path != null && path.endsWith(".py")) BaseLoader.get().invalidatePyScript(path);
                else if (path != null && path.endsWith(".js")) js = true;
            }
            if (js) BaseLoader.get().clearJs();
        } catch (Throwable ignored) {
            android.util.Log.e("PluginActivity", "PluginActivity.invalidateFiles failed", ignored);
        }
        RefreshEvent.home();
    }

    private void onPluginChanged() {
        updateCount();
    }

    // ================= 插件健康检测（简化版） =================
    //
    // 测法：当前页签的插件一起测（10 并发，不排队）。py/js：静默加载 spider
    // （失败不弹 Toast）＋ 调一次 homeContent(true) 验证真能出数据。探针任务
    // 体内按源本身的定向归属打点（见 probeOne 内注），测的是该源在正常使用
    // 路由（直连／走节点）下的真可用性，不拿直连结果冒充。
    // html 无蜘蛛可探，按网页源的本性测：本地文件在且非空 ＋ 先起本机服务、
    // 再经打开路的 /file/ 路由（路径百分号编码）真取一次，
    // 服务给出的页面字节与文件逐字等长才算通——测的就是打开路的服务与路由
    // 本身，不套蜘蛛测法、也不摆假检测。
    // 档位：≤5s 能用；5~15s 慢；异常/超时/空数据 挂了（标红）。
    // 阈值依据：壳子自己给 spider 首页的耐心是 35s（SiteApi.HOME_SUB_TIMEOUT_SECONDS，
    // 交互式等待天花板）；节点测延迟用 2s 纯 TCP 超时（网络基线）。探针取 15s 超时——
    // 超过 15s 没回首页数据的源交互式已没法用；5s 是"感觉不卡"的分界（健康站点手机流量下
    // 一般 1~3s 回来）。结果按插件路径持久化，只有点检测钮才重测，进页绝不自动测。

    private static final long PROBE_TIMEOUT_MS = 15000;
    private static final long SLOW_LINE_MS = 5000;

    private void runHealthCheck() {
        if (testing) return;
        final List<Plugin> all = new ArrayList<>(plugins);
        if (all.isEmpty()) {
            ToastUtil.show(this, "没有插件可测", Toast.LENGTH_SHORT);
            return;
        }
        testing = true;
        testingPaths.clear();
        for (Plugin p : all) testingPaths.add(p.getPath());
        adapter.setTesting(testingPaths);
        adapter.notifyDataSetChanged();
        final String type = kind;
        ToastUtil.show(this, "开始检测，共 " + all.size() + " 个插件", Toast.LENGTH_SHORT);
        ExecutorService pool = Executors.newFixedThreadPool(Math.min(10, all.size()));
        AtomicInteger done = new AtomicInteger();
        AtomicInteger ok = new AtomicInteger();
        AtomicInteger slow = new AtomicInteger();
        AtomicInteger dead = new AtomicInteger();
        for (Plugin p : all) {
            pool.execute(() -> {
                int grade;
                long ms;
                String reason = "";
                try {
                    ms = probeOne(p);
                    grade = ms <= SLOW_LINE_MS ? PluginHealth.OK : PluginHealth.SLOW;
                } catch (Throwable t) {
                    grade = PluginHealth.DEAD;
                    ms = 0;
                    reason = deadReason(t);
                }
                PluginHealth.save(PluginActivity.this, p.getPath(), grade, ms, reason);
                if (grade == PluginHealth.OK) ok.incrementAndGet();
                else if (grade == PluginHealth.SLOW) slow.incrementAndGet();
                else dead.incrementAndGet();
                int finished = done.incrementAndGet();
                runOnUiThread(() -> {
                    int idx = plugins.indexOf(p);
                    if (idx >= 0) adapter.notifyItemChanged(idx);
                    if (finished == all.size()) {
                        testing = false;
                        testingPaths.clear();
                        adapter.setTesting(null);
                        PluginHealth.setLastCheck(PluginActivity.this, type);
                        updateCount();
                        adapter.notifyDataSetChanged();
                        ToastUtil.show(PluginActivity.this,
                                "检测完成：能用 " + ok.get() + "，慢 " + slow.get() + "，挂了 " + dead.get(),
                                Toast.LENGTH_SHORT);
                    }
                });
            });
        }
        pool.shutdown();
    }

    /**
     * 探一个插件：py/js 静默加载＋一次 homeContent；html 走 probeHtml。
     * 返回耗时毫秒。抛异常 = 挂了（加载失败 / 超时 / 空数据），
     * 异常消息经 deadReason 换成人话原因落盘呈现。
     */
    private long probeOne(Plugin p) throws Exception {
        if (PluginKinds.HTML.equals(p.getType())) return probeHtml(p);
        long start = System.nanoTime();
        ExecutorService one = Executors.newSingleThreadExecutor();
        try {
            Future<String> f = one.submit(() -> {
                // 按源定向（走节点）归属：正常使用时 SiteApi.marked 在调用蜘蛛的
                // 线程上 push (kind=源 type, id=动态源 key)，蜘蛛取数才吃得到
                // 定向表（SourceGate 按线程归属裁决，py 另有同线程问口）。探针
                // 此前裸调 homeContent、线程上无归属——定向走节点的源在探针里
                // 恒直连，数据只经节点可达的源被系统性误判「挂了」（全局走节点
                // 开着时才碰巧测得准）。照正路同形在探针任务体内打点、按栈恢复。
                SourceGate.Mark prev = SourceGate.push(p.getType(), probeSiteKey(p));
                try {
                    Spider spider = BaseLoader.get().getSpiderQuiet(
                            "health:" + p.getPath(), p.getPath(), "", null);
                    try {
                        if (spider instanceof SpiderNull) throw new RuntimeException("spider load failed");
                        String home = spider.homeContent(true);
                        if (home == null || home.trim().isEmpty()) throw new RuntimeException("empty home");
                        return home;
                    } finally {
                        // 不污染正常缓存：健康检查用的 key 用完即清
                        try {
                            if ("py".equals(p.getType())) BaseLoader.get().removePySpider("health:" + p.getPath());
                            else BaseLoader.get().removeJsSpider("health:" + p.getPath());
                        } catch (Throwable ignored) {
                            android.util.Log.e("PluginActivity", "PluginActivity.probeOne failed", ignored);
                        }
                    }
                } finally {
                    SourceGate.pop(prev);
                }
            });
            f.get(PROBE_TIMEOUT_MS, TimeUnit.MILLISECONDS);
            return (System.nanoTime() - start) / 1_000_000;
        } finally {
            one.shutdownNow();
        }
    }

    /**
     * 插件的动态源 key（定向表与正常打点共用的身份）：keyPrefix＋文件名去尾缀，
     * 与 VodFragment 选文件建动态源、SourcePolicyActivity 列定向开关同一口径。
     */
    private static String probeSiteKey(Plugin p) {
        String name = new File(p.getPath()).getName();
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        return PluginKinds.keyPrefixOf(p.getType()) + base;
    }

    /** 检测探针的人话失败：消息即落盘呈现的挂了原因。 */
    private static final class ProbeException extends Exception {
        ProbeException(String reason) {
            super(reason);
        }
    }

    /**
     * 探一个 HTML 网页源：与 py/js 同骨架（单线程 Future＋15s 超时封顶）。
     * 判定在 checkHtmlOpenable：文件关＋本机服务 /file/ 路由关，两关全过才算通。
     */
    private long probeHtml(Plugin p) throws Exception {
        long start = System.nanoTime();
        ExecutorService one = Executors.newSingleThreadExecutor();
        try {
            Future<?> f = one.submit(() -> {
                checkHtmlOpenable(p);
                return null;
            });
            f.get(PROBE_TIMEOUT_MS, TimeUnit.MILLISECONDS);
            return (System.nanoTime() - start) / 1_000_000;
        } finally {
            one.shutdownNow();
        }
    }

    private void checkHtmlOpenable(Plugin p) throws Exception {
        File f = new File(p.getPath());
        if (!f.isFile()) throw new ProbeException("文件不存在");
        if (f.length() == 0) throw new ProbeException("文件是空的");
        // 照打开路先起服务：HomeWebController.load 取地址前必先 Server.start，
        // 服务没在跑时端口是坏值、不起就测必整签假挂（PlaybackActivity 同形守卫）。
        // 起服务＋判就绪＋拼地址必须在 Server 同一把锁内连做：start 本体
        // synchronized、先赋 nano 后写端口，并发探针在锁外会读到 isRunning 已真、
        // 端口却还是坏值 -1 的中间态而拼出坏地址误挂；在锁内则 start 要么整段
        // 跑完（端口已写）要么还没开始，isRunning 即真就绪。
        String url;
        com.fongmi.android.tv.server.Server server = com.fongmi.android.tv.server.Server.get();
        synchronized (server) {
            if (!server.isRunning()) server.start();
            if (!server.isRunning()) {
                throw new ProbeException("本地服务没启动");
            }
            // 地址与打开路同源：homePage=file://＋绝对路径经 UrlUtil.convert 换成
            // 本机服务 /file/ 地址，前缀逐字相同（Server.getAddress("/file/") 即
            // convert 的拼法）。路径段百分号编码后发：convert 的裸串里空格会切断
            // 请求行、中文会与服务端解码错位，编码形态探针自身才判定得准；
            // 服务端 decodePercent 还原回原路径。（含 %/+/#/? 的极端文件名，
            // 打开路是裸串形态、与编码形态结果可能不同，以打开路为准。）
            url = server.getAddress("/file/")
                    + android.net.Uri.encode(f.getAbsolutePath(), "/");
        }
        java.net.HttpURLConnection conn = null;
        try {
            conn = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(10000);
            int code = conn.getResponseCode();
            if (code != 200) throw new ProbeException("本地服务打不开（HTTP " + code + "）");
            long total = 0;
            try (java.io.InputStream in = conn.getInputStream()) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) total += n;
            }
            if (total == 0) throw new ProbeException("页面内容是空的");
            if (total != f.length()) throw new ProbeException("本地服务给的页面不完整");
        } catch (ProbeException e) {
            throw e;
        } catch (java.net.SocketTimeoutException e) {
            throw new ProbeException("检测超时");
        } catch (Exception e) {
            throw new ProbeException("本地服务连不上");
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /** 挂了原因：探针的人话消息直用；蜘蛛路的已知失败换人话；其余归加载失败。 */
    private static String deadReason(Throwable t) {
        Throwable c = t;
        while (c instanceof java.util.concurrent.ExecutionException && c.getCause() != null) c = c.getCause();
        if (c instanceof java.util.concurrent.TimeoutException) return "检测超时";
        String m = c.getMessage();
        if (c instanceof ProbeException) return m;
        if ("empty home".equals(m)) return "首页没数据";
        if ("spider load failed".equals(m)) return "蜘蛛加载失败";
        return "加载失败";
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 1001 && resultCode == RESULT_OK && data != null) {
            List<String> imported = new ArrayList<>();
            boolean importFailed = false;
            try {
                if (data.getClipData() != null) {
                    int count = data.getClipData().getItemCount();
                    for (int i = 0; i < count; i++) {
                        String dest = copyPluginFile(data.getClipData().getItemAt(i).getUri());
                        if (dest != null) imported.add(dest);
                    }
                } else if (data.getData() != null) {
                    String dest = copyPluginFile(data.getData());
                    if (dest != null) imported.add(dest);
                }
            } catch (Exception e) {
                e.printStackTrace();
                importFailed = true;
            }
            // 同一脚本的缀号变体一并清掉（与打开方式导入同口径，只留正名一份，
            // fix168-pyimport2）；删掉的路径并进失效名单，免得旧蜘蛛还认得它
            try {
                java.io.File dir = new java.io.File(getFilesDir(), PluginKinds.dirOf(kind));
                for (String dest : new ArrayList<>(imported)) {
                    imported.addAll(PluginFileJudge.purgeAvoidVariants(dir, new java.io.File(dest).getName()));
                }
            } catch (Throwable ignored) {
                android.util.Log.e("PluginActivity", "PluginActivity.onActivityResult failed", ignored);
            }
            invalidateFiles(imported);
            loadPlugins();
            if (importFailed) ToastUtil.show(this, "导入未全部完成，有插件拷贝失败未导入", Toast.LENGTH_SHORT);
        }
    }

    private String copyPluginFile(android.net.Uri uri) throws Exception {
        String fileName = getFileName(uri);
        if (fileName == null) return null;
        fileName = fileName.trim();
        // 白名单三类全收、落盘目录随当前页签（py/js 现行口径原样，html 同规加入）
        if (!fileName.endsWith(".py") && !fileName.endsWith(".js") && !fileName.endsWith(".html")) return null;
        // 名归一：带避让缀号的名字（「名(1).py」）按正名落盘，同名直接覆盖，
        // 不许缀号坐实成另一份（他亲令，fix168-pyimport2）
        fileName = PluginFileJudge.canonicalName(fileName);
        java.io.File dir = new java.io.File(getFilesDir(), PluginKinds.dirOf(kind));
        if (!dir.exists()) dir.mkdirs();
        java.io.File dest = new java.io.File(dir, fileName);
        try (java.io.InputStream in = getContentResolver().openInputStream(uri);
             java.io.OutputStream out = new java.io.FileOutputStream(dest)) {
            byte[] buf = new byte[8192];
            int len;
            while ((len = in.read(buf)) > 0) out.write(buf, 0, len);
        }
        return dest.getAbsolutePath();
    }

    private String getFileName(android.net.Uri uri) {
        String result = null;
        if ("content".equals(uri.getScheme())) {
            try (android.database.Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    int idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                    if (idx >= 0) result = cursor.getString(idx);
                }
            } catch (Exception e) {
                android.util.Log.e("PluginActivity", "PluginActivity.getFileName failed", e);
            }
        }
        if (result == null) result = uri.getLastPathSegment();
        return result;
    }
}