# Technik und Erfahrungen

*[English version](INTERNALS.md)*

Für alle, die an der App mitbauen. Sammlungen: `BUILD-A-COLLECTION.de.md`. Befehle gelten im Ordner des Projekts.

## Aufbau
| Teil | Inhalt |
|---|---|
| `app/core` | Kern: Daten, Suche, Speicher, Fotos auswerten; Sammlungen unter `collection/` |
| `app/ui` | Oberfläche für alle Geräte (Compose Multiplatform) |
| `app/android` | Kamera, Scannen (CameraX, zxing-cpp, nur EAN-13), Fotoablauf |
| `app/desktop` | Linux-Programm, Abgleich mit dem Handy über adb, Texterkennung (Tesseract), Messwerkzeuge |

## Bausteine und Versionen
- Kotlin 2.4.21, Compose Multiplatform 1.12.2, Android Gradle Plugin 9.5.3, Gradle 9.9.3, JDK 21
- Android: ab Version 11 (API 30), gebaut gegen API 37.2, nur arm64-v8a; CameraX 1.7.0, zxing-cpp 3.2.3, Tesseract4Android 4.9.0 (Apache-Lizenz, von JitPack)
- Rechner: Linux x86-64; Tesseract als eigenes Programm

## Bauen, testen, ansehen
- `bash build` = alle Tests. Mit Schaltern, aber ohne Aufgabe (`bash build --console=plain`) laufen **keine** Tests.
- `bash build :desktop:run` = Programm mit Testdaten (`~/.cache/yashelf/development`). Echte Daten nur mit `-Dyashelf.release=yes`.
- Werkzeuge: `bash build :desktop:tool -Parguments="--screenshots|<ordner>"`, Angaben mit `|` getrennt:

| Werkzeug | zeigt |
|---|---|
| `--screenshots` | jede Seite als PNG, Rechner- und Handygröße |
| `--demo` | Einzelbilder für die Scan-Animation im README, aus erfundenen Büchern im Testbestand |
| `--dump` | alles, was die App aus einer Datenkopie macht, als Text: vor und nach einem Umbau vergleichen |
| `--corner-benchmark`, `--glare-benchmark` | Fotoauswertung an gemalten Bildern aus Titelbildern |
| `--viewfinder-benchmark`, `--frame-benchmark`, `--stitch-all`, `--stitch-trial` | Fotoauswertung an echten Aufnahmen (`truth.tsv` = richtige Ecken) |
| `--search-weights`, `--explain-corners` | Gewichte der Eckensuche suchen, eine Entscheidung erklären |
| `--text-benchmark`, `--recognize-text` | Texterkennung an gemalten und echten Rückseiten |
| `--genre-check`, `--marc-check` | gespeicherte Antworten der Nationalbibliothek (Genres) und von K10plus einlesen |

- Sucher aufzeichnen: leere Datei `debug-on` im App-Ordner auf dem Handy anlegen, Fotoansicht öffnen. Fotos und `trace.tsv` liegen in `debug/<zeit>/`. Danach beides löschen.
- Eigene Aufnahmen mitprüfen: `YASHELF_RECORDINGS=<ordner>` mit JPGs und `corners.tsv` (Aufbau: `ViewfinderImagesTest.kt`).
- Zeiten am Handy: `adb logcat -d -s yashelf`.

## Veröffentlichen und Updates
- `VERSION` und beide Changelogs anpassen (Überschrift `## <Version> (<Datum>)`, die Punkte darunter zeigt die App als Neuigkeiten), committen, `bash build packages`.
- Veröffentlichung auf GitHub unter dem Tag `v<Version>`, mit **allen** Dateien aus dem Paketordner, nicht als Vorabversion (die findet die App nicht). GitLab bekommt nur Quelltext und Tag.
- Die App liest `…/releases/latest/download/latest.txt` und `latest.txt.sig`, die Dateien selbst unter `…/releases/download/v<Version>/`. Geprüft wird gegen `update-certificate.pem`. Wer YAShelf unter eigenem Namen verteilt, ersetzt dieses Zertifikat und die Adresse in `app/core/build.gradle.kts`.
- Updates gibt es nur in fertigen Programmen: am Rechner erkennbar an der Datei `PACKAGE`, am Handy an der Signatur.
- Ohne Veröffentlichung proben: zwei Pakete mit `YASHELF_TRIAL_VERSION=<Version> YASHELF_UPDATE_URL=http://127.0.0.1:<Anschluss>/r` bauen und die Dateien unter den Pfaden oben anbieten; am Handy dazu `adb reverse`. Java nimmt den Heimordner nicht aus `HOME`, für leere Testdaten `JAVA_TOOL_OPTIONS=-Duser.home=<ordner>` setzen.

## Speicher und Abgleich
- Gespeichert wird je Eingabe eine Zeile: Kennung (`id`), Feld (`field`), Wert (`value`), Zeit (`time`), Gerät (`device`), Nummer (`number`). Je Feld gewinnt die jüngste.
- Jedes Gerät schreibt nur eigene Paketdateien, die sich danach nie ändern. Deshalb gibt es beim Abgleich keine Konfliktkopien.
- Dateiname: `<gerät>-<erste Nummer>-<letzte Nummer>.jsonl`, je Zeile ein JSON-Objekt, die erste Zeile nennt die Fassung des Formats:

```
{"format":2,"note":"YAShelf: one input per line (item, field, value, time in ms, device, running number)"}
{"id":"isbn-9783551551672","field":"title","value":"Beispiel","time":1767139200000,"device":"pc","number":1}
```

- Format 2 hat englische Feldnamen. Daten in Format 1 (bis 0.3.0) lehnt die App ab und speichert nichts, bis sie mit `convert-format-1.py` umgewandelt sind; Apps, die nur Format 1 kennen, lehnen Format 2 ebenso ab.
- Vorgegebene Genres stehen englisch in den Dateien und werden nur für die Anzeige übersetzt; eigene bleiben, wie eingetippt.
- **WLAN** (`Wifi.kt`): Das Handy horcht auf Anschluss 48217, solange die App zu sehen und gekoppelt ist, und sagt sich per mDNS als `_yashelf._tcp` an. Der Rechner ruft an, bei ihm muss kein Anschluss offen sein. Er fragt von Anschluss 5353 aus, weil die Antwort dann an alle geht und übliche Firewalls sie durchlassen.
- Verschlüsselt wird mit TLS 1.3 aus Java und Android. Jedes Gerät hat ein eigenes, selbst unterschriebenes Zertifikat (`local/wifi-identity.p12`, nie abgleichen); geprüft wird nur der Fingerabdruck. Der QR-Code enthält den des Rechners und ein einmaliges Geheimnis, mit dem das Handy beweist, dass es den Code gesehen hat.
- Schlüssel von Feldern und Sammlungen nie ändern. Pakete anderer Geräte liest die App beim Start und nach dem Abgleich.
- Zurücknehmen (`Store.revert`): `last-change.tsv` merkt sich je Gerät nur die Nummern der letzten großen Änderung. Die alten Werte stehen noch in den Paketen und werden neu geschrieben; spätere Eingaben bleiben.
- Kennung: `isbn-…`, ohne ISBN `books-without-…` aus Titel und erstem Autor (`identifierWithoutNumber`). Dasselbe Buch wird so auf zwei Geräten eines. Die Rechnung nie ändern. „ISBN nachtragen“ und „Zusammenführen“ schreiben auf die Kennung mit ISBN und löschen die andere; was ein anderes Gerät vor dem Abgleich noch in die gelöschte schreibt, geht dabei verloren.
- Wünsche sind normale Einträge mit `wish` = „yes“. `Library.items` enthält sie nicht, `Library.all` schon: Zählen und Auflisten mit `items`, Kennung oder Nummer nachschlagen mit `all`. Fassungen vor dem 1.1.2027 zeigen sie wie Vorhandenes.
- Cover sind unveränderliche Dateien mit Prüfsumme im Namen. Ein zweites offenes Fenster beendet sich (Code 3), sonst gingen Eingaben verloren.

## Datenquellen
- **Nationalbibliothek (DNB):** Klappentext über MARC 856 „Inhaltstext“, Schlagworte in 653. Sie drosselt nach vielen Abfragen (HTTP 429, nach wenigen Minuten wieder frei).
  Deshalb: nur Fehlendes fragen, höchstens 2 gleichzeitig, nach der ersten Absage aufhören. Zum Probieren gespeicherte Antworten nehmen, nicht das Netz.
- **Open Library** füllt Lücken. Sie bittet um höchstens 1 Abfrage je Sekunde und 100 Titelbilder in 5 Minuten; `Network.kt` hält den Abstand ein. Aus dem Netz werden nur leere Felder gefüllt, Eigenes nie überschrieben.
- **K10plus** wird nur gefragt, wenn danach noch Titel, Autor, Verlag oder Seiten fehlen. Verlagsreihen übernimmt die App von dort nicht.
- Andere Sprachen und Länder: `DATA-SOURCES.de.md`.
- Rechte an Titelbildern und Klappentexten gehören den Verlagen: nicht ins Repo.

## Fotos auswerten
- Aufnehmen und messen mit der Test-App: `PHOTOTEST.de.md`. Am Handy gilt: einfach, ohne Grafikkarte, ohne Netz.
- Ablauf: `PhotoGuide` (vier Punkte) → `CornerSearch` je Foto → `ImageRegistration` und `Dewarp` → `Composer` (Spiegelungen ersetzen) → `Shadow`.
- Alle vier Fotos bewerten jeden Rahmen gemeinsam. Schatten und Lichtflecken wandern, der Buchrand nicht.
- 42 echte Durchgänge (7 Untergründe, 3 Bücher, ohne und mit Handylicht): 30 gut (Rahmen unter 3 % daneben), 7 brauchbar, 5 schlecht (über 10 %), alle 5 ohne Licht. Das Licht ist deshalb Vorgabe.
- **Bekannte Grenzen:** dunkles Buch neben hartem dunklem Schatten, Schatten des Handys bei Lampenlicht, stark spiegelnde Umschläge.
- **Titel vom Cover lesen geht schlecht:** An 46 Covern las Tesseract den Titel nur bei 15 bis 17 % vollständig, mit sechs Aufbereitungen zusammen bei 26 %. Deshalb bietet die Textkamera Zeilen zum Antippen an und empfiehlt die Titelseite innen.
- Texterkennung liest in drei Aufbereitungen (`Lighting`), die beste gewinnt.

## Fallstricke
- **Gemalte Probebilder reichen nicht.** Ihnen fehlten Schatten und falsche Ecken, deshalb blieben Fehler unbemerkt. Immer auch echte Aufnahmen rechnen.
- **Ein richtiger Rahmen ist noch kein gutes Bild.** Die Messung sieht Schatten auf dem Cover nicht; Ergebnisse ansehen.
- Titel, die mit dem Reihennamen beginnen, sortieren nach Bandnummer (`titleKey`), sonst steht Band 1 hinter Band 3.
- adb „no permissions“ trotz richtiger Rechte: Es läuft ein alter adb-Dienst. Eigenen Dienst mit `ANDROID_ADB_SERVER_PORT=5038` nehmen und danach beenden.

## Ähnliche Projekte (Stand 30.12.2026, nur die Projektseiten gelesen)
Openreads (Flutter, GPL-2.0) · NeverTooManyBooks (Java, GPL-3.0) · Openshelf (Flutter, GPL-3.0, liest gedruckte ISBN) · Jelu (Kotlin, MIT, mit Server) · AndroidDocumentScanner (Kotlin, MIT, OpenCV).

## Wortliste: alter Name → neuer Name
| Alt | Neu |
|---|---|
| `bau` | `build` |
| `bau freigeben` | `build release` |
| `bau installieren` | `build install` |
| `bau pakete` | `build packages` |
| `starten` | `start` |
| `entwickeln` | `develop` |
| `fototest` | `phototest` |
| `einrichten.sh` | `setup.sh` |
| `:desktop:freigabe -Pziel` | `:desktop:bundle -Ptarget` |
| `:desktop:werkzeug -Pangaben` | `:desktop:tool -Parguments` |
| `app/gemeinsam`, `app/oberflaeche` | `app/core`, `app/ui` |
| `sammlung/buecher/` | `collection/books/` |
| `sprachen/Englisch.kt` | `languages/German.kt` |
| `lizenzen/`, `symbole/` | `licenses/`, `icons/` |
| `daten/`, `lokal/` | `data/`, `local/` |
| `pakete/` | `packages/` |
| `YASHELF_DATEN` | `YASHELF_DATA` |
| `YASHELF_GERAET` | `YASHELF_DEVICE` |
| `YASHELF_HANDY` | `YASHELF_PHONE` |
| `YASHELF_AUFNAHMEN` | `YASHELF_RECORDINGS` |
| `YASHELF_SPRACHE` | `YASHELF_LANGUAGE` |
| `YASHELF_SIGNATUR_DATEI`, `_PW`, `_ALIAS` | `YASHELF_SIGNING_FILE`, `_PASSWORD`, `_ALIAS` |
| `YASHELF_PROBEVERSION` | `YASHELF_TRIAL_VERSION` |
| `YASHELF_UPDATE_ADRESSE` | `YASHELF_UPDATE_URL` |
| `YASHELF_STARTER` | `YASHELF_LAUNCHERS` |
| `Sammlung` | `CollectionType` |
| `SAMMLUNGEN` | `COLLECTIONS` |
| `Feld`, `Art` | `Field`, `Kind` |
| `Eintrag` | `Item` |
| `Bestand` | `Library` |
| `Speicher` | `Store` |
| `Datenquelle`, `Buchdaten` | `DataSource`, `BookData` |
| `Netz`, `Wlan` | `Network`, `Wifi` |
| `Sprache` | `Language` |
| `Fotofuehrung` | `PhotoGuide` |
| `Eckensuche` | `CornerSearch` |
| `Zusammensetzen` | `Composer` |
| `id` (Kennung) | `id` |
| `feld`, `wert`, `zeit` | `field`, `value`, `time` |
| `geraet`, `nummer` | `device`, `number` |
| `titel`, `untertitel` | `title`, `subtitle` |
| `autoren`, `verlag`, `seiten` | `authors`, `publisher`, `pages` |
| `reihe`, `band` | `series`, `volume` |
| `beschreibung`, `anmerkung` | `description`, `note` |
| `gelesen`, `bewertung` | `read`, `rating` |
| `wunsch`, `geloescht` | `wish`, `deleted` |
| `verliehenan`, `verliehenam` | `lentto`, `lentsince` |
| `ja` | `yes` |
| `aktuell.txt` | `latest.txt` |
| `wlan-ausweis.p12` | `wifi-identity.p12` |
