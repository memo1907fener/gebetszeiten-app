package de.gebetszeiten.app.core;

/**
 * Astronomische Berechnung der Gebetszeiten (Sonnenstand nach Jean Meeus,
 * "Astronomical Algorithms"). Reines Java ohne Android-Abhaengigkeiten,
 * damit die Berechnung getrennt getestet werden kann.
 *
 * Ergebnis: sechs Zeitpunkte als Epoch-Millisekunden (UTC):
 * Fajr/Imsak, Sonnenaufgang, Dhuhr, Asr, Maghrib, Isha.
 */
public final class PrayerCalc {

    public static final int FAJR = 0, SUNRISE = 1, DHUHR = 2, ASR = 3, MAGHRIB = 4, ISHA = 5;

    /** Berechnungsmethode: Winkel fuer Fajr/Isha und feste Minuten-Zuschlaege. */
    public static final class Method {
        public final String id;
        public final double fajrAngle;
        public final double ishaAngle;
        /** Wenn > 0: Isha = Maghrib + so viele Minuten (Umm al-Qura). */
        public final int ishaInterval;
        /** Zuschlaege in Minuten je Zeit (Fajr, Sonnenaufgang, Dhuhr, Asr, Maghrib, Isha). */
        public final int[] adjust;
        /** Diyanet-Besonderheiten (Tagesdeklination, Regeln ab 45 Grad Breite). */
        public final boolean diyanet;

        Method(String id, double fajrAngle, double ishaAngle, int ishaInterval, int[] adjust) {
            this.diyanet = "diyanet".equals(id);
            this.id = id;
            this.fajrAngle = fajrAngle;
            this.ishaAngle = ishaAngle;
            this.ishaInterval = ishaInterval;
            this.adjust = adjust;
        }
    }

    /** Reihenfolge = Index in den Einstellungen. 0 = Diyanet (Voreinstellung). */
    public static final Method[] METHODS = {
            new Method("diyanet", 18.0, 17.0, 0, new int[]{0, -7, 5, 4, 7, 0}),
            new Method("mwl", 18.0, 17.0, 0, new int[]{0, 0, 1, 0, 0, 0}),
            new Method("ummalqura", 18.5, 0.0, 90, new int[]{0, 0, 0, 0, 0, 0}),
            new Method("egypt", 19.5, 17.5, 0, new int[]{0, 0, 1, 0, 0, 0}),
            new Method("isna", 15.0, 15.0, 0, new int[]{0, 0, 1, 0, 0, 0}),
    };

    private PrayerCalc() {
    }

    /**
     * @param year      Kalenderjahr am Ort
     * @param month     Monat 1..12
     * @param day       Tag 1..31
     * @param lat       geografische Breite (Nord positiv)
     * @param lon       geografische Laenge (Ost positiv)
     * @param method    Index in METHODS
     * @param asrFactor 1 = Standard (Schafi), 2 = Hanafi
     * @return sechs Zeitpunkte in Epoch-Millisekunden, auf volle Minuten gerundet
     */
    public static long[] compute(int year, int month, int day, double lat, double lon, int method, int asrFactor) {
        Method m = METHODS[Math.max(0, Math.min(METHODS.length - 1, method))];
        double jd = julianDay(year, month, day);
        Solar today = new Solar(jd, lat, lon, m.diyanet);
        Solar tomorrow = new Solar(jd + 1, lat, lon, m.diyanet);

        double sunrise = today.sunrise;
        double sunset = today.sunset;
        double dhuhr = today.transit;
        double asr = today.afternoon(asrFactor);
        double fajr = today.hourAngle(-m.fajrAngle, false);
        double isha;

        // Nachtlaenge (Stunden) von heutigem Sonnenuntergang bis morgigem Sonnenaufgang.
        double night = (tomorrow.sunrise + 24.0) - sunset;

        if (m.diyanet && Math.abs(lat) >= 45.0) {
            // Diyanet ab 45 Grad Breite (aus den amtlichen Tabellen 2026 abgeleitet):
            // Isha bei 16 Grad; in den hellen Sommernaechten werden Isha und Imsak
            // "geschaetzt" (takdir) und auf einen Anteil der Nacht begrenzt.
            // Die amtliche Sonderregel ist hier nur angenaehert.
            isha = today.hourAngle(-16.0, true);
            double nightMin = night * 60.0;
            // Nachtlaenge an dem Tag, an dem die 18-Grad-Daemmerung gerade noch entsteht.
            // In der Zeit ohne echte Daemmerung bleibt das Verhaeltnis dieses Tages bestehen.
            double absLat = Math.abs(lat);
            double floorMin = 470.0;
            double dStar = 72.0 - absLat;
            if (dStar < 23.44) {
                double cosH = (sinD(-50.0 / 60.0) - sinD(absLat) * sinD(dStar)) / (cosD(absLat) * cosD(dStar));
                if (cosH > -1.0 && cosH < 1.0) {
                    floorMin = Math.max(floorMin, 1440.0 - 8.0 * Math.toDegrees(Math.acos(cosH)));
                }
            }
            double a = 0.18 + (Math.max(nightMin, floorMin) - 470.0) * (0.025 / 87.0);
            a = Math.max(0.18, Math.min(0.205, a));
            double w = Math.max(0.0, Math.min(1.0, (nightMin - floorMin) / 30.0));
            boolean shortening = (today.declinationTrend() * (lat >= 0 ? 1 : -1)) > 0;
            double third = a * nightMin;
            double capIshaMin = shortening ? third : third - 3.0 * w;
            double capFajrMin = shortening ? (1.125 - 0.075 * w) * third : (1.125 - 0.025 * w) * third;
            double capIsha = sunset + capIshaMin / 60.0;
            if (Double.isNaN(isha) || isha > capIsha) {
                isha = capIsha;
            }
            double capFajr = sunrise - capFajrMin / 60.0;
            if (Double.isNaN(fajr) || fajr < capFajr) {
                fajr = capFajr;
            }
        } else {
            isha = m.ishaInterval > 0 ? Double.NaN : today.hourAngle(-m.ishaAngle, true);
            // Hohe Breitengrade: wenn die Daemmerung den Winkel nicht erreicht oder sehr
            // weit in die Nacht reicht, wird auf einen Anteil der Nacht begrenzt
            // (Winkel/60, bei 18 Grad also knapp ein Drittel der Nacht).
            double safeFajr = sunrise - (m.fajrAngle / 60.0) * night;
            if (Double.isNaN(fajr) || safeFajr > fajr) {
                fajr = safeFajr;
            }
            if (m.ishaInterval > 0) {
                isha = sunset + m.ishaInterval / 60.0;
            } else {
                double safeIsha = sunset + (m.ishaAngle / 60.0) * night;
                if (Double.isNaN(isha) || safeIsha < isha) {
                    isha = safeIsha;
                }
            }
        }

        double[] hours = {fajr, sunrise, dhuhr, asr, sunset, isha};
        long base = epochMillisUtc(year, month, day);
        long[] out = new long[6];
        for (int i = 0; i < 6; i++) {
            if (Double.isNaN(hours[i])) {
                // Polartag/Polarnacht: kein Wert berechenbar.
                out[i] = Long.MIN_VALUE;
                continue;
            }
            long ms = base + Math.round(hours[i] * 3600000.0) + m.adjust[i] * 60000L;
            out[i] = Math.round(ms / 60000.0) * 60000L;
        }
        return out;
    }

    /** Qibla-Richtung in Grad von geografisch Nord, im Uhrzeigersinn. */
    public static double qibla(double lat, double lon) {
        double kLat = Math.toRadians(21.4225), kLon = 39.8262;
        double la = Math.toRadians(lat), d = Math.toRadians(kLon - lon);
        double b = Math.toDegrees(Math.atan2(Math.sin(d) * Math.cos(kLat),
                Math.cos(la) * Math.sin(kLat) - Math.sin(la) * Math.cos(kLat) * Math.cos(d)));
        return (b + 360.0) % 360.0;
    }

    // ---------------------------------------------------------------- Kalender

    static double julianDay(int year, int month, int day) {
        int y = month > 2 ? year : year - 1;
        int mo = month > 2 ? month : month + 12;
        int a = y / 100;
        int b = 2 - a + a / 4;
        int i0 = (int) (365.25 * (y + 4716));
        int i1 = (int) (30.6001 * (mo + 1));
        return i0 + i1 + day + b - 1524.5;
    }

    /** Epoch-Millisekunden fuer 00:00 UTC des Datums (proleptisch gregorianisch). */
    static long epochMillisUtc(int year, int month, int day) {
        return Math.round((julianDay(year, month, day) - 2440587.5) * 86400000.0);
    }

    // ------------------------------------------------------------- Sonnenstand

    private static double unwind(double a) {
        double r = a % 360.0;
        return r < 0 ? r + 360.0 : r;
    }

    private static double quadrantShift(double a) {
        if (a >= -180 && a <= 180) {
            return a;
        }
        return a - 360.0 * Math.round(a / 360.0);
    }

    private static double sinD(double deg) {
        return Math.sin(Math.toRadians(deg));
    }

    private static double cosD(double deg) {
        return Math.cos(Math.toRadians(deg));
    }

    /** Scheinbare Sonnenkoordinaten fuer einen Julianischen Tag (0h UT). */
    private static final class Coords {
        final double declination;
        final double rightAscension;
        final double siderealTime;

        Coords(double jd) {
            double t = (jd - 2451545.0) / 36525.0;
            double l0 = unwind(280.4664567 + 36000.76983 * t + 0.0003032 * t * t);
            double lp = unwind(218.3165 + 481267.8813 * t);
            double omega = unwind(125.04452 - 1934.136261 * t + 0.0020708 * t * t + t * t * t / 450000.0);
            double mAnom = unwind(357.52911 + 35999.05029 * t - 0.0001537 * t * t);
            double center = (1.914602 - 0.004817 * t - 0.000014 * t * t) * sinD(mAnom)
                    + (0.019993 - 0.000101 * t) * sinD(2 * mAnom)
                    + 0.000289 * sinD(3 * mAnom);
            double om2 = 125.04 - 1934.136 * t;
            double lambda = unwind(l0 + center - 0.00569 - 0.00478 * sinD(om2));
            double theta0 = unwind(280.46061837 + 360.98564736629 * (jd - 2451545.0)
                    + 0.000387933 * t * t - t * t * t / 38710000.0);
            double dPsi = (-17.2 / 3600) * sinD(omega) - (1.32 / 3600) * sinD(2 * l0)
                    - (0.23 / 3600) * sinD(2 * lp) + (0.21 / 3600) * sinD(2 * omega);
            double dEps = (9.2 / 3600) * cosD(omega) + (0.57 / 3600) * cosD(2 * l0)
                    + (0.10 / 3600) * cosD(2 * lp) - (0.09 / 3600) * cosD(2 * omega);
            double eps0 = 23.439291 - 0.013004167 * t - 0.0000001639 * t * t + 0.0000005036 * t * t * t;
            double epsApp = eps0 + 0.00256 * cosD(om2);
            declination = Math.toDegrees(Math.asin(sinD(epsApp) * sinD(lambda)));
            rightAscension = unwind(Math.toDegrees(Math.atan2(cosD(epsApp) * sinD(lambda), cosD(lambda))));
            siderealTime = theta0 + dPsi * cosD(eps0 + dEps);
        }
    }

    private static double interpolate(double y2, double y1, double y3, double n) {
        double a = y2 - y1, b = y3 - y2, c = b - a;
        return y2 + (n / 2) * (a + b + n * c);
    }

    private static double interpolateAngles(double y2, double y1, double y3, double n) {
        double a = unwind(y2 - y1), b = unwind(y3 - y2), c = b - a;
        return y2 + (n / 2) * (a + b + n * c);
    }

    /** Sonnenzeiten eines Tages in UTC-Stunden (koennen < 0 oder > 24 sein). */
    private static final class Solar {
        final double lat, lon;
        final Coords prev, cur, next;
        final double approxTransit;
        final double transit, sunrise, sunset;

        /** true: Deklination des Tagesbeginns fuer alle Zeiten (wie die Diyanet-Tabellen). */
        final boolean fixedDeclination;

        Solar(double jd, double lat, double lon, boolean fixedDeclination) {
            this.lat = lat;
            this.lon = lon;
            this.fixedDeclination = fixedDeclination;
            prev = new Coords(jd - 1);
            cur = new Coords(jd);
            next = new Coords(jd + 1);
            double m0 = ((cur.rightAscension - lon - cur.siderealTime) / 360.0) % 1.0;
            if (m0 < 0) {
                m0 += 1.0;
            }
            approxTransit = m0;
            transit = correctedTransit();
            sunrise = hourAngle(-50.0 / 60.0, false);
            sunset = hourAngle(-50.0 / 60.0, true);
        }

        private double correctedTransit() {
            double lw = -lon;
            double theta = unwind(cur.siderealTime + 360.985647 * approxTransit);
            double alpha = unwind(interpolateAngles(cur.rightAscension, prev.rightAscension, next.rightAscension, approxTransit));
            double h = quadrantShift(theta - lw - alpha);
            return (approxTransit + h / -360.0) * 24.0;
        }

        /** Zeitpunkt, an dem die Sonne die Hoehe {@code angle} (Grad) erreicht. */
        double hourAngle(double angle, boolean afterTransit) {
            double lw = -lon;
            double term1 = sinD(angle) - sinD(lat) * sinD(cur.declination);
            double term2 = cosD(lat) * cosD(cur.declination);
            double cosH0 = term1 / term2;
            if (cosH0 < -1.0 || cosH0 > 1.0) {
                return Double.NaN;
            }
            double h0 = Math.toDegrees(Math.acos(cosH0));
            double mm = afterTransit ? approxTransit + h0 / 360.0 : approxTransit - h0 / 360.0;
            double theta = unwind(cur.siderealTime + 360.985647 * mm);
            double alpha = unwind(interpolateAngles(cur.rightAscension, prev.rightAscension, next.rightAscension, mm));
            double delta = fixedDeclination ? cur.declination
                    : interpolate(cur.declination, prev.declination, next.declination, mm);
            double h = theta - lw - alpha;
            double alt = Math.toDegrees(Math.asin(sinD(lat) * sinD(delta) + cosD(lat) * cosD(delta) * cosD(h)));
            double dm = (alt - angle) / (360.0 * cosD(delta) * cosD(lat) * sinD(h));
            return (mm + dm) * 24.0;
        }

        double declinationTrend() {
            return next.declination - cur.declination;
        }

        /** Asr: Schattenlaenge = Faktor * Objekthoehe + Mittagsschatten. */
        double afternoon(int shadowFactor) {
            double tangent = Math.abs(lat - cur.declination);
            double inverse = shadowFactor + Math.tan(Math.toRadians(tangent));
            double angle = Math.toDegrees(Math.atan(1.0 / inverse));
            return hourAngle(angle, true);
        }
    }
}
