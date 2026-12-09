package de.gebetszeiten.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.List;

/** Plant die naechsten Ereignisse als Alarme. Nach jedem Alarm wird neu geplant. */
final class AlarmScheduler {

    static final String ACTION = "de.gebetszeiten.app.REMINDER";
    private static final int BASE = 1000;
    /** Frueher wurden bis zu 40 Plaetze belegt; alle werden vor dem Planen geleert. */
    private static final int CLEAR = 40;
    private static final int SLOTS = 24;

    private AlarmScheduler() {
    }

    static boolean exactAllowed(Context ctx) {
        if (Build.VERSION.SDK_INT < 31) {
            return true;
        }
        AlarmManager am = ctx.getSystemService(AlarmManager.class);
        return am != null && am.canScheduleExactAlarms();
    }

    static synchronized void rescheduleAll(Context context) {
        Context ctx = context.getApplicationContext();
        AlarmManager am = ctx.getSystemService(AlarmManager.class);
        if (am != null) {
            for (int i = 0; i < CLEAR; i++) {
                PendingIntent old = PendingIntent.getBroadcast(ctx, BASE + i, baseIntent(ctx),
                        PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
                if (old != null) {
                    am.cancel(old);
                    old.cancel();
                }
            }
            Prefs p = new Prefs(ctx);
            if (p.hasCity()) {
                List<Engine.Event> events = Engine.plan(p, System.currentTimeMillis(), PrayerWidget.hasWidgets(ctx) || p.ongoing());
                boolean exact = exactAllowed(ctx);
                int n = 0;
                for (Engine.Event e : events) {
                    if (n >= SLOTS) {
                        break;
                    }
                    Intent in = baseIntent(ctx)
                            .putExtra("type", e.type)
                            .putExtra("prayer", e.prayer)
                            .putExtra("at", e.time)
                            .putExtra("pt", e.prayerTime)
                            .putExtra("extra", e.extra);
                    PendingIntent pi = PendingIntent.getBroadcast(ctx, BASE + n, in,
                            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                    try {
                        if (exact) {
                            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, e.time, pi);
                        } else {
                            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, e.time, pi);
                        }
                    } catch (SecurityException ex) {
                        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, e.time, pi);
                    }
                    n++;
                }
            }
        }
        PrayerWidget.updateAll(ctx);
        Notifier.updateOngoing(ctx, new Prefs(ctx));
    }

    private static Intent baseIntent(Context ctx) {
        return new Intent(ctx, AlarmReceiver.class).setAction(ACTION);
    }
}
