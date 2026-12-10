package com.baladang.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Foto bukti kerja + panggilan Gemini (vision).
 * Foto disimpan di penyimpanan internal aplikasi, bukan di galeri.
 */
final class Foto {

    private static final int MAX_PX = 1280;
    private static final int THUMB_PX = 220;
    private static final int QUALITY = 82;

    private Foto() {
    }

    static File dir(Context c) {
        File d = new File(c.getFilesDir(), "foto");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    private static byte[] readAll(InputStream in) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        return bo.toByteArray();
    }

    private static Bitmap perkecil(Bitmap bm, int maxPx) {
        float scale = Math.min(1f, (float) maxPx / Math.max(bm.getWidth(), bm.getHeight()));
        if (scale >= 1f) return bm;
        Bitmap sc = Bitmap.createScaledBitmap(bm,
                Math.max(1, Math.round(bm.getWidth() * scale)),
                Math.max(1, Math.round(bm.getHeight() * scale)), true);
        bm.recycle();
        return sc;
    }

    /** Salin foto dari kamera/galeri ke penyimpanan aplikasi (diperkecil). */
    static String simpan(Context c, Uri uri) throws Exception {
        InputStream in = c.getContentResolver().openInputStream(uri);
        if (in == null) throw new Exception("foto tidak terbaca");
        byte[] raw = readAll(in);

        BitmapFactory.Options probe = new BitmapFactory.Options();
        probe.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(raw, 0, raw.length, probe);
        int sample = 1;
        while (probe.outWidth / sample > MAX_PX * 2 || probe.outHeight / sample > MAX_PX * 2) {
            sample *= 2;
            if (sample > 16) break;
        }

        BitmapFactory.Options opt = new BitmapFactory.Options();
        opt.inSampleSize = sample;
        Bitmap bm = BitmapFactory.decodeByteArray(raw, 0, raw.length, opt);
        if (bm == null) throw new Exception("foto tidak dikenali");
        bm = perkecil(bm, MAX_PX);

        File f = new File(dir(c), "foto_" + System.currentTimeMillis() + ".jpg");
        FileOutputStream os = new FileOutputStream(f);
        bm.compress(Bitmap.CompressFormat.JPEG, QUALITY, os);
        os.close();
        bm.recycle();
        return f.getAbsolutePath();
    }

    /** Thumbnail kecil sebagai data URI (supaya ringan ditampilkan di WebView). */
    static String thumbData(String path) {
        try {
            File f = new File(path);
            if (!f.exists()) return "";
            BitmapFactory.Options probe = new BitmapFactory.Options();
            probe.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, probe);
            int sample = 1;
            while (probe.outWidth / sample > THUMB_PX * 2 || probe.outHeight / sample > THUMB_PX * 2) {
                sample *= 2;
                if (sample > 16) break;
            }
            BitmapFactory.Options opt = new BitmapFactory.Options();
            opt.inSampleSize = sample;
            Bitmap bm = BitmapFactory.decodeFile(path, opt);
            if (bm == null) return "";
            bm = perkecil(bm, THUMB_PX);

            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            bm.compress(Bitmap.CompressFormat.JPEG, 72, bo);
            bm.recycle();
            return "data:image/jpeg;base64," + Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP);
        } catch (Exception e) {
            return "";
        }
    }

    static boolean hapus(String path) {
        try {
            return new File(path).delete();
        } catch (Exception e) {
            return false;
        }
    }

    private static String base64File(String path) throws Exception {
        InputStream in = new java.io.FileInputStream(path);
        byte[] raw = readAll(in);
        return Base64.encodeToString(raw, Base64.NO_WRAP);
    }

    /**
     * Kirim foto + pertanyaan ke Gemini. Mengembalikan teks jawaban.
     * Melempar Exception dengan pesan yang bisa ditampilkan ke pengguna.
     */
    static String tanyaGemini(String key, String model, String prompt, String fotoPath) throws Exception {
        if (key == null || key.trim().isEmpty()) {
            throw new Exception("API key belum diisi");
        }
        String modelName = (model == null || model.trim().isEmpty())
                ? "gemini-2.5-flash-lite" : model.trim();

        JSONArray parts = new JSONArray();

        if (fotoPath != null && !fotoPath.isEmpty() && new File(fotoPath).exists()) {
            JSONObject inline = new JSONObject();
            inline.put("mime_type", "image/jpeg");
            inline.put("data", base64File(fotoPath));
            JSONObject p = new JSONObject();
            p.put("inline_data", inline);
            parts.put(p);
        }

        JSONObject textPart = new JSONObject();
        textPart.put("text", prompt);
        parts.put(textPart);

        JSONObject content = new JSONObject();
        content.put("parts", parts);
        JSONArray contents = new JSONArray();
        contents.put(content);

        JSONObject gen = new JSONObject();
        gen.put("temperature", 0.4);
        gen.put("maxOutputTokens", 900);

        JSONObject body = new JSONObject();
        body.put("contents", contents);
        body.put("generationConfig", gen);

        String url = "https://generativelanguage.googleapis.com/v1beta/models/"
                + modelName + ":generateContent";

        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        con.setRequestMethod("POST");
        con.setConnectTimeout(20000);
        con.setReadTimeout(60000);
        con.setDoOutput(true);
        con.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        con.setRequestProperty("x-goog-api-key", key);

        OutputStream os = con.getOutputStream();
        os.write(body.toString().getBytes(StandardCharsets.UTF_8));
        os.close();

        int code = con.getResponseCode();
        InputStream is = (code >= 200 && code < 300) ? con.getInputStream() : con.getErrorStream();
        String text = is == null ? "" : new String(readAll(is), StandardCharsets.UTF_8);

        if (code < 200 || code >= 300) {
            String msg = "HTTP " + code;
            try {
                JSONObject err = new JSONObject(text).optJSONObject("error");
                if (err != null) {
                    String m = err.optString("message", "");
                    if (!m.isEmpty()) msg += ": " + m;
                }
            } catch (Exception ignored) {
            }
            if (code == 400 && msg.toLowerCase().contains("api key")) {
                msg = "API key ditolak. Periksa key di Setelan.";
            }
            if (code == 404) {
                msg = "Model tidak tersedia. Ganti nama model di Setelan.";
            }
            throw new Exception(msg);
        }

        JSONObject res = new JSONObject(text);
        JSONArray cands = res.optJSONArray("candidates");
        StringBuilder sb = new StringBuilder();
        if (cands != null) {
            for (int i = 0; i < cands.length(); i++) {
                JSONObject cand = cands.optJSONObject(i);
                if (cand == null) continue;
                JSONObject cont = cand.optJSONObject("content");
                if (cont == null) continue;
                JSONArray ps = cont.optJSONArray("parts");
                if (ps == null) continue;
                for (int j = 0; j < ps.length(); j++) {
                    JSONObject p = ps.optJSONObject(j);
                    if (p != null) sb.append(p.optString("text", ""));
                }
            }
        }

        String out = sb.toString().trim();
        if (out.isEmpty()) throw new Exception("Jawaban AI kosong");
        return out;
    }
}
