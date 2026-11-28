package com.xingchen.tv.theme;

public class XingChenTheme {

    public static final String WP_BUILTIN = "builtin";
    public static final String WP_LOCAL = "local";
    public static final String WP_URL = "url";
    public static final String WP_COLOR = "color";

    /** 表面皮：磨砂＝现行半透磨砂（默认值，存量用户零变化）。 */
    public static final String SKIN_MOSHA = "mosha";
    /** 表面皮：素白＝实底纯白。 */
    public static final String SKIN_SUBAI = "subai";

    public String wallpaperType = WP_BUILTIN;
    public String wallpaperValue = "shanjian";
    public int glassAlpha = 55;
    public boolean wallpaperBlur = false;
    public String skin = SKIN_MOSHA;

    public boolean isSubai() {
        return SKIN_SUBAI.equals(skin);
    }

    public static XingChenTheme load(android.content.Context ctx) {
        XingChenTheme t = new XingChenTheme();
        android.content.SharedPreferences sp = ctx.getSharedPreferences("xingchen", android.content.Context.MODE_PRIVATE);
        t.wallpaperType = sp.getString("wallpaper_type", WP_BUILTIN);
        t.wallpaperValue = sp.getString("wallpaper_value", "shanjian");
        String oldWp = sp.getString("wallpaper", "shanjian");
        if (!"shanjian".equals(oldWp) && WP_BUILTIN.equals(t.wallpaperType)) {
            if ("color".equals(oldWp)) {
                t.wallpaperType = WP_COLOR;
                t.wallpaperValue = sp.getString("wallpaper_color", "#8fb0d1");
            }
        }
        t.glassAlpha = sp.getInt("glass_alpha", 55);
        t.wallpaperBlur = sp.getBoolean("wallpaper_blur", false);
        t.skin = sp.getString("skin", SKIN_MOSHA);
        return t;
    }

    public void save(android.content.Context ctx) {
        android.content.SharedPreferences.Editor e = ctx.getSharedPreferences("xingchen", android.content.Context.MODE_PRIVATE).edit();
        e.putString("wallpaper_type", wallpaperType);
        e.putString("wallpaper_value", wallpaperValue);
        e.putInt("glass_alpha", glassAlpha);
        e.putBoolean("wallpaper_blur", wallpaperBlur);
        e.putString("skin", skin);
        e.apply();
    }
}
