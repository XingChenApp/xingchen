package com.fongmi.android.tv.ui.activity;

/**
 * 素白套开屏入口（B10 开屏配套，2026-11-24）：转交逻辑与磨砂套完全同一份
 * （父类 SplashActivity.onCreate 原样继承，本类零代码），唯一差别是清单
 * 主题挂 Theme.Splash.Subai（清冷白底 #FCFCFD＋深金标 #B8862E）。
 *
 * 为什么要多一个类：清单主题是静态的，运行时读 SP 选不了；activity-alias
 * 又不许挂主题。所以桌面入口分两条——磨砂走父类本体（现行条目一字未动、
 * 默认启用），素白走本类＋默认关闭的别名 SplashSubaiEntry，两条入口由
 * ThemeManager.syncSplashEntry 按当前皮启停（先启新、后停旧）。
 */
public class SplashSubaiActivity extends SplashActivity {
}
