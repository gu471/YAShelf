# Eigene Sammlung bauen

*[English version](SAMMLUNG-BAUEN.en.md)*

Der Kern (Scannen, Liste, Suche, Bearbeiten, Tags, Cover, Speicher, Abgleich) kennt keine Bücher. Er richtet sich nach einer Beschreibung.
Muster: `sammlung/buecher/Buecher.kt`. Kleinstes Beispiel: `Brettspiele` in `AndereSammlungTest.kt` (rund 6 Zeilen).

## In vier Schritten
1. **Ordner** `app/gemeinsam/src/commonMain/kotlin/de/gu471/yashelf/sammlung/<name>/` mit einem `object … : Sammlung("schluessel", "Einzahl", "Mehrzahl")`.
2. **Pflicht:** `felder`, `nummer` (Feld für den Barcode) und `nummerLesen` (welche Barcodes gehören hierher?).
3. **Anmelden:** eine Zeile in `SAMMLUNGEN` (`Sammlung.kt`).
4. **Datenquelle** (freiwillig): Klasse mit `Datenquelle` und eine Zeile in `Datenquellen.kt`, dazu `ausDemNetz = true`.

## Freiwillig
| Angabe | bewirkt |
|---|---|
| `zustand` | Knopf und Filter wie „Gelesen / Ungelesen“ |
| `personen` | anklickbare Autoren, Interpreten … |
| `Feld.REIHE` und `Feld.BAND` in `felder` | Reihenseite, Band davor und danach, fehlende Bände |
| `Feld.GENRES` in `felder`, `genres` | Genre-Auswahl und Vorgabeliste |
| `Feld.TEXTFOTO` in `felder` | Beschreibung abfotografieren und erkennen |
| `werkFelder`, dazu `ausgaben` in der Datenquelle | „Andere Ausgabe suchen“ und Anlegen ohne Nummer: Felder, die in jeder Ausgabe gleich sind |
| `nummerAusText`, `nummerImText` | gedruckte Nummer mit der Kamera lesen |
| `sortierungen`, `texte` | weitere Sortierungen, schönere Beschriftungen; alle Texte auf Deutsch in `tr("…")`, die Übersetzung in `sprachen/Englisch.kt` |

Die Übersicht „Was fehlt“ prüft Titel, Personen, Cover, Beschreibung und Genres, soweit die Sammlung diese Felder hat.

## Regeln
- `schluessel` von Sammlung und Feldern stehen in den Dateien: **nie ändern**, sonst sind Eingaben unsichtbar.
- Die Art eines Feldes (`Art`) bestimmt Eingabe, Prüfung, Anzeige und Sortierung. Neues Feld = eine Zeile.
- Barcodes: 978/979 sind ISBN. Alles andere ist ein allgemeiner Warencode (EAN); er verrät nicht, um welche Ware es geht.
- Jede Sammlung braucht einen Test wie `AndereSammlungTest`.

## Fehlt noch
- Der Umschalter zwischen Sammlungen in der Oberfläche. Es ist nur „Bücher“ angemeldet, gezeigt wird die erste aus `SAMMLUNGEN`.
- Der Fotoablauf sagt noch überall „Buch“.
