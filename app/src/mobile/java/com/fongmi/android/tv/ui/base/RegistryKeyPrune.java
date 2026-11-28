package com.fongmi.android.tv.ui.base;

import android.os.Bundle;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

/**
 * 存档注册表死键清理（2026-11-24 存档撑爆案，05:19:54 TransactionTooLarge 的垫底项）。
 *
 * 铸造源（179 成品 dex 亲验）：每个碎片的子 FragmentManager 在 attachController 时
 * 往宿主 Activity 的 ActivityResultRegistry 里登记 3 把键，键名嵌父碎片的 who
 * （每实例一张 UUID）：FragmentManager:&lt;who&gt;:StartActivityForResult /
 * StartIntentSenderForResult / RequestPermissions。首页一个分类页（FolderFragment）
 * 就铸 3 把，约 150 个分类一整代约 450 把；碎片自己的登记键同理嵌 who
 * （fragment_&lt;who&gt;_rq#&lt;计数&gt;）。
 *
 * 滞留机制（同 dex 亲验）：注册表 onSaveInstanceState 全量写出 keyToRc、
 * onRestoreInstanceState 把存档里的键无条件全量绑回；键的出口只有两条——活登记的
 * 生命周期走到 ON_DESTROY 时自注销、活 FM 的 dispatchDestroy 注销。恢复出来的键
 * 没有登记本体、没有观察者，属主碎片若不在同一包的碎片名单里（上一代翻页碎片
 * 整代换新后 who 全变），就永远没人再认领，之后每次存档原样再写一遍，只涨不降。
 * 崩溃包实测注册键 201,988 字节、请求码 10,124 字节，折合约 1,265 把键、平均
 * 约 76 字符，与 FM 键形逐项吻合；当场活着的分类页只占约三分之一，其余全是死键。
 *
 * 清法（存档时同包一致性过滤）：本法在 BaseActivity.onSaveInstanceState 的
 * super 之后跑，此时注册表与碎片状态都已写进同一个 outState。先从本包的碎片
 * 状态里收齐全部 who（fragment_&lt;who&gt; 条目、含 childFragmentManager 递归层），
 * 再过滤注册键：嵌 who 的键（FM 三键与 fragment_ 登记键）只留 who 还在本包
 * 碎片名单里的；顶层 FM 三键（无 who 段）与 activity_rq# 等其余键一律不动。
 *
 * 活键为什么伤不到：能被恢复的碎片必在本包碎片名单里（恢复侧正是按这些
 * fragment_&lt;who&gt; 条目重建碎片，dex 亲验），名单外的 who 在下个进程里不会
 * 被任何碎片认领——新碎片铸新 who、恢复碎片必在名单内——其键既不能再登记、
 * 也不能被 launch（launch 只经属主 FM/碎片手里的 launcher），删之无损。
 * 退一步说，纵有名单外碎片在恢复时重挂子 FM，它也会以同 who 同键重新登记
 * （registerKey 现场绑新请求码），唯一可能丢的是「跨进程死亡时正在飞的
 * 一次废弃 API 结果」，咱家碎片不用那条路。
 *
 * 本法只删「属主已不在本包」的键，不按数量下刀、不整表清空；结构对不上
 * （缺包、键码两表不等长）整轮不动，失败只记日志、不许把存档本身弄崩。
 */
public final class RegistryKeyPrune {

    private static final String KEY_SAVED_STATE_REGISTRY = "androidx.lifecycle.BundlableSavedStateRegistry.key";
    private static final String KEY_ACTIVITY_RESULT = "android:support:activity-result";
    private static final String KEY_FRAGMENTS = "android:support:fragments";
    private static final String KEY_REGISTERED_KEYS = "KEY_COMPONENT_ACTIVITY_REGISTERED_KEYS";
    private static final String KEY_REGISTERED_RCS = "KEY_COMPONENT_ACTIVITY_REGISTERED_RCS";
    private static final String KEY_LAUNCHED_KEYS = "KEY_COMPONENT_ACTIVITY_LAUNCHED_KEYS";
    private static final String FRAGMENT_PREFIX = "fragment_";
    private static final String FM_PREFIX = "FragmentManager:";
    private static final String CHILD_FM_KEY = "childFragmentManager";
    private static final String[] FM_SUFFIXES = {"StartActivityForResult", "StartIntentSenderForResult", "RequestPermissions"};

    private RegistryKeyPrune() {
    }

    public static void pruneDeadKeys(Bundle outState) {
        try {
            if (outState == null) return;
            Bundle saved = outState.getBundle(KEY_SAVED_STATE_REGISTRY);
            if (saved == null) return;
            Bundle result = saved.getBundle(KEY_ACTIVITY_RESULT);
            Bundle fragments = saved.getBundle(KEY_FRAGMENTS);
            if (result == null || fragments == null) return;
            ArrayList<String> keys = result.getStringArrayList(KEY_REGISTERED_KEYS);
            ArrayList<Integer> rcs = result.getIntegerArrayList(KEY_REGISTERED_RCS);
            if (keys == null || rcs == null || keys.size() != rcs.size() || keys.isEmpty()) return;
            Set<String> liveWhos = new HashSet<>();
            collectFragmentWhos(fragments, liveWhos);
            ArrayList<String> keptKeys = new ArrayList<>(keys.size());
            ArrayList<Integer> keptRcs = new ArrayList<>(rcs.size());
            for (int i = 0; i < keys.size(); i++) {
                String key = keys.get(i);
                if (key != null && isDeadOwnerKey(key, liveWhos)) continue;
                keptKeys.add(key);
                keptRcs.add(rcs.get(i));
            }
            if (keptKeys.size() == keys.size()) return;
            result.putStringArrayList(KEY_REGISTERED_KEYS, keptKeys);
            result.putIntegerArrayList(KEY_REGISTERED_RCS, keptRcs);
            ArrayList<String> launched = result.getStringArrayList(KEY_LAUNCHED_KEYS);
            if (launched != null) {
                ArrayList<String> keptLaunched = new ArrayList<>(launched.size());
                for (String key : launched) {
                    if (key == null || !isDeadOwnerKey(key, liveWhos)) keptLaunched.add(key);
                }
                if (keptLaunched.size() != launched.size()) result.putStringArrayList(KEY_LAUNCHED_KEYS, keptLaunched);
            }
        } catch (Exception ignored) {
            android.util.Log.e("RegistryKeyPrune", "RegistryKeyPrune.pruneDeadKeys failed", ignored);
        }
    }

    /** 收齐一份碎片状态包里的全部 who：fragment_<who> 条目逐个收，顺 childFragmentManager 往下递归。 */
    private static void collectFragmentWhos(Bundle fragments, Set<String> out) {
        if (fragments == null) return;
        for (String key : fragments.keySet()) {
            if (key == null || !key.startsWith(FRAGMENT_PREFIX)) continue;
            out.add(key.substring(FRAGMENT_PREFIX.length()));
            Bundle state = fragments.getBundle(key);
            if (state != null) collectFragmentWhos(state.getBundle(CHILD_FM_KEY), out);
        }
    }

    /**
     * 判死：只判嵌 who 的两种键。FM 键形＝FragmentManager:[who:]后缀——无 who 段
     * 的是顶层 FM 三键、恒活；带 who 段的看 who 在不在名单。碎片键形＝
     * fragment_<who>_rq#<计数>，同样看名单。其余键（activity_rq# 等）一律不判。
     */
    private static boolean isDeadOwnerKey(String key, Set<String> liveWhos) {
        if (key.startsWith(FM_PREFIX)) {
            String rest = key.substring(FM_PREFIX.length());
            for (String suffix : FM_SUFFIXES) {
                if (rest.equals(suffix)) return false;
                if (rest.endsWith(":" + suffix)) {
                    return !liveWhos.contains(rest.substring(0, rest.length() - suffix.length() - 1));
                }
            }
            return false;
        }
        if (key.startsWith(FRAGMENT_PREFIX)) {
            int split = key.indexOf("_rq#", FRAGMENT_PREFIX.length());
            if (split > FRAGMENT_PREFIX.length()) {
                return !liveWhos.contains(key.substring(FRAGMENT_PREFIX.length(), split));
            }
        }
        return false;
    }
}
