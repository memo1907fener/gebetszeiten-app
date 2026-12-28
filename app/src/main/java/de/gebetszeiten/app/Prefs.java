package de.gebetszeiten.app;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Locale;

/** Gespeicherte Einstellungen (Stadt, Sprache, Methode, Erinnerungen). */
final class Prefs {
    final SharedPreferences sp;

    Prefs(Context context) {
        sp = context.getApplicationContext().getSharedPreferences("prefs", Context.MODE_PRIVATE);
    }

    String lang() {
        String l = sp.getString("lang", null);
        if (l == null) {
            String d = Locale.getDefault().getLanguage();
            l = "tr".equals(d) || "de".equals(d) || "fr".equals(d) || "bs".equals(d) || "ru".equals(d) ? d : "en";
        }
        return l;
    }

    boolean hasCity() {
        return sp.getBoolean("hasCity", false);
    }

    String cityName() {
        return sp.getString("cityName", "");
    }

    String cityCountry() {
        return sp.getString("cityCountry", "");
    }

    String cityRegion() {
        return sp.getString("cityRegion", "");
    }

    double lat() {
        return Double.longBitsToDouble(sp.getLong("lat", 0L));
    }

    double lon() {
        return Double.longBitsToDouble(sp.getLong("lon", 0L));
    }

    String tz() {
        return sp.getString("tz", "UTC");
    }

    int method() {
        return sp.getInt("method", 0);
    }

    /** 0 = Standard (Schafi), 1 = Hanafi. */
    int asr() {
        return sp.getInt("asr", 0);
    }

    /** Erinnerung so viele Minuten vor Sonnenaufgang, dass die Fajr-Zeit endet (0 = aus). */
    int fajrEnd() {
        return sp.getInt("fajrEnd", 30);
    }

    /** Vorab-Erinnerung in Minuten (0 = aus). */
    int before() {
        return sp.getInt("before", 10);
    }

    /** Standard-Ton: "ezan", "vib", "silent", "sys" (Systemton) oder "s:id" (mitgelieferter Ton). */
    String snd() {
        String v = sp.getString("snd", "");
        if (!v.isEmpty()) {
            return v;
        }
        int old = sound();
        return old == 3 ? "ezan" : old == 1 ? "vib" : old == 2 ? "silent" : "sys";
    }

    /** Eigener Ton eines Gebets; leer bedeutet: wie der Standard-Ton. */
    String sndRaw(int prayer) {
        return sp.getString("snd" + prayer, "");
    }

    /** Der Ton, der fuer dieses Gebet gilt. */
    String choice(int prayer) {
        String v = sndRaw(prayer);
        return v.isEmpty() ? snd() : v;
    }

    /** Alte Einstellung (bis Build 8): 0 = Signalton, 1 = Vibration, 2 = stumm, 3 = Ezan. */
    int sound() {
        return sp.getInt("sound", 0);
    }

    boolean friday() {
        return sp.getBoolean("friday", true);
    }

    /** Erinnerung je Gebet; Index 1 (Sonnenaufgang) hat keine Erinnerung. */
    boolean bell(int index) {
        return index != 1 && sp.getBoolean("bell" + index, true);
    }

    /** Minutenkorrektur je Zeit (-30..30), Index 0..5. */
    int adjust(int index) {
        return sp.getInt("adj" + index, 0);
    }

    /** Stummschaltung waehrend des Gebets in Minuten (0 = aus). */
    int mute() {
        return sp.getInt("mute", 0);
    }

    /** Erinnerung an religioese Tage. */
    boolean dayRemind() {
        return sp.getBoolean("dayRemind", true);
    }

    /** Dauer-Anzeige: feste Benachrichtigung mit dem naechsten Gebet. */
    boolean ongoing() {
        return sp.getBoolean("ongoing", false);
    }

    /** Taegliche Benachrichtigung mit dem Hadis des Tages. */
    boolean hadithRemind() {
        return sp.getBoolean("hadithRemind", false);
    }
}
