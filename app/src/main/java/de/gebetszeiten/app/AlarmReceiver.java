package de.gebetszeiten.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Wird zur Erinnerungszeit geweckt, zeigt die Benachrichtigung und plant die naechsten Alarme. */
public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent != null && AlarmScheduler.ACTION.equals(intent.getAction())) {
            Prefs p = new Prefs(context);
            long at = intent.getLongExtra("at", 0L);
            long late = System.currentTimeMillis() - at;
            // Nach laengerer Verspaetung (z. B. Geraet war aus) nicht mehr anzeigen.
            if (p.hasCity() && late > -60000L && late < 20 * 60000L) {
                Notifier.showEvent(context, p, intent.getIntExtra("type", 0), intent.getIntExtra("prayer", 0),
                        intent.getLongExtra("pt", at));
            }
        }
        AlarmScheduler.rescheduleAll(context);
    }
}
