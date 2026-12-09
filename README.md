# Gebetszeiten · Namaz Vakitleri · Prayer Times

Android-App für islamische Gebetszeiten in Türkisch, Deutsch und Englisch.

- Stadt per Suche eingeben (offline, über 100.000 Orte), fünf Gebetszeiten plus Sonnenaufgang
- Erinnerungen zur Gebetszeit, wahlweise vorab und fürs Freitagsgebet
- Qibla-Kompass mit Kaaba-Symbol
- Berechnungsmethode Diyanet (Voreinstellung), umschaltbar auf MWL, Umm al-Qura, Ägypten, ISNA
- Keine Internet-Berechtigung: Die Zeiten werden auf dem Gerät berechnet

## APK herunterladen

Jeder Push auf `main` baut über GitHub Actions eine APK. Sie liegt danach unter
**Releases → latest** als `Gebetszeiten.apk`. Auf dem Android-Handy herunterladen, öffnen und die
Installation aus dieser Quelle erlauben.

## Aufbau

| Pfad | Inhalt |
| --- | --- |
| `app/src/main/assets/www/index.html` | Oberfläche (HTML/CSS/JavaScript), läuft in einer WebView |
| `app/src/main/java/de/gebetszeiten/app/core/` | Berechnung der Gebetszeiten und Städtesuche (reines Java) |
| `app/src/main/java/de/gebetszeiten/app/` | Android-Teil: Alarme, Benachrichtigungen, Kompass, Speicherung |
| `app/src/main/assets/cities.tsv` | Städte mit Koordinaten und Zeitzone |
| `tools/CoreTest.java` | Test der Berechnung gegen veröffentlichte Diyanet-Zeiten |
| `.github/workflows/build.yml` | Build der APK |

## Hinweise

- Die APK wird mit dem Test-Schlüssel in `keystore/` signiert, damit sich neue Versionen über alte
  installieren lassen. Für eine Veröffentlichung im Play Store muss ein eigener, geheimer Schlüssel her.
- Diyanet-Methode: Abgleich mit dem amtlichen Kalender 2026 ergibt in der Regel ±1 Minute. Nördlich von
  45° Breite schätzt Diyanet İmsak und Yatsı im Sommer nach einer Sonderregel; die App nähert diese Regel
  an und kann dann um einige Minuten abweichen.

## Lizenzen

- Städtedaten: [GeoNames](https://www.geonames.org/), CC BY 4.0
- Schriften Rubik und Noto Naskh Arabic: SIL Open Font License 1.1 (siehe `licenses/`)
