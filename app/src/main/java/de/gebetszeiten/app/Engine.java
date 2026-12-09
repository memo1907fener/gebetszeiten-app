package de.gebetszeiten.app;

import de.gebetszeiten.app.core.PrayerCalc;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** Verbindet Einstellungen und Berechnung: Zeiten eines Tages und geplante Erinnerungen. */
final class Engine {

    static final int[] PRAYERS = {0, 2, 3, 4, 5};

    static final int TYPE_PRAYER = 0, TYPE_BEFORE = 1, TYPE_FRIDAY = 2;

    static final class Event {
        final long time;
        final int type;
        final int prayer;
        final long prayerTime;

        Event(long time, int type, int prayer, long prayerTime) {
            this.time = time;
            this.type = type;
            this.prayer = prayer;
            this.prayerTime = prayerTime;
        }
    }

    private Engine() {
    }

    private static Calendar day(Prefs p, int dayOffset) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone(p.tz()));
        c.add(Calendar.DAY_OF_MONTH, dayOffset);
        return c;
    }

    /** Sechs Zeiten (Epoch-Millisekunden) fuer heute + dayOffset am gewaehlten Ort. */
    static long[] times(Prefs p, int dayOffset) {
        Calendar c = day(p, dayOffset);
        return PrayerCalc.compute(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH),
                p.lat(), p.lon(), p.method(), p.asr() == 1 ? 2 : 1);
    }

    static String hm(long ms, String tzId) {
        if (ms == Long.MIN_VALUE) {
            return "–";
        }
        SimpleDateFormat f = new SimpleDateFormat("HH:mm", Locale.ROOT);
        f.setTimeZone(TimeZone.getTimeZone(tzId));
        return f.format(new Date(ms));
    }

    /** Naechstes Gebet ab jetzt: {Index, Zeitpunkt}. */
    static long[] next(Prefs p, long now) {
        for (int off = 0; off <= 2; off++) {
            long[] t = times(p, off);
            for (int i : PRAYERS) {
                if (t[i] != Long.MIN_VALUE && t[i] > now) {
                    return new long[]{i, t[i]};
                }
            }
        }
        return new long[]{0, Long.MIN_VALUE};
    }

    /** Alle Erinnerungen der naechsten drei Tage, die noch in der Zukunft liegen. */
    static List<Event> plan(Prefs p, long now) {
        List<Event> out = new ArrayList<>();
        int before = p.before();
        for (int off = 0; off <= 2; off++) {
            long[] t = times(p, off);
            for (int i : PRAYERS) {
                if (!p.bell(i) || t[i] == Long.MIN_VALUE) {
                    continue;
                }
                add(out, now, t[i], TYPE_PRAYER, i, t[i]);
                if (before > 0) {
                    add(out, now, t[i] - before * 60000L, TYPE_BEFORE, i, t[i]);
                }
            }
            if (p.friday() && t[2] != Long.MIN_VALUE && day(p, off).get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY) {
                add(out, now, t[2] - 45 * 60000L, TYPE_FRIDAY, 2, t[2]);
            }
        }
        Collections.sort(out, new Comparator<Event>() {
            @Override
            public int compare(Event a, Event b) {
                return Long.compare(a.time, b.time);
            }
        });
        return out;
    }

    private static void add(List<Event> out, long now, long time, int type, int prayer, long prayerTime) {
        if (time > now + 3000L) {
            out.add(new Event(time, type, prayer, prayerTime));
        }
    }
}
