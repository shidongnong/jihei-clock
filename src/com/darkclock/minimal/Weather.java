package com.darkclock.minimal;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.Charset;
import java.util.Locale;

/**
 * 极简天气：IP 定位 → open-meteo 取当前气温，只用来在右下角显示一个温度数字。
 * 20 分钟缓存一次，失败时沿用上次结果；全程后台线程，网络不可用不影响时钟。
 */
public final class Weather {

    private static final String TAG = "DarkClockWeather";
    private static final long TTL = 20 * 60 * 1000L;
    private static final double DEFAULT_LAT = 23.13;   // 兜底坐标：广州
    private static final double DEFAULT_LON = 113.25;

    public interface Listener {
        void onTemperature(int celsius);
    }

    private static boolean running = false;

    private Weather() {
    }

    public static void refresh(final Context ctx, final Listener listener) {
        final Context app = ctx.getApplicationContext();
        final int cached = Prefs.getInt(app, "wx_temp", Integer.MIN_VALUE);
        long at = Prefs.getLong(app, "wx_time", 0L);
        long now = System.currentTimeMillis();

        if (cached != Integer.MIN_VALUE) {
            listener.onTemperature(cached);
            if (now - at < TTL) return;
        }
        if (running) return;
        running = true;

        new Thread(new Runnable() {
            @Override
            public void run() {
                int result = Integer.MIN_VALUE;
                try {
                    double lat = DEFAULT_LAT;
                    double lon = DEFAULT_LON;
                    long geoAt = Prefs.getLong(app, "wx_geo_time", 0L);
                    String latS = Prefs.getStr(app, "wx_lat", null);
                    String lonS = Prefs.getStr(app, "wx_lon", null);
                    if (latS != null && lonS != null
                            && System.currentTimeMillis() - geoAt < 24L * 3600 * 1000) {
                        lat = Double.parseDouble(latS);
                        lon = Double.parseDouble(lonS);
                    } else {
                        JSONObject geo = getJson("https://ipwho.is/");
                        if (geo != null && geo.optBoolean("success", false)) {
                            lat = geo.optDouble("latitude", lat);
                            lon = geo.optDouble("longitude", lon);
                            Prefs.setStr(app, "wx_lat", String.valueOf(lat));
                            Prefs.setStr(app, "wx_lon", String.valueOf(lon));
                            Prefs.setLong(app, "wx_geo_time", System.currentTimeMillis());
                        }
                    }

                    String url = String.format(Locale.US,
                            "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&current=temperature_2m",
                            lat, lon);
                    JSONObject wx = getJson(url);
                    if (wx == null) {
                        // 国内网络首次请求常被瞬断，退避后重试一次
                        try { Thread.sleep(2500); } catch (InterruptedException ignored) { }
                        wx = getJson(url);
                    }
                    if (wx != null) {
                        JSONObject cur = wx.optJSONObject("current");
                        if (cur != null && cur.has("temperature_2m")) {
                            result = (int) Math.round(cur.optDouble("temperature_2m"));
                        }
                    }
                } catch (Exception e) {
                    Log.w(TAG, "weather failed: " + e);
                }

                final int value = result;
                if (value == Integer.MIN_VALUE) {
                    running = false;
                    return;
                }
                Prefs.setInt(app, "wx_temp", value);
                Prefs.setLong(app, "wx_time", System.currentTimeMillis());
                new Handler(Looper.getMainLooper()).post(new Runnable() {
                    @Override
                    public void run() {
                        running = false;
                        listener.onTemperature(value);
                    }
                });
            }
        }).start();
    }

    private static JSONObject getJson(String urlStr) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(12000);
            conn.setReadTimeout(12000);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("User-Agent", "DarkClock/2.0");
            int code = conn.getResponseCode();
            if (code != 200) return null;
            BufferedReader br = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), Charset.forName("UTF-8")));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line);
            }
            br.close();
            return new JSONObject(sb.toString());
        } catch (Exception e) {
            Log.w(TAG, "http failed: " + urlStr + " " + e);
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
