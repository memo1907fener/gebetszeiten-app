package de.gebetszeiten.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

/** Erstellt die Benachrichtigungskanaele und zeigt Erinnerungen an. */
final class Notifier {

    private static final String CH_TONE = "prayer_tone_v1";
    private static final String CH_VIBRATE = "prayer_vibrate_v1";
    private static final String CH_SILENT = "prayer_silent_v1";

    private Notifier() {
    }

    static void ensureChannels(Context ctx) {
        NotificationManager nm = ctx.getSystemService(NotificationManager.class);
        if (nm == null) {
            return;
        }
        NotificationChannel tone = new NotificationChannel(CH_TONE, ctx.getString(R.string.channel_tone), NotificationManager.IMPORTANCE_HIGH);
        tone.enableVibration(true);
        tone.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(tone);

        NotificationChannel vib = new NotificationChannel(CH_VIBRATE, ctx.getString(R.string.channel_vibrate), NotificationManager.IMPORTANCE_HIGH);
        vib.setSound(null, null);
        vib.enableVibration(true);
        vib.setVibrationPattern(new long[]{0, 300, 200, 300});
        vib.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(vib);

        NotificationChannel silent = new NotificationChannel(CH_SILENT, ctx.getString(R.string.channel_silent), NotificationManager.IMPORTANCE_LOW);
        silent.setSound(null, null);
        silent.enableVibration(false);
        nm.createNotificationChannel(silent);
    }

    static void showEvent(Context ctx, Prefs p, int type, int prayer, long prayerTime) {
        String[] t = Texts.event(p.lang(), type, prayer, Engine.hm(prayerTime, p.tz()), p.cityName(), p.before());
        int id = type == Engine.TYPE_FRIDAY ? 200 : 100 + prayer;
        show(ctx, p, id, t[0], t[1]);
    }

    static void show(Context ctx, Prefs p, int id, String title, String text) {
        ensureChannels(ctx);
        NotificationManager nm = ctx.getSystemService(NotificationManager.class);
        if (nm == null) {
            return;
        }
        int sound = p.sound();
        String channel = sound == 1 ? CH_VIBRATE : (sound == 2 ? CH_SILENT : CH_TONE);
        Intent open = new Intent(ctx, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(ctx, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(ctx, channel)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(text)
                .setColor(0xFF1F2D5A)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setShowWhen(true)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .build();
        try {
            nm.notify(id, n);
        } catch (SecurityException ignored) {
            // Benachrichtigungen nicht erlaubt
        }
    }
}
