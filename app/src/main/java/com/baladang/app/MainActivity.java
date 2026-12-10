package com.baladang.app;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.CalendarContract;
import android.provider.MediaStore;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

public class MainActivity extends Activity {

    private static final int REQ_CAL = 2001;
    private static final int REQ_LOC = 2002;
    private static final int REQ_NOTIF = 2003;
    private static final int REQ_SAVE = 2004;
    private static final int REQ_OPEN = 2005;
    private static final int REQ_FOTO_PICK = 2006;
    private static final int REQ_FOTO_CAM = 2007;
    private static final int REQ_CAM_PERM = 2008;

    private WebView web;
    private String pendingCal = null;
    private String pendingSave = null;
    private boolean locating = false;
    private File pendingCamFile = null;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(false);
        s.setTextZoom(100);
        if (s.getUserAgentString() != null) {
            s.setUserAgentString(s.getUserAgentString() + " Baladang/2.0");
        }
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, String url) {
                return !url.startsWith("file:///android_asset/");
            }
        });
        web.addJavascriptInterface(new Bridge(), "Android");
        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");

        Notifier.ensureChannel(this);
        Reminder.scheduleAll(this);
        askNotificationPermission();
    }

    private void askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
        }
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) {
            web.goBack();
        } else {
            super.onBackPressed();
        }
    }

    private void toast(final String msg) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                Toast.makeText(MainActivity.this, msg, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void js(final String code) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                try {
                    if (web != null) web.evaluateJavascript(code, null);
                } catch (Exception ignored) {
                }
            }
        });
    }

    /* -------------------- jembatan JS -------------------- */
    private class Bridge {

        @JavascriptInterface
        public void toast(String msg) {
            MainActivity.this.toast(msg);
        }

        /** Simpan cermin data supaya alarm bisa menghitung tanpa WebView. */
        @JavascriptInterface
        public void syncData(String json) {
            Store.saveData(MainActivity.this, json);
        }

        @JavascriptInterface
        public void setReminders(String pagi, String malam) {
            Store.saveTimes(MainActivity.this, pagi, malam);
            Reminder.scheduleAll(MainActivity.this);
        }

        @JavascriptInterface
        public String getWeatherCache() {
            return Store.loadWeather(MainActivity.this);
        }

        /** Tombol "Kirim contoh": susun pesan seperti alarm sungguhan. */
        @JavascriptInterface
        public void testNotify(final String slot) {
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        String weather = null;
                        double lat = Store.lat(MainActivity.this);
                        double lon = Store.lon(MainActivity.this);
                        if (!Double.isNaN(lat) && !Double.isNaN(lon)) {
                            weather = Weather.fetch(lat, lon);
                            if (weather != null) Store.saveWeather(MainActivity.this, weather);
                        }
                        if (weather == null) weather = Store.loadWeather(MainActivity.this);

                        Messages.Out out = Messages.build(
                                slot == null ? "pagi" : slot,
                                Store.loadData(MainActivity.this), weather);
                        Notifier.post(MainActivity.this,
                                "malam".equals(slot) ? 2 : 1, out.title, out.body);
                        toast("Contoh notifikasi dikirim");
                    } catch (Exception e) {
                        toast("Gagal kirim contoh notifikasi");
                    }
                }
            }).start();
        }

        @JavascriptInterface
        public void refreshWeather(final double lat, final double lon) {
            new Thread(new Runnable() {
                @Override
                public void run() {
                    String w = Weather.fetch(lat, lon);
                    if (w == null) {
                        js("window.__onWeather('')");
                        return;
                    }
                    Store.saveWeather(MainActivity.this, w);
                    js("window.__onWeather(" + w + ")");
                }
            }).start();
        }

        @JavascriptInterface
        public void requestLocation() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    startLocate();
                }
            });
        }

        @JavascriptInterface
        public void saveBackup(final String json) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    pendingSave = json;
                    String name = "baladang-" + new SimpleDateFormat("yyyyMMdd", Locale.US)
                            .format(new Date()) + ".json";
                    Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("application/json");
                    i.putExtra(Intent.EXTRA_TITLE, name);
                    try {
                        startActivityForResult(i, REQ_SAVE);
                    } catch (Exception e) {
                        toast("Tidak ada aplikasi penyimpan file");
                    }
                }
            });
        }

        @JavascriptInterface
        public void openBackup() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("*/*");
                    try {
                        startActivityForResult(i, REQ_OPEN);
                    } catch (Exception e) {
                        toast("Tidak ada aplikasi pemilih file");
                    }
                }
            });
        }

        @JavascriptInterface
        public void copyText(final String text) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                        cm.setPrimaryClip(ClipData.newPlainText("Baladang", text));
                        Toast.makeText(MainActivity.this, "Disalin", Toast.LENGTH_SHORT).show();
                    } catch (Exception e) {
                        Toast.makeText(MainActivity.this, "Gagal menyalin", Toast.LENGTH_SHORT).show();
                    }
                }
            });
        }

        @JavascriptInterface
        public void shareText(final String text) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        Intent i = new Intent(Intent.ACTION_SEND);
                        i.setType("text/plain");
                        i.putExtra(Intent.EXTRA_SUBJECT, "Jadwal ladang - Baladang");
                        i.putExtra(Intent.EXTRA_TEXT, text);
                        startActivity(Intent.createChooser(i, "Bagikan jadwal"));
                    } catch (Exception e) {
                        toast("Tidak ada aplikasi untuk membagikan");
                    }
                }
            });
        }

        @JavascriptInterface
        public void addToCalendar(String json) {
            if (checkSelfPermission(Manifest.permission.WRITE_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
                pendingCal = json;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        requestPermissions(new String[]{
                                Manifest.permission.WRITE_CALENDAR,
                                Manifest.permission.READ_CALENDAR
                        }, REQ_CAL);
                    }
                });
                return;
            }
            insertEvents(json);
        }

        /* ---------- foto bukti kerja ---------- */

        @JavascriptInterface
        public void pilihFoto() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        Intent i = new Intent(Intent.ACTION_PICK);
                        i.setType("image/*");
                        startActivityForResult(i, REQ_FOTO_PICK);
                    } catch (Exception e) {
                        toast("Tidak ada aplikasi galeri");
                    }
                }
            });
        }

        @JavascriptInterface
        public void ambilFoto() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    MainActivity.this.mulaiKamera();
                }
            });
        }

        @JavascriptInterface
        public String fotoThumb(String path) {
            if (path == null || path.isEmpty()) return "";
            try {
                String base = getFilesDir().getAbsolutePath() + File.separator;
                if (!new File(path).getAbsolutePath().startsWith(base)) return "";
            } catch (Exception e) {
                return "";
            }
            return Foto.thumbData(path);
        }

        @JavascriptInterface
        public void hapusFoto(String path) {
            if (path == null || path.isEmpty()) return;
            try {
                String base = getFilesDir().getAbsolutePath() + File.separator;
                if (new File(path).getAbsolutePath().startsWith(base)) Foto.hapus(path);
            } catch (Exception ignored) {
            }
        }

        /* ---------- asisten AI ---------- */

        @JavascriptInterface
        public boolean hasApiKey() {
            return Store.hasApiKey(MainActivity.this);
        }

        @JavascriptInterface
        public void setApiKey(String key) {
            Store.saveApiKey(MainActivity.this, key);
        }

        @JavascriptInterface
        public void hapusApiKey() {
            Store.saveApiKey(MainActivity.this, "");
        }

        @JavascriptInterface
        public String getAiModel() {
            return Store.aiModel(MainActivity.this);
        }

        @JavascriptInterface
        public void setAiModel(String model) {
            Store.saveAiModel(MainActivity.this, model);
        }

        @JavascriptInterface
        public void tanyaAI(final String prompt, final String fotoPath) {
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        String key = Store.apiKey(MainActivity.this);
                        String model = Store.aiModel(MainActivity.this);
                        if (key.isEmpty()) {
                            js("window.__onAIError('API key belum diisi. Buka Setelan > Asisten AI.')");
                            return;
                        }
                        if (fotoPath == null || fotoPath.isEmpty() || !new File(fotoPath).exists()) {
                            js("window.__onAIError('Foto tidak ditemukan. Simpan ulang catatan ini.')");
                            return;
                        }
                        String jawab = Foto.tanyaGemini(key, model, prompt, fotoPath);
                        js("window.__onAI(" + JSONObject.quote(jawab) + ")");
                    } catch (Exception e) {
                        String msg = e.getMessage() == null ? "Gagal menghubungi AI" : e.getMessage();
                        js("window.__onAIError(" + JSONObject.quote(msg) + ")");
                    }
                }
            }).start();
        }
    }

    /* -------------------- foto: kamera & galeri -------------------- */
    private void mulaiKamera() {
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_CAM_PERM);
            return;
        }
        doKamera();
    }

    private void doKamera() {
        try {
            File tmp = new File(getCacheDir(), "kamera.jpg");
            if (tmp.exists()) tmp.delete();
            pendingCamFile = tmp;
            Uri out = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", tmp);
            Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            i.putExtra(MediaStore.EXTRA_OUTPUT, out);
            i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            i.setClipData(ClipData.newUri(getContentResolver(), "foto", out));
            startActivityForResult(i, REQ_FOTO_CAM);
        } catch (Exception e) {
            pendingCamFile = null;
            toast("Kamera tidak tersedia");
        }
    }

    private void imporFoto(final Uri uri) {
        imporFoto(uri, null);
    }

    private void imporFoto(final Uri uri, final File hapusSumber) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String path = Foto.simpan(MainActivity.this, uri);
                    js("window.__onFoto(" + JSONObject.quote(path) + ")");
                } catch (Exception e) {
                    String msg = e.getMessage() == null ? "Gagal menyimpan foto" : e.getMessage();
                    js("window.__onFotoError(" + JSONObject.quote(msg) + ")");
                } finally {
                    if (hapusSumber != null && hapusSumber.exists()) hapusSumber.delete();
                }
            }
        }).start();
    }

    /* -------------------- lokasi -------------------- */
    private void startLocate() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED
                && checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            }, REQ_LOC);
            return;
        }
        doLocate();
    }

    private void doLocate() {
        if (locating) return;
        locating = true;
        final LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) {
            finishLocate(null, "Layanan lokasi tidak tersedia");
            return;
        }

        Location best = null;
        try {
            for (String p : new String[]{LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER}) {
                Location l = lm.getLastKnownLocation(p);
                if (l == null) continue;
                if (best == null || l.getTime() > best.getTime()) best = l;
            }
        } catch (Exception ignored) {
        }

        final Location last = best;
        if (last != null && System.currentTimeMillis() - last.getTime() < 10 * 60 * 1000L) {
            finishLocate(last, null);
            return;
        }

        final LocationListener listener = new LocationListener() {
            @Override
            public void onLocationChanged(Location location) {
                finishLocate(location, null);
            }

            @Override
            public void onStatusChanged(String provider, int status, Bundle extras) {
            }

            @Override
            public void onProviderEnabled(String provider) {
            }

            @Override
            public void onProviderDisabled(String provider) {
            }
        };

        try {
            lm.requestSingleUpdate(LocationManager.GPS_PROVIDER, listener, Looper.getMainLooper());
            lm.requestSingleUpdate(LocationManager.NETWORK_PROVIDER, listener, Looper.getMainLooper());
        } catch (Exception ignored) {
        }

        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!locating) return;
                if (last != null) {
                    finishLocate(last, null);
                } else {
                    finishLocate(null, "GPS belum dapat - coba di luar ruangan, atau isi manual");
                }
            }
        }, 12000);
    }

    private void finishLocate(Location l, String err) {
        if (!locating) return;
        locating = false;
        if (l == null) {
            js("window.__onLocationError(" + JSONObject.quote(err == null ? "Lokasi tidak ditemukan" : err) + ")");
            return;
        }
        Store.saveLocation(this, l.getLatitude(), l.getLongitude());
        js("window.__onLocation(" + l.getLatitude() + "," + l.getLongitude() + ")");
    }

    /* -------------------- hasil aktivitas -------------------- */
    @Override
    protected void onActivityResult(int req, int code, Intent data) {
        super.onActivityResult(req, code, data);

        if (req == REQ_SAVE) {
            if (code != RESULT_OK || data == null || data.getData() == null) {
                pendingSave = null;
                return;
            }
            try {
                OutputStream os = getContentResolver().openOutputStream(data.getData());
                if (os != null) {
                    os.write(pendingSave.getBytes(StandardCharsets.UTF_8));
                    os.close();
                    toast("Cadangan tersimpan");
                }
            } catch (Exception e) {
                toast("Gagal menyimpan cadangan");
            }
            pendingSave = null;
            return;
        }

        if (req == REQ_OPEN) {
            if (code != RESULT_OK || data == null || data.getData() == null) return;
            try {
                ContentResolver cr = getContentResolver();
                InputStream in = cr.openInputStream(data.getData());
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n;
                while (in != null && (n = in.read(buf)) > 0) bo.write(buf, 0, n);
                if (in != null) in.close();

                String text = new String(bo.toByteArray(), StandardCharsets.UTF_8);
                // validasi ringan: harus JSON dengan kunci lahan
                new JSONObject(text);
                js("window.__onImport(" + JSONObject.quote(text) + ")");
            } catch (Exception e) {
                toast("File cadangan tidak dikenali");
            }
            return;
        }

        if (req == REQ_FOTO_PICK) {
            if (code != RESULT_OK || data == null || data.getData() == null) return;
            imporFoto(data.getData());
            return;
        }

        if (req == REQ_FOTO_CAM) {
            File tmp = pendingCamFile;
            pendingCamFile = null;
            if (code != RESULT_OK || tmp == null || !tmp.exists() || tmp.length() == 0) {
                if (tmp != null && tmp.exists()) tmp.delete();
                js("window.__onFotoError('Foto batal diambil')");
                return;
            }
            imporFoto(Uri.fromFile(tmp), tmp);
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);

        if (code == REQ_CAL) {
            boolean ok = res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED;
            if (ok && pendingCal != null) {
                String data = pendingCal;
                pendingCal = null;
                insertEvents(data);
            } else {
                pendingCal = null;
                toast("Izin kalender ditolak - jadwal tidak disimpan");
            }
        }

        if (code == REQ_LOC) {
            boolean ok = res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED;
            if (ok) {
                doLocate();
            } else {
                js("window.__onLocationError('Izin lokasi ditolak - isi koordinat manual')");
            }
        }

        if (code == REQ_CAM_PERM) {
            boolean ok = res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED;
            if (ok) {
                doKamera();
            } else {
                js("window.__onFotoError('Izin kamera ditolak - pakai Galeri')");
            }
        }
    }

    /* -------------------- kalender -------------------- */
    private void insertEvents(final String json) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                int n = 0;
                int skip = 0;
                try {
                    long calId = primaryCalendarId();
                    if (calId <= 0) {
                        toast("Tidak ada kalender yang bisa dipakai");
                        return;
                    }
                    JSONArray arr = new JSONArray(json);
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.getJSONObject(i);
                        String date = o.optString("date", "");
                        String title = o.optString("title", "Baladang");
                        String desc = o.optString("desc", "");

                        long start = millisAt(date, 6, 0);
                        if (start <= 0) continue;

                        if (exists(calId, title, start)) {
                            skip++;
                            continue;
                        }

                        ContentValues v = new ContentValues();
                        v.put(CalendarContract.Events.CALENDAR_ID, calId);
                        v.put(CalendarContract.Events.TITLE, title);
                        v.put(CalendarContract.Events.DESCRIPTION, desc);
                        v.put(CalendarContract.Events.DTSTART, start);
                        v.put(CalendarContract.Events.DTEND, start + 60L * 60L * 1000L);
                        v.put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().getID());
                        v.put(CalendarContract.Events.HAS_ALARM, 1);

                        Uri uri = getContentResolver().insert(CalendarContract.Events.CONTENT_URI, v);
                        if (uri == null) continue;
                        long eid = ContentUris.parseId(uri);
                        n++;

                        ContentValues r = new ContentValues();
                        r.put(CalendarContract.Reminders.EVENT_ID, eid);
                        r.put(CalendarContract.Reminders.MINUTES, 0);
                        r.put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT);
                        try {
                            getContentResolver().insert(CalendarContract.Reminders.CONTENT_URI, r);
                        } catch (Exception ignored) {
                        }
                    }
                } catch (SecurityException se) {
                    toast("Izin kalender bermasalah");
                    return;
                } catch (Exception e) {
                    toast("Gagal menulis kalender");
                    return;
                }

                final int total = n;
                final int dup = skip;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        String msg;
                        if (total == 0 && dup > 0) {
                            msg = "Semua jadwal sudah ada di kalender";
                        } else if (dup > 0) {
                            msg = total + " jadwal masuk kalender, " + dup + " sudah ada";
                        } else {
                            msg = total + " jadwal masuk kalender (alarm 06.00)";
                        }
                        Toast.makeText(MainActivity.this, msg, Toast.LENGTH_LONG).show();
                    }
                });
            }
        }).start();
    }

    private boolean exists(long calId, String title, long start) {
        Cursor c = null;
        try {
            c = getContentResolver().query(
                    CalendarContract.Events.CONTENT_URI,
                    new String[]{CalendarContract.Events._ID},
                    CalendarContract.Events.CALENDAR_ID + "=? AND "
                            + CalendarContract.Events.TITLE + "=? AND "
                            + CalendarContract.Events.DTSTART + "=?",
                    new String[]{String.valueOf(calId), title, String.valueOf(start)},
                    null);
            return c != null && c.moveToFirst();
        } catch (Exception e) {
            return false;
        } finally {
            if (c != null) c.close();
        }
    }

    private long primaryCalendarId() {
        ContentResolver cr = getContentResolver();
        String[] proj = {
                CalendarContract.Calendars._ID,
                CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL
        };
        String sel = CalendarContract.Calendars.VISIBLE + "=1 AND "
                + CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL + ">="
                + CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR;
        Cursor c = null;
        try {
            c = cr.query(CalendarContract.Calendars.CONTENT_URI, proj, sel, null,
                    CalendarContract.Calendars.IS_PRIMARY + " DESC");
            if (c != null && c.moveToFirst()) {
                return c.getLong(0);
            }
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
        return -1;
    }

    private long millisAt(String ymd, int hour, int minute) {
        try {
            String[] p = ymd.split("-");
            Calendar c = Calendar.getInstance();
            c.set(Calendar.YEAR, Integer.parseInt(p[0]));
            c.set(Calendar.MONTH, Integer.parseInt(p[1]) - 1);
            c.set(Calendar.DAY_OF_MONTH, Integer.parseInt(p[2]));
            c.set(Calendar.HOUR_OF_DAY, hour);
            c.set(Calendar.MINUTE, minute);
            c.set(Calendar.SECOND, 0);
            c.set(Calendar.MILLISECOND, 0);
            return c.getTimeInMillis();
        } catch (Exception e) {
            return -1;
        }
    }
}
