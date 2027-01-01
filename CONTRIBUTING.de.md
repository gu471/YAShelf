# Mitmachen

*[English version](CONTRIBUTING.md)*

## Wohin damit?

- **Fehler, Ideen und Beiträge** am besten auf [GitLab](https://gitlab.com/gu471/YAShelf). Dort läuft alles zusammen.
- **[GitHub](https://github.com/gu471/YAShelf)** hat denselben Stand. Wer lieber dort arbeitet, kann sich auch dort melden, ich lese beides.

## Womit anfangen?

- **Guter Einstieg:** eine neue Sammlung (Musik, Filme, Spiele …), siehe [Eigene Sammlung bauen](BUILD-A-COLLECTION.de.md), oder eine Datenquelle für eine andere Sprache, siehe [Datenquellen](DATA-SOURCES.de.md).
- **Fotos verbessern:** Mit der Test-App aufnehmen und messen, siehe [Fotos testen und verbessern](PHOTOTEST.de.md). Am Rechner gern mit Grafikkarte. Am Handy muss es einfach bleiben und ohne Grafikkarte laufen.
- **Übersetzen:** Übersetzungen sind willkommen. Eine Sprache ist eine Datei:
  1. `app/core/src/commonMain/kotlin/de/gu471/yashelf/languages/German.kt` kopieren und die rechte Seite übersetzen. Links steht der englische Text aus dem Quelltext. Hinter „English“ steht der Name der neuen Sprache, so erscheint sie in der Auswahl. `{0}` ist ein Platzhalter, `{0:lower}` schreibt ihn klein. Spaltennamen für den CSV-Import stehen daneben in `Columns.kt`, auch für Sprachen ohne Übersetzung; Korrekturen von Muttersprachlern sind willkommen.
  2. In `Language.kt` eine Zeile mit dem Sprachkürzel ergänzen, zum Beispiel `"fr" to FRENCH`.
  3. Mit `YASHELF_LANGUAGE=fr` am Rechner ansehen. Ein Test meldet vergessene Texte.

## Regeln

- **Neue Texte** in der Oberfläche stehen englisch in `tr("…")` und brauchen eine deutsche Übersetzung in `languages/German.kt`. Fehlt eine Übersetzung, erscheint der englische Text.
- **Tests:** `bash build` muss fehlerfrei durchlaufen. Jede Sammlung und jede Datenquelle braucht einen eigenen Test. GitLab lässt die Tests bei jedem Merge Request laufen, der etwas in `app/` ändert. Die Handy-App baut es nicht, dafür bei Änderungen daran bitte auch `bash build apk` ausführen.
- **Nicht ins Repo:** echte Titelbilder, Klappentexte, persönliche Listen, Schlüssel. In Tests nur erfundene Bücher.
- **Schlüssel von Feldern und Sammlungen nie ändern.** Sonst werden vorhandene Eingaben unsichtbar.
- **Sprache:** Code, Kommentare, Commits und Issues sind englisch (Issues auf Deutsch sind auch willkommen). Die Doku gibt es auf Englisch und Deutsch; ändert sie sich, bitte beide anpassen.
- **Änderungen**, die Nutzer bemerken, kommen mit einer Zeile in `CHANGELOG.de.md` und `CHANGELOG.md`.

## Windows und iOS

Beides ist offen. Ich habe dafür keine Geräte und kann Beiträge **nicht selbst testen**. Schreib deshalb bitte dazu, womit du getestet hast. Am besten kümmert sich jemand dauerhaft um das System.

Was nach dem Quelltext zu tun wäre, ausprobiert ist davon nichts:

- **Windows:** Die Rechner-Fassung läuft auf Java, der Kern sollte sich also mitnehmen lassen. Die Skripte (`build`, `start`, `setup.sh`) sind für die Linux-Shell geschrieben. Speicherorte, Gerätename und der Pfad zu `adb` sind auf Linux ausgelegt.
- **iOS:** Dafür braucht es einen Mac. Oberfläche und Kern liegen im gemeinsamen Teil. Neu zu schreiben sind Speicher, Netz, Kamera, Barcode-Scan und der Abgleich.

Android und Linux müssen dabei weiter laufen.

## Lizenz der Beiträge

YAShelf erscheint unter GPL-3.0. Beiträge kommen unter der **MIT-Lizenz** herein. So kann das Projekt später auch unter einer freieren Lizenz erscheinen.

Schreib dazu in deinen Vorschlag: „Mein Beitrag steht unter der MIT-Lizenz.“ Reiche nur ein, was du selbst weitergeben darfst.
