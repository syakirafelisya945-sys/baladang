package com.baladang.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;

/** Menyusun kalimat notifikasi dari tugas + cuaca. */
final class Messages {

    private Messages() {
    }

    static class Out {
        String title = "Baladang";
        String body = "";
    }

    static Out build(String slot, String dataJson, String weatherJson) {
        boolean pagi = !"malam".equals(slot);
        Out o = new Out();

        JSONObject today = null, tomorrow = null;
        boolean weatherOk = false;
        try {
            if (weatherJson != null && weatherJson.length() > 0) {
                JSONObject w = new JSONObject(weatherJson);
                JSONArray d = w.optJSONArray("days");
                if (d != null && d.length() > 0) {
                    today = d.optJSONObject(0);
                    tomorrow = d.length() > 1 ? d.optJSONObject(1) : today;
                    weatherOk = today != null;
                }
            }
        } catch (Exception ignored) {
        }

        // tugas: pagi lihat hari ini (delta -2..0) + besok, malam lihat besok
        List<Tasks.Item> dekat = Tasks.window(dataJson, pagi ? -2 : 1, pagi ? 3 : 4);
        boolean adaSemprot = false;
        boolean adaPupuk = false;
        for (Tasks.Item it : dekat) {
            if (it.key.startsWith("semprot")) adaSemprot = true;
            if (it.key.startsWith("pupuk")) adaPupuk = true;
        }

        if (pagi) {
            o.title = "Baladang - hari ini";
        } else {
            o.title = "Baladang - besok";
        }

        StringBuilder sb = new StringBuilder();

        if (dekat.isEmpty()) {
            sb.append("Tidak ada tugas mendesak.");
        } else {
            Tasks.Item first = dekat.get(0);
            String kapan;
            if (first.delta < 0) kapan = "telat " + (-first.delta) + " hari: ";
            else if (first.delta == 0) kapan = "hari ini: ";
            else if (first.delta == 1) kapan = "besok: ";
            else kapan = first.delta + " hari lagi: ";
            sb.append(kapan).append(first.label);
            if (!first.lahan.isEmpty()) sb.append(" (").append(first.lahan).append(")");
            if (dekat.size() > 1) {
                sb.append(". Juga: ").append(Tasks.ringkas(dekat.subList(1, dekat.size()), 2));
            }
            sb.append(".");
        }

        if (weatherOk) {
            int probT = tomorrow == null ? 0 : tomorrow.optInt("prob", 0);
            double windT = tomorrow == null ? 0 : tomorrow.optDouble("wind", 0);
            int probH = today.optInt("prob", 0);
            double windH = today.optDouble("wind", 0);
            String descT = Weather.describe(tomorrow == null ? 0 : tomorrow.optInt("code", 0));
            String descH = Weather.describe(today.optInt("code", 0));

            String tips = null;
            if (adaSemprot && probH < 40 && windH < 25 && probT >= 60) {
                tips = "Hari ini cerah, besok hujan - semprot sekarang.";
            } else if (adaSemprot && windT >= 25) {
                tips = "Angin kencang besok (" + Math.round(windT) + " km/j) - tunda semprot.";
            } else if (adaSemprot && probT >= 60) {
                tips = "Besok hujan (" + probT + "%) - tunda semprot.";
            } else if (adaSemprot && probT < 30) {
                tips = "Besok cerah - waktu nyemprot.";
            } else if (adaPupuk && probT >= 60) {
                tips = "Besok hujan - jangan memupuk, urea tercuci.";
            } else if (adaPupuk && probT < 30) {
                tips = "Besok cerah - bagus untuk memupuk.";
            }

            if (tips != null) {
                sb.append(" ").append(tips);
            } else {
                sb.append(" Cuaca besok: ").append(descT)
                        .append(", ").append(Math.round(tomorrow == null ? 0 : tomorrow.optDouble("tmax", 0)))
                        .append("C");
                if (probT > 0) sb.append(" (hujan ").append(probT).append("%)");
                sb.append(". Hari ini: ").append(descH).append(".");
            }
        } else {
            sb.append(" Cuaca belum bisa diambil - nyalakan internet.");
        }

        o.body = sb.toString().trim();
        return o;
    }
}
