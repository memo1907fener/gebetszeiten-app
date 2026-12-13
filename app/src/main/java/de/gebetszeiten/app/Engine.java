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

/** Verbindet Einstellungen und Berechnung: Zeiten eines Tages und geplante Ereignisse. */
final class Engine {

    static final int[] PRAYERS = {0, 2, 3, 4, 5};

    static final int TYPE_PRAYER = 0, TYPE_BEFORE = 1, TYPE_FRIDAY = 2, TYPE_MUTE_ON = 3, TYPE_MUTE_OFF = 4,
            TYPE_DAY = 5, TYPE_HADITH = 6, TYPE_TICK = 7, TYPE_FAJR_END = 8;

    static final class Event {
        final long time;
        final int type;
        final int prayer;
        final long prayerTime;
        final String extra;

        Event(long time, int type, int prayer, long prayerTime, String extra) {
            this.time = time;
            this.type = type;
            this.prayer = prayer;
            this.prayerTime = prayerTime;
            this.extra = extra;
        }
    }

    private Engine() {
    }

    static Calendar day(Prefs p, int dayOffset) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone(p.tz()));
        c.add(Calendar.DAY_OF_MONTH, dayOffset);
        return c;
    }

    /** Sechs Zeiten (Epoch-Millisekunden) fuer ein Datum am gewaehlten Ort, inklusive Minutenkorrektur. */
    static long[] timesFor(Prefs p, int year, int month, int dayOfMonth) {
        long[] t = PrayerCalc.compute(year, month, dayOfMonth, p.lat(), p.lon(), p.method(), p.asr() == 1 ? 2 : 1);
        for (int i = 0; i < 6; i++) {
            if (t[i] != Long.MIN_VALUE) {
                t[i] += p.adjust(i) * 60000L;
            }
        }
        return t;
    }

    /** Sechs Zeiten fuer heute + dayOffset. */
    static long[] times(Prefs p, int dayOffset) {
        Calendar c = day(p, dayOffset);
        return timesFor(p, c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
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

    /** Alle Ereignisse der naechsten Tage, die noch in der Zukunft liegen, nach Zeit sortiert. */
    static List<Event> plan(Prefs p, long now, boolean withTicks) {
        List<Event> out = new ArrayList<>();
        int before = p.before();
        int mute = p.mute();
        int fajrEnd = p.fajrEnd();
        for (int off = 0; off <= 2; off++) {
            long[] t = times(p, off);
            Calendar c = day(p, off);
            // Hinweis vor Sonnenaufgang: die Zeit fuer das Fajr-Gebet laeuft ab.
            if (fajrEnd > 0 && t[0] != Long.MIN_VALUE && t[1] != Long.MIN_VALUE && t[1] - fajrEnd * 60000L > t[0]) {
                add(out, now, t[1] - fajrEnd * 60000L, TYPE_FAJR_END, 0, t[1], null);
            }
            for (int i : PRAYERS) {
                if (t[i] == Long.MIN_VALUE) {
                    continue;
                }
                if (p.bell(i)) {
                    add(out, now, t[i], TYPE_PRAYER, i, t[i], null);
                    if (before > 0) {
                        add(out, now, t[i] - before * 60000L, TYPE_BEFORE, i, t[i], null);
                    }
                } else if (withTicks) {
                    add(out, now, t[i] + 1000L, TYPE_TICK, i, t[i], null);
                }
                if (mute > 0) {
                    long start = t[i] + ("ezan".equals(p.choice(i)) ? 5 : 1) * 60000L;
                    add(out, now, start, TYPE_MUTE_ON, i, t[i], null);
                    add(out, now, start + mute * 60000L, TYPE_MUTE_OFF, i, t[i], null);
                }
            }
            if (p.friday() && t[2] != Long.MIN_VALUE && c.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY) {
                add(out, now, t[2] - 45 * 60000L, TYPE_FRIDAY, 2, t[2], null);
            }
            if (p.dayRemind()) {
                String keys = Days.keysFor(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
                if (keys != null) {
                    add(out, now, atLocal(c, 12, 0), TYPE_DAY, 0, 0L, keys);
                }
            }
            if (p.hadithRemind()) {
                add(out, now, atLocal(c, 9, 0), TYPE_HADITH, 0, 0L, null);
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

    private static long atLocal(Calendar day, int hour, int minute) {
        Calendar c = (Calendar) day.clone();
        c.set(Calendar.HOUR_OF_DAY, hour);
        c.set(Calendar.MINUTE, minute);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    private static void add(List<Event> out, long now, long time, int type, int prayer, long prayerTime, String extra) {
        if (time > now + 3000L) {
            out.add(new Event(time, type, prayer, prayerTime, extra));
        }
    }
}
