package de.gebetszeiten.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Plant die Erinnerungen nach Neustart, App-Update oder geaenderter Uhrzeit/Zeitzone neu. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        AlarmScheduler.rescheduleAll(context);
    }
}
