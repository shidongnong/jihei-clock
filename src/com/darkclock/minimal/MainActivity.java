package com.darkclock.minimal;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.Toast;

/**
 * 极黑时钟主界面：常亮、全屏、纯黑，专门给旧手机做桌面时钟。
 */
public class MainActivity extends Activity implements ClockView.Host {

    private ClockView clockView;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private BroadcastReceiver batteryReceiver;
    private int appliedBrightness = Integer.MIN_VALUE;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (clockView != null) clockView.onTick();
            // 日夜模式：每秒核对一次当前时段该用的亮度，跨过夜间开始/结束即自动切换
            int want = Prefs.effectiveBrightness(MainActivity.this);
            if (want != appliedBrightness) applyBrightness(want);
            long now = System.currentTimeMillis();
            long delay = 1000L - (now % 1000L) + 20L;
            handler.postDelayed(this, delay);
        }
    };

    /** 位移刷新：25fps 连续推进（每帧位移约 0.1px），肉眼看不到“跳格”。 */
    private final Runnable frameTicker = new Runnable() {
        @Override
        public void run() {
            if (clockView != null) clockView.onFrame();
            boolean burn = Prefs.getBool(MainActivity.this, Prefs.BURN, true);
            handler.postDelayed(this, burn ? 40L : 200L);
        }
    };

    /** 每 10 分钟刷新一次天气，Weather 内部另有 20 分钟缓存兜底。 */
    private final Runnable weatherTicker = new Runnable() {
        @Override
        public void run() {
            refreshWeather();
            handler.postDelayed(this, 10 * 60 * 1000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setBackgroundDrawable(new ColorDrawable(0xFF000000));
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        clockView = new ClockView(this);
        clockView.setHost(this);
        setContentView(clockView);

        hideSystemUi();
        applyOrientation();
        applyBrightness(Prefs.effectiveBrightness(this));
        registerBattery();
        // v3.6：日历字号默认值由 100% 提到 180%，老用户首次升级时迁移一次
        if (Prefs.getInt(this, "cal_ver", 0) < 1) {
            if (Math.abs(Prefs.calScale(this) - 1.0f) < 0.001f) {
                Prefs.setFloat(this, Prefs.CAL_SCALE, Prefs.DEFAULT_CAL_SCALE);
            }
            Prefs.setInt(this, "cal_ver", 1);
        }
        if (Prefs.getInt(this, "wx_ver", 0) != 4) {
            Prefs.setInt(this, "wx_temp", Integer.MIN_VALUE);
            Prefs.setLong(this, "wx_time", 0L);
            Prefs.setInt(this, "wx_ver", 4);
        }
        refreshWeather();
    }

    private void refreshWeather() {
        if (clockView == null) return;
        Weather.refresh(this, new Weather.Listener() {
            @Override
            public void onTemperature(int celsius) {
                if (clockView != null) clockView.setTemperature(celsius);
            }
        });
    }

    /** 返回键回滚设置后重新套用屏幕方向。 */
    public void reapplyOrientation() {
        applyOrientation();
    }

    /** 屏幕方向：0 自动、1 锁横、2 锁竖。 */
    private void applyOrientation() {
        int o = Prefs.getInt(this, Prefs.ORIENT, 0);
        if (o == 1) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        } else if (o == 2) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT);
        } else {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR);
        }
    }

    private void hideSystemUi() {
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
    }

    private void applyBrightness(int value) {
        appliedBrightness = value;
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        if (value < 0) {
            lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
        } else {
            lp.screenBrightness = Math.max(0.02f, Math.min(1f, value / 100f));
        }
        getWindow().setAttributes(lp);
    }

    private void registerBattery() {
        batteryReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                int level = intent.getIntExtra("level", -1);
                int scale = intent.getIntExtra("scale", 100);
                if (level >= 0 && scale > 0) {
                    clockView.setBatteryLevel(Math.round(level * 100f / scale));
                }
            }
        };
        Intent sticky = registerReceiver(batteryReceiver,
                new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (sticky != null) {
            int level = sticky.getIntExtra("level", -1);
            int scale = sticky.getIntExtra("scale", 100);
            if (level >= 0 && scale > 0) {
                clockView.setBatteryLevel(Math.round(level * 100f / scale));
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideSystemUi();
        handler.removeCallbacks(ticker);
        handler.removeCallbacks(frameTicker);
        handler.removeCallbacks(weatherTicker);
        handler.post(ticker);
        handler.post(frameTicker);
        handler.postDelayed(weatherTicker, 10 * 60 * 1000L);
        applyBrightness(Prefs.effectiveBrightness(this));
        refreshWeather();
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(ticker);
        handler.removeCallbacks(frameTicker);
        handler.removeCallbacks(weatherTicker);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (batteryReceiver != null) {
            try {
                unregisterReceiver(batteryReceiver);
            } catch (Exception ignored) {
            }
            batteryReceiver = null;
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUi();
    }

    @Override
    public void onBackPressed() {
        if (clockView != null && clockView.isOverlayVisible()) {
            clockView.hideOverlay();
            return;
        }
        super.onBackPressed();
    }

    @Override
    public void onBrightnessCycle() {
        // 单击屏幕不再切亮度，亮度只从设置面板里改
    }

    public void onSetBrightness(int value) {
        Prefs.setInt(this, Prefs.BRIGHT, value);
        applyBrightness(value);
    }

    @Override
    public void onPrefsChanged() {
        applyOrientation();
        applyBrightness(Prefs.effectiveBrightness(this));
        if (clockView != null) clockView.invalidate();
    }
}
