package de.gebetszeiten.app;

/** Texte fuer Benachrichtigungen und das Widget in Tuerkisch, Deutsch, Englisch, Franzoesisch, Bosnisch und Russisch. */
final class Texts {

    private static final String[] TR = {"İmsak", "Güneş", "Öğle", "İkindi", "Akşam", "Yatsı"};
    private static final String[] DE = {"Fajr", "Sonnenaufgang", "Dhuhr", "Asr", "Maghrib", "Isha"};
    private static final String[] EN = {"Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha"};
    private static final String[] FR = {"Fajr", "Lever du soleil", "Dhuhr", "Asr", "Maghrib", "Isha"};
    private static final String[] BS = {"Sabah", "Izlazak sunca", "Podne", "Ikindija", "Ak\u0161am", "Jacija"};
    private static final String[] RU = {"Фаджр", "Восход", "Зухр", "Аср", "Магриб", "Иша"};

    private Texts() {
    }

    static String name(String lang, int prayer) {
        String[] a = "tr".equals(lang) ? TR : ("de".equals(lang) ? DE : ("fr".equals(lang) ? FR : ("bs".equals(lang) ? BS : ("ru".equals(lang) ? RU : EN))));
        return a[Math.max(0, Math.min(5, prayer))];
    }

    /** {Titel, Text} fuer eine Gebets-Erinnerung. */
    /** Titel und Text des Hinweises, dass die Fajr-Zeit bald endet. */
    static String[] fajrEnd(String lang, String sunriseHm, String city, int min) {
        if ("tr".equals(lang)) {
            return new String[]{"Sabah namaz\u0131n\u0131n vakti " + min + " dk sonra \u00e7\u0131k\u0131yor", "G\u00fcne\u015f saat " + sunriseHm + " · " + city};
        }
        if ("de".equals(lang)) {
            return new String[]{"Fajr endet in " + min + " Min", "Sonnenaufgang um " + sunriseHm + " Uhr · " + city};
        }
        if ("fr".equals(lang)) {
            return new String[]{"Fajr se termine dans " + min + " min", "Lever du soleil \u00e0 " + sunriseHm + " · " + city};
        }
        if ("bs".equals(lang)) {
            return new String[]{"Sabah isti\u010de za " + min + " min", "Izlazak sunca u " + sunriseHm + " · " + city};
        }
        if ("ru".equals(lang)) {
            return new String[]{"Фаджр закончится через " + min + " мин", "Восход в " + sunriseHm + " · " + city};
        }
        return new String[]{"Fajr ends in " + min + " min", "Sunrise at " + sunriseHm + " · " + city};
    }

    static String[] event(String lang, int type, int prayer, String hm, String city, int beforeMin) {
        String n = name(lang, prayer);
        if (type == Engine.TYPE_FRIDAY) {
            if ("tr".equals(lang)) {
                return new String[]{"Cuma namazı", n + " saat " + hm + " · " + city};
            }
            if ("de".equals(lang)) {
                return new String[]{"Freitagsgebet", n + " um " + hm + " Uhr · " + city};
            }
            if ("fr".equals(lang)) {
                return new String[]{"Pri\u00e8re du vendredi", n + " \u00e0 " + hm + " · " + city};
            }
            if ("bs".equals(lang)) {
                return new String[]{"D\u017euma-namaz", n + " u " + hm + " · " + city};
            }
            if ("ru".equals(lang)) {
                return new String[]{"Пятничный намаз", n + " в " + hm + " · " + city};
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
            if ("fr".equals(lang)) {
                return new String[]{n + " dans " + beforeMin + " min", "\u00c0 " + hm + " · " + city};
            }
            if ("bs".equals(lang)) {
                return new String[]{n + " za " + beforeMin + " min", "U " + hm + " · " + city};
            }
            if ("ru".equals(lang)) {
                return new String[]{n + " через " + beforeMin + " мин", "В " + hm + " · " + city};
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
        if ("fr".equals(lang)) {
            return new String[]{title, "Heure de la pri\u00e8re \u00e0 " + city};
        }
        if ("bs".equals(lang)) {
            return new String[]{title, "Vrijeme namaza \u2013 " + city};
        }
        if ("ru".equals(lang)) {
            return new String[]{title, "Время намаза · " + city};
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
        if ("fr".equals(lang)) {
            return new String[]{(night ? "Ce soir : " : "Aujourd\u2019hui : ") + n, "Selon le calendrier du Diyanet"};
        }
        if ("bs".equals(lang)) {
            return new String[]{(night ? "Ve\u010deras: " : "Danas: ") + n, "Prema kalendaru Diyaneta"};
        }
        if ("ru".equals(lang)) {
            return new String[]{(night ? "Сегодня вечером: " : "Сегодня: ") + n, "По календарю Диянета"};
        }
        return new String[]{(night ? "Tonight: " : "Today: ") + n, "According to the Diyanet calendar"};
    }

    static String hadithTitle(String lang) {
        if ("tr".equals(lang)) {
            return "Günün hadisi";
        }
        if ("fr".equals(lang)) {
            return "Hadith du jour";
        }
        if ("bs".equals(lang)) {
            return "Hadis dana";
        }
        if ("ru".equals(lang)) {
            return "Хадис дня";
        }
        return "de".equals(lang) ? "Hadis des Tages" : "Hadith of the day";
    }

    static String widgetNext(String lang) {
        if ("tr".equals(lang)) {
            return "Sıradaki vakit";
        }
        if ("fr".equals(lang)) {
            return "Prochaine pri\u00e8re";
        }
        if ("bs".equals(lang)) {
            return "Sljede\u0107i namaz";
        }
        if ("ru".equals(lang)) {
            return "Следующий намаз";
        }
        return "de".equals(lang) ? "Nächstes Gebet" : "Next prayer";
    }

    /** Beschriftung des Knopfes, der den Ezan beendet. */
    static String stop(String lang) {
        if ("tr".equals(lang)) {
            return "Durdur";
        }
        if ("fr".equals(lang)) {
            return "Arr\u00eater";
        }
        if ("bs".equals(lang)) {
            return "Zaustavi";
        }
        if ("ru".equals(lang)) {
            return "Остановить";
        }
        return "de".equals(lang) ? "Stoppen" : "Stop";
    }
}
