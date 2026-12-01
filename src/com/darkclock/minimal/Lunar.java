package com.darkclock.minimal;

/**
 * 公历转农历（1900-2100），用于显示「马年十月廿三」这种农历日期。
 * 数据为标准的农历年编码表：低 4 位为闰月月份，bit16 表示闰月大小，
 * bit15..bit4 表示 12 个月的月大小。
 */
public final class Lunar {

    private static final int[] INFO = {
            0x04bd8, 0x04ae0, 0x0a570, 0x054d5, 0x0d260, 0x0d950, 0x16554, 0x056a0, 0x09ad0, 0x055d2, // 1900
            0x04ae0, 0x0a5b6, 0x0a4d0, 0x0d250, 0x1d255, 0x0b540, 0x0d6a0, 0x0ada2, 0x095b0, 0x14977, // 1910
            0x04970, 0x0a4b0, 0x0b4b5, 0x06a50, 0x06d40, 0x1ab54, 0x02b60, 0x09570, 0x052f2, 0x04970, // 1920
            0x06566, 0x0d4a0, 0x0ea50, 0x06e95, 0x05ad0, 0x02b60, 0x186e3, 0x092e0, 0x1c8d7, 0x0c950, // 1930
            0x0d4a0, 0x1d8a6, 0x0b550, 0x056a0, 0x1a5b4, 0x025d0, 0x092d0, 0x0d2b2, 0x0a950, 0x0b557, // 1940
            0x06ca0, 0x0b550, 0x15355, 0x04da0, 0x0a5b0, 0x14573, 0x052b0, 0x0a9a8, 0x0e950, 0x06aa0, // 1950
            0x0aea6, 0x0ab50, 0x04b60, 0x0aae4, 0x0a570, 0x05260, 0x0f263, 0x0d950, 0x05b57, 0x056a0, // 1960
            0x096d0, 0x04dd5, 0x04ad0, 0x0a4d0, 0x0d4d4, 0x0d250, 0x0d558, 0x0b540, 0x0b6a0, 0x195a6, // 1970
            0x095b0, 0x049b0, 0x0a974, 0x0a4b0, 0x0b27a, 0x06a50, 0x06d40, 0x0af46, 0x0ab60, 0x09570, // 1980
            0x04af5, 0x04970, 0x064b0, 0x074a3, 0x0ea50, 0x06b58, 0x055c0, 0x0ab60, 0x096d5, 0x092e0, // 1990
            0x0c960, 0x0d954, 0x0d4a0, 0x0da50, 0x07552, 0x056a0, 0x0abb7, 0x025d0, 0x092d0, 0x0cab5, // 2000
            0x0a950, 0x0b4a0, 0x0baa4, 0x0ad50, 0x055d9, 0x04ba0, 0x0a5b0, 0x15176, 0x052b0, 0x0a930, // 2010
            0x07954, 0x06aa0, 0x0ad50, 0x05b52, 0x04b60, 0x0a6e6, 0x0a4e0, 0x0d260, 0x0ea65, 0x0d530, // 2020
            0x05aa0, 0x076a3, 0x096d0, 0x04afb, 0x04ad0, 0x0a4d0, 0x1d0b6, 0x0d250, 0x0d520, 0x0dd45, // 2030
            0x0b5a0, 0x056d0, 0x055b2, 0x049b0, 0x0a577, 0x0a4b0, 0x0aa50, 0x1b255, 0x06d20, 0x0ada0, // 2040
            0x14b63, 0x09370, 0x049f8, 0x04970, 0x064b0, 0x168a6, 0x0ea50, 0x06b20, 0x1a6c4, 0x0aae0, // 2050
            0x0a2e0, 0x0d2e3, 0x0c960, 0x0d557, 0x0d4a0, 0x0da50, 0x05d55, 0x056a0, 0x0a6d0, 0x055d4, // 2060
            0x052d0, 0x0a9b8, 0x0a950, 0x0b4a0, 0x0b6a6, 0x0ad50, 0x055a0, 0x0aba4, 0x0a5b0, 0x052b0, // 2070
            0x0b273, 0x06930, 0x07337, 0x06aa0, 0x0ad50, 0x14b55, 0x04b60, 0x0a570, 0x054e4, 0x0d160, // 2080
            0x0e968, 0x0d520, 0x0daa0, 0x16aa6, 0x056d0, 0x04ae0, 0x0a9d4, 0x0a2d0, 0x0d150, 0x0f252, // 2090
            0x0d520                                                                                    // 2100
    };

    private static final String[] MONTH_CN = {"正", "二", "三", "四", "五", "六", "七", "八", "九", "十", "冬", "腊"};
    private static final String[] ZODIAC = {"鼠", "牛", "虎", "兔", "龙", "蛇", "马", "羊", "猴", "鸡", "狗", "猪"};

    private Lunar() {
    }

    private static int yearDays(int y) {
        int sum = 348;
        for (int i = 0x8000; i > 0x8; i >>= 1) {
            if ((INFO[y - 1900] & i) != 0) sum++;
        }
        return sum + leapDays(y);
    }

    private static int leapMonth(int y) {
        return INFO[y - 1900] & 0xf;
    }

    private static int leapDays(int y) {
        if (leapMonth(y) == 0) return 0;
        return (INFO[y - 1900] & 0x10000) != 0 ? 30 : 29;
    }

    private static int monthDays(int y, int m) {
        return (INFO[y - 1900] & (0x10000 >> m)) != 0 ? 30 : 29;
    }

    private static long daysFromCivil(int y, int m, int d) {
        y -= m <= 2 ? 1 : 0;
        long era = (y >= 0 ? y : y - 399) / 400;
        long yoe = y - era * 400;
        long doy = (153 * (m + (m > 2 ? -3 : 9)) + 2) / 5 + d - 1;
        long doe = yoe * 365 + yoe / 4 - yoe / 100 + doy;
        return era * 146097 + doe - 719468;
    }

    /**
     * 公历转农历。
     *
     * @return {农历年, 农历月, 农历日, 是否闰月}
     */
    public static int[] solarToLunar(int year, int month, int day) {
        int y = Math.max(1900, Math.min(2100, year));
        int offset = (int) (daysFromCivil(year, month, day)
                - daysFromCivil(1900, 1, 31));

        int lunarYear = 1900;
        while (offset > 0 && lunarYear < 2100) {
            int len = yearDays(lunarYear);
            if (offset >= len) {
                offset -= len;
                lunarYear++;
            } else {
                break;
            }
        }

        int leap = leapMonth(lunarYear);
        int resultMonth = 1;
        boolean resultLeap = false;
        int resultDay = offset + 1;
        boolean done = false;

        for (int m = 1; m <= 12 && !done; m++) {
            int len = monthDays(lunarYear, m);
            if (resultDay <= len) {
                resultMonth = m;
                resultLeap = false;
                done = true;
                break;
            }
            resultDay -= len;

            if (leap > 0 && m == leap) {
                int llen = leapDays(lunarYear);
                if (resultDay <= llen) {
                    resultMonth = m;
                    resultLeap = true;
                    done = true;
                    break;
                }
                resultDay -= llen;
            }
        }

        return new int[]{lunarYear, resultMonth, resultDay, resultLeap ? 1 : 0};
    }

    /** 例如「马年十月廿三」。 */
    public static String format(int year, int month, int day) {
        int[] l = solarToLunar(year, month, day);
        String zodiac = ZODIAC[Math.floorMod(l[0] - 4, 12)];
        String m = (l[3] == 1 ? "闰" : "") + MONTH_CN[Math.max(0, Math.min(11, l[1] - 1))] + "月";
        return zodiac + "年" + m + dayCn(l[2]);
    }

    /** 农历日：初一…三十。 */
    public static String dayCn(int d) {
        if (d == 10) return "初十";
        if (d == 20) return "二十";
        if (d == 30) return "三十";
        int tens = d / 10;
        String prefix;
        if (tens == 0) prefix = "初";
        else if (tens == 1) prefix = "十";
        else if (tens == 2) prefix = "廿";
        else prefix = "三";
        int unit = d % 10;
        String[] num = {"一", "二", "三", "四", "五", "六", "七", "八", "九"};
        if (unit == 0) return prefix + "十";
        return prefix + num[unit - 1];
    }
}
