package com.darkclock.minimal;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.EditText;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Locale;

/**
 * 日历查看界面（v4.2）：参考小米日历的月视图——大号月份、周一起始的 7 列网格、
 * 数字下面是农历/节日、今天高亮；下方是所选日期的农历信息和当天备忘录。
 * 左下角「返回」回主界面，右下角「＋ 添加备忘」新建，点已有备忘可编辑或删除。
 */
public class CalendarActivity extends Activity {

    private Board board;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xFF000000));
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setShowWhenLocked(true);
        setTurnScreenOn(true);
        board = new Board(this);
        setContentView(board);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        hideSystemUi();
    }

    /** 全屏沉浸；必须在 setContentView 之后调用，否则 decor 还没创建。 */
    private void hideSystemUi() {
        try {
            Window w = getWindow();
            if (Build.VERSION.SDK_INT >= 30) {
                w.setDecorFitsSystemWindows(false);
                WindowInsetsController c = w.getInsetsController();
                if (c != null) {
                    c.hide(WindowInsets.Type.systemBars());
                    c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                }
            } else {
                w.getDecorView().setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                                | View.SYSTEM_UI_FLAG_FULLSCREEN
                                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
            }
        } catch (Exception ignored) {
        }
    }

    /** 回主界面：显式拉起 MainActivity，避免任务栈/进程被系统回收后只剩桌面。 */
    private void goHome() {
        try {
            android.content.Intent i = new android.content.Intent(this, MainActivity.class);
            i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK
                    | android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(i);
        } catch (Exception ignored) {
        }
        finish();
        overridePendingTransition(0, 0);
    }

    @Override
    public void onBackPressed() {
        goHome();
    }

    // ============================================================== 自绘看板

    private final class Board extends View {

        private static final int NONE = 0, BACK = 1, PREV = 2, NEXT = 3, CELL = 4, ADD = 5, MEMO = 6;

        private final Paint num = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        private final Paint sub = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        private final Paint big = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);

        private final RectF backRect = new RectF();
        private final RectF prevRect = new RectF();
        private final RectF nextRect = new RectF();
        private final RectF addRect = new RectF();
        private final RectF[] cells = new RectF[42];
        private final int[] cellDay = new int[42];
        private final int[] cellMon = new int[42];
        private final int[] cellDom = new int[42];
        private final RectF[] memoRects = new RectF[8];
        private final int[] memoIndex = new int[8];

        private final int accent;
        private final int textColor = 0xFFEDEDED;
        private final int subColor = 0xFF8A8A8A;
        private final int shadowColor = 0xFF4A4A4A;

        private final Calendar shown = Calendar.getInstance();
        private int year, month;          // month 0-11
        private int selY, selM, selD;

        private int cellCount;

        private int cellDayOf(int d) {
            return d;
        }

        Board(android.content.Context c) {
            super(c);
            Typeface tf = Typeface.create("sans-serif", Typeface.NORMAL);
            num.setTypeface(tf);
            sub.setTypeface(tf);
            big.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            setClickable(true);
            accent = Prefs.paletteColor(c);
            shown.set(Calendar.DAY_OF_MONTH, 1);
            year = shown.get(Calendar.YEAR);
            month = shown.get(Calendar.MONTH);
            Calendar now = Calendar.getInstance();
            selY = now.get(Calendar.YEAR);
            selM = now.get(Calendar.MONTH);
            selD = now.get(Calendar.DAY_OF_MONTH);
            for (int i = 0; i < 42; i++) cells[i] = new RectF();
            for (int i = 0; i < 8; i++) memoRects[i] = new RectF();
        }

        private float dp(float v) {
            return getResources().getDisplayMetrics().density * v;
        }

        // -------------------------------------------------------------- 日期文案

        private final String[] MONTHS = {"正", "二", "三", "四", "五", "六", "七", "八", "九", "十", "冬", "腊"};
        private final String[] WEEK = {"一", "二", "三", "四", "五", "六", "日"};

        private String lunarLabel(int y, int m, int d) {
            String fest = festival(m + 1, d);
            if (fest != null) return fest;
            int[] l = Lunar.solarToLunar(y, m + 1, d);
            if (l[2] == 1) return (l[3] == 1 ? "闰" : "") + MONTHS[Math.max(0, Math.min(11, l[1] - 1))] + "月";
            return Lunar.dayCn(l[2]);
        }

        private String festival(int m, int d) {
            if (m == 1 && d == 1) return "元旦";
            if (m == 2 && d == 14) return "情人节";
            if (m == 3 && d == 8) return "妇女节";
            if (m == 5 && d == 1) return "劳动节";
            if (m == 6 && d == 1) return "儿童节";
            if (m == 9 && d == 10) return "教师节";
            if (m == 10 && d == 1) return "国庆节";
            if (m == 11 && d == 11) return "双十一";
            if (m == 12 && d == 24) return "平安夜";
            if (m == 12 && d == 25) return "圣诞节";
            return null;
        }

        private String lunarBig(int y, int m, int d) {
            int[] l = Lunar.solarToLunar(y, m + 1, d);
            return (l[3] == 1 ? "闰" : "") + MONTHS[Math.max(0, Math.min(11, l[1] - 1))] + "月" + Lunar.dayCn(l[2]);
        }

        private String solarBig(int y, int m, int d) {
            String[] wk = {"星期日", "星期一", "星期二", "星期三", "星期四", "星期五", "星期六"};
            Calendar c = Calendar.getInstance();
            c.set(y, m, d);
            return (m + 1) + "月" + d + "日 · " + wk[c.get(Calendar.DAY_OF_WEEK) - 1];
        }

        // -------------------------------------------------------------- 布局

        private float gridLeft, gridTop, gridW, cellW, cellH;
        private float panelLeft, panelTop, panelW, panelH;
        private boolean landscape;
        private float titleBaseY;

        private void layoutAll() {
            int w = getWidth();
            int h = getHeight();
            if (w == 0 || h == 0) return;
            landscape = w > h;
            float m = dp(18);

            backRect.setEmpty();
            prevRect.set(w - m - dp(96), dp(10), w - m - dp(52), dp(10) + dp(44));
            nextRect.set(w - m - dp(48), dp(10), w - m - dp(4), dp(10) + dp(44));

            titleBaseY = dp(96);

            float weekH = dp(26);
            if (landscape) {
                gridLeft = m;
                gridTop = dp(112);
                gridW = w * 0.55f;
                float avail = h - gridTop - dp(18) - weekH;
                cellH = Math.min(dp(62), avail / 6f);
                cellW = gridW / 7f;

                panelLeft = gridLeft + gridW + dp(18);
                panelTop = dp(112);
                panelW = w - panelLeft - m;
                panelH = h - panelTop - dp(18);
            } else {
                gridLeft = m;
                gridTop = dp(150);
                gridW = w - 2 * m;
                float avail = h * 0.46f - weekH;
                cellH = Math.min(dp(56), avail / 6f);
                cellW = gridW / 7f;

                float gridBottom = gridTop + weekH + 6 * cellH;
                panelLeft = m;
                panelTop = gridBottom + dp(14);
                panelW = w - 2 * m;
                panelH = h - panelTop - dp(16);
            }

            // 单元格
            Calendar c = Calendar.getInstance();
            c.set(year, month, 1);
            int firstDow = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7;   // 周一 = 0
            int days = c.getActualMaximum(Calendar.DAY_OF_MONTH);
            // 固定 6 行 42 格，前后空格补上上/下个月的日期（灰字），和手机日历一致
            cellCount = 42;
            for (int i = 0; i < 42; i++) {
                int r = i / 7, col = i % 7;
                float l = gridLeft + col * cellW;
                float t = gridTop + weekH + r * cellH;
                cells[i].set(l, t, l + cellW, t + cellH);
                Calendar cc = Calendar.getInstance();
                cc.set(year, month, 1);
                cc.add(Calendar.DAY_OF_MONTH, i - firstDow);
                cellDom[i] = cc.get(Calendar.DAY_OF_MONTH);
                cellMon[i] = cc.get(Calendar.MONTH);
                int dayOfMonth = i - firstDow + 1;
                cellDay[i] = (dayOfMonth >= 1 && dayOfMonth <= days) ? cellDayOf(dayOfMonth) : 0;
            }

            addRect.set(panelLeft + panelW - dp(112), panelTop + panelH - dp(46),
                    panelLeft + panelW, panelTop + panelH - dp(6));
        }

        // -------------------------------------------------------------- 绘制

        @Override
        protected void onDraw(Canvas c) {
            super.onDraw(c);
            layoutAll();
            int w = getWidth(), h = getHeight();

            // 顶部：月份导航
            big.setColor(textColor);
            big.setTextSize(dp(78));
            float mw = big.measureText((month + 1) + "月");
            c.drawText((month + 1) + "月", dp(18), titleBaseY, big);
            big.setTextSize(dp(16));
            big.setColor(subColor);
            c.drawText(year + " 年", dp(18) + mw + dp(10), titleBaseY - dp(4), big);

            sub.setColor(accent);
            sub.setTextSize(dp(30));
            sub.setTextAlign(Paint.Align.CENTER);
            c.drawText("‹", prevRect.centerX(), prevRect.centerY() + dp(10), sub);
            c.drawText("›", nextRect.centerX(), nextRect.centerY() + dp(10), sub);
            sub.setTextAlign(Paint.Align.LEFT);

            // 星期行
            num.setColor(subColor);
            num.setTextSize(dp(13));
            num.setTextAlign(Paint.Align.CENTER);
            float weekBase = gridTop + dp(20);
            for (int i = 0; i < 7; i++) {
                num.setColor(i >= 5 ? accent : subColor);
                c.drawText(WEEK[i], gridLeft + (i + 0.5f) * cellW, weekBase, num);
            }

            Calendar today = Calendar.getInstance();
            int ty = today.get(Calendar.YEAR), tm = today.get(Calendar.MONTH), td = today.get(Calendar.DAY_OF_MONTH);

            for (int i = 0; i < cellCount; i++) {
                int d = cellDay[i];
                RectF rc = cells[i];
                boolean isSel = d > 0 && selY == year && selM == month && selD == d;
                boolean isToday = d > 0 && ty == year && tm == month && td == d;

                if (isSel) {
                    // v4.5：选中块统一为中性深灰（今天与普通选中日同一套样式），
                    // 不再用整块亮色填充，避免白字压浅底看不清
                    fill.setColor(0xFF2E2E2E);
                    fill.setAlpha(255);
                    float inset = dp(3);
                    c.drawRoundRect(new RectF(rc.left + inset, rc.top + inset, rc.right - inset, rc.bottom - inset), dp(9), dp(9), fill);
                }

                if (d <= 0) {
                    // 上/下个月的日期，灰字占位
                    num.setTextSize(dp(20));
                    num.setTextAlign(Paint.Align.CENTER);
                    num.setColor(0xFF343434);
                    c.drawText(String.valueOf(cellDom[i]), rc.centerX(), rc.top + cellH * 0.5f, num);
                    continue;
                }

                num.setTextSize(dp(20));
                num.setTextAlign(Paint.Align.CENTER);
                num.setColor(isSel ? 0xFFFFFFFF : textColor);
                c.drawText(String.valueOf(d), rc.centerX(), rc.top + cellH * 0.5f, num);

                sub.setTextSize(dp(10));
                sub.setTextAlign(Paint.Align.CENTER);
                String lab = lunarLabel(year, month, d);
                boolean colored = lab.length() <= 3 && (festival(month + 1, d) != null);
                sub.setColor(colored ? accent : (isSel ? 0xFFB8B8B8 : subColor));
                if (lab.length() > 4) lab = lab.substring(0, 4);
                c.drawText(lab, rc.centerX(), rc.top + cellH * 0.5f + dp(15), sub);

                // 有备忘的画一个小点
                if (hasMemo(year, month, d)) {
                    fill.setColor(accent);
                    fill.setAlpha(isSel ? 255 : 170);
                    c.drawCircle(rc.centerX(), rc.top + cellH - dp(4), dp(2.2f), fill);
                }
            }
            num.setTextAlign(Paint.Align.LEFT);
            sub.setTextAlign(Paint.Align.LEFT);

            // 下方面板
            drawPanel(c);
            if (panelBottomOverflow) {
                // 面板高度不够时不再画提示，避免压到按钮
            }
        }

        private boolean panelBottomOverflow;

        private void drawPanel(Canvas c) {
            fill.setColor(0xFF141414);
            c.drawRoundRect(new RectF(panelLeft, panelTop, panelLeft + panelW, panelTop + panelH), dp(14), dp(14), fill);

            float x = panelLeft + dp(18);
            float y = panelTop + dp(30);

            big.setColor(accent);
            big.setTextSize(dp(34));
            String lb = lunarBig(selY, selM, selD);
            c.drawText(lb, x, y, big);

            sub.setColor(subColor);
            sub.setTextSize(dp(13));
            c.drawText(solarBig(selY, selM, selD), x, y + dp(22), sub);

            line.setColor(0xFF2A2A2A);
            line.setStrokeWidth(dp(1));
            c.drawLine(x, y + dp(36), panelLeft + panelW - dp(18), y + dp(36), line);

            // 备忘录标题
            ArrayList<String> memos = memos(selY, selM, selD);
            sub.setColor(textColor);
            sub.setTextSize(dp(15));
            c.drawText("备忘", x, y + dp(62), sub);
            sub.setColor(subColor);
            sub.setTextSize(dp(12));
            c.drawText(memos.isEmpty() ? "" : memos.size() + " 条", x + dp(40), y + dp(62), sub);

            float ly = y + dp(86);
            float limit = panelTop + panelH - dp(52);
            int shownCount = 0;
            for (int i = 0; i < memos.size() && i < 8; i++) {
                if (ly > limit) break;
                RectF rr = memoRects[i];
                rr.set(x - dp(8), ly - dp(19), panelLeft + panelW - dp(16), ly + dp(7));
                memoIndex[i] = i;
                shownCount++;
                sub.setColor(accent);
                sub.setTextSize(dp(13));
                c.drawText("•", x, ly, sub);
                sub.setColor(textColor);
                sub.setTextSize(dp(14));
                String txt = memos.get(i);
                if (txt.length() > 18) txt = txt.substring(0, 18) + "…";
                c.drawText(txt, x + dp(14), ly, sub);
                ly += dp(26);
            }
            for (int i = shownCount; i < 8; i++) memoRects[i].set(0, 0, 0, 0);

            if (memos.isEmpty() && ly <= limit) {
                sub.setColor(shadowColor);
                sub.setTextSize(dp(13));
                c.drawText("点「＋ 添加备忘」记下今天要做的事", x, ly + dp(4), sub);
            }

            // 添加按钮
            fill.setColor(accent);
            fill.setAlpha(38);
            c.drawRoundRect(addRect, dp(22), dp(22), fill);
            sub.setColor(accent);
            sub.setTextSize(dp(14));
            sub.setTextAlign(Paint.Align.CENTER);
            c.drawText("＋ 添加备忘", addRect.centerX(), addRect.centerY() + dp(5), sub);
            sub.setTextAlign(Paint.Align.LEFT);

            // 返回主界面（面板左下角描边胶囊）
            RectF home = homeRect();
            line.setColor(0xFF3A3A3A);
            line.setStrokeWidth(dp(1));
            c.drawRoundRect(home, dp(20), dp(20), line);
            sub.setColor(accent);
            sub.setTextSize(dp(14));
            sub.setTextAlign(Paint.Align.CENTER);
            c.drawText("‹ 返回主界面", home.centerX(), home.centerY() + dp(5), sub);
            sub.setTextAlign(Paint.Align.LEFT);
        }

        private RectF homeRect() {
            RectF r = new RectF();
            r.set(panelLeft + dp(18), panelTop + panelH - dp(46),
                    panelLeft + dp(152), panelTop + panelH - dp(6));
            return r;
        }

        private void drawTextButton(Canvas c, RectF r, String s) {
            sub.setColor(accent);
            sub.setTextSize(dp(14));
            sub.setTextAlign(Paint.Align.LEFT);
            c.drawText(s, r.left, r.centerY() + dp(5), sub);
        }

        // -------------------------------------------------------------- 备忘存储

        private String key(int y, int m, int d) {
            return String.format(Locale.US, "memo_%04d%02d%02d", y, m + 1, d);
        }

        private ArrayList<String> memos(int y, int m, int d) {
            String raw = Prefs.getStr(getContext(), key(y, m, d), "");
            ArrayList<String> out = new ArrayList<String>();
            if (raw == null || raw.length() == 0) return out;
            for (String s : raw.split("\n")) {
                if (s != null && s.trim().length() > 0) out.add(s.trim());
            }
            return out;
        }

        private boolean hasMemo(int y, int m, int d) {
            String raw = Prefs.getStr(getContext(), key(y, m, d), "");
            return raw != null && raw.trim().length() > 0;
        }

        private void saveMemos(int y, int m, int d, ArrayList<String> list) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < list.size(); i++) {
                if (i > 0) sb.append('\n');
                sb.append(list.get(i));
            }
            Prefs.setStr(getContext(), key(y, m, d), sb.toString());
            invalidate();
        }

        private void addMemoDialog() {
            final EditText et = new EditText(CalendarActivity.this);
            et.setHint("写下这天的安排…");
            et.setMinLines(3);
            et.setGravity(android.view.Gravity.TOP | android.view.Gravity.LEFT);
            new AlertDialog.Builder(CalendarActivity.this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle((selM + 1) + "月" + selD + "日 备忘录")
                    .setView(et)
                    .setPositiveButton("保存", new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int w) {
                            String t = et.getText().toString().trim();
                            if (t.length() == 0) return;
                            ArrayList<String> list = memos(selY, selM, selD);
                            list.add(t.replace('\n', ' '));
                            saveMemos(selY, selM, selD, list);
                        }
                    })
                    .setNegativeButton("取消", null)
                    .show();
        }

        private void editMemoDialog(final int index) {
            final ArrayList<String> list = memos(selY, selM, selD);
            if (index < 0 || index >= list.size()) return;
            final EditText et = new EditText(CalendarActivity.this);
            et.setText(list.get(index));
            et.setMinLines(3);
            et.setGravity(android.view.Gravity.TOP | android.view.Gravity.LEFT);
            new AlertDialog.Builder(CalendarActivity.this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle("编辑备忘")
                    .setView(et)
                    .setPositiveButton("保存", new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int w) {
                            String t = et.getText().toString().trim();
                            if (t.length() > 0) list.set(index, t.replace('\n', ' '));
                            saveMemos(selY, selM, selD, list);
                        }
                    })
                    .setNeutralButton("删除", new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int w) {
                            list.remove(index);
                            saveMemos(selY, selM, selD, list);
                        }
                    })
                    .setNegativeButton("取消", null)
                    .show();
        }

        // -------------------------------------------------------------- 触摸

        private int hit(float x, float y) {
            if (backRect.contains(x, y)) return BACK;
            RectF hr0 = homeRect();
            if (hr0.contains(x, y)) return BACK;
            if (prevRect.contains(x, y)) return PREV;
            if (nextRect.contains(x, y)) return NEXT;
            if (addRect.contains(x, y)) return ADD;
            for (int i = 0; i < cellCount; i++) {
                if (cells[i].contains(x, y)) return CELL;
            }
            for (int i = 0; i < 8; i++) {
                if (memoRects[i].width() > 0 && memoRects[i].contains(x, y)) return MEMO;
            }
            return NONE;
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (e.getActionMasked() != MotionEvent.ACTION_UP) return true;
            float x = e.getX(), y = e.getY();
            int what = hit(x, y);
            if (what == BACK) {
                goHome();
                return true;
            }
            if (what == PREV) {
                month--;
                if (month < 0) {
                    month = 11;
                    year--;
                }
                invalidate();
                return true;
            }
            if (what == NEXT) {
                month++;
                if (month > 11) {
                    month = 0;
                    year++;
                }
                invalidate();
                return true;
            }
            if (what == ADD) {
                addMemoDialog();
                return true;
            }
            if (what == CELL) {
                for (int i = 0; i < cellCount; i++) {
                    if (cells[i].contains(x, y) && cellDay[i] > 0) {
                        selY = year;
                        selM = month;
                        selD = cellDay[i];
                        invalidate();
                        return true;
                    }
                }
                return true;
            }
            if (what == MEMO) {
                for (int i = 0; i < 8; i++) {
                    if (memoRects[i].width() > 0 && memoRects[i].contains(x, y)) {
                        editMemoDialog(memoIndex[i]);
                        return true;
                    }
                }
            }
            return true;
        }
    }
}
