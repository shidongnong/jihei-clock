package com.darkclock.minimal;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

/**
 * 7 段数码管绘制工具。
 * 笔画端头做 45° 斜切，相邻笔画在拐角处自然留下菱形缺口，接近真实 LED 显示屏。
 */
public final class Led {

    private static final int A = 1;
    private static final int B = 2;
    private static final int C = 4;
    private static final int D = 8;
    private static final int E = 16;
    private static final int F = 32;
    private static final int G = 64;

    /** 数字宽高比（宽 : 高）。 */
    public static final float ASPECT = 0.48f;
    /** 笔画粗细相对数字宽度的比例。 */
    public static final float THICK = 0.215f;

    private Led() {
    }

    private static int mask(char c) {
        switch (c) {
            case '0': return A | B | C | D | E | F;
            case '1': return B | C;
            case '2': return A | B | G | E | D;
            case '3': return A | B | G | C | D;
            case '4': return F | G | B | C;
            case '5': return A | F | G | C | D;
            case '6': return A | F | G | E | C | D;
            case '7': return A | B | C;
            case '8': return A | B | C | D | E | F | G;
            case '9': return A | B | C | D | F | G;
            default: return 0;
        }
    }

    /** 数字占位宽度：'1' 收窄，避免与其他数字之间出现大片空白。 */
    public static float advance(char c, float digitW) {
        if (c == '1') return digitW * 0.74f;
        if (c == '-') return digitW * 1.05f;
        return digitW;
    }

    public static float charWidth(char c, float digitW, float dashW) {
        return c == '-' ? dashW : digitW;
    }

    /** 一串字符（数字与 '-'）的总宽度。 */
    public static float stringWidth(String s, float digitW, float dashW, float gap) {
        if (s == null || s.length() == 0) return 0f;
        float total = gap * (s.length() - 1);
        for (int i = 0; i < s.length(); i++) {
            total += charWidth(s.charAt(i), digitW, dashW);
        }
        return total;
    }

    /**
     * 画一串数字/横线，返回结束时的 x 坐标。
     *
     * @param x     左边界
     * @param yTop  顶部
     * @param digitW 单个数字宽度
     * @param digitH 数字高度
     * @param gap   字间距
     */
    public static float drawString(Canvas c, String s, float x, float yTop,
                                   float digitW, float digitH, float gap, Paint p) {
        if (s == null) return x;
        float dashW = digitW * 0.90f;
        float cursor = x;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '-') {
                horizontal(c, cursor, cursor + dashW, yTop + digitH * 0.5f,
                        digitH * THICK * 0.62f, p, digitH * THICK * 0.30f);
            } else {
                drawDigit(c, ch, cursor, yTop, digitW, digitH, p);
            }
            cursor += charWidth(ch, digitW, dashW) + gap;
        }
        return cursor - gap;
    }

    public static void drawDigit(Canvas c, char ch, float x, float yTop,
                                 float w, float h, Paint p) {
        int m = mask(ch);
        if (m == 0) return;
        float t = w * THICK;
        float t2 = t / 2f;
        float xL = x + t2;
        float xR = x + w - t2;
        if (ch == '1') {
            // 「1」只有右侧上下两段，落在同一根竖轴上；把它移到数字格中轴，避免溢出压到下一个数字
            xL = xR = x + w / 2f;
        }
        float yT = yTop + t2;
        float yM = yTop + h / 2f;
        float yB = yTop + h - t2;

        if ((m & A) != 0) horizontal(c, xL, xR, yT, t, p, t2);
        if ((m & D) != 0) horizontal(c, xL, xR, yB, t, p, t2);
        if ((m & G) != 0) horizontal(c, xL, xR, yM, t, p, t2);
        if ((m & F) != 0) vertical(c, yT, yM, xL, t, p, t2);
        if ((m & E) != 0) vertical(c, yM, yB, xL, t, p, t2);
        if ((m & B) != 0) vertical(c, yT, yM, xR, t, p, t2);
        if ((m & C) != 0) vertical(c, yM, yB, xR, t, p, t2);
    }

    /** 冒号：上下两个圆点。 */
    public static void drawColon(Canvas c, float cx, float yTop, float h, float t, Paint p,
                                 boolean upperVisible, boolean lowerVisible) {
        float r = t * 0.56f;
        if (upperVisible) c.drawCircle(cx, yTop + h * 0.30f, r, p);
        if (lowerVisible) c.drawCircle(cx, yTop + h * 0.70f, r, p);
    }

    private static void horizontal(Canvas c, float x1, float x2, float yc,
                                   float t, Paint p, float tip) {
        float notch = t * 0.05f;
        x1 += notch;
        x2 -= notch;
        Path path = new Path();
        path.moveTo(x1, yc);
        path.lineTo(x1 + tip, yc - t / 2f);
        path.lineTo(x2 - tip, yc - t / 2f);
        path.lineTo(x2, yc);
        path.lineTo(x2 - tip, yc + t / 2f);
        path.lineTo(x1 + tip, yc + t / 2f);
        path.close();
        c.drawPath(path, p);
    }

    private static void vertical(Canvas c, float y1, float y2, float xc,
                                 float t, Paint p, float tip) {
        float notch = t * 0.05f;
        y1 += notch;
        y2 -= notch;
        Path path = new Path();
        path.moveTo(xc, y1);
        path.lineTo(xc + t / 2f, y1 + tip);
        path.lineTo(xc + t / 2f, y2 - tip);
        path.lineTo(xc, y2);
        path.lineTo(xc - t / 2f, y2 - tip);
        path.lineTo(xc - t / 2f, y1 + tip);
        path.close();
        c.drawPath(path, p);
    }
}
