package de.gebetszeiten.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

/** Erstellt die Benachrichtigungskanaele und zeigt Erinnerungen an. */
final class Notifier {

    private static final String CH_TONE = "prayer_tone_v1";
    private static final String CH_VIBRATE = "prayer_vibrate_v1";
    private static final String CH_SILENT = "prayer_silent_v1";
    private static final String CH_EZAN = "prayer_ezan_v1";
    private static final String CH_INFO = "info_v1";

    private Notifier() {
    }

    /** Nummer der eingebauten Ezan-Aufnahme (res/raw/ezan) oder 0, wenn keine vorhanden ist. */
    static int ezanResource(Context ctx) {
        return ctx.getResources().getIdentifier("ezan", "raw", ctx.getPackageName());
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

        NotificationChannel info = new NotificationChannel(CH_INFO, ctx.getString(R.string.channel_info), NotificationManager.IMPORTANCE_DEFAULT);
        nm.createNotificationChannel(info);

        int ezan = ezanResource(ctx);
        if (ezan != 0) {
            NotificationChannel ch = new NotificationChannel(CH_EZAN, ctx.getString(R.string.channel_ezan), NotificationManager.IMPORTANCE_HIGH);
            AudioAttributes aa = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
            ch.setSound(Uri.parse("android.resource://" + ctx.getPackageName() + "/" + ezan), aa);
            ch.enableVibration(true);
            ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            nm.createNotificationChannel(ch);
        }
    }

    private static String prayerChannel(Context ctx, Prefs p, boolean atPrayerTime) {
        int sound = p.sound();
        if (sound == 1) {
            return CH_VIBRATE;
        }
        if (sound == 2) {
            return CH_SILENT;
        }
        if (sound == 3 && atPrayerTime && ezanResource(ctx) != 0) {
            return CH_EZAN;
        }
        return CH_TONE;
    }

    static void showEvent(Context ctx, Prefs p, int type, int prayer, long prayerTime) {
        String[] t = Texts.event(p.lang(), type, prayer, Engine.hm(prayerTime, p.tz()), p.cityName(), p.before());
        int id = type == Engine.TYPE_FRIDAY ? 200 : 100 + prayer;
        show(ctx, id, prayerChannel(ctx, p, type == Engine.TYPE_PRAYER), t[0], t[1]);
    }

    static void showTest(Context ctx, Prefs p, int prayer, long prayerTime) {
        String[] t = Texts.event(p.lang(), Engine.TYPE_PRAYER, prayer, Engine.hm(prayerTime, p.tz()), p.cityName(), 0);
        show(ctx, 300, prayerChannel(ctx, p, true), t[0], t[1]);
    }

    static void showDay(Context ctx, Prefs p, String keys) {
        if (keys == null) {
            return;
        }
        int id = 400;
        for (String key : keys.split(",")) {
            String[] t = Texts.day(p.lang(), key);
            show(ctx, id++, CH_INFO, t[0], t[1]);
        }
    }

    /** Hadis des Tages aus den mitgelieferten Daten (gleiche Auswahl wie in der Oberflaeche). */
    static void showHadith(Context ctx, Prefs p) {
        try {
            InputStream in = ctx.getAssets().open("www/data/hadith.json");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            in.close();
            JSONArray items = new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8)).getJSONArray("items");
            if (items.length() == 0) {
                return;
            }
            JSONObject item = items.getJSONObject((int) (LocalDate.now().toEpochDay() % items.length()));
            JSONObject t = item.optJSONObject(p.lang());
            if (t == null) {
                t = item.getJSONObject("en");
            }
            show(ctx, 500, CH_INFO, Texts.hadithTitle(p.lang()), t.getString("t") + "\n" + t.optString("a", "") + "\nHadeethEnc.com");
        } catch (Exception ignored) {
            // ohne Daten keine Benachrichtigung
        }
    }

    static void show(Context ctx, int id, String channel, String title, String text) {
        ensureChannels(ctx);
        NotificationManager nm = ctx.getSystemService(NotificationManager.class);
        if (nm == null) {
            return;
        }
        Intent open = new Intent(ctx, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(ctx, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(ctx, channel)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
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
