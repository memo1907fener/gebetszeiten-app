package de.gebetszeiten.app;

/** Texte fuer Benachrichtigungen und das Widget in Tuerkisch, Deutsch und Englisch. */
final class Texts {

    private static final String[] TR = {"İmsak", "Güneş", "Öğle", "İkindi", "Akşam", "Yatsı"};
    private static final String[] DE = {"Fajr", "Sonnenaufgang", "Dhuhr", "Asr", "Maghrib", "Isha"};
    private static final String[] EN = {"Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha"};

    private Texts() {
    }

    static String name(String lang, int prayer) {
        String[] a = "tr".equals(lang) ? TR : ("de".equals(lang) ? DE : EN);
        return a[Math.max(0, Math.min(5, prayer))];
    }

    /** {Titel, Text} fuer eine Gebets-Erinnerung. */
    static String[] event(String lang, int type, int prayer, String hm, String city, int beforeMin) {
        String n = name(lang, prayer);
        if (type == Engine.TYPE_FRIDAY) {
            if ("tr".equals(lang)) {
                return new String[]{"Cuma namazı", n + " saat " + hm + " · " + city};
            }
            if ("de".equals(lang)) {
                return new String[]{"Freitagsgebet", n + " um " + hm + " Uhr · " + city};
            }
            return new String[]{"Friday prayer", n + " at " + hm + " · " + city};
        }
        if (type == Engine.TYPE_BEFORE) {
            if ("tr".equals(lang)) {
                return new String[]{n + " vaktine " + beforeMin + " dk", "Saat " + hm + " · " + city};
            }
            if ("de".equals(lang)) {
                return new String[]{n + " in " + beforeMin + " Min", "Um " + hm + " Uhr · " + city};
            }
            return new String[]{n + " in " + beforeMin + " min", "At " + hm + " · " + city};
        }
        String title = n + " · " + hm;
        if ("tr".equals(lang)) {
            return new String[]{title, city + " için namaz vakti"};
        }
        if ("de".equals(lang)) {
            return new String[]{title, "Gebetszeit in " + city};
        }
        return new String[]{title, "Prayer time in " + city};
    }

    /** {Titel, Text} fuer einen religioesen Tag. */
    static String[] day(String lang, String key) {
        String n = Days.name(key, lang);
        boolean night = Days.isNight(key);
        if ("tr".equals(lang)) {
            return new String[]{(night ? "Bu gece: " : "Bugün: ") + n, "Diyanet takvimine göre"};
        }
        if ("de".equals(lang)) {
            return new String[]{(night ? "Heute Abend: " : "Heute: ") + n, "Nach dem Diyanet-Kalender"};
        }
        return new String[]{(night ? "Tonight: " : "Today: ") + n, "According to the Diyanet calendar"};
    }

    static String hadithTitle(String lang) {
        if ("tr".equals(lang)) {
            return "Günün hadisi";
        }
        return "de".equals(lang) ? "Hadis des Tages" : "Hadith of the day";
    }

    static String widgetNext(String lang) {
        if ("tr".equals(lang)) {
            return "Sıradaki vakit";
        }
        return "de".equals(lang) ? "Nächstes Gebet" : "Next prayer";
    }
}
