package de.gebetszeiten.app;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Religioese Tage nach dem Kalender des Diyanet (veroeffentlichte Listen fuer 2026 und 2027).
 * Bei Kandil-Naechten ist das Datum der Tag, an dessen Abend die Nacht beginnt.
 */
final class Days {

    /** Datum (JJJJ-MM-TT) und Schluessel. */
    private static final String[][] LIST = {
            {"2026-12-10", "uc_aylar"}, {"2026-12-10", "regaib"},
            {"2027-01-04", "mirac"}, {"2027-01-22", "berat"}, {"2027-02-08", "ramazan"}, {"2027-03-05", "kadir"},
            {"2027-03-08", "arefe_r"}, {"2027-03-09", "bayram_r1"}, {"2027-03-10", "bayram_r2"}, {"2027-03-11", "bayram_r3"},
            {"2027-05-15", "arefe_k"}, {"2027-05-16", "bayram_k1"}, {"2027-05-17", "bayram_k2"}, {"2027-05-18", "bayram_k3"},
            {"2027-05-19", "bayram_k4"}, {"2027-06-06", "hicri"}, {"2027-06-15", "asure"}, {"2027-08-13", "mevlid"},
            {"2027-11-29", "uc_aylar"}, {"2027-12-02", "regaib"}, {"2027-12-24", "mirac"},
    };

    /** Schluessel, tuerkisch, deutsch, englisch, franzoesisch, bosnisch, russisch. */
    private static final String[][] NAMES = {
            {"uc_aylar", "Üç ayların başlangıcı", "Beginn der drei heiligen Monate", "Start of the three holy months", "D\u00e9but des trois mois sacr\u00e9s", "Po\u010detak tri sveta mjeseca", "Начало трёх священных месяцев"},
            {"regaib", "Regaib Kandili", "Regaib-Nacht (Regaib Kandili)", "Laylat al-Raghaib (Regaib Kandili)", "Nuit de Regaib", "Lejletu-r-regaib", "Ночь Рагаиб"},
            {"mirac", "Miraç Kandili", "Miraç-Nacht (Himmelfahrt des Propheten)", "Laylat al-Mi’raj (Miraç Kandili)", "Nuit du Mi\u2019raj", "Lejletu-l-mi\u2019rad\u017e", "Ночь Мирадж"},
            {"berat", "Berat Kandili", "Berat-Nacht (Berat Kandili)", "Laylat al-Bara’ah (Berat Kandili)", "Nuit de Berat", "Lejletu-l-berat", "Ночь Бараат"},
            {"ramazan", "Ramazan başlangıcı", "Beginn des Ramadan", "Start of Ramadan", "D\u00e9but du Ramadan", "Po\u010detak ramazana", "Начало Рамадана"},
            {"kadir", "Kadir Gecesi", "Kadir-Nacht (Laylat al-Qadr)", "Laylat al-Qadr (Kadir Gecesi)", "Nuit du Destin (Laylat al-Qadr)", "Lejletu-l-kadr", "Ночь предопределения (Ляйлят аль-Кадр)"},
            {"arefe_r", "Ramazan Bayramı arefesi", "Vortag des Ramadanfestes (Arefe)", "Eve of Eid al-Fitr (Arefe)", "Veille de l\u2019A\u00efd al-Fitr", "Dan uo\u010di Ramazanskog bajrama", "Канун Ураза-байрама"},
            {"bayram_r1", "Ramazan Bayramı 1. gün", "Ramadanfest, 1. Tag", "Eid al-Fitr, day 1", "A\u00efd al-Fitr, 1er jour", "Ramazanski bajram, 1. dan", "Ураза-байрам, 1-й день"},
            {"bayram_r2", "Ramazan Bayramı 2. gün", "Ramadanfest, 2. Tag", "Eid al-Fitr, day 2", "A\u00efd al-Fitr, 2e jour", "Ramazanski bajram, 2. dan", "Ураза-байрам, 2-й день"},
            {"bayram_r3", "Ramazan Bayramı 3. gün", "Ramadanfest, 3. Tag", "Eid al-Fitr, day 3", "A\u00efd al-Fitr, 3e jour", "Ramazanski bajram, 3. dan", "Ураза-байрам, 3-й день"},
            {"arefe_k", "Kurban Bayramı arefesi", "Vortag des Opferfestes (Arefe)", "Day of Arafah (eve of Eid al-Adha)", "Jour d\u2019Arafat", "Dan Arefata", "День Арафа"},
            {"bayram_k1", "Kurban Bayramı 1. gün", "Opferfest, 1. Tag", "Eid al-Adha, day 1", "A\u00efd al-Adha, 1er jour", "Kurban-bajram, 1. dan", "Курбан-байрам, 1-й день"},
            {"bayram_k2", "Kurban Bayramı 2. gün", "Opferfest, 2. Tag", "Eid al-Adha, day 2", "A\u00efd al-Adha, 2e jour", "Kurban-bajram, 2. dan", "Курбан-байрам, 2-й день"},
            {"bayram_k3", "Kurban Bayramı 3. gün", "Opferfest, 3. Tag", "Eid al-Adha, day 3", "A\u00efd al-Adha, 3e jour", "Kurban-bajram, 3. dan", "Курбан-байрам, 3-й день"},
            {"bayram_k4", "Kurban Bayramı 4. gün", "Opferfest, 4. Tag", "Eid al-Adha, day 4", "A\u00efd al-Adha, 4e jour", "Kurban-bajram, 4. dan", "Курбан-байрам, 4-й день"},
            {"hicri", "Hicri yılbaşı (1449)", "Islamisches Neujahr (1449)", "Islamic New Year (1449)", "Nouvel an h\u00e9girien (1449)", "Hid\u017eretska nova godina (1449)", "Новый год по хиджре (1449)"},
            {"asure", "Aşure günü", "Aschura-Tag", "Day of Ashura", "Jour d\u2019Achoura", "Dan A\u0161ure", "День Ашура"},
            {"mevlid", "Mevlid Kandili", "Mevlid-Nacht (Geburt des Propheten)", "Mawlid an-Nabi (Mevlid Kandili)", "Mawlid (naissance du Proph\u00e8te)", "Mevlud", "Мавлид (рождение Пророка)"},
    };

    private Days() {
    }

    static String name(String key, String lang) {
        int col = "tr".equals(lang) ? 1 : ("de".equals(lang) ? 2 : ("fr".equals(lang) ? 4 : ("bs".equals(lang) ? 5 : ("ru".equals(lang) ? 6 : 3))));
        for (String[] n : NAMES) {
            if (n[0].equals(key)) {
                return n[col];
            }
        }
        return key;
    }

    /** true, wenn der Tag mit einer Nacht (Kandil) verbunden ist. */
    static boolean isNight(String key) {
        return "regaib".equals(key) || "mirac".equals(key) || "berat".equals(key) || "kadir".equals(key) || "mevlid".equals(key);
    }

    /** Schluessel fuer ein Datum (mehrere durch Komma getrennt) oder null. */
    static String keysFor(int year, int month, int day) {
        String date = String.format(java.util.Locale.ROOT, "%04d-%02d-%02d", year, month, day);
        StringBuilder sb = null;
        for (String[] e : LIST) {
            if (e[0].equals(date)) {
                if (sb == null) {
                    sb = new StringBuilder(e[1]);
                } else {
                    sb.append(',').append(e[1]);
                }
            }
        }
        return sb == null ? null : sb.toString();
    }

    static JSONArray json(String lang) throws JSONException {
        JSONArray a = new JSONArray();
        for (String[] e : LIST) {
            JSONObject o = new JSONObject();
            o.put("d", e[0]);
            o.put("k", e[1]);
            o.put("name", name(e[1], lang));
            o.put("night", isNight(e[1]));
            a.put(o);
        }
        return a;
    }
}
