# YAShelf

**Y**et **A**nother **Shelf**: an app for your own book collection, for Android and Linux. Scan a barcode, get title, authors and series, then search, sort and tag.
Your data stays in plain files on your devices. Books are the first collection; the core knows nothing about books, so other collections (music, films, games …) can be added.

**The user interface, the code and the documentation are in German.** Deutsch: siehe unten.

## Status
A private project, provided as is, without support. Feel free to use it as a starting point for something better. Largely written with [Claude Code](https://claude.com/claude-code).
There are no ready-made downloads, only source code. Keep backups of your data.

## Features
- Scan single books or a whole pile; "do I already own this?" mode for the bookshop
- Search, sort, filter; genres, tags, series with missing volumes; read / unread, notes, rating
- Cover photo from four pictures: straightened, reflections removed. Blurb from a photo with text recognition (Tesseract, on the PC)
- Overview of missing details, looked up again only when you ask for it
- Sync between phone and PC over USB (adb); between PCs with any file sync tool

## Build
Requires Linux x86-64, JDK 21 and the Android SDK (platform 37.2, platform-tools). Optional: `tesseract-ocr-deu`. The phone needs Android 11 or later and an arm64 processor.
```
bash bau                  # all tests
bash bau :desktop:run     # Linux app with test data
bash bau freigeben        # freeze the committed state as your own version
bash einrichten.sh        # menu entries
bash bau installieren     # build the phone app and install it over USB
```
| Variable | Meaning (all optional) |
|---|---|
| `YASHELF_DATEN` | data folder on the PC, default `~/.local/share/yashelf/daten` |
| `YASHELF_GERAET` | short name of this PC in the data files, default: host name. Do not change it later |
| `YASHELF_CACHE` | build output and test data, default `~/.cache/yashelf` |
| `YASHELF_SIGNATUR_DATEI`, `_ALIAS`, `_PW` | your own signing key (PKCS12). Without it, the debug key of this PC is used: fine for trying out, but updates from another PC then require uninstalling, which deletes the data on the phone |
| `YASHELF_HANDY` | search pattern for `adb devices -l` if several devices are connected |
| `JAVA_HOME`, `ANDROID_HOME`, `ADB_VENDOR_KEYS` | as usual |

## Online services and privacy
The app sends the ISBN of a book to the German National Library (DNB) and Open Library when it looks up details. Nothing else leaves your devices, and nothing is sent to the author.
Title data of the DNB is CC0. **Covers and blurbs are not:** the rights belong to the publishers. Keep them for yourself and do not publish them.

## Documentation (German)
- [`SAMMLUNG-BAUEN.md`](SAMMLUNG-BAUEN.md): add your own collection
- [`TECHNIK.md`](TECHNIK.md): structure, tools, data sources, lessons learned
- [`CONTRIBUTING.md`](CONTRIBUTING.md): how to contribute

## License
[GPL-3.0](LICENSE), Copyright (C) 2026 gu471. The Gradle wrapper (`app/gradlew`, `app/gradle/wrapper/`) is under the Apache License 2.0.

---

## Auf Deutsch
Eine App für die eigene Büchersammlung, für Android und Linux: Barcode scannen, Angaben holen, suchen, sortieren, abgleichen. Privates Projekt, so wie es ist, ohne Support.
Nimm es gern als Grundlage. Befehle und Einstellungen stehen oben, der Rest in den verlinkten Dateien.
