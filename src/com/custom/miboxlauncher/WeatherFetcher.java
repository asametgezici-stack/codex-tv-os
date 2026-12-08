package com.custom.miboxlauncher;

import android.content.Context;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;

public class WeatherFetcher {

    public interface Callback {
        void onWeatherLoaded(String summary);
    }

    public static void fetchAsync(Callback callback) {
        fetchAsync(null, callback);
    }

    public static void fetchAsync(Context ctx, Callback callback) {
        Thread t = new Thread(() -> {
            try {
                String geoJson = httpGet("https://ipwho.is/");
                if (geoJson == null) return;
                JSONObject geo = new JSONObject(geoJson);
                if (!geo.optBoolean("success", false)) return;

                String city = geo.optString("city", "");
                double lat = geo.optDouble("latitude", Double.NaN);
                double lon = geo.optDouble("longitude", Double.NaN);
                if (Double.isNaN(lat) || Double.isNaN(lon)) return;

                String wUrl = String.format(Locale.US,
                    "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&current_weather=true",
                    lat, lon);
                String wJson = httpGet(wUrl);
                if (wJson == null) return;
                JSONObject wObj = new JSONObject(wJson);
                JSONObject cw = wObj.optJSONObject("current_weather");
                if (cw == null) return;

                int temp = (int) Math.round(cw.optDouble("temperature", 0));
                int code = cw.optInt("weathercode", 0);
                boolean tr = (ctx == null) || CodexI18n.isTr(ctx);
                String desc = describeWmo(code, tr);
                String icon = iconWmo(code);

                String result = icon + "  " + temp + "°C"
                    + (city.isEmpty() ? "" : "  •  " + city)
                    + "  •  " + desc;
                if (callback != null) callback.onWeatherLoaded(result);
            } catch (Throwable ignored) {}
        });
        t.setDaemon(true);
        t.start();
    }

    private static String httpGet(String urlStr) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(4500);
            conn.setReadTimeout(4500);
            conn.setRequestProperty("User-Agent", "CodexTV/2.0");
            if (conn.getResponseCode() != 200) return null;
            BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            br.close();
            return sb.toString();
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String iconWmo(int code) {
        if (code == 0) return "☀";
        if (code <= 3) return "⛅";
        if (code == 45 || code == 48) return "☁";
        if ((code >= 51 && code <= 67) || (code >= 80 && code <= 82)) return "☂";
        if (code >= 71 && code <= 77) return "❄";
        if (code >= 95) return "⚡";
        return "☁";
    }

    private static String describeWmo(int code, boolean tr) {
        if (code == 0) return tr ? "Açık" : "Clear";
        if (code == 1) return tr ? "Az Bulutlu" : "Mainly Clear";
        if (code == 2) return tr ? "Parçalı Bulutlu" : "Partly Cloudy";
        if (code == 3) return tr ? "Kapalı" : "Overcast";
        if (code == 45 || code == 48) return tr ? "Sisli" : "Fog";
        if (code >= 51 && code <= 57) return tr ? "Çiseleme" : "Drizzle";
        if (code >= 61 && code <= 67) return tr ? "Yağmurlu" : "Rain";
        if (code >= 71 && code <= 77) return tr ? "Karlı" : "Snow";
        if (code >= 80 && code <= 82) return tr ? "Sağanak" : "Showers";
        if (code >= 95) return tr ? "Fırtınalı" : "Storm";
        return tr ? "Bulutlu" : "Cloudy";
    }
}
