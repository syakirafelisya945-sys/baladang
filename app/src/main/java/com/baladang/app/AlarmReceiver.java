package com.baladang.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Dipicu alarm harian: ambil cuaca, susun pesan, kirim notifikasi. */
public class AlarmReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        final PendingResult pr = goAsync();
        final Context app = context.getApplicationContext();
        final String slot = intent == null || intent.getStringExtra("slot") == null
                ? "pagi" : intent.getStringExtra("slot");

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String weather = null;
                    double lat = Store.lat(app);
                    double lon = Store.lon(app);
                    if (!Double.isNaN(lat) && !Double.isNaN(lon)) {
                        weather = Weather.fetch(lat, lon);
                        if (weather != null) Store.saveWeather(app, weather);
                    }
                    if (weather == null) weather = Store.loadWeather(app);

                    Messages.Out out = Messages.build(slot, Store.loadData(app), weather);
                    Notifier.post(app, "malam".equals(slot) ? 2 : 1, out.title, out.body);
                } catch (Exception ignored) {
                } finally {
                    try {
                        pr.finish();
                    } catch (Exception ignored) {
                    }
                }
            }
        }).start();
    }
}
