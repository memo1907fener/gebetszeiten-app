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
    private static final String CH_PLAY = "ezan_play_v1";
    private static final String CH_ONGOING = "ongoing_v1";
    private static final int ID_ONGOING = 600;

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

        NotificationChannel play = new NotificationChannel(CH_PLAY, ctx.getString(R.string.channel_ezan_play), NotificationManager.IMPORTANCE_HIGH);
        play.setSound(null, null);
        play.enableVibration(true);
        play.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(play);

        NotificationChannel ongoing = new NotificationChannel(CH_ONGOING, ctx.getString(R.string.channel_ongoing), NotificationManager.IMPORTANCE_LOW);
        ongoing.setSound(null, null);
        ongoing.enableVibration(false);
        ongoing.setShowBadge(false);
        nm.createNotificationChannel(ongoing);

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

    /** Kanal fuer einen mitgelieferten Ton; wird beim ersten Gebrauch angelegt. */
    private static String toneChannel(Context ctx, String id) {
        int res = Sounds.res(ctx, id);
        NotificationManager nm = ctx.getSystemService(NotificationManager.class);
        if (res == 0 || nm == null) {
            return CH_TONE;
        }
        String ch = "snd_" + id + "_v1";
        if (nm.getNotificationChannel(ch) == null) {
            NotificationChannel c = new NotificationChannel(ch, ctx.getString(R.string.channel_tone) + ": " + Sounds.name(ctx, id), NotificationManager.IMPORTANCE_HIGH);
            AudioAttributes aa = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
            c.setSound(Uri.parse("android.resource://" + ctx.getPackageName() + "/" + res), aa);
            c.enableVibration(true);
            c.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            nm.createNotificationChannel(c);
        }
        return ch;
    }

    /** Kanal fuer die Erinnerung zu einem Gebet; vorab und vor Sonnenaufgang erklingen nur kurze Toene. */
    private static String prayerChannel(Context ctx, Prefs p, int prayer, boolean atPrayerTime) {
        ensureChannels(ctx);
        String c = p.choice(prayer);
        if ("vib".equals(c)) {
            return CH_VIBRATE;
        }
        if ("silent".equals(c)) {
            return CH_SILENT;
        }
        if ("ezan".equals(c)) {
            return atPrayerTime && ezanResource(ctx) != 0 ? CH_EZAN : CH_TONE;
        }
        if (c.startsWith("s:")) {
            String id = c.substring(2);
            return atPrayerTime || Sounds.seconds(ctx, id) <= 6.0 ? toneChannel(ctx, id) : CH_TONE;
        }
        return CH_TONE;
    }

    /** true, wenn zur Gebetszeit der Ezan erklingen soll und das Handy nicht stumm geschaltet ist. */
    private static boolean ezanWanted(Context ctx, Prefs p, int prayer) {
        if (!"ezan".equals(p.choice(prayer))) {
            return false;
        }
        if (ezanResource(ctx) == 0 && !EzanService.file(ctx, "main").exists()) {
            return false;
        }
        android.media.AudioManager am = (android.media.AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        return am == null || am.getRingerMode() == android.media.AudioManager.RINGER_MODE_NORMAL;
    }

    /** Hinweis vor Sonnenaufgang, dass die Fajr-Zeit bald endet (immer mit dem kurzen Ton, nie mit Ezan). */
    static void showFajrEnd(Context ctx, Prefs p, long sunrise) {
        String[] t = Texts.fajrEnd(p.lang(), Engine.hm(sunrise, p.tz()), p.cityName(), p.fajrEnd());
        String motto = Mottos.line(ctx, p, 0);
        show(ctx, 106, prayerChannel(ctx, p, 0, false), t[0], motto == null ? t[1] : motto, motto == null ? t[1] : motto + "\n" + t[1]);
    }

    static void showEvent(Context ctx, Prefs p, int type, int prayer, long prayerTime) {
        String[] t = Texts.event(p.lang(), type, prayer, Engine.hm(prayerTime, p.tz()), p.cityName(), p.before());
        int id = type == Engine.TYPE_FRIDAY ? 200 : 100 + prayer;
        // Zur Gebetszeit steht ein Ruf oder Vers in der Benachrichtigung, darunter der Ort.
        String motto = type == Engine.TYPE_PRAYER ? Mottos.line(ctx, p, prayer) : null;
        String text = motto == null ? t[1] : motto;
        String big = motto == null ? t[1] : motto + "\n" + t[1];
        if (type == Engine.TYPE_PRAYER && ezanWanted(ctx, p, prayer) && EzanService.play(ctx, prayer, t[0], big)) {
            return;
        }
        show(ctx, id, prayerChannel(ctx, p, prayer, type == Engine.TYPE_PRAYER), t[0], text, big);
    }

    static void showTest(Context ctx, Prefs p, int prayer, long prayerTime) {
        String[] t = Texts.event(p.lang(), Engine.TYPE_PRAYER, prayer, Engine.hm(prayerTime, p.tz()), p.cityName(), 0);
        String motto = Mottos.line(ctx, p, prayer);
        String text = motto == null ? t[1] : motto;
        String big = motto == null ? t[1] : motto + "\n" + t[1];
        if (ezanWanted(ctx, p, prayer) && EzanService.play(ctx, prayer, t[0], big)) {
            return;
        }
        show(ctx, 300, prayerChannel(ctx, p, prayer, true), t[0], text, big);
    }

    static void showSilent(Context ctx, int id, String title, String text) {
        show(ctx, id, CH_SILENT, title, text);
    }

    /** Benachrichtigung waehrend der Ezan-Wiedergabe, mit Stopp-Knopf. */
    static Notification ezanNotification(Context ctx, String title, String text, PendingIntent stop) {
        ensureChannels(ctx);
        Intent open = new Intent(ctx, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(ctx, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String label = Texts.stop(new Prefs(ctx).lang());
        Notification.Action action = new Notification.Action.Builder(
                android.graphics.drawable.Icon.createWithResource(ctx, R.drawable.ic_stat), label, stop).build();
        return new Notification.Builder(ctx, CH_PLAY)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setColor(0xFF1F2D5A)
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setShowWhen(true)
                .setContentIntent(pi)
                .setDeleteIntent(stop)
                .addAction(action)
                .build();
    }

    /** Dauer-Anzeige mit dem naechsten Gebet und laufendem Countdown; wird bei jedem Planen erneuert. */
    static void updateOngoing(Context ctx, Prefs p) {
        NotificationManager nm = ctx.getSystemService(NotificationManager.class);
        if (nm == null) {
            return;
        }
        if (!p.ongoing() || !p.hasCity()) {
            nm.cancel(ID_ONGOING);
            return;
        }
        ensureChannels(ctx);
        long[] next = Engine.next(p, System.currentTimeMillis());
        if (next[1] == Long.MIN_VALUE) {
            nm.cancel(ID_ONGOING);
            return;
        }
        String lang = p.lang();
        Intent open = new Intent(ctx, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(ctx, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(ctx, CH_ONGOING)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(Texts.name(lang, (int) next[0]) + " \u00b7 " + Engine.hm(next[1], p.tz()))
                .setContentText(Texts.widgetNext(lang) + " \u00b7 " + p.cityName())
                .setColor(0xFF1F2D5A)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(true)
                .setWhen(next[1])
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(pi)
                .build();
        try {
            nm.notify(ID_ONGOING, n);
        } catch (SecurityException ignored) {
            // Benachrichtigungen nicht erlaubt
        }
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
        show(ctx, id, channel, title, text, text);
    }

    /** Wie oben; {@code big} ist der ausfuehrliche Text, der beim Aufklappen erscheint. */
    static void show(Context ctx, int id, String channel, String title, String text, String big) {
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
                .setStyle(new Notification.BigTextStyle().bigText(big))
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
