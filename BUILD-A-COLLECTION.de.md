# Eigene Sammlung bauen

*[English version](BUILD-A-COLLECTION.md)*

Der Kern (Scannen, Liste, Suche, Bearbeiten, Tags, Cover, Speicher, Abgleich) kennt keine Bücher. Er richtet sich nach einer Beschreibung.
Muster: `collection/books/Books.kt`. Kleinstes Beispiel: `BoardGames` (Brettspiele) in `OtherCollectionTypeTest.kt` (rund 6 Zeilen).

## In vier Schritten
1. **Ordner** `app/core/src/commonMain/kotlin/de/gu471/yashelf/collection/<name>/` mit einem `object … : CollectionType("key", "singular", "plural")`.
2. **Pflicht:** `fields`, `number` (Feld für den Barcode) und `parseNumber` (welche Barcodes gehören hierher?).
3. **Anmelden:** eine Zeile in `COLLECTIONS` (`CollectionType.kt`).
4. **Datenquelle** (freiwillig): Klasse mit `DataSource` und eine Zeile in `DataSources.kt`, dazu `fromNetwork = true`.

## Freiwillig
| Angabe | bewirkt |
|---|---|
| `statusFlag` | Knopf und Filter wie „Gelesen / Ungelesen“ |
| `peopleField` | anklickbare Autoren, Interpreten … |
| `Field.SERIES` und `Field.VOLUME` in `fields` | Reihenseite, Band davor und danach, fehlende Bände |
| `Field.GENRES` in `fields`, `genres` | Genre-Auswahl und Vorgabeliste |
| `Field.TEXT_PHOTO` in `fields` | Beschreibung abfotografieren und erkennen |
| `workFields`, dazu `editions` in der Datenquelle | „Andere Ausgabe suchen“ und Anlegen ohne Nummer: Felder, die in jeder Ausgabe gleich sind |
| `numberFromText`, `numberInText` | gedruckte Nummer mit der Kamera lesen |
| `sortings`, `texts` | weitere Sortierungen, schönere Beschriftungen; alle Texte auf Englisch in `tr("…")`, die Übersetzung in `languages/German.kt` |

Die Übersicht „Was fehlt“ prüft Titel, Personen, Cover, Beschreibung und Genres, soweit die Sammlung diese Felder hat.

## Regeln
- `key` von Sammlung und Feldern stehen in den Dateien: **nie ändern**, sonst sind Eingaben unsichtbar.
- Die Art eines Feldes (`Kind`) bestimmt Eingabe, Prüfung, Anzeige und Sortierung. Neues Feld = eine Zeile.
- Barcodes: 978/979 sind ISBN. Alles andere ist ein allgemeiner Warencode (EAN); er verrät nicht, um welche Ware es geht.
- Jede Sammlung braucht einen Test wie `OtherCollectionTypeTest`.

## Fehlt noch
- Der Umschalter zwischen Sammlungen in der Oberfläche. Es ist nur „Bücher“ angemeldet, gezeigt wird die erste aus `COLLECTIONS`.
- Der Fotoablauf sagt noch überall „Buch“.
