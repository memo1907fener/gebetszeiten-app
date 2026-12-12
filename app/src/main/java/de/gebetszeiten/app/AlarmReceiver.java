package de.gebetszeiten.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Wird zur geplanten Zeit geweckt, fuehrt das Ereignis aus und plant die naechsten Alarme. */
public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent != null && AlarmScheduler.ACTION.equals(intent.getAction())) {
            Prefs p = new Prefs(context);
            int type = intent.getIntExtra("type", 0);
            long at = intent.getLongExtra("at", 0L);
            long late = System.currentTimeMillis() - at;
            // Nach laengerer Verspaetung (z. B. Geraet war aus) keine Benachrichtigung mehr.
            boolean onTime = late > -60000L && late < 20 * 60000L;
            if (type == Engine.TYPE_MUTE_OFF) {
                Muter.off(context, p);
            } else if (p.hasCity() && onTime) {
                if (type == Engine.TYPE_PRAYER || type == Engine.TYPE_BEFORE || type == Engine.TYPE_FRIDAY) {
                    Notifier.showEvent(context, p, type, intent.getIntExtra("prayer", 0), intent.getLongExtra("pt", at));
                } else if (type == Engine.TYPE_FAJR_END) {
                    Notifier.showFajrEnd(context, p, intent.getLongExtra("pt", at));
                } else if (type == Engine.TYPE_MUTE_ON) {
                    Muter.on(context, p);
                } else if (type == Engine.TYPE_DAY) {
                    Notifier.showDay(context, p, intent.getStringExtra("extra"));
                } else if (type == Engine.TYPE_HADITH) {
                    Notifier.showHadith(context, p);
                }
            }
        }
        AlarmScheduler.rescheduleAll(context);
    }
}
