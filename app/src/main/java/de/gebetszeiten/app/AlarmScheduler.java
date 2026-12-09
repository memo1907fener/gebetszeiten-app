package de.gebetszeiten.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.List;

/** Plant die Erinnerungen als Alarme. Nach jedem Alarm wird neu geplant. */
final class AlarmScheduler {

    static final String ACTION = "de.gebetszeiten.app.REMINDER";
    private static final int BASE = 1000;
    private static final int SLOTS = 40;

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
        if (am == null) {
            return;
        }
        for (int i = 0; i < SLOTS; i++) {
            PendingIntent old = PendingIntent.getBroadcast(ctx, BASE + i, baseIntent(ctx),
                    PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
            if (old != null) {
                am.cancel(old);
                old.cancel();
            }
        }
        Prefs p = new Prefs(ctx);
        if (!p.hasCity()) {
            return;
        }
        List<Engine.Event> events = Engine.plan(p, System.currentTimeMillis());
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
                    .putExtra("pt", e.prayerTime);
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

    private static Intent baseIntent(Context ctx) {
        return new Intent(ctx, AlarmReceiver.class).setAction(ACTION);
    }
}
