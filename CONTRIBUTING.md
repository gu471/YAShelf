# Mitmachen

*[English version](CONTRIBUTING.en.md)*

- **Guter Einstieg:** eine neue Sammlung (Musik, Filme, Spiele …), siehe [Eigene Sammlung bauen](SAMMLUNG-BAUEN.md), oder eine Datenquelle für eine andere Sprache, siehe [Datenquellen](DATENQUELLEN.md).
- **Fotos verbessern:** Mit der Test-App aufnehmen und messen, siehe [Fotos testen und verbessern](FOTOTEST.md). Am Rechner gern mit Grafikkarte. Am Handy muss es einfach bleiben und ohne Grafikkarte laufen.
- **Übersetzen:** Übersetzungen sind willkommen. Eine Sprache ist eine Datei:
  1. `app/gemeinsam/src/commonMain/kotlin/de/gu471/yashelf/sprachen/Englisch.kt` kopieren und die rechte Seite übersetzen. `{0}` ist ein Platzhalter, `{0:klein}` schreibt ihn klein.
  2. In `Sprache.kt` eine Zeile mit dem Sprachkürzel ergänzen, zum Beispiel `"fr" to FRANZOESISCH`.
  3. Mit `YASHELF_SPRACHE=fr` am Rechner ansehen. Ein Test meldet vergessene Texte.
- **Neue Texte** in der Oberfläche stehen deutsch in `tr("…")` und brauchen eine englische Übersetzung.
- **Tests:** `bash bau` muss fehlerfrei durchlaufen. Jede Sammlung und jede Datenquelle braucht einen eigenen Test.
- **Nicht ins Repo:** echte Titelbilder, Klappentexte, persönliche Listen, Schlüssel. In Tests nur erfundene Bücher.
- **Schlüssel von Feldern und Sammlungen nie ändern.** Sonst werden vorhandene Eingaben unsichtbar.
- **Sprache:** Bezeichner und Kommentare sind deutsch. Beiträge auf Englisch sind trotzdem willkommen. Ändert sich die Doku, bitte beide Sprachen anpassen.

## Lizenz der Beiträge

YAShelf erscheint unter GPL-3.0. Beiträge kommen unter der **MIT-Lizenz** herein. So kann das Projekt später auch unter einer freieren Lizenz erscheinen.

Schreib dazu in deinen Vorschlag: „Mein Beitrag steht unter der MIT-Lizenz.“ Reiche nur ein, was du selbst weitergeben darfst.
