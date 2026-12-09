package de.gebetszeiten.app;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.IBinder;

import java.io.File;

/** Spielt den Ezan ab (eigene Datei oder eingebaute Aufnahme) und zeigt dabei einen Stopp-Knopf. */
public class EzanService extends Service implements MediaPlayer.OnCompletionListener, MediaPlayer.OnErrorListener {

    static final String ACTION_PLAY = "de.gebetszeiten.app.EZAN_PLAY";
    static final String ACTION_STOP = "de.gebetszeiten.app.EZAN_STOP";
    private static final int NOTIFICATION_ID = 700;

    private MediaPlayer player;
    private String title = "";
    private String text = "";
    private int prayer;

    static File file(Context ctx, String which) {
        return new File(ctx.getFilesDir(), "ezan_" + which);
    }

    /** Startet die Wiedergabe; false, wenn der Dienst nicht gestartet werden durfte. */
    static boolean play(Context ctx, int prayer, String title, String text) {
        Intent in = new Intent(ctx, EzanService.class).setAction(ACTION_PLAY)
                .putExtra("prayer", prayer).putExtra("title", title).putExtra("text", text);
        try {
            ctx.startForegroundService(in);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    static void stop(Context ctx) {
        try {
            ctx.stopService(new Intent(ctx, EzanService.class));
        } catch (RuntimeException ignored) {
            // lief nicht
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || !ACTION_PLAY.equals(intent.getAction())) {
            finish(false);
            return START_NOT_STICKY;
        }
        prayer = intent.getIntExtra("prayer", 0);
        title = String.valueOf(intent.getStringExtra("title"));
        text = String.valueOf(intent.getStringExtra("text"));
        Intent stop = new Intent(this, EzanService.class).setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 2, stop, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = Notifier.ezanNotification(this, title, text, stopPi);
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            } else {
                startForeground(NOTIFICATION_ID, n);
            }
        } catch (RuntimeException e) {
            finish(true);
            return START_NOT_STICKY;
        }
        release();
        try {
            MediaPlayer mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());
            File custom = prayer == 0 && file(this, "fajr").exists() ? file(this, "fajr") : file(this, "main");
            if (custom.exists()) {
                mp.setDataSource(custom.getAbsolutePath());
            } else {
                int res = Notifier.ezanResource(this);
                if (res == 0) {
                    mp.release();
                    finish(true);
                    return START_NOT_STICKY;
                }
                AssetFileDescriptor afd = getResources().openRawResourceFd(res);
                mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
                afd.close();
            }
            mp.setOnCompletionListener(this);
            mp.setOnErrorListener(this);
            mp.prepare();
            mp.start();
            player = mp;
        } catch (Exception e) {
            finish(true);
        }
        return START_NOT_STICKY;
    }

    @Override
    public void onCompletion(MediaPlayer mp) {
        finish(true);
    }

    @Override
    public boolean onError(MediaPlayer mp, int what, int extra) {
        finish(true);
        return true;
    }

    /** Beendet die Wiedergabe; auf Wunsch bleibt eine stille Erinnerung stehen. */
    private void finish(boolean keepReminder) {
        release();
        stopForeground(true);
        if (keepReminder && !title.isEmpty()) {
            Notifier.showSilent(this, 100 + prayer, title, text);
        }
        stopSelf();
    }

    private void release() {
        if (player != null) {
            try {
                player.stop();
            } catch (RuntimeException ignored) {
                // war schon beendet
            }
            player.release();
            player = null;
        }
    }

    @Override
    public void onDestroy() {
        release();
        super.onDestroy();
    }
}
