package com.weihe.mgctoolbox;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Locale;

/**
 * 界面语言：跟随系统 / 简体中文 / English。
 *
 * 规则（用户 2026-12-19 定）：默认跟随系统；系统语言只要不是中文（zh 开头）
 * 就一律切英文，不做其它语种。
 */
public final class L10n {

    public static final String MODE_SYSTEM = "system";
    public static final String MODE_ZH = "zh";
    public static final String MODE_EN = "en";

    private static final String PREF = "mgctoolbox";

    private static String mode = MODE_SYSTEM;
    private static boolean zh = true;

    private L10n() { }

    public static void init(Context c) {
        SharedPreferences p = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        mode = p.getString("lang", MODE_SYSTEM);
        if (!MODE_ZH.equals(mode) && !MODE_EN.equals(mode)) mode = MODE_SYSTEM;
        if (MODE_ZH.equals(mode)) {
            zh = true;
        } else if (MODE_EN.equals(mode)) {
            zh = false;
        } else {
            String lang = Locale.getDefault().getLanguage();
            zh = lang != null && lang.toLowerCase(Locale.US).startsWith("zh");
        }
    }

    public static String getMode() {
        return mode;
    }

    public static void setMode(Context c, String m) {
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString("lang", m).apply();
        init(c);
    }

    public static boolean isZh() {
        return zh;
    }

    /** 当前语言下取对应文案。 */
    public static String s(String zhText, String enText) {
        return zh ? zhText : enText;
    }

    public static String modeLabel(String m) {
        if (MODE_ZH.equals(m)) return s("简体中文", "简体中文");
        if (MODE_EN.equals(m)) return s("English", "English");
        return s("跟随系统", "Follow system");
    }
}
