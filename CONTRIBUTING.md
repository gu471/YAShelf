# Contributing

*[Deutsche Fassung](CONTRIBUTING.de.md)*

## Where to?

- **Bugs, ideas and contributions** are best placed on [GitLab](https://gitlab.com/gu471/YAShelf). Everything comes together there.
- **[GitHub](https://github.com/gu471/YAShelf)** has the same state. If you prefer working there, get in touch there, I read both.

## Where to start?

- **Good first steps:** a new collection (music, films, games …), see [Build your own collection](BUILD-A-COLLECTION.md), or a data source for another language, see [Data sources](DATA-SOURCES.md).
- **Improve the photos:** record and measure with the test app, see [Test and improve the photos](PHOTOTEST.md). You may use a GPU on the PC. On the phone it must stay simple and run without one.
- **Translating:** translations are welcome. A language is one file:
  1. Copy `app/core/src/commonMain/kotlin/de/gu471/yashelf/languages/German.kt` and translate the right-hand side. The left-hand side is the English text from the source code. Translate "English" with the name of the new language, this is how it appears in the selection. `{0}` is a placeholder, `{0:lower}` puts it in lower case. Column names for the CSV import are next to it in `Columns.kt`, also for languages without a translation; corrections by native speakers are welcome.
  2. Add a line with the language code to `Language.kt`, for example `"fr" to FRENCH`.
  3. Set `YASHELF_LANGUAGE=fr` to view it on the PC. A test reports missing texts.

## Rules

- **New texts** in the user interface are written in English inside `tr("…")` and need a German translation in `languages/German.kt`. Where a translation is missing, the English text applies.
- **Tests:** `bash build` must pass without errors. Every collection and every data source needs its own test. GitLab runs the tests for every merge request that changes something in `app/`; it does not build the phone app, so please also run `bash build apk` if you changed something there.
- **Keep out of the repo:** real covers, blurbs, personal lists, keys. Use invented books only in tests.
- **Never change the keys of fields or collections.** Existing entries would become invisible.
- **Language:** code, comments, commits and issues are in English (issues in German are welcome too). The documentation exists in English and German; if you change it, please update both.
- **Changes** that users notice get a line in `CHANGELOG.de.md` and `CHANGELOG.md`.

## Windows and iOS

Both are open. I do not have the devices and **cannot test** contributions myself. Please say what you tested on. Ideally, someone looks after the system permanently.

This is what the code suggests needs doing; none of it has been tried:

- **Windows:** the PC version runs on Java, so the core should carry over. The scripts (`build`, `start`, `setup.sh`) are written for the Linux shell. Storage locations, device name and the path to `adb` are geared to Linux.
- **iOS:** this needs a Mac. The user interface and the core are in the shared part. Storage, network, camera, barcode scanning and syncing have to be written anew.

Android and Linux must keep working.

## License of contributions

YAShelf is published under GPL-3.0. Contributions are accepted under the **MIT License**. This allows the project to be published under a more permissive license later.

Please state in your pull request: "My contribution is licensed under the MIT License." Only submit what you are entitled to pass on.
