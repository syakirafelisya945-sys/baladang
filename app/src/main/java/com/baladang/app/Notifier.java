package com.baladang.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** Kanal notifikasi + kirim. */
final class Notifier {

    static final String CHANNEL = "baladang_reminder";

    private Notifier() {
    }

    static void ensureChannel(Context c) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        NotificationChannel ch = nm.getNotificationChannel(CHANNEL);
        if (ch == null) {
            ch = new NotificationChannel(CHANNEL, "Pengingat ladang",
                    NotificationManager.IMPORTANCE_DEFAULT);
            ch.setDescription("Jadwal rawat jagung + prakiraan cuaca");
            ch.enableVibration(true);
            nm.createNotificationChannel(ch);
        }
    }

    static void post(Context c, int id, String title, String body) {
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                NotificationManager nm0 = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm0 != null && !nm0.areNotificationsEnabled()) return;
            }
            ensureChannel(c);

            Intent open = new Intent(c, MainActivity.class);
            open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent pi = PendingIntent.getActivity(c, 0, open,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            Notification.Builder b;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                b = new Notification.Builder(c, CHANNEL);
            } else {
                b = new Notification.Builder(c);
            }

            b.setContentTitle(title)
                    .setContentText(body)
                    .setStyle(new Notification.BigTextStyle().bigText(body))
                    .setSmallIcon(R.drawable.ic_stat)
                    .setAutoCancel(true)
                    .setContentIntent(pi);

            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(id, b.build());
        } catch (Exception ignored) {
        }
    }
}
