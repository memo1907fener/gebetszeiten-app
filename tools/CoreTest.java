import de.gebetszeiten.app.core.CityDb;
import de.gebetszeiten.app.core.PrayerCalc;

import java.io.FileInputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.TimeZone;

/**
 * Prueft die Berechnung gegen veroeffentlichte Diyanet-Zeiten und die Staedtesuche.
 * Laeuft ohne Android: javac + java, siehe .github/workflows/build.yml.
 */
public class CoreTest {
    static int failures = 0;

    static void check(String city, String tz, int y, int m, int d, double lat, double lon, String expected, int tolerance) {
        long[] t = PrayerCalc.compute(y, m, d, lat, lon, 0, 1);
        SimpleDateFormat f = new SimpleDateFormat("HH:mm");
        f.setTimeZone(TimeZone.getTimeZone(tz));
        String[] exp = expected.split(" ");
        StringBuilder got = new StringBuilder();
        boolean ok = true;
        for (int i = 0; i < 6; i++) {
            String s = f.format(new Date(t[i]));
            got.append(i == 0 ? "" : " ").append(s);
            int a = Integer.parseInt(s.substring(0, 2)) * 60 + Integer.parseInt(s.substring(3));
            int b = Integer.parseInt(exp[i].substring(0, 2)) * 60 + Integer.parseInt(exp[i].substring(3));
            if (Math.abs(a - b) > tolerance) {
                ok = false;
            }
        }
        System.out.printf("%-4s %-10s %04d-%02d-%02d  berechnet %s | Diyanet %s (Toleranz %d Min)%n", ok ? "OK" : "FAIL", city, y, m, d, got, expected, tolerance);
        if (!ok) {
            failures++;
        }
    }

    public static void main(String[] args) throws Exception {
        // Referenzwerte: namazvakitleri.diyanet.gov.tr (Ingolstadt, Jahr 2026) und Presse-Tabellen.
        check("Ingolstadt", "Europe/Berlin", 2026, 1, 11, 48.76508, 11.42372, "06:11 07:58 12:27 14:25 16:46 18:20", 1);
        check("Ingolstadt", "Europe/Berlin", 2026, 4, 11, 48.76508, 11.42372, "04:37 06:25 13:20 17:03 20:06 21:40", 1);
        check("Ingolstadt", "Europe/Berlin", 2026, 10, 11, 48.76508, 11.42372, "05:43 07:21 13:06 16:03 18:41 20:07", 1);
        check("Ingolstadt", "Europe/Berlin", 2026, 12, 11, 48.76508, 11.42372, "06:01 07:50 12:12 14:04 16:25 18:01", 1);
        check("Ingolstadt", "Europe/Berlin", 2026, 6, 21, 48.76508, 11.42372, "03:35 05:04 13:21 17:37 21:28 22:47", 5);
        check("Ingolstadt", "Europe/Berlin", 2026, 8, 1, 48.76508, 11.42372, "03:52 05:41 13:26 17:31 21:01 22:33", 5);
        check("Berlin", "Europe/Berlin", 2026, 2, 19, 52.52437, 13.41053, "05:21 07:08 12:25 14:57 17:32 19:07", 1);
        check("Berlin", "Europe/Berlin", 2026, 7, 19, 52.52437, 13.41053, "03:26 05:00 13:18 17:35 21:26 22:49", 5);
        check("Istanbul", "Europe/Istanbul", 2026, 8, 27, 41.01384, 28.94966, "04:46 06:19 13:11 16:54 19:53 21:19", 1);

        double q = PrayerCalc.qibla(52.52437, 13.41053);
        System.out.printf("%-4s Qibla Berlin %.1f Grad%n", Math.abs(q - 136.7) < 0.3 ? "OK" : "FAIL", q);
        if (Math.abs(q - 136.7) >= 0.3) {
            failures++;
        }

        if (args.length > 0) {
            CityDb db = new CityDb();
            db.load(new FileInputStream(args[0]));
            String[][] cases = {{"koln", "Köln"}, {"munc", "München"}, {"istanb", "İstanbul"}, {"viyana", "Wien"}, {"ingol", "Ingolstadt"}};
            for (String[] c : cases) {
                List<CityDb.Hit> r = db.search(c[0], 5);
                boolean ok = !r.isEmpty() && r.get(0).city.name.equals(c[1]);
                System.out.printf("%-4s Suche \"%s\" -> %s%n", ok ? "OK" : "FAIL", c[0], r.isEmpty() ? "nichts" : r.get(0).city.name);
                if (!ok) {
                    failures++;
                }
            }
            System.out.println(db.size() + " Staedte in der Datenbank");
        }
        if (failures > 0) {
            System.out.println(failures + " Fehler");
            System.exit(1);
        }
    }
}
