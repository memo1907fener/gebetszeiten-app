# Gebetszeiten · Namaz Vakitleri · Prayer Times

Android-App für islamische Gebetszeiten in Türkisch, Deutsch, Englisch, Französisch, Bosnisch und Russisch.

- Stadt per Suche eingeben (offline, über 100.000 Orte, auch in kyrillischer Schrift) oder Standort verwenden,
  mehrere Lieblingsstädte
- Erinnerungen zur Gebetszeit, wahlweise vorab und fürs Freitagsgebet; Ton pro Gebet wählbar: Ezan (auch eigene
  Aufnahme, eigener Ezan für Fajr, Stopp-Knopf), Rufe und Rezitationen, zehn kurze Töne, Systemton, Vibration oder
  stumm – alles offline, mit Probehören; Dauer-Anzeige mit Countdown
- Qibla-Kompass mit Kaaba-Symbol, Homescreen-Widget
- Koran offline (114 Suren, arabischer Text und Übersetzung, Lesezeichen, Weiterlesen)
- Hadis und Ayet des Tages, Bittgebete, Esmaül Hüsna, Kurzanleitung für Abdest und Gebet
- Monatsübersicht (İmsakiye) mit Ramadan-Karte, Minutenkorrektur pro Gebet
- Ramadan-İmsakiye zum Anpassen und Drucken oder als PDF speichern: sechs Vorlagen mit Ornamenten (Tulpe, Rose,
  Sterne, Nacht …), Überschrift, Sprache, Spalten, eigenes Logo oder Bild und Banner-Text
- Rufe aus Ezan und Kamet („Es-salâtü hayrun mine’n-nevm“ zum Fajr u. a.) und Koranverse zum Gebet in Wecker und
  Benachrichtigung
- Erinnerung vor Sonnenaufgang, dass die Fajr-Zeit bald endet (15, 30 oder 45 Minuten vorher)
- Hijri-Kalender, religiöse Tage, Fasten-Tracker, Zekat-Rechner
- Zikirmatik mit Tesbihat (33 · 33 · 33), Gebets-Tracker mit Statistik und Kaza-Zähler
- Stummschaltung während des Gebets, Moscheen in der Nähe (öffnet die Karten-App)
- Dunkles und helles Design, Akzentfarben, Schriftgrößen; Sicherung per Export und Import
- Oberfläche im Stil von Material 3: Kacheln in Gruppen unter „Mehr“, Einstellungen als Liste mit Auswahlblättern
- Update direkt aus der App (Mehr → Info & Update, nur in der GitHub-Variante)
- Berechnungsmethode Diyanet (Voreinstellung), umschaltbar auf MWL, Umm al-Qura, Ägypten, ISNA
- Die Gebetszeiten werden auf dem Gerät berechnet; das Internet wird nur für die Update-Suche genutzt

## APK herunterladen

Jeder Push auf `main` baut über GitHub Actions eine APK. Sie liegt danach unter
**Releases → latest** als `Gebetszeiten.apk`. Auf dem Android-Handy herunterladen, öffnen und die
Installation aus dieser Quelle erlauben.

## Zwei Varianten

| Variante | Zweck | Besonderheiten |
| --- | --- | --- |
| `github` | Test-APK aus den Releases (`Gebetszeiten.apk`) | eigener Updater, Kennung `de.gebetszeiten.app` |
| `play` | Paket für Google Play (`.aab` als Actions-Artefakt, `Gebetszeiten-Store-Test.apk` zum Ausprobieren) | Ziel-API 36, ohne Internet-Berechtigung und ohne Updater, Kennung `io.github.memo1907fener.gebetszeiten` |

Alles zur Veröffentlichung bei Google Play steht in [`store/ANLEITUNG.md`](store/ANLEITUNG.md).

## Aufbau

| Pfad | Inhalt |
| --- | --- |
| `app/src/main/assets/www/index.html` | Oberfläche (HTML/CSS/JavaScript), läuft in einer WebView |
| `app/src/main/java/de/gebetszeiten/app/core/` | Berechnung der Gebetszeiten und Städtesuche (reines Java) |
| `app/src/main/java/de/gebetszeiten/app/` | Android-Teil: Alarme, Benachrichtigungen, Kompass, Speicherung |
| `app/src/main/assets/cities.tsv` | Städte mit Koordinaten und Zeitzone |
| `tools/CoreTest.java` | Test der Berechnung gegen veröffentlichte Diyanet-Zeiten |
| `app/src/github/`, `app/src/play/` | Was nur eine der beiden Varianten braucht (Updater, Berechtigungen) |
| `.github/workflows/build.yml` | Build der APK und des Store-Pakets |
| `store/` | Anleitung, Texte, Bilder und Datenschutzerklärung für Google Play |

## Hinweise

- Die Test-APK wird mit dem Test-Schlüssel in `keystore/` signiert, damit sich neue Versionen über alte
  installieren lassen. Für Google Play braucht es einen eigenen, geheimen Schlüssel; er wird über
  GitHub-Secrets eingebunden (siehe `store/ANLEITUNG.md`).
- Diyanet-Methode: Abgleich mit dem amtlichen Kalender 2026 ergibt in der Regel ±1 Minute. Nördlich von
  45° Breite schätzt Diyanet İmsak und Yatsı im Sommer nach einer Sonderregel; die App nähert diese Regel
  an und kann dann um einige Minuten abweichen.

## Inhalte und Lizenzen

- Städtedaten und russische Ortsnamen: [GeoNames](https://www.geonames.org/), CC BY 4.0
- Hadithe und Bittgebete: [HadeethEnc.com](https://hadeethenc.com/), Texte unverändert übernommen, Quelle in der App genannt
- Korantext und Übersetzungen: [QuranEnc.com](https://quranenc.com/) (Englisch: Saheeh International / Noor International
  Center, Deutsch: Frank Bubenheim, Türkisch, Bosnisch und Russisch: Rowwad Translation Center, Französisch: Noor
  International Center), Texte samt Fußnoten unverändert, mit Versionsangabe in der App
- Ezan-Aufnahme: „The Adhan - Muslim Call to Prayer“ von Aaqib Azeez, Wikimedia Commons, CC0
- Töne und Rufe: Benachrichtigungstöne aus dem Android Open Source Project (Apache 2.0), Rezitationen von
  Wikimedia Commons (gemeinfrei bzw. CC BY-SA, Urheber in der App unter „Info“), Einzelheiten in `licenses/TOENE.md`
- Religiöse Tage: Kalender des Diyanet für 2026 und 2027; Hijri-Daten im Kalender nach Umm al-Qura
- Rufe und Verse in den Benachrichtigungen: Wortlaut aus Ezan und Kamet; Verse unverändert von QuranEnc.com
  (`tools/make_motto.py` erzeugt daraus `data/motto.json`)
- Anleitung für Abdest und Gebet: eigene Kurzfassung nach hanafitischer Praxis, ohne Rezitationstexte
- Schriften Rubik und Noto Naskh Arabic: SIL Open Font License 1.1 (siehe `licenses/`)

Die Inhalte werden mit `tools/fetch_data.py` über den Workflow „Inhalte laden“ abgerufen.
