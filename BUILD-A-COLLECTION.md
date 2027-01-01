# Build your own collection

*[Deutsche Fassung](BUILD-A-COLLECTION.de.md)*

The core (scanning, list, search, editing, tags, covers, storage, sync) knows nothing about books. It follows a description.
Example: `collection/books/Books.kt`. Smallest example: `BoardGames` in `OtherCollectionTypeTest.kt`, about 6 lines.

## Four steps
1. **Folder** `app/core/src/commonMain/kotlin/de/gu471/yashelf/collection/<name>/` with an `object … : CollectionType("key", "singular", "plural")`.
2. **Required:** `fields`, `number` (the field for the barcode) and `parseNumber` (which barcodes belong here?).
3. **Register:** one line in `COLLECTIONS` (`CollectionType.kt`).
4. **Data source** (optional): a class that implements `DataSource` and one line in `DataSources.kt`, plus `fromNetwork = true`.

## Optional
| Declaration | Effect |
|---|---|
| `statusFlag` | button and filter such as "read / unread" |
| `peopleField` | clickable authors, artists … |
| `Field.SERIES` and `Field.VOLUME` in `fields` | series page, previous and next volume, missing volumes |
| `Field.GENRES` in `fields`, `genres` | genre selection and default list |
| `Field.TEXT_PHOTO` in `fields` | photograph and recognise the description |
| `workFields`, plus `editions` in the data source | "Find another edition" and adding without a number: fields that are the same in every edition |
| `numberFromText`, `numberInText` | read a printed number with the camera |
| `sortings`, `texts` | more sort orders, nicer labels; all texts in English inside `tr("…")`, the translation in `languages/German.kt` |

The overview "What is missing" checks title, people, cover, description and genres, as far as the collection has these fields.

## Rules
- The keys (`key`) of collections and fields are stored in the files: **never change them**, or existing entries become invisible.
- The type of a field (`Kind`) determines input, validation, display and sorting. A new field is one line.
- Barcodes: 978/979 are ISBNs. Everything else is a general product code (EAN); it does not reveal what kind of product it is.
- Every collection needs a test like `OtherCollectionTypeTest`.

## Still missing
- A switch between collections in the user interface. Only books are registered; the app shows the first entry of `COLLECTIONS`.
- The photo guide still says "book" everywhere.
