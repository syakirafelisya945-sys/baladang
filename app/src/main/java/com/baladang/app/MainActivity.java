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
import android.net.Uri;
import android.os.Bundle;
import android.provider.CalendarContract;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Calendar;
import java.util.TimeZone;

public class MainActivity extends Activity {

    private static final int REQ_CAL = 1001;
    private WebView web;
    private String pendingCal = null;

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
            s.setUserAgentString(s.getUserAgentString() + " Baladang/1.0");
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

    /* -------------------- jembatan JS -------------------- */
    private class Bridge {

        @JavascriptInterface
        public void toast(String msg) {
            MainActivity.this.toast(msg);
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
