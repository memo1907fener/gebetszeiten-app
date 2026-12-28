package de.gebetszeiten.app.core;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;

/**
 * Offline-Staedtesuche. Die Daten stammen von GeoNames (CC BY 4.0) und liegen als
 * Tabulator-getrennte Datei vor: Name, Land, Region, Breite, Laenge, Zeitzonen-Index,
 * weitere Schreibweisen (durch | getrennt). Die Datei ist nach Einwohnerzahl sortiert.
 */
public final class CityDb {

    public static final class City {
        public final String name;
        public final String country;
        public final String region;
        public final double lat;
        public final double lon;
        public final String tz;
        final String[] labels;
        final String[] keys;

        City(String name, String country, String region, double lat, double lon, String tz, String[] labels, String[] keys) {
            this.name = name;
            this.country = country;
            this.region = region;
            this.lat = lat;
            this.lon = lon;
            this.tz = tz;
            this.labels = labels;
            this.keys = keys;
        }
    }

    public static final class Hit {
        public final City city;
        /** Schreibweise, die zur Eingabe passt (z. B. "Munich" statt "München"). */
        public final String label;

        Hit(City city, String label) {
            this.city = city;
            this.label = label;
        }
    }

    private final List<City> cities = new ArrayList<>();

    public int size() {
        return cities.size();
    }

    public void load(InputStream in) throws IOException {
        BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8), 1 << 16);
        String[] zones = new String[0];
        String line;
        while ((line = r.readLine()) != null) {
            if (line.startsWith("#tz\t")) {
                zones = line.substring(4).split("\\|");
                continue;
            }
            String[] p = line.split("\t", -1);
            if (p.length < 7) {
                continue;
            }
            try {
                int zi = Integer.parseInt(p[5]);
                String tz = zi >= 0 && zi < zones.length ? zones[zi] : "UTC";
                String[] alts = p[6].isEmpty() ? new String[0] : p[6].split("\\|");
                String[] labels = new String[alts.length + 1];
                String[] keys = new String[alts.length + 1];
                labels[0] = p[0];
                keys[0] = normalize(p[0]);
                for (int i = 0; i < alts.length; i++) {
                    labels[i + 1] = alts[i];
                    keys[i + 1] = normalize(alts[i]);
                }
                cities.add(new City(p[0], p[1], p[2], Double.parseDouble(p[3]), Double.parseDouble(p[4]), tz, labels, keys));
            } catch (NumberFormatException ignored) {
                // fehlerhafte Zeile ueberspringen
            }
        }
    }

    /** Sucht Staedte, deren Name mit der Eingabe beginnt; danach solche, die sie enthalten. */
    public List<Hit> search(String query, int limit) {
        String q = normalize(query);
        List<Hit> byName = new ArrayList<>();
        List<Hit> byAlt = new ArrayList<>();
        List<Hit> contains = new ArrayList<>();
        if (q.length() < 2) {
            return byName;
        }
        for (City c : cities) {
            int best = -1;
            boolean isPrefix = false;
            for (int i = 0; i < c.keys.length; i++) {
                String k = c.keys[i];
                if (k.startsWith(q)) {
                    best = i;
                    isPrefix = true;
                    break;
                }
                if (best < 0 && q.length() >= 3 && k.contains(q)) {
                    best = i;
                }
            }
            if (best < 0) {
                continue;
            }
            Hit hit = new Hit(c, c.labels[best]);
            if (isPrefix && best == 0) {
                byName.add(hit);
                if (byName.size() >= limit) {
                    break;
                }
            } else if (isPrefix) {
                if (byAlt.size() < limit) {
                    byAlt.add(hit);
                }
            } else if (contains.size() < limit) {
                contains.add(hit);
            }
        }
        List<Hit> out = new ArrayList<>(byName);
        for (Hit h : byAlt) {
            if (out.size() < limit) {
                out.add(h);
            }
        }
        for (Hit h : contains) {
            if (out.size() < limit) {
                out.add(h);
            }
        }
        return out;
    }

    /** Naechstgelegene Stadt der Datenbank (fuer die Zeitzone frei eingegebener Orte). */
    public City nearest(double lat, double lon) {
        City best = null;
        double bestD = Double.MAX_VALUE;
        double cos = Math.cos(Math.toRadians(lat));
        for (City c : cities) {
            double dLat = c.lat - lat;
            double dLon = (c.lon - lon) * cos;
            double d = dLat * dLat + dLon * dLon;
            if (d < bestD) {
                bestD = d;
                best = c;
            }
        }
        return best;
    }

    /** Kleinbuchstaben ohne Akzente und Sonderzeichen, damit "Koln", "köln" und "KÖLN" gleich sind; kyrillische Buchstaben bleiben erhalten. */
    public static String normalize(String s) {
        if (s == null) {
            return "";
        }
        String t = Normalizer.normalize(s.toLowerCase(java.util.Locale.ROOT), Normalizer.Form.NFD);
        StringBuilder sb = new StringBuilder(t.length());
        boolean space = false;
        for (int i = 0; i < t.length(); i++) {
            char ch = t.charAt(i);
            if (Character.getType(ch) == Character.NON_SPACING_MARK) {
                continue;
            }
            String rep = null;
            switch (ch) {
                case 'ı': rep = "i"; break;   // ı
                case 'ß': rep = "ss"; break;  // ß
                case 'æ': rep = "ae"; break;  // æ
                case 'ø': rep = "o"; break;   // ø
                case 'đ': rep = "d"; break;   // đ
                case 'ł': rep = "l"; break;   // ł
                case 'œ': rep = "oe"; break;  // œ
                case 'þ': rep = "th"; break;  // þ
                case 'ð': rep = "d"; break;   // ð
                case 'ə': rep = "e"; break;   // ə
                default: break;
            }
            if (rep != null) {
                if (space && sb.length() > 0) {
                    sb.append(' ');
                }
                space = false;
                sb.append(rep);
            } else if ((ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9') || (ch >= '\u0430' && ch <= '\u044f')) {
                if (space && sb.length() > 0) {
                    sb.append(' ');
                }
                space = false;
                sb.append(ch);
            } else {
                space = true;
            }
        }
        return sb.toString();
    }
}
