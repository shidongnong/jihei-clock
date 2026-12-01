package com.darkclock.minimal;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.InputType;
import android.text.format.DateFormat;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Locale;
import java.util.Random;

/**
 * 时钟界面（全部自绘）v3.1：
 * - 三种字体：数码管 / 粗体 / 细体；时钟字号与日历字号分开设置
 * - 竖屏表头分两行（日期+星期 / 农历+温度），横屏单行
 * - 防烧屏位移：桌球式反弹，速度以「秒/格」计，可键盘输入
 * - 冒号熄灭 alpha=0 完全隐藏
 */
public class ClockView extends View {

    public interface Host {
        void onBrightnessCycle();

        void onSetBrightness(int value);

        void onPrefsChanged();
    }

    private static final int ROW_STYLE = 1;
    private static final int ROW_COLOR = 2;
    private static final int ROW_BREATH = 3;
    private static final int ROW_BREATH_SEC = 4;
    private static final int ROW_CLOCK_SIZE = 5;
    private static final int ROW_CAL_SIZE = 6;
    private static final int ROW_GAP = 7;
    private static final int ROW_LAYOUT = 8;
    private static final int ROW_SEC = 9;
    private static final int ROW_DATE = 10;
    private static final int ROW_LUNAR = 11;
    private static final int ROW_TEMP = 12;
    private static final int ROW_BATT = 13;
    private static final int ROW_H24 = 14;
    private static final int ROW_ORIENT = 15;
    private static final int ROW_BLINK = 16;
    private static final int ROW_BURN = 17;
    private static final int ROW_BURN_SPEED = 18;
    private static final int ROW_BURN_PX = 30;
    private static final int ROW_BRIGHT = 19;
    private static final int ROW_AUTO_DN = 22;
    private static final int ROW_DAY_BRIGHT = 23;
    private static final int ROW_NIGHT_BRIGHT = 24;
    private static final int ROW_NIGHT_START = 25;
    private static final int ROW_NIGHT_END = 26;
    private static final int ROW_BACK = 27;
    private static final int ROW_SAVE = 28;
    private static final int ROW_BOOT = 29;
    private static final int ROW_RESET = 20;
    private static final int ROW_CLOSE = 21;

    private final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Paint sp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Paint lp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Paint op = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Paint dp = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Typeface thin;
    private final Typeface bold;
    private final Rect tmp = new Rect();
    private final Rect dateBox = new Rect();
    private final Rect secBox = new Rect();
    // v4.2：日历行（表头文字）的命中区域，单击它进入日历查看界面
    private final Rect headerHit = new Rect();

    private Host host;

    private float posX = -1f;
    private float posY = -1f;
    private float velX = 0f;
    private float velY = 0f;
    private long lastFrame = 0L;
    private float contentW = 0f;
    private float contentH = 0f;
    private float edgeInset = 0f;
    // 本帧“真正画到墨”的边界（相对绘制原点），用来做撞边判定，避免按布局盒撞边留白
    private float visL = 0f, visR = 0f, visT = 0f, visB = 0f;
    private float accL, accR, accT, accB;
    private boolean burnInit = false;

    private int breathColor = 0;
    private long breathAt = 0L;
    private final Random rnd = new Random();

    private int batteryPct = -1;
    private Integer temperature = null;

    private boolean overlayVisible = false;
    private final ArrayList<Row> rows = new ArrayList<Row>();
    private final ArrayList<RectF> rowRects = new ArrayList<RectF>();
    private int pressedRow = -1;
    private final GestureDetector gestures;

    public ClockView(Context context) {
        super(context);
        thin = Typeface.create("sans-serif-thin", Typeface.NORMAL);
        bold = Typeface.create("sans-serif", Typeface.BOLD);
        tp.setTypeface(thin);
        sp.setTypeface(thin);
        lp.setTypeface(thin);
        op.setTypeface(thin);
        setClickable(true);
        gestures = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) {
                return true;
            }

            @Override
            public boolean onSingleTapConfirmed(MotionEvent e) {
                // v4.2：单击「日历」那一行文字 → 进入日历查看界面
                if (!overlayVisible && headerHit.width() > 0
                        && headerHit.contains((int) e.getX(), (int) e.getY())) {
                    openCalendar();
                    return true;
                }
                if (!overlayVisible && host != null) {
                    host.onBrightnessCycle();
                }
                return true;
            }

            @Override
            public void onLongPress(MotionEvent e) {
                if (!overlayVisible) {
                    showOverlay();
                }
            }
        });
    }

    public void setHost(Host h) {
        host = h;
    }

    /** v4.2：打开日历查看界面。 */
    private void openCalendar() {
        try {
            Intent i = new Intent(getContext(), CalendarActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(i);
        } catch (Exception e) {
            android.util.Log.e("DarkClock", "calendar fail", e);
        }
    }

    /** v4.2：锁屏时只显示时钟，触摸一律吞掉，解锁后才能操作。 */
    public void setBatteryLevel(int pct) {
        if (pct != batteryPct) {
            batteryPct = pct;
            invalidate();
        }
    }

    public void setTemperature(Integer c) {
        temperature = c;
        invalidate();
    }

    public boolean isOverlayVisible() {
        return overlayVisible;
    }

    /** 面板打开时的偏好快照：点「返回」整表回滚，等于本次修改全部不作数。 */
    private java.util.Map<String, ?> prefsSnapshot;

    public void showOverlay() {
        prefsSnapshot = Prefs.snapshot(getContext());
        overlayVisible = true;
        pressedRow = -1;
        invalidate();
    }

    public void hideOverlay() {
        overlayVisible = false;
        pressedRow = -1;
        invalidate();
    }

    public void onTick() {
        invalidate();
    }

    public void onFrame() {
        updateBurn();
        if (Prefs.getBool(getContext(), Prefs.BREATH, true)) {
            updateBreath();
        }
        invalidate();
    }

    // ================================================================== 位移（桌球式反弹）

    private void updateBurn() {
        long nowMs = System.currentTimeMillis();
        float dt = lastFrame == 0L ? 0f : (nowMs - lastFrame) / 1000f;
        lastFrame = nowMs;
        if (dt > 2f) dt = 2f;

        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0 || contentW <= 0f || contentH <= 0f) return;

        edgeInset = dp(2f);
        // 用实际墨迹边界算行程：左边贴 edgeInset、右边贴 w-edgeInset，两侧都能撞到边
        float loX = edgeInset - visL;
        float hiX = w - edgeInset - visR;
        float loY = edgeInset - visT;
        float hiY = h - edgeInset - visB;
        if (hiX < loX) {
            loX = hiX = (loX + hiX) / 2f;
        }
        if (hiY < loY) {
            loY = hiY = (loY + hiY) / 2f;
        }

        Context ctx = getContext();
        if (!Prefs.getBool(ctx, Prefs.BURN, true)) {
            posX = (loX + hiX) / 2f;
            posY = (loY + hiY) / 2f;
            velX = 0f;
            velY = 0f;
            burnInit = false;
            return;
        }

        float sec = Math.max(0.2f, Prefs.burnSeconds(ctx));

        if (!burnInit) {
            posX = (loX + hiX) / 2f;
            posY = (loY + hiY) / 2f;
            burnInit = true;
            return;
        }

        // 内容尺寸/方向变了，行程变了，先把位置拉回范围内
        posX = Math.max(loX, Math.min(hiX, posX));
        posY = Math.max(loY, Math.min(hiY, posY));

        // 速度沿用「秒/格」语义，但一格现在是固定像素（默认 80px，跟屏幕尺寸无关），45° 斜着走；
        // 行程由布局阶段预留的 10% 留白保证，横屏竖屏都不会一边几乎不动、另一边飞快。
        float unit = Prefs.burnPx(ctx);
        float speed = unit / sec;
        float rangeX = hiX - loX;
        float rangeY = hiY - loY;
        float vx = rangeX > 1f ? speed * 0.72f : 0f;
        float vy = rangeY > 1f ? speed * 0.69f : 0f;
        if (velX < 0f) vx = -vx;
        if (velY < 0f) vy = -vy;

        posX += vx * dt;
        posY += vy * dt;

        if (rangeX > 1f) {
            if (posX <= loX) {
                posX = 2f * loX - posX;
                vx = -vx;
            } else if (posX >= hiX) {
                posX = 2f * hiX - posX;
                vx = -vx;
            }
            posX = Math.max(loX, Math.min(hiX, posX));
        }
        if (rangeY > 1f) {
            if (posY <= loY) {
                posY = 2f * loY - posY;
                vy = -vy;
            } else if (posY >= hiY) {
                posY = 2f * hiY - posY;
                vy = -vy;
            }
            posY = Math.max(loY, Math.min(hiY, posY));
        }
        velX = vx;
        velY = vy;
    }

    private void resetBurn() {
        posX = -1f;
        posY = -1f;
        burnInit = false;
        velX = 0f;
        velY = 0f;
        lastFrame = 0L;
    }

    private void updateBreath() {
        long now = System.currentTimeMillis();
        float sec = Math.max(1f, Prefs.breathSeconds(getContext()));
        if (breathAt == 0L || now - breathAt >= (long) (sec * 1000f)) {
            breathAt = now;
            float hue = rnd.nextFloat() * 360f;
            breathColor = Color.HSVToColor(new float[]{hue, 0.45f, 0.97f});
        }
    }

    // ================================================================== 颜色与小工具

    private int mainColor() {
        if (Prefs.getBool(getContext(), Prefs.BREATH, true)) {
            if (breathColor == 0) updateBreath();
            return breathColor;
        }
        return Prefs.paletteColor(getContext());
    }

    private static int dim(int color, float k) {
        int a = Color.alpha(color);
        return Color.argb(a, (int) (Color.red(color) * k),
                (int) (Color.green(color) * k), (int) (Color.blue(color) * k));
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    private boolean use24h() {
        int mode = Prefs.getInt(getContext(), Prefs.H24, 1);
        if (mode == 1) return true;
        if (mode == 2) return false;
        return DateFormat.is24HourFormat(getContext());
    }

    private String weekdayCn(Calendar now) {
        String[] names = {"星期日", "星期一", "星期二", "星期三", "星期四", "星期五", "星期六"};
        return names[now.get(Calendar.DAY_OF_WEEK) - 1];
    }

    private String dateDigits(Calendar now) {
        return String.format(Locale.US, "%d-%02d-%02d",
                now.get(Calendar.YEAR), now.get(Calendar.MONTH) + 1,
                now.get(Calendar.DAY_OF_MONTH));
    }

    private String lunarText(Calendar now) {
        if (!Prefs.getBool(getContext(), Prefs.LUNAR, true)) return "";
        return Lunar.format(now.get(Calendar.YEAR), now.get(Calendar.MONTH) + 1,
                now.get(Calendar.DAY_OF_MONTH));
    }

    private String tempText() {
        if (!Prefs.getBool(getContext(), Prefs.TEMP, true) || temperature == null) return "";
        return temperature + "℃";
    }

    private boolean burnOn() {
        return Prefs.getBool(getContext(), Prefs.BURN, true);
    }

    // 注意：posX 贴左边时会小于 0（行程本来就要为负），判断必须用 burnInit，
    // 不能用 posX >= 0 这种哨兵，否则到左边缘会瞬间掉回屏幕中心。
    private float originX(int w) {
        return burnOn() && burnInit ? posX : (w - contentW) / 2f;
    }

    private float originY(int h) {
        return burnOn() && burnInit ? posY : (h - contentH) / 2f;
    }

    // ---------------------------------------------------------------- 墨迹边界累积

    private void beginInk() {
        accL = Float.MAX_VALUE;
        accR = -Float.MAX_VALUE;
        accT = Float.MAX_VALUE;
        accB = -Float.MAX_VALUE;
    }

    private void addInk(float l, float r, float t, float b) {
        if (l < accL) accL = l;
        if (r > accR) accR = r;
        if (t < accT) accT = t;
        if (b > accB) accB = b;
    }

    private void endInk() {
        if (accR > accL && accB > accT) {
            visL = accL;
            visR = accR;
            visT = accT;
            visB = accB;
        } else {
            visL = 0f;
            visR = contentW;
            visT = 0f;
            visB = contentH;
        }
    }

    /** 数码管单字的墨迹宽度：'1' 只有中间两条竖线，其余近似占满整格。 */
    private void inkLedDigit(char ch, float x, float y, float w, float h) {
        float inkW = ch == '1' ? w * Led.THICK : w * 0.94f;
        addInk(x + (w - inkW) / 2f, x + (w + inkW) / 2f, y, y + h);
    }

    /** 文字串的墨迹边界：centered=true 时 x 为中心，否则 x 为左端。 */
    private void inkText(Paint p, String txt, float x, float baseline, boolean centered) {
        if (txt == null || txt.length() == 0) return;
        Rect r = tmp;
        p.getTextBounds(txt, 0, txt.length(), r);
        float left = centered ? x + r.left - p.measureText(txt) / 2f : x + r.left;
        float right = centered ? x + r.right - p.measureText(txt) / 2f : x + r.right;
        addInk(left, right, baseline + r.top, baseline + r.bottom);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        try {
            int style = Prefs.getInt(getContext(), Prefs.STYLE, 1);
            if (style == 1) {
                renderLed(canvas);
            } else {
                renderText(canvas, style == 2);
            }
            if (overlayVisible) {
                drawOverlay(canvas);
            }
        } catch (Throwable t) {
            canvas.drawColor(0xFF000000);
            drawFallback(canvas);
        }
    }

    private void drawFallback(Canvas canvas) {
        try {
            Calendar now = Calendar.getInstance();
            String t = String.format(Locale.US, "%02d:%02d",
                    now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE));
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(0xFFFFFFFF);
            p.setTextSize(Math.min(getWidth(), getHeight()) * 0.26f);
            p.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(t, getWidth() / 2f, getHeight() / 2f, p);
        } catch (Throwable ignored) {
        }
    }

    // ================================================================== 数码管样式

    private void renderLed(Canvas c) {
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) return;

        Context ctx = getContext();
        int color = mainColor();
        int lineColor = dim(color, 0.72f);

        Calendar now = Calendar.getInstance();
        boolean is24 = use24h();
        int h24 = now.get(Calendar.HOUR_OF_DAY);
        int hour = is24 ? h24 : (h24 % 12 == 0 ? 12 : h24 % 12);
        String hs = String.format(Locale.US, "%02d", hour);
        String ms = String.format(Locale.US, "%02d", now.get(Calendar.MINUTE));
        String ss = String.format(Locale.US, "%02d", now.get(Calendar.SECOND));

        boolean showSec = Prefs.getBool(ctx, Prefs.SEC, true);
        boolean blink = Prefs.getBool(ctx, Prefs.BLINK, true);
        boolean showDate = Prefs.getBool(ctx, Prefs.DATE, true);
        boolean dateBelow = Prefs.getBool(ctx, Prefs.LAYOUT_BELOW, false);
        boolean portrait = h > w;

        float clockScale = Prefs.clockScale(ctx);
        float calScale = Prefs.calScale(ctx);
        float gapRatio = Prefs.gapRatio(ctx);

        float padX = w * 0.03f;

        float digitH = h * 0.47f;
        float digitW = digitH * Led.ASPECT;
        float gap = digitW * gapRatio;
        float colonW = digitW * 0.52f;
        float secH = digitH * 0.52f;
        float secW = secH * Led.ASPECT;
        float secGap = secW * 0.16f;

        // 固定槽宽：四位数字各占同样宽度，走秒时整块不会左右跳
        float totalW = 4 * digitW + 4 * gap + colonW;
        if (showSec) totalW += gap * 1.2f + 2 * secW + secGap;
        float ampmW = 0f;

        float topFs = h * 0.045f;
        float sdH = topFs * 0.98f;
        float sdW = sdH * Led.ASPECT;
        float sdGap = sdW * 0.42f;

        String datePart = dateDigits(now);

        lp.setTypeface(bold);
        lp.setLetterSpacing(0.05f);
        lp.setTextSize(topFs);

        // 表头整行统一用同一套加粗文字绘制，避免“数码管日期 + 细体汉字”粗细不一致

        float dateW = lp.measureText(datePart);

        String week = " " + weekdayCn(now);
        String lunar = lunarText(now);
        String temp = tempText();

        float wWeek = lp.measureText(week);
        float wLunar = lunar.length() > 0 ? lp.measureText("  " + lunar) : 0f;
        float wTemp = temp.length() > 0 ? lp.measureText("  " + temp) : 0f;

        float head1W;
        float head2W = 0f;
        float headH;
        String line2 = "";
        if (portrait) {
            head1W = dateW + wWeek;
            if (lunar.length() > 0 || temp.length() > 0) {
                line2 = lunar + (lunar.length() > 0 && temp.length() > 0 ? "  " : "") + temp;
                head2W = lp.measureText(line2);
            }
            headH = sdH + (head2W > 0f ? topFs * 0.62f + topFs * 0.98f : 0f);
        } else {
            head1W = dateW + wWeek + wLunar + wTemp;
            headH = sdH;
        }

        float gapV = digitH * 0.09f;
        float dateH = showDate ? headH : 0f;
        contentW = Math.max(totalW, showDate ? Math.max(head1W, head2W) : 0f);
        contentH = (showDate ? dateH + gapV : 0f) + digitH;

        // 防烧屏开着时要给反弹留出行程，否则横屏内容几乎占满宽度，只能上下晃
        boolean burn = Prefs.getBool(ctx, Prefs.BURN, true);
        float travelX = burn ? w * 0.10f : 0f;
        float travelY = burn ? h * 0.10f : 0f;
        // v3.9：先按 100% 算出“刚好放得下”的基准尺寸，再分别乘以时钟/日历倍率，
        // 两个字号互不影响；放大后超出屏幕的部分直接裁掉。
        float baseW = w - 2 * padX - travelX;
        float baseH = h - 2 * dp(6f) - travelY;
        float k = 1f;
        if (contentW > baseW) k = Math.min(k, baseW / contentW);
        if (contentH > baseH) k = Math.min(k, baseH / contentH);
        if (k < 1f) {
            digitH *= k; digitW *= k; gap *= k; colonW *= k;
            secH *= k; secW *= k; secGap *= k; totalW *= k;
            topFs *= k; sdH *= k; sdW *= k; sdGap *= k;
            dateW *= k; head1W *= k; head2W *= k; headH *= k; gapV *= k;
            contentW *= k; contentH *= k;
        }
        digitH *= clockScale; digitW *= clockScale; gap *= clockScale;
        colonW *= clockScale; secH *= clockScale; secW *= clockScale; secGap *= clockScale;
        topFs *= calScale; sdH *= calScale; sdW *= calScale; sdGap *= calScale;
        dateW *= calScale; wWeek *= calScale; wLunar *= calScale; wTemp *= calScale;
        lp.setTextSize(topFs);
        lp.setLetterSpacing(0.05f);
        totalW = 4 * digitW + 4 * gap + colonW;
        if (showSec) totalW += gap * 1.2f + 2 * secW + secGap;
        head1W = portrait ? dateW + wWeek : dateW + wWeek + wLunar + wTemp;
        if (portrait && line2.length() > 0) head2W = lp.measureText(line2);
        headH = portrait ? sdH + (head2W > 0f ? topFs * 0.62f + topFs * 0.98f : 0f) : sdH;
        gapV = digitH * 0.09f;
        dateH = showDate ? headH : 0f;
        contentW = Math.max(totalW, showDate ? Math.max(head1W, head2W) : 0f);
        contentH = (showDate ? dateH + gapV : 0f) + digitH;

        float ox = originX(w);
        float oy = originY(h);

        c.save();
        c.translate(ox, oy);
        beginInk();

        dp.setColor(color);
        dp.setStyle(Paint.Style.FILL);

        float headerTop = dateBelow ? digitH + gapV : 0f;
        float digitsTop = dateBelow ? 0f : dateH + gapV;
        float timeLeft = (contentW - totalW) / 2f;

        float cursor = timeLeft;
        Led.drawDigit(c, hs.charAt(0), cursor, digitsTop, digitW, digitH, dp);
        inkLedDigit(hs.charAt(0), cursor, digitsTop, digitW, digitH);
        cursor += digitW + gap;
        Led.drawDigit(c, hs.charAt(1), cursor, digitsTop, digitW, digitH, dp);
        inkLedDigit(hs.charAt(1), cursor, digitsTop, digitW, digitH);
        cursor += digitW + gap;

        int colonAlpha = blink ? (now.get(Calendar.SECOND) % 2 == 0 ? 255 : 0) : 255;
        if (colonAlpha > 0) {
            dp.setAlpha(colonAlpha);
            Led.drawColon(c, cursor + colonW / 2f, digitsTop, digitH, digitW * Led.THICK, dp, true, true);
            dp.setAlpha(255);
            float halfT = digitW * Led.THICK * 0.5f;
            addInk(cursor + colonW / 2f - halfT, cursor + colonW / 2f + halfT, digitsTop, digitsTop + digitH);
        }
        cursor += colonW + gap;

        Led.drawDigit(c, ms.charAt(0), cursor, digitsTop, digitW, digitH, dp);
        inkLedDigit(ms.charAt(0), cursor, digitsTop, digitW, digitH);
        cursor += digitW + gap;
        Led.drawDigit(c, ms.charAt(1), cursor, digitsTop, digitW, digitH, dp);
        inkLedDigit(ms.charAt(1), cursor, digitsTop, digitW, digitH);
        cursor += digitW;

        if (showSec) {
            cursor += gap * 1.2f;
            float secTop = digitsTop + digitH - secH;
            Led.drawDigit(c, ss.charAt(0), cursor, secTop, secW, secH, dp);
            inkLedDigit(ss.charAt(0), cursor, secTop, secW, secH);
            cursor += secW + secGap;
            Led.drawDigit(c, ss.charAt(1), cursor, secTop, secW, secH, dp);
            inkLedDigit(ss.charAt(1), cursor, secTop, secW, secH);
        }

        if (!is24) {
            lp.setColor(color);
            lp.setAlpha(205);
            lp.setTextAlign(Paint.Align.LEFT);
            lp.setTextSize(topFs);
            c.drawText(h24 < 12 ? "AM" : "PM", cursor + gap * 0.6f, digitsTop + digitH * 0.16f, lp);
            inkText(lp, h24 < 12 ? "AM" : "PM", cursor + gap * 0.6f, digitsTop + digitH * 0.16f, false);
            lp.setAlpha(255);
        }

        if (showDate) {
            dp.setColor(lineColor);
            lp.setColor(lineColor);
            lp.setTextSize(topFs);
            lp.setLetterSpacing(0.05f);
            lp.setTextAlign(Paint.Align.LEFT);

            float line1Left = (contentW - head1W) / 2f;
            float baseline = headerTop + topFs * 0.92f;
            c.drawText(datePart, line1Left, baseline, lp);
            inkText(lp, datePart, line1Left, baseline, false);
            addInk(line1Left, line1Left + dateW, headerTop, headerTop + topFs);
            c.drawText(week, line1Left + dateW, baseline, lp);
            inkText(lp, week, line1Left + dateW, baseline, false);

            if (!portrait) {
                float tx = line1Left + dateW + wWeek;
                if (lunar.length() > 0) {
                    c.drawText("  " + lunar, tx, baseline, lp);
                    inkText(lp, "  " + lunar, tx, baseline, false);
                    tx += wLunar;
                }
                if (temp.length() > 0) {
                    c.drawText("  " + temp, tx, baseline, lp);
                    inkText(lp, "  " + temp, tx, baseline, false);
                }
            } else if (head2W > 0f) {
                float l2Left = (contentW - head2W) / 2f;
                float l2Top = headerTop + sdH + topFs * 0.62f;
                c.drawText(line2, l2Left, l2Top + topFs * 0.92f, lp);
                inkText(lp, line2, l2Left, l2Top + topFs * 0.92f, false);
            }
            float hw = Math.max(head1W, head2W);
            float hl = (contentW - hw) / 2f;
            headerHit.set((int) (ox + hl), (int) (oy + headerTop),
                    (int) (ox + hl + hw), (int) (oy + headerTop + headH));
            lp.setLetterSpacing(0f);
        }

        if (Prefs.getBool(ctx, Prefs.BATT, false) && batteryPct >= 0) {
            lp.setColor(batteryPct <= 20 ? 0xFFE05B4A : lineColor);
            lp.setTextSize(h * 0.038f);
            lp.setTextAlign(Paint.Align.RIGHT);
            lp.getTextBounds("100%", 0, 4, tmp);
            c.drawText(batteryPct + "%", w - padX, padX * 0.4f - tmp.top, lp);
            lp.setTextAlign(Paint.Align.LEFT);
        }

        endInk();
        c.restore();
    }

    // ================================================================== 粗体 / 细体样式

    private void renderText(Canvas c, boolean useBold) {
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) return;

        Context ctx = getContext();
        int color = mainColor();
        int subColor = dim(color, 0.72f);

        Calendar now = Calendar.getInstance();
        boolean is24 = use24h();
        int h24 = now.get(Calendar.HOUR_OF_DAY);
        int hour = is24 ? h24 : (h24 % 12 == 0 ? 12 : h24 % 12);
        String hh = String.format(Locale.US, "%02d", hour);
        String mm = String.format(Locale.US, "%02d", now.get(Calendar.MINUTE));
        String ss = String.format(Locale.US, "%02d", now.get(Calendar.SECOND));

        boolean showSec = Prefs.getBool(ctx, Prefs.SEC, true);
        boolean blink = Prefs.getBool(ctx, Prefs.BLINK, true);
        boolean showDate = Prefs.getBool(ctx, Prefs.DATE, true);
        boolean dateBelow = Prefs.getBool(ctx, Prefs.LAYOUT_BELOW, false);
        boolean portrait = h > w;

        float clockScale = Prefs.clockScale(ctx);
        float calScale = Prefs.calScale(ctx);
        float gapRatio = Prefs.gapRatio(ctx);

        Paint p = tp;
        p.setTypeface(useBold ? bold : thin);
        p.setLetterSpacing(0f);
        p.setTextAlign(Paint.Align.LEFT);

        float ts = h * 0.46f;
        float secSize = ts * 0.34f;
        float apSize = ts * 0.20f;
        float digitW = 0f;
        float colonW = 0f;
        float secW = 0f;
        float apW = 0f;
        float track = 0f;
        float gapSec = 0f;
        float gapAp = 0f;
        float limitW = w * 0.94f;

        // 数字槽宽取「最宽数字」，四点位等宽 → 走秒/走分不会改变整块宽度
        for (int pass = 0; pass < 3; pass++) {
            p.setTextSize(ts);
            digitW = 0f;
            for (char d = '0'; d <= '9'; d++) {
                float dw = p.measureText(String.valueOf(d));
                if (dw > digitW) digitW = dw;
            }
            p.getTextBounds("0", 0, 1, tmp);
            colonW = p.measureText(":");
            track = digitW * gapRatio * 0.57f;

            sp.setTypeface(p.getTypeface());
            sp.setTextSize(secSize);
            secW = sp.measureText("00");
            gapSec = showSec ? ts * 0.06f : 0f;

            lp.setTypeface(thin);
            lp.setTextSize(apSize);
            apW = is24 ? 0f : lp.measureText("AM");
            gapAp = is24 ? 0f : ts * 0.06f;

            float tw = 4 * digitW + colonW + 4 * track
                    + (showSec ? gapSec + secW : 0f)
                    + (is24 ? 0f : gapAp + apW);
            if (tw > limitW) {
                float r = limitW / tw;
                ts *= r;
                secSize *= r;
                apSize *= r;
            } else {
                break;
            }
        }

        p.setTextSize(ts);
        digitW = 0f;
        for (char d = '0'; d <= '9'; d++) {
            float dw = p.measureText(String.valueOf(d));
            if (dw > digitW) digitW = dw;
        }
        p.getTextBounds("0", 0, 1, tmp);
        float digitH = tmp.height();
        colonW = p.measureText(":");
        track = digitW * gapRatio * 0.57f;
        sp.setTypeface(p.getTypeface());
        sp.setTextSize(secSize);
        secW = sp.measureText("00");
        gapSec = showSec ? ts * 0.06f : 0f;
        lp.setTypeface(thin);
        lp.setTextSize(apSize);
        apW = is24 ? 0f : lp.measureText("AM");
        gapAp = is24 ? 0f : ts * 0.06f;

        // v3.9：文字模式同样先算基准，再按用户倍率各自放大，时钟与日历互不影响
        ts *= clockScale;
        secSize *= clockScale;
        apSize *= clockScale;
        p.setTextSize(ts);
        digitW = 0f;
        for (char d = '0'; d <= '9'; d++) {
            float dw = p.measureText(String.valueOf(d));
            if (dw > digitW) digitW = dw;
        }
        p.getTextBounds("0", 0, 1, tmp);
        digitH = tmp.height();
        colonW = p.measureText(":");
        track = digitW * gapRatio * 0.57f;
        sp.setTypeface(p.getTypeface());
        sp.setTextSize(secSize);
        secW = sp.measureText("00");
        gapSec = showSec ? ts * 0.06f : 0f;
        lp.setTypeface(thin);
        lp.setTextSize(apSize);
        apW = is24 ? 0f : lp.measureText("AM");
        gapAp = is24 ? 0f : ts * 0.06f;

        float totalW = 4 * digitW + colonW + 4 * track
                + (showSec ? gapSec + secW : 0f)
                + (is24 ? 0f : gapAp + apW);

        float dateSize = Math.max(dp(11f), h * 0.045f);
        lp.setTypeface(bold);   // 表头统一加粗，手机亮度低时也看得清
        lp.setTextSize(dateSize);
        lp.setLetterSpacing(0.05f);
        lp.setTextAlign(Paint.Align.LEFT);

        String datePart = dateDigits(now);
        String week = weekdayCn(now);
        String lunar = lunarText(now);
        String temp = tempText();

        String line1;
        String line2 = "";
        if (portrait) {
            line1 = datePart + " " + week;
            line2 = lunar + (lunar.length() > 0 && temp.length() > 0 ? "  " : "") + temp;
        } else {
            line1 = datePart + "  " + week
                    + (lunar.length() > 0 ? "  " + lunar : "")
                    + (temp.length() > 0 ? "  " + temp : "");
        }
        // 表头先按基准字号算宽，放不下就先缩基准，再单独乘以日历倍率
        float line1W0 = showDate ? lp.measureText(line1) : 0f;
        float line2W0 = (showDate && line2.length() > 0) ? lp.measureText(line2) : 0f;
        float headLimit = w * 0.94f;
        float headMax = Math.max(line1W0, line2W0);
        float headK = (headMax > headLimit && headMax > 0f) ? headLimit / headMax : 1f;
        dateSize *= headK * calScale;
        lp.setTextSize(dateSize);
        float line1W = showDate ? lp.measureText(line1) : 0f;
        float line2W = (showDate && line2.length() > 0) ? lp.measureText(line2) : 0f;
        float lineH = dateSize * 1.12f;
        float headerH = showDate ? (line2W > 0f ? lineH * 2f : lineH) : 0f;
        float gapV = digitH * 0.12f;

        contentW = Math.max(totalW, Math.max(line1W, line2W));
        contentH = digitH + (showDate ? gapV + headerH : 0f);
        boolean burn = Prefs.getBool(ctx, Prefs.BURN, true);

        float ox = originX(w);
        float oy = originY(h);
        c.save();
        c.translate(ox, oy);
        beginInk();

        float headerTop = dateBelow ? digitH + gapV : 0f;
        float digitsTop = dateBelow ? 0f : headerH + gapV;
        float timeLeft = (contentW - totalW) / 2f;
        float baseline = digitsTop - tmp.top;

        p.setColor(color);
        p.setAlpha(255);

        String d1 = hh.substring(0, 1);
        String d2 = hh.substring(1, 2);
        String d3 = mm.substring(0, 1);
        String d4 = mm.substring(1, 2);

        float x = timeLeft;
        float dx = x + (digitW - p.measureText(d1)) / 2f;
        c.drawText(d1, dx, baseline, p);
        inkText(p, d1, dx, baseline, false);
        x += digitW + track;
        dx = x + (digitW - p.measureText(d2)) / 2f;
        c.drawText(d2, dx, baseline, p);
        inkText(p, d2, dx, baseline, false);
        x += digitW + track;

        int colonAlpha = blink ? (now.get(Calendar.SECOND) % 2 == 0 ? 255 : 0) : 255;
        if (colonAlpha > 0) {
            p.setAlpha(colonAlpha);
            dx = x + (colonW - p.measureText(":")) / 2f;
            c.drawText(":", dx, baseline, p);
            inkText(p, ":", dx, baseline, false);
            p.setAlpha(255);
        }
        x += colonW + track;

        dx = x + (digitW - p.measureText(d3)) / 2f;
        c.drawText(d3, dx, baseline, p);
        inkText(p, d3, dx, baseline, false);
        x += digitW + track;
        dx = x + (digitW - p.measureText(d4)) / 2f;
        c.drawText(d4, dx, baseline, p);
        inkText(p, d4, dx, baseline, false);
        x += digitW;

        if (showSec) {
            x += gapSec;
            sp.setColor(subColor);
            sp.setAlpha(255);
            sp.setTextSize(secSize);
            sp.setTextAlign(Paint.Align.LEFT);
            c.drawText(ss, x, baseline, sp);   // 与时间同基线 → 贴在右下，不再往上飘
            inkText(sp, ss, x, baseline, false);
            x += secW;
        }

        if (!is24) {
            x += gapAp;
            lp.setColor(subColor);
            lp.setAlpha(255);
            lp.setTextAlign(Paint.Align.LEFT);
            lp.setTextSize(apSize);
            c.drawText(h24 < 12 ? "AM" : "PM", x, baseline - digitH * 0.55f, lp);
            inkText(lp, h24 < 12 ? "AM" : "PM", x, baseline - digitH * 0.55f, false);
        }

        if (showDate) {
            lp.setColor(subColor);
            lp.setTextSize(dateSize);
            lp.setLetterSpacing(0.05f);
            lp.setTextAlign(Paint.Align.CENTER);
            c.drawText(line1, contentW / 2f, headerTop + dateSize * 0.92f, lp);
            inkText(lp, line1, contentW / 2f, headerTop + dateSize * 0.92f, true);
            if (line2W > 0f) {
                c.drawText(line2, contentW / 2f, headerTop + lineH + dateSize * 0.92f, lp);
                inkText(lp, line2, contentW / 2f, headerTop + lineH + dateSize * 0.92f, true);
            }
            float hw2 = Math.max(line1W, line2W);
            headerHit.set((int) (ox + contentW / 2f - hw2 / 2f), (int) (oy + headerTop),
                    (int) (ox + contentW / 2f + hw2 / 2f), (int) (oy + headerTop + headerH));
            lp.setLetterSpacing(0f);
            lp.setTextAlign(Paint.Align.LEFT);
        }

        if (Prefs.getBool(ctx, Prefs.BATT, false) && batteryPct >= 0) {
            float bs = Math.max(dp(12f), ts * 0.062f);
            lp.setTextSize(bs);
            lp.setTextAlign(Paint.Align.RIGHT);
            lp.setColor(batteryPct <= 20 ? 0xFFE05B4A : subColor);
            lp.getTextBounds("100%", 0, 4, tmp);
            c.drawText(batteryPct + "%", w - dp(20f), dp(18f) - tmp.top, lp);
            lp.setTextAlign(Paint.Align.LEFT);
        }

        p.setLetterSpacing(0f);
        endInk();
        c.restore();
    }

    // ================================================================== 设置面板

    private class Row {
        int id;
        String label;
        String value;
        boolean highlight;

        Row(int id, String label, String value, boolean highlight) {
            this.id = id;
            this.label = label;
            this.value = value;
            this.highlight = highlight;
        }
    }

    private void buildRows() {
        Context ctx = getContext();
        rows.clear();

        rows.add(new Row(ROW_STYLE, "字体选择", Prefs.styleLabel(ctx), true));
        rows.add(new Row(ROW_COLOR, "字体颜色", Prefs.paletteLabel(ctx), true));
        rows.add(new Row(ROW_BREATH, "随机变色", Prefs.getBool(ctx, Prefs.BREATH, true) ? "开" : "关",
                Prefs.getBool(ctx, Prefs.BREATH, true)));
        rows.add(new Row(ROW_BREATH_SEC, "变色间隔", Prefs.numLabel(Prefs.breathSeconds(ctx)) + " 秒", true));
        rows.add(new Row(ROW_CLOCK_SIZE, "时钟字号",
                Math.round(Prefs.clockScale(ctx) * 100) + "%", true));
        rows.add(new Row(ROW_CAL_SIZE, "日历字号",
                Math.round(Prefs.calScale(ctx) * 100) + "%", true));
        rows.add(new Row(ROW_GAP, "字间距",
                Math.round(Prefs.gapRatio(ctx) * 100) + "%", true));
        rows.add(new Row(ROW_LAYOUT, "页面布局",
                Prefs.getBool(ctx, Prefs.LAYOUT_BELOW, false) ? "日期在下" : "日期在上", true));

        rows.add(new Row(ROW_SEC, "显示秒", Prefs.getBool(ctx, Prefs.SEC, true) ? "开" : "关",
                Prefs.getBool(ctx, Prefs.SEC, true)));
        rows.add(new Row(ROW_DATE, "显示日期", Prefs.getBool(ctx, Prefs.DATE, true) ? "开" : "关",
                Prefs.getBool(ctx, Prefs.DATE, true)));
        rows.add(new Row(ROW_LUNAR, "显示农历", Prefs.getBool(ctx, Prefs.LUNAR, true) ? "开" : "关",
                Prefs.getBool(ctx, Prefs.LUNAR, true)));
        rows.add(new Row(ROW_TEMP, "显示温度", Prefs.getBool(ctx, Prefs.TEMP, true) ? "开" : "关",
                Prefs.getBool(ctx, Prefs.TEMP, true)));
        rows.add(new Row(ROW_BATT, "显示电量", Prefs.getBool(ctx, Prefs.BATT, false) ? "开" : "关",
                Prefs.getBool(ctx, Prefs.BATT, false)));

        int hm = Prefs.getInt(ctx, Prefs.H24, 1);
        rows.add(new Row(ROW_H24, "24 小时制",
                hm == 0 ? "跟随系统" : (hm == 1 ? "24 小时" : "12 小时"), true));

        int or = Prefs.getInt(ctx, Prefs.ORIENT, 0);
        rows.add(new Row(ROW_ORIENT, "屏幕方向",
                or == 0 ? "自动旋转" : (or == 1 ? "锁定横屏" : "锁定竖屏"), true));

        rows.add(new Row(ROW_BLINK, "冒号闪烁", Prefs.getBool(ctx, Prefs.BLINK, true) ? "开" : "关",
                Prefs.getBool(ctx, Prefs.BLINK, true)));
        rows.add(new Row(ROW_BURN, "防烧屏位移", Prefs.getBool(ctx, Prefs.BURN, true) ? "开" : "关",
                Prefs.getBool(ctx, Prefs.BURN, true)));
        rows.add(new Row(ROW_BURN_SPEED, "位移速度", Prefs.numLabel(Prefs.burnSeconds(ctx)) + " 秒/格", true));
        rows.add(new Row(ROW_BURN_PX, "每格位移", Prefs.numLabel(Prefs.burnPx(ctx)) + " px", true));
        rows.add(new Row(ROW_BRIGHT, "屏幕亮度",
                Prefs.brightnessLabel(Prefs.manualBright(ctx)), true));

        boolean autoDn = Prefs.autoDayNight(ctx);
        boolean nightNow = Prefs.isNightNow(ctx);
        rows.add(new Row(ROW_AUTO_DN, "日夜模式",
                autoDn ? ("自动 · 现在" + (nightNow ? "夜间" : "日间")
                        + "（" + (nightNow ? Prefs.nightBright(ctx) : Prefs.dayBright(ctx)) + "%）")
                        : "关闭", autoDn));
        rows.add(new Row(ROW_DAY_BRIGHT, "日间亮度", Prefs.dayBright(ctx) + "%", true));
        rows.add(new Row(ROW_NIGHT_BRIGHT, "夜间亮度", Prefs.nightBright(ctx) + "%", true));
        rows.add(new Row(ROW_NIGHT_START, "夜间开始", Prefs.timeLabel(Prefs.nightStart(ctx)), true));
        rows.add(new Row(ROW_NIGHT_END, "夜间结束", Prefs.timeLabel(Prefs.nightEnd(ctx)), true));

        rows.add(new Row(ROW_BOOT, "开机自启",
                Prefs.getBool(ctx, Prefs.BOOT, false) ? "开" : "关", true));
        rows.add(new Row(ROW_RESET, "恢复默认设置", "", false));
        rows.add(new Row(ROW_BACK, "返回", "", false));
        rows.add(new Row(ROW_SAVE, "保存设置", "", false));
    }

    private void drawOverlay(Canvas c) {
        int w = getWidth();
        int h = getHeight();

        buildRows();

        c.drawColor(0xB3000000);

        float maxH = h * 0.90f;
        float availRows = maxH - dp(86f);
        int cols = 1;
        if (w > dp(420f)) {
            cols = (rows.size() > 22 && w > dp(560f)) ? 3 : 2;
        }
        int perCol = (rows.size() + cols - 1) / cols;
        float rowH = Math.min(dp(50f), availRows / Math.max(1, perCol));

        float panelW;
        if (cols == 1) {
            panelW = Math.min(w * 0.92f, dp(440f));
        } else if (cols == 2) {
            panelW = Math.min(w * 0.94f, dp(920f));
        } else {
            panelW = Math.min(w * 0.96f, dp(1260f));
        }
        float panelH = Math.min(maxH, dp(86f) + rowH * perCol + dp(10f));
        float left = (w - panelW) / 2f;
        float top = (h - panelH) / 2f;

        fetchPanel(c, left, top, panelW, panelH);

        op.setTypeface(thin);
        op.setColor(0xFFFFFFFF);
        op.setTextSize(dp(19f));
        op.setTextAlign(Paint.Align.LEFT);
        c.drawText("设置", left + dp(24f), top + dp(40f), op);

        op.setColor(0xFF565656);
        op.setTextSize(dp(11.5f));
        op.setTextAlign(Paint.Align.RIGHT);
        c.drawText("点击切换 / 数字项可键盘输入 · 返回键关闭",
                left + panelW - dp(24f), top + dp(40f), op);
        op.setTextAlign(Paint.Align.LEFT);

        rowRects.clear();
        float colW = panelW / cols;
        float baseTop = top + dp(62f);
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            int col = i / perCol;
            int idx = i % perCol;
            float x0 = left + col * colW;

            RectF box = new RectF(x0 + dp(8f), baseTop + idx * rowH,
                    x0 + colW - dp(8f), baseTop + (idx + 1) * rowH);
            rowRects.add(box);

            if (pressedRow == i) {
                fill.setColor(0x1AFFFFFF);
                c.drawRoundRect(box, dp(8f), dp(8f), fill);
            }

            op.setTextSize(Math.max(dp(12f), Math.min(dp(15f), rowH * 0.30f)));
            float ty = box.centerY() - (op.ascent() + op.descent()) / 2f;
            boolean isBtn = r.id == ROW_RESET
                    || r.id == ROW_BACK || r.id == ROW_SAVE;
            op.setColor(isBtn ? 0xFFFFFFFF : 0xFFD9D9D9);

            if (isBtn) {
                op.setTextAlign(Paint.Align.CENTER);
                c.drawText(r.label, box.centerX(), ty, op);
                op.setTextAlign(Paint.Align.LEFT);
            } else {
                c.drawText(r.label, box.left + dp(16f), ty, op);
                op.setTextAlign(Paint.Align.RIGHT);
                op.setColor(r.highlight ? 0xFF7FB8FF : 0xFF7A7A7A);
                c.drawText(r.value, box.right - dp(16f), ty, op);
                op.setTextAlign(Paint.Align.LEFT);
            }

            boolean lastInCol = idx == perCol - 1 || i == rows.size() - 1;
            if (!lastInCol) {
                fill.setColor(0x33666666);
                c.drawRect(box.left + dp(16f), box.bottom - dp(0.6f),
                        box.right - dp(16f), box.bottom, fill);
            }
        }
    }

    private void fetchPanel(Canvas c, float left, float top, float w, float h) {
        fill.setColor(0xFF0B0B0B);
        float r = dp(18f);
        c.drawRoundRect(new RectF(left, top, left + w, top + h), r, r, fill);
        fill.setColor(0x33FFFFFF);
        fill.setStyle(Paint.Style.STROKE);
        fill.setStrokeWidth(dp(0.8f));
        c.drawRoundRect(new RectF(left, top, left + w, top + h), r, r, fill);
        fill.setStyle(Paint.Style.FILL);
    }

    private int hitRow(float x, float y) {
        for (int i = 0; i < rowRects.size(); i++) {
            if (rowRects.get(i).contains(x, y)) return i;
        }
        return -1;
    }

    /** 数字项输入回调。 */
    private interface NumSink {
        void accept(float v);
    }

    private String trimNum(float v) {
        return v == Math.round(v) ? String.valueOf((int) v) : String.valueOf(v);
    }

    /** 弹出数字输入框：弹出后可直用键盘改数值。 */
    private interface TimeSink {
        void accept(int minutes);
    }

    /** 时间输入：填 HH:MM（如 22:00），24 小时制；返回当天第几分钟。 */
    private void askTime(String title, int initMinutes, final TimeSink sink) {
        EditText et = new EditText(getContext());
        et.setInputType(InputType.TYPE_CLASS_DATETIME | InputType.TYPE_DATETIME_VARIATION_TIME);
        et.setText(Prefs.timeLabel(initMinutes));
        et.setSelectAllOnFocus(true);
        et.setTextSize(22f);

        new AlertDialog.Builder(getContext())
                .setTitle(title + "（24 小时制，HH:MM，可跨零点）")
                .setView(et)
                .setNegativeButton("取消", null)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        String txt = et.getText().toString().trim();
                        int minutes = parseHm(txt);
                        if (minutes >= 0) {
                            sink.accept(minutes);
                            resetBurn();
                            invalidate();
                        } else {
                            Toast.makeText(getContext(), "格式不对，请填 HH:MM，如 22:00",
                                    Toast.LENGTH_SHORT).show();
                        }
                    }
                })
                .show();
    }

    private static int parseHm(String txt) {
        try {
            String t = txt.replace('：', ':').trim();
            String[] parts = t.split(":");
            int hh = Integer.parseInt(parts[0].trim());
            int mm = parts.length > 1 ? Integer.parseInt(parts[1].trim()) : 0;
            if (hh < 0 || hh > 23 || mm < 0 || mm > 59) return -1;
            return hh * 60 + mm;
        } catch (Throwable t) {
            return -1;
        }
    }

    private void askNumber(String title, float init, final float min, final float max,
                           final String unit, final NumSink sink) {
        askNumber(title, init, min, max, unit, sink, false);
    }

    /** unlimited=true 时不显示上限（字号这类参数不设最大值）。 */
    private void askNumber(String title, float init, final float min, final float max,
                           final String unit, final NumSink sink, boolean unlimited) {
        EditText et = new EditText(getContext());
        et.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        et.setText(trimNum(Math.round(init * 10f) / 10f));
        et.setSelectAllOnFocus(true);
        et.setTextSize(22f);

        new AlertDialog.Builder(getContext())
                .setTitle(unlimited
                        ? title + "（" + unit + "，≥" + trimNum(min) + "）"
                        : title + "（" + unit + "，" + trimNum(min) + "～" + trimNum(max) + "）")
                .setView(et)
                .setNegativeButton("取消", null)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        try {
                            float v = Float.parseFloat(et.getText().toString().trim());
                            v = Math.max(min, Math.min(max, v));
                            sink.accept(v);
                            resetBurn();
                            invalidate();
                        } catch (Throwable ignored) {
                        }
                    }
                })
                .show();
    }

    private void activate(int id) {
        Context ctx = getContext();
        switch (id) {
            case ROW_STYLE:
                Prefs.setInt(ctx, Prefs.STYLE, (Prefs.getInt(ctx, Prefs.STYLE, 1) + 1) % 3);
                break;
            case ROW_COLOR:
                Prefs.setInt(ctx, Prefs.PALETTE,
                        (Prefs.getInt(ctx, Prefs.PALETTE, 0) + 1) % Prefs.PALETTE_COLORS.length);
                break;
            case ROW_BREATH: {
                boolean on = !Prefs.getBool(ctx, Prefs.BREATH, true);
                Prefs.setBool(ctx, Prefs.BREATH, on);
                breathAt = 0L;
                breathColor = 0;
                if (on) updateBreath();
                break;
            }
            case ROW_BREATH_SEC:
                askNumber("变色间隔", Prefs.breathSeconds(ctx), 1f, 3600f, "秒", new NumSink() {
                    @Override
                    public void accept(float v) {
                        Prefs.setFloat(getContext(), Prefs.BREATH_SEC, v);
                        breathAt = 0L;
                    }
                });
                return;
            case ROW_CLOCK_SIZE:
                askNumber("时钟字号", Prefs.clockScale(ctx) * 100f, 20f, 1e5f, "%", new NumSink() {
                    @Override
                    public void accept(float v) {
                        Prefs.setFloat(getContext(), Prefs.CLOCK_SCALE, v / 100f);
                        if (host != null) host.onPrefsChanged();
                    }
                }, true);
                return;
            case ROW_CAL_SIZE:
                askNumber("日历字号", Prefs.calScale(ctx) * 100f, 20f, 1e5f, "%", new NumSink() {
                    @Override
                    public void accept(float v) {
                        Prefs.setFloat(getContext(), Prefs.CAL_SCALE, v / 100f);
                        if (host != null) host.onPrefsChanged();
                    }
                }, true);
                return;
            case ROW_GAP:
                askNumber("字间距", Prefs.gapRatio(ctx) * 100f, 5f, 120f, "% 相对字宽", new NumSink() {
                    @Override
                    public void accept(float v) {
                        Prefs.setFloat(getContext(), Prefs.GAP_RATIO, v / 100f);
                    }
                });
                return;
            case ROW_LAYOUT:
                Prefs.setBool(ctx, Prefs.LAYOUT_BELOW, !Prefs.getBool(ctx, Prefs.LAYOUT_BELOW, false));
                break;
            case ROW_SEC:
                Prefs.setBool(ctx, Prefs.SEC, !Prefs.getBool(ctx, Prefs.SEC, true));
                break;
            case ROW_DATE:
                Prefs.setBool(ctx, Prefs.DATE, !Prefs.getBool(ctx, Prefs.DATE, true));
                break;
            case ROW_LUNAR:
                Prefs.setBool(ctx, Prefs.LUNAR, !Prefs.getBool(ctx, Prefs.LUNAR, true));
                break;
            case ROW_BATT:
                Prefs.setBool(ctx, Prefs.BATT, !Prefs.getBool(ctx, Prefs.BATT, false));
                break;
            case ROW_TEMP:
                Prefs.setBool(ctx, Prefs.TEMP, !Prefs.getBool(ctx, Prefs.TEMP, true));
                break;
            case ROW_H24:
                Prefs.setInt(ctx, Prefs.H24, (Prefs.getInt(ctx, Prefs.H24, 1) + 1) % 3);
                break;
            case ROW_ORIENT: {
                int or = (Prefs.getInt(ctx, Prefs.ORIENT, 0) + 1) % 3;
                Prefs.setInt(ctx, Prefs.ORIENT, or);
                if (host != null) host.onPrefsChanged();
                resetBurn();
                break;
            }
            case ROW_BLINK:
                Prefs.setBool(ctx, Prefs.BLINK, !Prefs.getBool(ctx, Prefs.BLINK, true));
                break;
            case ROW_BURN: {
                boolean on = !Prefs.getBool(ctx, Prefs.BURN, true);
                Prefs.setBool(ctx, Prefs.BURN, on);
                resetBurn();
                break;
            }
            case ROW_BURN_SPEED:
                askNumber("位移速度（走一格所需秒数）", Prefs.burnSeconds(ctx), 0.3f, 600f, "秒", new NumSink() {
                    @Override
                    public void accept(float v) {
                        Prefs.setFloat(getContext(), Prefs.BURN_SEC, v);
                    }
                });
                return;
            case ROW_BURN_PX:
                askNumber("每格位移（固定像素）", Prefs.burnPx(ctx), 2f, 600f, "px", new NumSink() {
                    @Override
                    public void accept(float v) {
                        Prefs.setFloat(getContext(), Prefs.BURN_PX, v);
                    }
                });
                return;
            case ROW_BRIGHT: {
                int next = Prefs.nextBrightness(Prefs.manualBright(ctx));
                Prefs.setInt(ctx, Prefs.BRIGHT, next);
                if (host != null) host.onSetBrightness(next);
                break;
            }
            case ROW_AUTO_DN:
                Prefs.setBool(ctx, Prefs.AUTO_DN, !Prefs.autoDayNight(ctx));
                if (host != null) host.onPrefsChanged();
                break;
            case ROW_DAY_BRIGHT:
                askNumber("日间亮度", Prefs.dayBright(ctx), 1f, 100f, "%", new NumSink() {
                    @Override
                    public void accept(float v) {
                        Prefs.setInt(getContext(), Prefs.DAY_BRIGHT, (int) Math.round(v));
                        if (host != null) host.onPrefsChanged();
                    }
                });
                return;
            case ROW_NIGHT_BRIGHT:
                askNumber("夜间亮度", Prefs.nightBright(ctx), 1f, 100f, "%", new NumSink() {
                    @Override
                    public void accept(float v) {
                        Prefs.setInt(getContext(), Prefs.NIGHT_BRIGHT, (int) Math.round(v));
                        if (host != null) host.onPrefsChanged();
                    }
                });
                return;
            case ROW_NIGHT_START:
                askTime("夜间开始时间", Prefs.nightStart(ctx), new TimeSink() {
                    @Override
                    public void accept(int minutes) {
                        Prefs.setInt(getContext(), Prefs.NIGHT_START, minutes);
                        if (host != null) host.onPrefsChanged();
                    }
                });
                return;
            case ROW_NIGHT_END:
                askTime("夜间结束时间", Prefs.nightEnd(ctx), new TimeSink() {
                    @Override
                    public void accept(int minutes) {
                        Prefs.setInt(getContext(), Prefs.NIGHT_END, minutes);
                        if (host != null) host.onPrefsChanged();
                    }
                });
                return;
            case ROW_BOOT: {
                boolean on = !Prefs.getBool(ctx, Prefs.BOOT, false);
                Prefs.setBool(ctx, Prefs.BOOT, on);
                Toast.makeText(ctx, on ? "已开启开机自启（部分系统还需在手机管家里允许自启动）" : "已关闭开机自启",
                        Toast.LENGTH_SHORT).show();
                break;
            }
            case ROW_BACK:
                // 返回 = 放弃本次所有修改，恢复到打开面板前的设置
                Prefs.restore(ctx, prefsSnapshot);
                breathAt = 0L;
                breathColor = 0;
                resetBurn();
                if (host != null) {
                    host.onSetBrightness(Prefs.effectiveBrightness(ctx));
                    host.onPrefsChanged();
                }
                if (ctx instanceof MainActivity) ((MainActivity) ctx).reapplyOrientation();
                hideOverlay();
                Toast.makeText(ctx, "已返回，本次修改未保存", Toast.LENGTH_SHORT).show();
                return;
            case ROW_SAVE:
                // 所有项本来就是即时落库，这里再做一次刷新 + 落盘提示，然后退出面板
                Prefs.getBool(ctx, Prefs.BOOT, false);
                if (host != null) {
                    host.onSetBrightness(Prefs.effectiveBrightness(ctx));
                    host.onPrefsChanged();
                }
                resetBurn();
                hideOverlay();
                Toast.makeText(ctx, "设置已保存", Toast.LENGTH_SHORT).show();
                return;
            case ROW_RESET:
                Prefs.reset(ctx);
                breathAt = 0L;
                breathColor = 0;
                resetBurn();
                if (host != null) {
                    host.onSetBrightness(Prefs.manualBright(ctx));
                    host.onPrefsChanged();
                }
                break;
            default:
                break;
        }
        invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (overlayVisible) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    pressedRow = hitRow(e.getX(), e.getY());
                    invalidate();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (pressedRow >= 0 && hitRow(e.getX(), e.getY()) != pressedRow) {
                        pressedRow = -1;
                        invalidate();
                    }
                    return true;
                case MotionEvent.ACTION_UP: {
                    int up = hitRow(e.getX(), e.getY());
                    int row = pressedRow;
                    pressedRow = -1;
                    if (row >= 0 && up == row && row < rows.size()) {
                        activate(rows.get(row).id);
                    }
                    invalidate();
                    return true;
                }
                case MotionEvent.ACTION_CANCEL:
                    pressedRow = -1;
                    invalidate();
                    return true;
                default:
                    return true;
            }
        }
        gestures.onTouchEvent(e);
        return true;
    }
}
