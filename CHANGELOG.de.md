# Änderungen

*[English version](CHANGELOG.md)*

Was sich für Nutzer ändert, das Neueste zuerst. Kleinigkeiten stehen nur in den Commits. Die Version steht in der App im Menü unter „Über YAShelf“.

## 0.4.0 (1. Januar 2027)

**Die erste Version mit fertigen Downloads.** Wer YAShelf neu installiert, kann den Rest dieses Abschnitts überspringen. Er betrifft nur, wer eine ältere Version selbst gebaut hat.

**Beim Aktualisieren beachten:** Diese Version liest die Daten älterer nicht. Zuerst alle Geräte mit der alten Version abgleichen und YAShelf überall schließen, dann den Bestand umwandeln und alle Geräte gemeinsam aktualisieren. Version 0.3.0 findet dieses Update nicht selbst: von Hand herunterladen oder bauen.

### Geändert
- **Das Projekt ist jetzt englisch:** Quelltext, Kommentare, Meldungen der Skripte und Dateinamen. Die App gibt es weiter auf Deutsch und Englisch.
- **Datenformat 2:** englische Feldnamen. Ältere Apps lehnen die neuen Daten ab, und diese Version die alten. Einen vorhandenen Bestand einmal mit `python3 convert-format-1.py OLD NEW` umwandeln, `OLD` ist der alte Datenordner, `NEW` ein Ordner, den es noch nicht gibt. Der alte Ordner wird nur gelesen. Mit `--local` werden auch die Einstellungen des Rechners umgewandelt; Einzelheiten stehen in der Hilfe des Skripts (ohne Angaben aufrufen).
- **Neue Vorgabeordner:** `~/.local/share/yashelf/data` für Bücher und Cover, `~/.local/share/yashelf/local` für die Einstellungen des Rechners.
- **Handy:** Es beginnt mit leerem Bestand und bekommt die Bücher beim ersten Abgleich zurück.
- **Abgleich per WLAN:** Handy neu koppeln.
- **Umbenannte Befehle:** `bau` heißt jetzt `build`, `starten` `start`, `entwickeln` `develop`, `fototest` `phototest`, `einrichten.sh` `setup.sh`; aus `bau freigeben`, `installieren` und `pakete` wird `build release`, `install` und `packages`. `bash setup.sh` einmal neu ausführen.
- **Umbenannte Umgebungsvariablen:** `YASHELF_DATEN` heißt jetzt `YASHELF_DATA`, `YASHELF_GERAET` `YASHELF_DEVICE`, `YASHELF_HANDY` `YASHELF_PHONE`, `YASHELF_AUFNAHMEN` `YASHELF_RECORDINGS`, `YASHELF_SPRACHE` `YASHELF_LANGUAGE`, `YASHELF_SIGNATUR_DATEI`, `_PW` und `_ALIAS` `YASHELF_SIGNING_FILE`, `_PASSWORD` und `_ALIAS`, `YASHELF_PROBEVERSION` `YASHELF_TRIAL_VERSION`, `YASHELF_UPDATE_ADRESSE` `YASHELF_UPDATE_URL`, `YASHELF_STARTER` `YASHELF_LAUNCHERS`.

## 0.3.0 (1. Januar 2027)

**Beim Aktualisieren beachten:** Alle Geräte gemeinsam auf den neuen Stand bringen. Ältere Fassungen zeigen Wünsche wie eigene Bücher. Vorhandene Daten bleiben, wie sie sind.

### Neu
- **Fertige Downloads:** APK fürs Handy, `.deb` und `.tar.gz` für Linux.
- **Erster Start:** Am Rechner lässt sich der Ordner für die Bücher wählen und später wechseln. Ist er nicht da, etwa weil ein Laufwerk fehlt, fragt die App nach.
- **Updates:** Auf Wunsch sucht die App nach neuen Versionen und installiert sie, auch automatisch. Ohne Erlaubnis passiert nichts.
- **Logo** neben dem Namen und als Fenstersymbol.
- **Über YAShelf:** Version und Lizenzen, im Menü ganz unten.
- **Wunschliste:** Bücher vormerken, auch fehlende Bände einer Reihe. „Im Laden prüfen“ erkennt sie wieder.
- **Verleih:** eintragen, wer ein Buch seit wann hat, mit eigener Ansicht für alles Verliehene.
- **Abgleich per WLAN:** einmal per QR-Code koppeln, danach ohne Kabel. Verschlüsselt mit TLS 1.3, nur zwischen gekoppelten Geräten.
- **Bücher ohne Strichcode:** Die Kamera liest die gedruckte ISBN. Ganz ohne ISBN geht es über Titel und Autor, am Handy auch mit der Kamera.
- **ISBN nachtragen** und **Zusammenführen**, wenn dasselbe Buch mit und ohne ISBN eingetragen ist.
- **Andere Ausgabe suchen:** Kennt keine Quelle die ISBN, hilft die Suche nach Titel und Autor.
- **Mehrere ändern:** Tag, Genre oder „Gelesen“ für viele Bücher auf einmal, ausgewählt per Scan oder Häkchen.
- **Mehrere Tags oder Genres filtern:** Bücher mit allen gewählten oder mit mindestens einem davon.
- **Tags und Genres verwalten:** umbenennen, zusammenlegen, löschen. Die App zeigt vorher, welche Bücher sie noch haben.
- **Wünsche scannen:** beim Aufnehmen zwischen „Habe ich“ und „Wunsch“ wählen.
- **Sprache wählen:** im Menü unter „Sprache (Language)“, für jedes Gerät einzeln.
- **Papierkorb:** Gelöschtes zurückholen, den letzten Import oder „Mehrere ändern“ zurücknehmen. Vorher steht da, was geändert wurde.
- **CSV-Export:** alle Bücher als Tabelle speichern.
- **CSV-Import** mit Vorschau, in der sich App und Tabelle vergleichen und einzelne Angaben verwerfen lassen: eigene Tabellen, Goodreads, StoryGraph, Openreads, LibraryThing und andere. Erkennt Spaltennamen in 14 Sprachen. Die Formate der anderen Apps sind nach deren Beschreibungen gebaut und noch nicht mit echten Dateien erprobt.

### Geändert
- **Menü:** Alles außer Suchen, Sortieren und Filtern liegt jetzt im Menü oben links (☰).
- **„Bücher aufnehmen“** ersetzt „Scannen“ und „Neues Buch“: Strichcode, gedruckte ISBN oder Eintippen auf einer Seite.
- Über dem Kamerabild steht, was mit dem Gescannten geschieht. Dort lässt sich auch das Handylicht einschalten.
- Am Linux-Rechner folgt die App der Einstellung für hell und dunkel.
- Reihennamen aus dem Netz werden vorhandenen Reihen zugeordnet, auch bei leicht anderer Schreibweise.
- Werbung im Untertitel („Roman - Das große Epos …“) wird nicht mehr übernommen.

## 31. Dezember 2026

Erste Veröffentlichung für Android und Linux:
- Bücher per Strichcode aufnehmen. Angaben, Klappentext und Cover kommen von der Deutschen Nationalbibliothek, Open Library und K10plus.
- Suchen, filtern, sortieren, Reihen mit fehlenden Bänden, „Im Laden prüfen“, „Was fehlt“
- Cover und Klappentexte fotografieren
- Abgleich zwischen Handy und Rechner über das USB-Kabel
- Oberfläche auf Deutsch und Englisch
