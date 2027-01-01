# Contributing

*[Deutsche Fassung](CONTRIBUTING.md)*

## Where to?

- **Bugs, ideas and contributions** are best placed on [GitLab](https://gitlab.com/gu471/YAShelf). Everything comes together there.
- **[GitHub](https://github.com/gu471/YAShelf)** has the same state. If you prefer working there, get in touch there, I read both.

## Where to start?

- **Good first steps:** a new collection (music, films, games …), see [Build your own collection](SAMMLUNG-BAUEN.en.md), or a data source for another language, see [Data sources](DATENQUELLEN.en.md).
- **Improve the photos:** record and measure with the test app, see [Test and improve the photos](FOTOTEST.en.md). You may use a GPU on the PC. On the phone it must stay simple and run without one.
- **Translating:** translations are welcome. A language is one file:
  1. Copy `app/gemeinsam/src/commonMain/kotlin/de/gu471/yashelf/sprachen/Englisch.kt` and translate the right-hand side. Translate "Deutsch" with the name of the new language, this is how it appears in the selection. `{0}` is a placeholder, `{0:klein}` puts it in lower case. Column names for the CSV import are next to it in `Spalten.kt`, also for languages without a translation; corrections by native speakers are welcome.
  2. Add a line with the language code to `Sprache.kt`, for example `"fr" to FRANZOESISCH`.
  3. Set `YASHELF_SPRACHE=fr` to view it on the PC. A test reports missing texts.

## Rules

- **New texts** in the user interface are written in German inside `tr("…")` and need an English translation.
- **Tests:** `bash bau` must pass without errors. Every collection and every data source needs its own test.
- **Keep out of the repo:** real covers, blurbs, personal lists, keys. Use invented books only in tests.
- **Never change the keys of fields or collections.** Existing entries would become invisible.
- **Language:** identifiers and comments are in German. Contributions in English are welcome all the same. If you change the documentation, please update both languages.
- **Changes** that users notice get a line in `CHANGELOG.md` and `CHANGELOG.en.md`.

## Windows and iOS

Both are open. I do not have the devices and **cannot test** contributions myself. Please say what you tested on. Ideally, someone looks after the system permanently.

This is what the code suggests needs doing; none of it has been tried:

- **Windows:** the PC version runs on Java, so the core should carry over. The scripts (`bau`, `starten`, `einrichten.sh`) are written for the Linux shell. Storage locations, device name and the path to `adb` are geared to Linux.
- **iOS:** this needs a Mac. The user interface and the core are in the shared part. Storage, network, camera, barcode scanning and syncing have to be written anew.

Android and Linux must keep working.

## License of contributions

YAShelf is published under GPL-3.0. Contributions are accepted under the **MIT License**. This allows the project to be published under a more permissive license later.

Please state in your pull request: "My contribution is licensed under the MIT License." Only submit what you are entitled to pass on.
