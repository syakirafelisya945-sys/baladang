package com.baladang.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Hitung tugas jagung dari data yang dicerminkan dari WebView. */
final class Tasks {

    static final int[] HST = {0, 7, 11, 18, 29, 38, 48, 62, 78, 105};
    static final String[] KEY = {
            "tanam", "sulam", "pupuk1", "siang", "pupuk2",
            "hama1", "hama2", "cek1", "cek2", "panen"
    };
    static final String[] LABEL = {
            "Tugal / tanam",
            "Cek tumbuh + penyulaman",
            "Pupuk 1 - Phonska + 1/3 Urea",
            "Penyiangan / kored",
            "Pupuk 2 - sisa Urea + pembumbutan",
            "Semprot hama 1",
            "Semprot hama 2",
            "Cek penggerek tongkol",
            "Cek akhir + persiapan panen",
            "Panen"
    };

    static final String[] BULAN = {
            "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
            "Jul", "Agu", "Sep", "Okt", "Nov", "Des"
    };

    static class Item {
        String lahan = "";
        String key = "";
        String label = "";
        int hst;
        int delta;      // negatif = sudah lewat
        Date due;
    }

    private Tasks() {
    }

    static Date parse(String ymd) {
        try {
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            f.setLenient(false);
            return f.parse(ymd);
        } catch (Exception e) {
            return null;
        }
    }

    static Date today() {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTime();
    }

    static int diffDays(Date a, Date b) {
        long d = (b.getTime() - a.getTime()) / 86400000L;
        return (int) Math.round(d);
    }

    static String fmt(Date d) {
        Calendar c = Calendar.getInstance();
        c.setTime(d);
        return c.get(Calendar.DAY_OF_MONTH) + " " + BULAN[c.get(Calendar.MONTH)];
    }

    /** Semua tugas belum selesai yang jatuh tempo dalam rentang delta. */
    static List<Item> window(String dataJson, int from, int to) {
        List<Item> out = new ArrayList<>();
        if (dataJson == null || dataJson.length() == 0) return out;
        try {
            JSONObject root = new JSONObject(dataJson);
            JSONArray arr = root.optJSONArray("lahan");
            if (arr == null) return out;
            Date now = today();

            for (int i = 0; i < arr.length(); i++) {
                JSONObject l = arr.optJSONObject(i);
                if (l == null) continue;
                if (l.optBoolean("arsip", false)) continue;

                Date tanam = parse(l.optString("tanam", ""));
                if (tanam == null) continue;

                JSONObject done = l.optJSONObject("done");
                String nama = l.optString("nama", "Lahan");

                for (int k = 0; k < HST.length; k++) {
                    if (done != null && done.optInt(KEY[k], 0) == 1) continue;

                    Calendar c = Calendar.getInstance();
                    c.setTime(tanam);
                    c.add(Calendar.DAY_OF_MONTH, HST[k]);
                    Date due = c.getTime();

                    int delta = diffDays(now, due);
                    if (delta < from || delta > to) continue;

                    Item it = new Item();
                    it.lahan = nama;
                    it.key = KEY[k];
                    it.label = LABEL[k];
                    it.hst = HST[k];
                    it.delta = delta;
                    it.due = due;
                    out.add(it);
                }
            }
        } catch (Exception ignored) {
        }
        out.sort((a, b) -> a.delta - b.delta);
        return out;
    }

    /** "2 lahan: Pupuk 1, Semprot hama 1" */
    static String ringkas(List<Item> items, int max) {
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (Item it : items) {
            if (n >= max) break;
            if (n > 0) sb.append(", ");
            sb.append(it.label.split(" - ")[0]);
            n++;
        }
        return sb.toString();
    }
}
