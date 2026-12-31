# Technik und Erfahrungen

Für alle, die an der App mitbauen. Sammlungen: `SAMMLUNG-BAUEN.md`. Befehle gelten im Ordner des Projekts.

## Aufbau
| Teil | Inhalt |
|---|---|
| `app/gemeinsam` | Kern: Daten, Suche, Speicher, Fotos auswerten; Sammlungen unter `sammlung/` |
| `app/oberflaeche` | Oberfläche für alle Geräte (Compose Multiplatform) |
| `app/android` | Kamera, Scannen (CameraX, zxing-cpp, nur EAN-13), Fotoablauf |
| `app/desktop` | Linux-Programm, Abgleich mit dem Handy über adb, Texterkennung (Tesseract), Messwerkzeuge |

## Bauen, testen, ansehen
- `./bau` = alle Tests. `bash bau --console=plain` ohne Aufgabe startet **keine** Tests.
- `./bau :desktop:run` = Programm mit Testdaten (`~/.cache/yashelf/entwicklung`). Echte Daten nur mit `-Dyashelf.betrieb=ja`.
- Werkzeuge: `./bau :desktop:werkzeug -Pangaben="--bild|<ordner>"`, Angaben mit `|` getrennt:

| Werkzeug | zeigt |
|---|---|
| `--bild` | jede Seite als PNG, Rechner- und Handygröße |
| `--abzug` | alles, was die App aus einer Datenkopie macht, als Text: vor und nach einem Umbau vergleichen |
| `--eckenprobe`, `--spiegelprobe` | Fotoauswertung an gemalten Bildern aus Titelbildern |
| `--sucherprobe`, `--rahmenprobe`, `--ganzprobe`, `--zusammenprobe` | Fotoauswertung an echten Aufnahmen (`wahr.tsv` = richtige Ecken) |
| `--gewichte`, `--warum` | Gewichte der Eckensuche suchen, eine Entscheidung erklären |
| `--textprobe`, `--texterkennen` | Texterkennung an gemalten und echten Rückseiten |
| `--genreprobe` | Genre-Regeln an gespeicherten Antworten |

- Sucher aufzeichnen: leere Datei `debug-an` im App-Ordner auf dem Handy anlegen, Fotoansicht öffnen. Fotos und `ablauf.tsv` liegen in `debug/<zeit>/`. Danach beides löschen.
- Eigene Aufnahmen mitprüfen: `YASHELF_AUFNAHMEN=<ordner>` mit JPGs und `ecken.tsv` (Aufbau: `SucherbilderTest.kt`).
- Zeiten am Handy: `adb logcat -d -s yashelf`.

## Speicher und Abgleich
- Gespeichert wird je Eingabe eine Zeile: Kennung, Feld, Wert, Zeit, Gerät, Nummer. Je Feld gewinnt die jüngste.
- Jedes Gerät schreibt nur eigene Paketdateien, die sich danach nie ändern. Deshalb gibt es beim Abgleich keine Konfliktkopien.
- Schlüssel von Feldern und Sammlungen nie ändern. Pakete anderer Geräte liest die App beim Start und nach dem Abgleich.
- Cover sind unveränderliche Dateien mit Prüfsumme im Namen. Ein zweites offenes Fenster beendet sich (Code 3), sonst gingen Eingaben verloren.

## Datenquellen
- **Nationalbibliothek (DNB):** Klappentext über MARC 856 „Inhaltstext“, Schlagworte in 653. Sie drosselt nach vielen Abfragen (HTTP 429, nach wenigen Minuten wieder frei).
  Deshalb: nur Fehlendes fragen, höchstens 2 gleichzeitig, nach der ersten Absage aufhören. Zum Probieren gespeicherte Antworten nehmen, nicht das Netz.
- **Open Library** füllt Lücken. Sie bittet um höchstens 1 Abfrage je Sekunde und 100 Titelbilder in 5 Minuten; `Netz.kt` hält den Abstand ein. Aus dem Netz werden nur leere Felder gefüllt, Eigenes nie überschrieben.
- Rechte an Titelbildern und Klappentexten gehören den Verlagen: nicht ins Repo.

## Fotos auswerten
- Ablauf: `Fotofuehrung` (vier Punkte) → `Eckensuche` je Foto → `Ausrichten` → `Zusammensetzen` (Spiegelungen ersetzen) → `Schatten`.
- Alle vier Fotos bewerten jeden Rahmen gemeinsam. Schatten und Lichtflecken wandern, der Buchrand nicht.
- 42 echte Durchgänge (7 Untergründe, 3 Bücher, ohne und mit Handylicht): 30 gut (Rahmen unter 3 % daneben), 7 brauchbar, 5 schlecht (über 10 %), alle 5 ohne Licht. Das Licht ist deshalb Vorgabe.
- **Bekannte Grenzen:** dunkles Buch neben hartem dunklem Schatten, Schatten des Handys bei Lampenlicht, stark spiegelnde Umschläge.
- Texterkennung liest in drei Aufbereitungen (`Beleuchtung`), die beste gewinnt.

## Fallstricke
- **Gemalte Probebilder reichen nicht.** Ihnen fehlten Schatten und falsche Ecken, deshalb blieben Fehler unbemerkt. Immer auch echte Aufnahmen rechnen.
- **Ein richtiger Rahmen ist noch kein gutes Bild.** Die Messung sieht Schatten auf dem Cover nicht; Ergebnisse ansehen.
- Titel, die mit dem Reihennamen beginnen, sortieren nach Bandnummer (`titelSchluessel`), sonst steht Band 1 hinter Band 3.
- adb „no permissions“ trotz richtiger Rechte: Es läuft ein alter adb-Dienst. Eigenen Dienst mit `ANDROID_ADB_SERVER_PORT=5038` nehmen und danach beenden.

## Ähnliche Projekte (Stand 30.12.2026, nur die Projektseiten gelesen)
Openreads (Flutter, GPL-2.0) · NeverTooManyBooks (Java, GPL-3.0) · Openshelf (Flutter, GPL-3.0, liest gedruckte ISBN) · Jelu (Kotlin, MIT, mit Server) · AndroidDocumentScanner (Kotlin, MIT, OpenCV).
