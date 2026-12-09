package de.gebetszeiten.app;

import android.content.Context;
import android.media.AudioManager;

/** Stellt das Handy waehrend des Gebets auf Vibration und danach wieder auf Ton. */
final class Muter {

    private Muter() {
    }

    static void on(Context ctx, Prefs p) {
        AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        if (am == null || am.getRingerMode() != AudioManager.RINGER_MODE_NORMAL) {
            return;
        }
        try {
            am.setRingerMode(AudioManager.RINGER_MODE_VIBRATE);
            p.sp.edit().putBoolean("mutedByApp", true).apply();
        } catch (SecurityException ignored) {
            // z. B. wenn "Nicht stoeren" aktiv ist
        }
    }

    static void off(Context ctx, Prefs p) {
        if (!p.sp.getBoolean("mutedByApp", false)) {
            return;
        }
        p.sp.edit().remove("mutedByApp").apply();
        AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) {
            return;
        }
        try {
            if (am.getRingerMode() == AudioManager.RINGER_MODE_VIBRATE) {
                am.setRingerMode(AudioManager.RINGER_MODE_NORMAL);
            }
        } catch (SecurityException ignored) {
            // nichts zu tun
        }
    }
}
