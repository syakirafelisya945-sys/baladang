package com.baladang.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import java.util.Calendar;

/** Atur dua alarm harian: pagi dan malam. */
final class Reminder {

    static final int REQ_PAGI = 1001;
    static final int REQ_MALAM = 1002;

    private Reminder() {
    }

    static void scheduleAll(Context c) {
        schedule(c, Store.pagi(c), REQ_PAGI, "pagi");
        schedule(c, Store.malam(c), REQ_MALAM, "malam");
    }

    static void schedule(Context c, String hhmm, int req, String slot) {
        int h = 5, m = 30;
        try {
            String[] p = hhmm.split(":");
            h = Integer.parseInt(p[0]);
            m = Integer.parseInt(p[1]);
        } catch (Exception ignored) {
        }

        Calendar t = Calendar.getInstance();
        t.set(Calendar.HOUR_OF_DAY, h);
        t.set(Calendar.MINUTE, m);
        t.set(Calendar.SECOND, 0);
        t.set(Calendar.MILLISECOND, 0);
        if (t.getTimeInMillis() <= System.currentTimeMillis()) {
            t.add(Calendar.DAY_OF_MONTH, 1);
        }

        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;

        Intent i = new Intent(c, AlarmReceiver.class);
        i.putExtra("slot", slot);
        PendingIntent pi = PendingIntent.getBroadcast(
                c, req, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        try {
            am.setRepeating(AlarmManager.RTC_WAKEUP, t.getTimeInMillis(),
                    AlarmManager.INTERVAL_DAY, pi);
        } catch (Exception ignored) {
        }
    }
}
