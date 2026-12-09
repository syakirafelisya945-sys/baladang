package com.baladang.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.TimeZone;

/** Ambil prakiraan 3 hari dari Open-Meteo (gratis, tanpa API key). */
final class Weather {

    private Weather() {
    }

    /**
     * Hasil ternormalisasi:
     * {"fetched":1699999999999,"days":[{"date":"2026-12-09","code":3,"tmax":31.2,
     *   "tmin":24.1,"rain":2.4,"prob":60,"wind":12.3}, ...]}
     */
    static String fetch(double lat, double lon) {
        HttpURLConnection conn = null;
        try {
            String tz = URLEncoder.encode(TimeZone.getDefault().getID(), "UTF-8");
            String url = "https://api.open-meteo.com/v1/forecast"
                    + "?latitude=" + lat
                    + "&longitude=" + lon
                    + "&daily=weather_code,temperature_2m_max,temperature_2m_min,"
                    + "precipitation_sum,precipitation_probability_max,wind_speed_10m_max"
                    + "&timezone=" + tz
                    + "&forecast_days=3";

            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(12000);
            conn.setReadTimeout(12000);
            conn.setRequestProperty("User-Agent", "Baladang/2.0");

            int code = conn.getResponseCode();
            if (code != 200) return null;

            InputStream in = conn.getInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();

            JSONObject root = new JSONObject(new String(bo.toByteArray(), StandardCharsets.UTF_8));
            JSONObject d = root.optJSONObject("daily");
            if (d == null) return null;

            JSONArray time = d.optJSONArray("time");
            JSONArray wcode = d.optJSONArray("weather_code");
            JSONArray tmax = d.optJSONArray("temperature_2m_max");
            JSONArray tmin = d.optJSONArray("temperature_2m_min");
            JSONArray rain = d.optJSONArray("precipitation_sum");
            JSONArray prob = d.optJSONArray("precipitation_probability_max");
            JSONArray wind = d.optJSONArray("wind_speed_10m_max");
            if (time == null || wcode == null) return null;

            JSONArray days = new JSONArray();
            for (int i = 0; i < time.length(); i++) {
                JSONObject day = new JSONObject();
                day.put("date", time.optString(i, ""));
                day.put("code", wcode.optInt(i, 0));
                day.put("tmax", at(tmax, i));
                day.put("tmin", at(tmin, i));
                day.put("rain", at(rain, i));
                day.put("prob", prob == null ? 0 : prob.optInt(i, 0));
                day.put("wind", at(wind, i));
                days.put(day);
            }

            JSONObject out = new JSONObject();
            out.put("fetched", System.currentTimeMillis());
            out.put("days", days);
            return out.toString();
        } catch (Exception e) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static double at(JSONArray a, int i) {
        if (a == null || a.isNull(i)) return 0;
        return a.optDouble(i, 0);
    }

    /** Keterangan singkat kode cuaca WMO. */
    static String describe(int code) {
        if (code == 0) return "cerah";
        if (code == 1) return "cerah berawan";
        if (code == 2) return "berawan";
        if (code == 3) return "mendung";
        if (code == 45 || code == 48) return "berkabut";
        if (code >= 51 && code <= 57) return "gerimis";
        if (code >= 61 && code <= 65) return "hujan";
        if (code == 66 || code == 67) return "hujan beku";
        if (code >= 71 && code <= 77) return "salju";
        if (code >= 80 && code <= 82) return "hujan deras";
        if (code >= 85 && code <= 86) return "hujan salju";
        if (code >= 95) return "hujan + petir";
        return "berawan";
    }
}
