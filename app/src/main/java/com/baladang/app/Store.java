package com.baladang.app;

import android.content.Context;
import android.content.SharedPreferences;

/** Penyimpanan kecil: data lahan (cermin dari localStorage) + setelan. */
final class Store {

    private static final String PREF = "baladang_store";
    private static final String K_DATA = "data";
    private static final String K_LAT = "lat";
    private static final String K_LON = "lon";
    private static final String K_WEATHER = "weather_cache";
    private static final String K_PAGI = "jam_pagi";
    private static final String K_MALAM = "jam_malam";
    private static final String K_AIKEY = "ai_key";
    private static final String K_AIMODEL = "ai_model";

    private Store() {
    }

    private static SharedPreferences p(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    static void saveData(Context c, String json) {
        p(c).edit().putString(K_DATA, json).apply();
    }

    static String loadData(Context c) {
        return p(c).getString(K_DATA, "");
    }

    static void saveLocation(Context c, double lat, double lon) {
        p(c).edit().putString(K_LAT, String.valueOf(lat))
                .putString(K_LON, String.valueOf(lon)).apply();
    }

    static double lat(Context c) {
        try {
            return Double.parseDouble(p(c).getString(K_LAT, ""));
        } catch (Exception e) {
            return Double.NaN;
        }
    }

    static double lon(Context c) {
        try {
            return Double.parseDouble(p(c).getString(K_LON, ""));
        } catch (Exception e) {
            return Double.NaN;
        }
    }

    static boolean hasLocation(Context c) {
        return !Double.isNaN(lat(c)) && !Double.isNaN(lon(c));
    }

    static void saveWeather(Context c, String json) {
        p(c).edit().putString(K_WEATHER, json).apply();
    }

    static String loadWeather(Context c) {
        return p(c).getString(K_WEATHER, "");
    }

    static void saveTimes(Context c, String pagi, String malam) {
        p(c).edit().putString(K_PAGI, pagi).putString(K_MALAM, malam).apply();
    }

    static String pagi(Context c) {
        return p(c).getString(K_PAGI, "05:30");
    }

    static String malam(Context c) {
        return p(c).getString(K_MALAM, "20:00");
    }

    /* ---------- asisten AI (key milik pengguna, tidak ditanam di APK) ---------- */

    static String apiKey(Context c) {
        return p(c).getString(K_AIKEY, "");
    }

    static void saveApiKey(Context c, String key) {
        p(c).edit().putString(K_AIKEY, key == null ? "" : key.trim()).apply();
    }

    static boolean hasApiKey(Context c) {
        return !apiKey(c).isEmpty();
    }

    static String aiModel(Context c) {
        return p(c).getString(K_AIMODEL, "gemini-2.5-flash-lite");
    }

    static void saveAiModel(Context c, String model) {
        p(c).edit().putString(K_AIMODEL,
                model == null || model.trim().isEmpty() ? "gemini-2.5-flash-lite" : model.trim()).apply();
    }
}
