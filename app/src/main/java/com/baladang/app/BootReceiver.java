package com.baladang.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Setelah HP dinyalakan ulang, alarm harian dipasang lagi. */
public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        try {
            Notifier.ensureChannel(context);
            Reminder.scheduleAll(context);
        } catch (Exception ignored) {
        }
    }
}
