# YAShelf

*[English version](README.md)*

**Y**et **A**nother **Shelf**, auf Deutsch etwa „noch ein Regal“: eine App für die eigene Büchersammlung, für **Android und Linux**.

**Zu finden auf [GitLab](https://gitlab.com/gu471/YAShelf) und [GitHub](https://github.com/gu471/YAShelf)**, beide immer auf demselben Stand. Fehler und Vorschläge am liebsten auf [GitLab](https://gitlab.com/gu471/YAShelf/-/issues), GitHub lese ich aber auch.

**Getestet nur mit Android und Linux.** Windows und iOS kann ich selbst nicht testen. Hier ist [Hilfe willkommen](#windows-und-ios-hilfe-gesucht).

![YAShelf auf dem Handy: die Liste, ein Buch und die dunkle Ansicht](images/phone-de.png)

*Die Bücher im Bild sind erfunden.*

## Was das Projekt soll

- **Wissen, was im Regal steht.** Barcode scannen, die App holt Titel, Autor und Reihe. Danach lässt sich alles suchen, sortieren und mit Tags ordnen.
- **Die Daten gehören dir.** Sie liegen als einfache Dateien auf deinen Geräten. Kein Konto, kein Server, keine Werbung.
- **Eine Grundlage für andere.** Bücher sind nur die erste Sammlung. Der Kern weiß nichts von Büchern, also lassen sich Musik, Filme oder Spiele ergänzen. Er scannt den üblichen Strichcode auf Waren (EAN-13). Jede Sammlung entscheidet, welche Nummern zu ihr gehören: bei Büchern die ISBN, also EAN mit 978 oder 979 am Anfang.

YAShelf ist ein privates Projekt, so wie es ist und ohne Support. Es ist weitgehend mit [Claude Code](https://claude.com/claude-code) geschrieben.

## Was es kann

- **Scannen:** einzeln, einen ganzen Stapel oder im Buchladen („Habe ich das schon?“)
- **Ohne Strichcode:** Die Kamera liest auch die gedruckte ISBN. Bücher ganz ohne ISBN legt man über Titel und Autor an, mit Treffern der Deutschen Nationalbibliothek oder von Hand
- **Ordnen:** Suche, Sortierung, Genres, Tags, gelesen oder ungelesen, Bewertung, Anmerkungen
- **Reihen:** Band davor und danach, fehlende Bände
- **Wunschliste:** Bücher vormerken, auch fehlende Bände einer Reihe. Der Scan im Buchladen erkennt sie wieder
- **Verleih:** eintragen, wer ein Buch seit wann hat, und alle verliehenen auf einen Blick sehen
- **Übersicht „Was fehlt“:** welche Angaben noch leer sind und ob schon danach gesucht wurde
- **Andere Ausgabe suchen:** Kennt keine Quelle die ISBN, sucht die App nach Titel und Autor und übernimmt, was in jeder Ausgabe gleich ist (Autor, Reihe, Band, Sprache)
- **Cover fotografieren:** Die App führt durch vier Fotos, zieht sie gerade und setzt sie zusammen. Das mildert Spiegelungen, klappt aber nicht immer. Harte Schatten und stark glänzende Umschläge bleiben schwierig.
- **Klappentext fotografieren:** Die Texterkennung läuft auf dem Rechner. Das Ergebnis sollte man gegenlesen.
- **Mehrere ändern:** vielen Büchern auf einmal einen Tag oder ein Genre geben oder sie auf gelesen setzen, ausgewählt per Scan oder Häkchen. So bekommt ein ganzes Regal in einem Zug den Tag „Regal 3“
- **Papierkorb:** Gelöschtes zurückholen, den letzten Import oder „Mehrere ändern“ zurücknehmen
- **CSV-Export:** alle Bücher als Tabelle für LibreOffice, Excel und andere, auch mit Wünschen und Verleih
- **CSV-Import:** eigene Tabellen und die von Goodreads, StoryGraph, Openreads und LibraryThing, mit Vorschau. Spaltennamen werden in 14 Sprachen erkannt, alles andere ordnet man selbst zu
- **Abgleichen:** Handy und Rechner über das USB-Kabel oder verschlüsselt im WLAN, mehrere Rechner über ein beliebiges Programm zum Ordnerabgleich

## Technische Daten

**Handy**
- Android 11 oder neuer
- 64-Bit-ARM-Prozessor (arm64-v8a)
- Kamera zum Scannen

**Rechner**
- Linux auf x86-64, entwickelt unter Ubuntu 26.04
- Java 21
- für die Texterkennung: Tesseract mit deutschem Sprachpaket (bei englischer Oberfläche mit englischem). Die Handy-App übernimmt beim Bauen beide Sprachpakete von diesem Rechner (anderer Ort: `YASHELF_TESSDATA`); fehlt das englische, entsteht sie ohne Textkamera
- für den Abgleich über das Kabel: `adb` aus dem Android-SDK

**Programm**
- Kotlin Multiplatform mit Compose, eine gemeinsame Oberfläche für Handy und Rechner
- Alles rechnet auf dem Prozessor. Eine Grafikkarte ist nirgends nötig.
- Die Oberfläche ist deutsch oder englisch, je nach Sprache des Geräts oder im Menü unter „Sprache“ gewählt. Für alle anderen Sprachen und überall, wo eine Übersetzung fehlt, erscheint sie auf Englisch. Übersetzungen sind willkommen, siehe [Mitmachen](CONTRIBUTING.de.md).
- Quelltext, Kommentare und die Meldungen der Skripte sind englisch

## Windows und iOS: Hilfe gesucht

| System | Stand |
|---|---|
| Android | getestet, auf einem Handy |
| Linux | getestet, unter Ubuntu |
| Windows | **offen**, nie ausprobiert |
| iOS | **offen**, nie ausprobiert |

Für Windows und iOS fehlen mir die Geräte. Ich kann dafür weder etwas bauen noch prüfen, ob ein Beitrag läuft. Wer eines der Systeme nutzt, darf die Lücke gern schließen. Was dafür nötig wäre, steht unter [Mitmachen](CONTRIBUTING.de.md#windows-und-ios).

## Herunterladen

Fertige Programme liegen bei den [Veröffentlichungen auf GitLab](https://gitlab.com/gu471/YAShelf/-/releases), dieselben Dateien auch [auf GitHub](https://github.com/gu471/YAShelf/releases).

**Handy:** `YAShelf-….apk` herunterladen und öffnen. Android fragt beim ersten Mal, ob Apps aus dieser Quelle erlaubt sind.

**Ubuntu und Debian:** `yashelf_…_amd64.deb` herunterladen, dann im Ordner mit der Datei:

```
sudo apt install ./yashelf_*_amd64.deb
```

Java und die Texterkennung kommen dabei mit.

**Andere Linux-Systeme:** `YAShelf-…-linux-x64.tar.gz` entpacken, `README.txt` lesen. Java 21 oder neuer muss vorhanden sein.

**Prüfen, ob alles heil angekommen ist:** `SHA256SUMS` dazu herunterladen, dann:

```
sha256sum --ignore-missing -c SHA256SUMS
```

**Beim ersten Start** fragt die App am Rechner, wo die Bücher liegen sollen, und auf beiden Geräten, ob sie nach Updates suchen darf. Beides lässt sich später im Menü ändern.

**Aktualisieren:** Mit Erlaubnis sucht die App höchstens einmal am Tag nach einer neuen Version. Ohne Erlaubnis sucht sie nie. Die Daten bleiben bei jedem Update erhalten. Version 0.4.0 ändert das Datenformat: Vor dem Wechsel von einer älteren die [Änderungen](CHANGELOG.de.md) lesen.
- **Handy:** lädt und installiert selbst, auf Wunsch automatisch beim Verlassen der App. Beim ersten Mal fragt Android um Erlaubnis, unter Android 11 jedes Mal.
- **`.tar.gz`:** ersetzt sich beim nächsten Start selbst. Die vorige Version bleibt im Unterordner `old`.
- **`.deb`:** lädt das neue Paket und zeigt den Befehl zum Installieren.
- **Selbst gebaut:** keine Updates.

Jedes Update ist unterschrieben, und die App prüft das vor dem Installieren. Welche Version läuft, steht im Menü unter „Über YAShelf“.

Wer die Handy-App bisher selbst gebaut hat, muss sie einmal löschen, weil die Signatur eine andere ist. **Vorher abgleichen**, sonst sind die Daten auf dem Handy weg.

## Selbst bauen

### 1. Voraussetzungen

- JDK 21, unter Ubuntu:

```
sudo apt install openjdk-21-jdk
```

- Android-SDK in `~/Android/sdk` mit Plattform 37.2 und den Platform-Tools
- wer Klappentexte fotografieren will:

```
sudo apt install tesseract-ocr tesseract-ocr-deu
```

### 2. Ausprobieren

Alle Tests laufen lassen, dann das Programm mit einem leeren Testbestand starten:

```
bash build
bash build :desktop:run
```

### 3. Auf dem Rechner einrichten

Den aktuellen Stand testen und als eigene Fassung festhalten, danach Menüeinträge anlegen:

```
bash build release
bash setup.sh
```

### 4. Aufs Handy bringen

Am Handy USB-Debugging einschalten, Kabel anstecken, dann:

```
bash build install
```

Fertige Pakete wie oben (APK, `.deb`, `.tar.gz`) baut `bash build packages`, mit eigenem Signaturschlüssel. Die Version steht in der Datei `VERSION`.

**Wichtig:** Ohne eigenen Signaturschlüssel nimmt der Bau den Debug-Schlüssel dieses Rechners. Eine Fassung von einem anderen Rechner lässt sich dann nicht darüber installieren. Man müsste die App erst löschen, und damit auch die Daten auf dem Handy.

### 5. Einstellungen

Alles freiwillig, als Umgebungsvariablen:

- `YASHELF_DATA`: Ordner für Bücher und Cover, geht der Wahl in der App vor. Vorgabe: `~/.local/share/yashelf/data`
- `YASHELF_DEVICE`: kurzer Name dieses Rechners in den Dateien. Vorgabe: Rechnername. Später nicht mehr ändern.
- `YASHELF_CACHE`: Bauergebnisse und Testdaten. Vorgabe: `~/.cache/yashelf`
- `YASHELF_SIGNING_FILE`, `YASHELF_SIGNING_ALIAS`, `YASHELF_SIGNING_PASSWORD`: eigener Signaturschlüssel (PKCS12)
- `YASHELF_PHONE`: Suchmuster für `adb devices -l`, wenn mehrere Geräte angeschlossen sind
- `JAVA_HOME`, `ANDROID_HOME`, `ADB_VENDOR_KEYS`: wie üblich

## Benutzen

1. **Bücher aufnehmen:** im Menü (☰) „Bücher aufnehmen“. Am Handy einen Barcode nach dem anderen vor die Kamera halten, am Rechner die ISBN eintippen. Mit „Wunsch“ landet alles auf der Wunschliste.
   - Kein Strichcode: unter dem Kamerabild auf „Gedruckte ISBN“ umschalten.
   - ISBN später gefunden: auf der Seite des Buchs „ISBN nachtragen“. Steht dasselbe Buch mit und ohne ISBN da, bietet die App „Zusammenführen“ an.
   - Gar keine ISBN: „Bücher aufnehmen“, „Eintippen“, dann „Ohne ISBN“. Die Kamera liest Titel und Autor am besten von der Titelseite innen, verzierte Schrift auf dem Cover oft nicht.
2. **Lücken schließen:** „Was fehlt“ zeigt, was die Suche nicht gefunden hat. Kennt keine Quelle die ISBN, hilft beim Buch „Andere Ausgabe suchen“. Den Rest trägt man von Hand ein oder fotografiert ihn.
3. **Abgleichen:** Handy anstecken, am Rechner „Handy abgleichen“.
   - Ohne Kabel: einmal koppeln (am Rechner „WLAN einrichten“, „Handy koppeln“; am Handy im Menü „WLAN einrichten“, „Rechner koppeln“ und den Code scannen). Danach genügt es, YAShelf am Handy offen zu haben. Beide müssen im selben WLAN sein; Gastnetze trennen Geräte oft voneinander.
4. **Sichern:** Den Datenordner regelmäßig kopieren. Darin steckt alles.

## Netz, Datenschutz und Rechte

- Beim Nachschlagen schickt die App die **ISBN** an die Deutsche Nationalbibliothek, an Open Library und an K10plus. Bei „Andere Ausgabe suchen“ und „Ohne ISBN“ gehen der eingetippte **Titel und Autor** an die Deutsche Nationalbibliothek. Mehr verlässt deine Geräte nicht, und an den Autor geht nichts.
- **Updates:** Nur wenn du es erlaubst, fragt die App bei GitLab nach einer neuen Version. Dabei überträgt sie nichts über dich oder deine Bücher, GitLab sieht aber wie jede Webseite die Internetadresse.
- Namen beim Verleih bleiben auch nach der Rückgabe in den Datendateien stehen, weil die App dort nur anhängt. Ein Vorname oder Kürzel genügt.
- Der Abgleich im WLAN läuft direkt zwischen Handy und Rechner, verschlüsselt mit TLS 1.3 und nur zwischen gekoppelten Geräten. Solange die App am Handy offen und gekoppelt ist, ist im WLAN sichtbar, dass dort YAShelf läuft, aber nicht, was darin steht.
- **Titeldaten** der Nationalbibliothek und von K10plus sind frei (CC0).
- **Cover und Klappentexte sind es nicht.** Die Rechte liegen bei den Verlagen. Bitte nur für die eigene Sammlung nutzen und nicht veröffentlichen. Die App weist beim ersten Start darauf hin.

## Mehr lesen

- [Änderungen](CHANGELOG.de.md)
- [Mitmachen](CONTRIBUTING.de.md)
- [Eigene Sammlung bauen](BUILD-A-COLLECTION.de.md)
- [Fotos testen und verbessern](PHOTOTEST.de.md): eine zweite App zum Ausprobieren und Messen
- [Technik und Erfahrungen](INTERNALS.de.md)
- [Datenquellen, auch für andere Sprachen](DATA-SOURCES.de.md)

## Lizenz

[GPL-3.0](LICENSE), Copyright (C) 2026 gu471. Der Gradle-Wrapper (`app/gradlew`, `app/gradle/wrapper/`) steht unter der Apache-Lizenz 2.0.
