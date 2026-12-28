# Veröffentlichung bei Google Play – Schritt für Schritt

Stand: Dezember 2026. Vorbereitet ist alles, was sich ohne dein Konto und ohne deinen geheimen
Schlüssel erledigen lässt. Die Schritte unten kannst nur du selbst machen, weil sie an deine Person
gebunden oder nicht rückgängig zu machen sind.

## Was schon fertig ist

| Was | Wo |
| --- | --- |
| Store-Variante der App (Ziel-API 36, ohne Internet-Berechtigung, ohne eigenen Updater) | Variante `play` in `app/build.gradle`, `app/src/play/` |
| App-Bundle (`.aab`) für den Upload, bei jedem Build automatisch | GitHub → Actions → letzter Lauf „APK bauen“ → Artefakt **Gebetszeiten-Store-Paket** |
| Store-Variante zum Ausprobieren auf dem Handy | Releases → latest → `Gebetszeiten-Store-Test.apk` |
| Store-Texte (Titel, Kurz- und Langbeschreibung) in 5 Sprachen | `store/texte/` |
| Screenshots 1080 × 1920 (Deutsch, Türkisch, Englisch) | `store/screenshots/` |
| App-Symbol 512 × 512 und Vorstellungsgrafik 1024 × 500 | `store/grafik/` |
| Datenschutzerklärung (Deutsch, Englisch, Türkisch) | `store/datenschutz.md` |
| Antworten für die Formulare der Play Console | Abschnitt 5 unten |

## 1. Entwicklerkonto anlegen (einmalig, 25 US-Dollar)

1. <https://play.google.com/console/signup> öffnen und mit deinem Google-Konto anmelden.
2. Kontotyp **Privat** wählen, Gebühr bezahlen, Identität bestätigen (Ausweis) und ein Android-Gerät
   über die App „Play Console“ bestätigen.
3. Wichtig für neue Privatkonten: Bevor die App öffentlich erscheinen darf, verlangt Google einen
   **geschlossenen Test mit mindestens 12 Testern, die 14 Tage am Stück angemeldet bleiben**.
   Plane dafür Familie, Freunde oder die Moscheegemeinde ein (jeder braucht nur ein Google-Konto).

## 2. App-Kennung entscheiden (danach nicht mehr änderbar)

Voreingestellt ist `io.github.memo1907fener.gebetszeiten`. Die Kennung sieht man in der Play-Adresse
der App; sie lässt sich nach dem ersten Upload **nie mehr ändern**. Wenn du eine andere möchtest
(z. B. mit eigener Domain), ändere vor dem ersten Upload in `app/build.gradle` die Zeile
`applicationId 'io.github.memo1907fener.gebetszeiten'`.

Die Test-APK von GitHub hat absichtlich eine andere Kennung (`de.gebetszeiten.app`). Beide lassen sich
nebeneinander installieren. Deine Einstellungen nimmst du über **Mehr → Einstellungen → Sicherung**
(Exportieren / Importieren) mit.

## 3. Eigenen Schlüssel erzeugen (geheim halten!)

Der Schlüssel in `keystore/test.keystore` ist öffentlich und darf **nicht** für Google Play benutzt
werden. Erzeuge deinen eigenen auf deinem PC (PowerShell):

```powershell
winget install EclipseAdoptium.Temurin.17.JDK
```

PowerShell schließen, neu öffnen, dann:

```powershell
keytool -genkeypair -v -keystore "$env:USERPROFILE\Documents\gebetszeiten-upload.jks" -alias upload -keyalg RSA -keysize 2048 -validity 10000
```

`keytool` fragt nach einem Passwort (gut merken, am besten im Passwort-Manager) und nach Name/Ort
(frei wählbar). Bewahre die Datei `gebetszeiten-upload.jks` und das Passwort sicher auf – auch als
Kopie außerhalb des PCs. Lade die Datei **nicht** ins Repository hoch.

Danach die Datei als Text in die Zwischenablage legen:

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$env:USERPROFILE\Documents\gebetszeiten-upload.jks")) | Set-Clipboard
```

Auf GitHub im Repository: **Settings → Secrets and variables → Actions → New repository secret**,
vier Einträge anlegen:

| Name | Inhalt |
| --- | --- |
| `RELEASE_KEYSTORE_BASE64` | der Text aus der Zwischenablage |
| `RELEASE_KEYSTORE_PASSWORD` | dein Passwort |
| `RELEASE_KEY_ALIAS` | `upload` |
| `RELEASE_KEY_PASSWORD` | dasselbe Passwort |

Dann unter **Actions → APK bauen → Run workflow** einen Build starten. Das Artefakt heißt danach
`Gebetszeiten-Store-…-eigener-schluessel.aab` (vorher: `…-test-schluessel.aab`, nur zum Ansehen).

## 4. App in der Play Console anlegen

1. **App erstellen**: Name siehe `store/texte/de.md`, Standardsprache Deutsch, Typ „App“, kostenlos.
2. **Test → Geschlossener Test → Neuen Release erstellen**: die `.aab`-Datei hochladen.
   Bei „Play App Signing“ die Voreinstellung übernehmen (Google verwaltet den eigentlichen
   Signaturschlüssel, deiner ist der Upload-Schlüssel).
3. **Store-Eintrag**: Texte aus `store/texte/`, Bilder aus `store/grafik/` und `store/screenshots/`.
   Für Türkisch, Englisch, Französisch, Bosnisch und Russisch jeweils „Übersetzung hinzufügen“.
4. Tester-Liste mit mindestens 12 E-Mail-Adressen anlegen und den Einladungslink verschicken.
5. Nach 14 Tagen in der Play Console **Produktionszugriff beantragen**.

## 5. Antworten für die Formulare („App-Inhalte“)

| Formular | Antwort |
| --- | --- |
| Datenschutzerklärung | Adresse der Datei `store/datenschutz.md` auf GitHub: `https://github.com/memo1907fener/gebetszeiten-app/blob/main/store/datenschutz.md` (vorher deine Kontakt-E-Mail eintragen, siehe unten) |
| App-Zugriff | Alle Funktionen ohne Anmeldung verfügbar |
| Werbung | Nein, die App enthält keine Werbung |
| Einstufung des Inhalts | Fragebogen: Kategorie „Nachschlagewerke, Nachrichten oder Bildung“ bzw. „Dienstprogramm“; alle Fragen zu Gewalt, Sexualität, Glücksspiel usw. mit Nein |
| Zielgruppe | 13 Jahre und älter (nicht speziell für Kinder) |
| Datensicherheit | „Erhebt oder teilt deine App Nutzerdaten?“ → **Nein**. Der Standort wird nur auf dem Gerät verwendet, um die nächste Stadt vorzuschlagen, und verlässt das Gerät nicht. Die Store-Variante hat keine Internet-Berechtigung. |
| Behörden-App, Finanzfunktionen, Gesundheit, Nachrichten-App | jeweils Nein (der Zekat-Rechner ist ein reiner Taschenrechner) |
| Dienste im Vordergrund | Typ **Medienwiedergabe (mediaPlayback)**, Zweck: „Spielt zur Gebetszeit den Gebetsruf (Ezan) ab und zeigt dabei eine Benachrichtigung mit Stopp-Knopf.“ Google verlangt dazu einen Link zu einem kurzen Video (siehe unten). |
| Kategorie | Lifestyle |
| Kontaktdaten | deine E-Mail-Adresse (wird im Store angezeigt) |

**Video für „Dienste im Vordergrund“:** Bildschirmaufnahme am Handy starten, in der App
*Erinnerung → Ton: Ezan → Benachrichtigung testen* tippen, App verlassen, zeigen, dass der Ezan weiterläuft
und die Benachrichtigung den Knopf „Stoppen“ hat, dann stoppen. Das Video z. B. als nicht gelistetes
YouTube-Video hochladen und den Link eintragen.

**Datenschutzerklärung:** In `store/datenschutz.md` steht an drei Stellen `[KONTAKT-E-MAIL EINTRAGEN]`.
Dort deine E-Mail-Adresse einsetzen (direkt auf GitHub über den Stift bearbeiten).

## 6. Unterschiede der Store-Variante zur Test-APK

- Kein „Update aus der App“ (Updates kommen über Google Play), keine Internet-Berechtigung.
- Pünktliche Erinnerungen: Auf neueren Android-Versionen muss der Nutzer einmal
  **„Wecker und Erinnerungen“** erlauben; die App weist unter *Erinnerung* darauf hin. Ohne diese
  Erlaubnis kommen Erinnerungen einige Minuten ungenau und der Ezan erklingt als normaler
  Benachrichtigungston. (Die Berechtigung `USE_EXACT_ALARM`, die das ohne Nachfrage erlaubt, behält
  Google Wecker- und Kalender-Apps vor; ob eine Gebetszeiten-App darunter fällt, entscheidet Google
  im Einzelfall. Die Test-APK nutzt sie, die Store-Variante vorsichtshalber nicht.)
- Ziel-API 36 (Pflicht für neue Apps seit 31. August 2026). Auf Android 15 und neuer zeichnet die App
  deshalb bis unter die Systemleisten; das ist eingebaut, aber **noch nicht auf einem echten Gerät
  geprüft** – bitte vor dem Upload `Gebetszeiten-Store-Test.apk` einmal ausprobieren.

## 7. Vor dem ersten Upload ausprobieren

- Ezan zur Gebetszeit, Stopp-Knopf, eigene Ezan-Datei, Dauer-Anzeige, Widget
- Standort-Knopf in der Stadtauswahl, „Moscheen in der Nähe“
- Helles Design und große Schrift auf allen Seiten
- Koran: Sure öffnen, Lesezeichen setzen, „Weiterlesen“
