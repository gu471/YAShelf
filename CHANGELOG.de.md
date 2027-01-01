# Änderungen

*[English version](CHANGELOG.en.md)*

Was sich für Nutzer ändert, das Neueste zuerst. Kleinigkeiten stehen nur in den Commits. Die Version steht in der App im Menü unter „Über YAShelf“.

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
