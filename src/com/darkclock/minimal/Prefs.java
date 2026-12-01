package com.darkclock.minimal;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;

/** 偏好存储 + 各档位常量（v3.1：字号/间距/速度可键盘输入）。 */
public final class Prefs {

    public static final String FILE = "clock_prefs";

    public static final String STYLE = "style";          // 0=细体 1=数码管 2=粗体
    public static final String PALETTE = "palette";      // 字体颜色档位
    public static final String BREATH = "breath";        // 随机变色
    public static final String BREATH_SEC = "breath_sec_f";  // 变色间隔（秒，浮点）
    public static final String CLOCK_SCALE = "clock_scale_f"; // 时钟字号倍率
    public static final String CAL_SCALE = "cal_scale_f";     // 日历字号倍率
    public static final String GAP_RATIO = "gap_ratio_f";     // 字间距（相对字宽）
    public static final String BURN_SEC = "burn_sec_f";       // 位移速度：走一格秒数
    public static final String BURN_PX = "burn_px_f";         // 位移步长：一格固定多少像素
    public static final String LAYOUT_BELOW = "layout_below"; // true=日期在下
    public static final String SEC = "show_seconds";
    public static final String DATE = "show_date";
    public static final String LUNAR = "show_lunar";
    public static final String BATT = "show_battery";
    public static final String TEMP = "show_temp";
    public static final String H24 = "hour_mode";        // 0=跟随系统 1=24小时 2=12小时
    public static final String BURN = "burn_in";
    public static final String BLINK = "blink_colon";
    public static final String AMBER = "amber_mode";
    public static final String BOOT = "boot_start";
    public static final String BRIGHT = "brightness";    // -1=自动, 其余为百分比
    public static final String ORIENT = "orientation";   // 0=自动 1=横屏 2=竖屏
    public static final String AUTO_DN = "auto_daynight";      // 日夜自动切换
    public static final String DAY_BRIGHT = "day_bright";      // 日间亮度 %
    public static final String NIGHT_BRIGHT = "night_bright";  // 夜间亮度 %
    public static final String NIGHT_START = "night_start_min"; // 夜间开始（当天第几分钟）
    public static final String NIGHT_END = "night_end_min";     // 夜间结束（当天第几分钟）

    /** 字体颜色档位（偏冷到偏暖，都是浅色，纯黑底上不刺眼）。 */
    public static final int[] PALETTE_COLORS = {
            0xFFC9D3EC, // 冰蓝
            0xFFFFFFFF, // 纯白
            0xFF6FE7F2, // 青
            0xFF7CF29B, // 绿
            0xFFFFB36B, // 琥珀
            0xFFFF7AD9, // 品红
            0xFFB79CFF, // 紫
            0xFFFF8A5C  // 橙红
    };

    public static final String[] PALETTE_NAMES = {
            "冰蓝", "纯白", "青色", "绿色", "琥珀", "品红", "紫色", "橙红"
    };

    /** 手动亮度可选值（-1 表示跟随系统）。 */
    public static final int[] BRIGHT_STEPS = {10, 30, 50, 80, 100};

    public static final float DEFAULT_CLOCK_SCALE = 1.0f;
    public static final float DEFAULT_CAL_SCALE = 1.9f;
    public static final float DEFAULT_GAP_RATIO = 0.28f;
    public static final float DEFAULT_BURN_SEC = 10.0f;
    public static final float DEFAULT_BURN_PX = 80.0f;
    public static final float DEFAULT_BREATH_SEC = 20.0f;
    public static final int DEFAULT_MANUAL_BRIGHT = 20;
    public static final int DEFAULT_DAY_BRIGHT = 80;
    public static final int DEFAULT_NIGHT_BRIGHT = 20;
    public static final int DEFAULT_NIGHT_START = 18 * 60;   // 18:00
    public static final int DEFAULT_NIGHT_END = 6 * 60;      // 06:00

    private Prefs() {
    }

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public static boolean getBool(Context c, String key, boolean def) {
        return sp(c).getBoolean(key, def);
    }

    /** 面板打开时拍一张快照，点「返回」时整表回滚，做到“返回不更改设置”。 */
    public static java.util.Map<String, ?> snapshot(Context c) {
        return new java.util.HashMap<String, Object>(sp(c).getAll());
    }

    public static void restore(Context c, java.util.Map<String, ?> snap) {
        SharedPreferences.Editor e = sp(c).edit().clear();
        if (snap != null) {
            for (java.util.Map.Entry<String, ?> en : snap.entrySet()) {
                Object v = en.getValue();
                if (v instanceof Boolean) e.putBoolean(en.getKey(), (Boolean) v);
                else if (v instanceof Float) e.putFloat(en.getKey(), (Float) v);
                else if (v instanceof Integer) e.putInt(en.getKey(), (Integer) v);
                else if (v instanceof Long) e.putLong(en.getKey(), (Long) v);
                else if (v instanceof String) e.putString(en.getKey(), (String) v);
            }
        }
        e.commit();
    }

    public static void setBool(Context c, String key, boolean value) {
        sp(c).edit().putBoolean(key, value).apply();
    }

    public static int getInt(Context c, String key, int def) {
        return sp(c).getInt(key, def);
    }

    public static void setInt(Context c, String key, int value) {
        sp(c).edit().putInt(key, value).apply();
    }

    public static float getFloat(Context c, String key, float def) {
        try {
            return sp(c).getFloat(key, def);
        } catch (Throwable t) {
            return def;
        }
    }

    public static void setFloat(Context c, String key, float value) {
        sp(c).edit().putFloat(key, value).apply();
    }

    public static String getStr(Context c, String key, String def) {
        return sp(c).getString(key, def);
    }

    public static void setStr(Context c, String key, String value) {
        sp(c).edit().putString(key, value).apply();
    }

    public static long getLong(Context c, String key, long def) {
        return sp(c).getLong(key, def);
    }

    public static void setLong(Context c, String key, long value) {
        sp(c).edit().putLong(key, value).apply();
    }

    // ---------------------------------------------------------------- 数值与标签

    /** 整数显示为「3」，小数显示为「3.5」。 */
    public static String numLabel(float v) {
        if (Math.abs(v - Math.round(v)) < 0.05f) return String.valueOf(Math.round(v));
        return String.format(java.util.Locale.US, "%.1f", v);
    }

    public static String styleLabel(Context c) {
        int s = getInt(c, STYLE, 1);
        return s == 1 ? "数码管" : (s == 2 ? "粗体" : "细体");
    }

    public static int paletteColor(Context c) {
        int i = getInt(c, PALETTE, 0);
        if (i < 0 || i >= PALETTE_COLORS.length) i = 0;
        return PALETTE_COLORS[i];
    }

    public static String paletteLabel(Context c) {
        int i = getInt(c, PALETTE, 0);
        if (i < 0 || i >= PALETTE_NAMES.length) i = 0;
        return PALETTE_NAMES[i];
    }

    /** 字号倍率：只保底，不封顶（上限只做数值健壮性保护）。 */
    public static float clockScale(Context c) {
        float v = getFloat(c, CLOCK_SCALE, DEFAULT_CLOCK_SCALE);
        if (!(v > 0f) || Float.isNaN(v) || Float.isInfinite(v)) v = DEFAULT_CLOCK_SCALE;
        if (v < 0.2f) v = 0.2f;
        return v;
    }

    public static float calScale(Context c) {
        float v = getFloat(c, CAL_SCALE, DEFAULT_CAL_SCALE);
        if (!(v > 0f) || Float.isNaN(v) || Float.isInfinite(v)) v = DEFAULT_CAL_SCALE;
        if (v < 0.2f) v = 0.2f;
        return v;
    }

    public static float gapRatio(Context c) {
        float v = getFloat(c, GAP_RATIO, DEFAULT_GAP_RATIO);
        if (v < 0.05f) v = 0.05f;
        if (v > 1.2f) v = 1.2f;
        return v;
    }

    /** 防烧屏：一格固定多少像素（与屏幕尺寸无关，默认 80px）。 */
    public static float burnPx(Context c) {
        float v = getFloat(c, BURN_PX, DEFAULT_BURN_PX);
        if (!(v > 0f) || Float.isNaN(v) || Float.isInfinite(v)) v = DEFAULT_BURN_PX;
        if (v < 2f) v = 2f;
        if (v > 600f) v = 600f;
        return v;
    }

    /** 防烧屏：走一格（固定 burnPx 像素）用多少秒，越小越快。 */
    public static float burnSeconds(Context c) {
        float v = getFloat(c, BURN_SEC, DEFAULT_BURN_SEC);
        if (v < 0.3f) v = 0.3f;
        if (v > 600f) v = 600f;
        return v;
    }

    /** 随机变色间隔（秒）。 */
    public static float breathSeconds(Context c) {
        float v = getFloat(c, BREATH_SEC, DEFAULT_BREATH_SEC);
        if (v < 1f) v = 1f;
        if (v > 3600f) v = 3600f;
        return v;
    }

    // ---------------------------------------------------------------- 日夜模式

    public static boolean autoDayNight(Context c) {
        return getBool(c, AUTO_DN, true);
    }

    public static int dayBright(Context c) {
        int v = getInt(c, DAY_BRIGHT, DEFAULT_DAY_BRIGHT);
        return v < 1 ? 1 : (v > 100 ? 100 : v);
    }

    public static int nightBright(Context c) {
        int v = getInt(c, NIGHT_BRIGHT, DEFAULT_NIGHT_BRIGHT);
        return v < 1 ? 1 : (v > 100 ? 100 : v);
    }

    public static int nightStart(Context c) {
        int v = getInt(c, NIGHT_START, DEFAULT_NIGHT_START);
        return v < 0 ? 0 : (v > 1439 ? 1439 : v);
    }

    public static int nightEnd(Context c) {
        int v = getInt(c, NIGHT_END, DEFAULT_NIGHT_END);
        return v < 0 ? 0 : (v > 1439 ? 1439 : v);
    }

    /** 当前分钟数是否落在夜间区间（支持跨零点，如 22:00→07:00）。 */
    public static boolean isNight(Context c, int minutes) {
        int st = nightStart(c);
        int en = nightEnd(c);
        if (st == en) return false;
        if (st < en) return minutes >= st && minutes < en;
        return minutes >= st || minutes < en;
    }

    public static boolean isNightNow(Context c) {
        java.util.Calendar cal = java.util.Calendar.getInstance();
        return isNight(c, cal.get(java.util.Calendar.HOUR_OF_DAY) * 60
                + cal.get(java.util.Calendar.MINUTE));
    }

    /** 手动亮度（已夹到 1～100，不再有「自动/跟随系统」）。 */
    public static int manualBright(Context c) {
        int v = getInt(c, BRIGHT, DEFAULT_MANUAL_BRIGHT);
        return v < 1 ? DEFAULT_MANUAL_BRIGHT : (v > 100 ? 100 : v);
    }

    /** 实际该用的亮度：日夜自动时按当前时段取，关闭时用「屏幕亮度」。 */
    public static int effectiveBrightness(Context c) {
        if (!autoDayNight(c)) return manualBright(c);
        return isNightNow(c) ? nightBright(c) : dayBright(c);
    }

    /** 分钟数 -> "22:00"。 */
    public static String timeLabel(int minutes) {
        int m = minutes < 0 ? 0 : (minutes > 1439 ? 1439 : minutes);
        return String.format(java.util.Locale.US, "%02d:%02d", m / 60, m % 60);
    }

    /** 默认值：数码管、冰蓝、字号 100%、字间距标准、日期在上、防烧屏开（3 秒/格）。 */
    public static void reset(Context c) {
        sp(c).edit()
                .putInt(STYLE, 1)
                .putInt(PALETTE, 0)
                .putBoolean(BREATH, false)
                .putFloat(BREATH_SEC, DEFAULT_BREATH_SEC)
                .putFloat(CLOCK_SCALE, DEFAULT_CLOCK_SCALE)
                .putFloat(CAL_SCALE, DEFAULT_CAL_SCALE)
                .putFloat(GAP_RATIO, DEFAULT_GAP_RATIO)
                .putBoolean(LAYOUT_BELOW, false)
                .putFloat(BURN_SEC, DEFAULT_BURN_SEC)
                .putBoolean(SEC, false)
                .putBoolean(DATE, true)
                .putBoolean(LUNAR, true)
                .putBoolean(BATT, false)
                .putBoolean(TEMP, true)
                .putInt(H24, 1)
                .putBoolean(BURN, true)
                .putBoolean(BLINK, false)
                .putBoolean(AMBER, false)
                .putBoolean(BOOT, false)
                .putInt(BRIGHT, DEFAULT_DAY_BRIGHT)
                .putInt(ORIENT, 0)
                .putBoolean(AUTO_DN, true)
                .putInt(DAY_BRIGHT, DEFAULT_DAY_BRIGHT)
                .putInt(NIGHT_BRIGHT, DEFAULT_NIGHT_BRIGHT)
                .putInt(NIGHT_START, DEFAULT_NIGHT_START)
                .putInt(NIGHT_END, DEFAULT_NIGHT_END)
                .apply();
    }

    /** 把亮度值推到下一个档位，返回新值。 */
    public static int nextBrightness(int current) {
        for (int i = 0; i < BRIGHT_STEPS.length; i++) {
            if (BRIGHT_STEPS[i] == current) {
                return BRIGHT_STEPS[(i + 1) % BRIGHT_STEPS.length];
            }
        }
        return 30;
    }

    public static String brightnessLabel(int v) {
        return (v < 1 ? DEFAULT_DAY_BRIGHT : v) + "%";
    }
}
