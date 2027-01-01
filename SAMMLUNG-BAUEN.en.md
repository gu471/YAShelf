# Build your own collection

*[Deutsche Fassung](SAMMLUNG-BAUEN.md)*

The core (scanning, list, search, editing, tags, covers, storage, sync) knows nothing about books. It follows a description.
Example: `sammlung/buecher/Buecher.kt`. Smallest example: `Brettspiele` (board games) in `AndereSammlungTest.kt`, about 6 lines.

## Four steps
1. **Folder** `app/gemeinsam/src/commonMain/kotlin/de/gu471/yashelf/sammlung/<name>/` with an `object … : Sammlung("key", "singular", "plural")`.
2. **Required:** `felder` (fields), `nummer` (the field for the barcode) and `nummerLesen` (which barcodes belong here?).
3. **Register:** one line in `SAMMLUNGEN` (`Sammlung.kt`).
4. **Data source** (optional): a class that implements `Datenquelle` and one line in `Datenquellen.kt`, plus `ausDemNetz = true`.

## Optional
| Declaration | Effect |
|---|---|
| `zustand` | button and filter such as "read / unread" |
| `personen` | clickable authors, artists … |
| `Feld.REIHE` and `Feld.BAND` in `felder` | series page, previous and next volume, missing volumes |
| `Feld.GENRES` in `felder`, `genres` | genre selection and default list |
| `Feld.TEXTFOTO` in `felder` | photograph and recognise the description |
| `werkFelder`, plus `ausgaben` in the data source | "Find another edition" and adding without a number: fields that are the same in every edition |
| `nummerAusText`, `nummerImText` | read a printed number with the camera |
| `sortierungen`, `texte` | more sort orders, nicer labels; all texts in German inside `tr("…")`, the translation in `sprachen/Englisch.kt` |

The overview "What is missing" checks title, people, cover, description and genres, as far as the collection has these fields.

## Rules
- The keys (`schluessel`) of collections and fields are stored in the files: **never change them**, or existing entries become invisible.
- The type of a field (`Art`) determines input, validation, display and sorting. A new field is one line.
- Barcodes: 978/979 are ISBNs. Everything else is a general product code (EAN); it does not reveal what kind of product it is.
- Every collection needs a test like `AndereSammlungTest`.

## Still missing
- A switch between collections in the user interface. Only books are registered; the app shows the first entry of `SAMMLUNGEN`.
- The photo guide still says "Buch" (book) everywhere.
