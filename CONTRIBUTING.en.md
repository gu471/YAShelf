# Contributing

*[Deutsche Fassung](CONTRIBUTING.md)*

- **Good first steps:** a new collection (music, films, games …), see [Build your own collection](SAMMLUNG-BAUEN.en.md), or a data source for another language, see [Data sources](DATENQUELLEN.en.md).
- **Improve the photos:** record and measure with the test app, see [Test and improve the photos](FOTOTEST.en.md). You may use a GPU on the PC. On the phone it must stay simple and run without one.
- **Translating:** translations are welcome. A language is one file:
  1. Copy `app/gemeinsam/src/commonMain/kotlin/de/gu471/yashelf/sprachen/Englisch.kt` and translate the right-hand side. `{0}` is a placeholder, `{0:klein}` puts it in lower case.
  2. Add a line with the language code to `Sprache.kt`, for example `"fr" to FRANZOESISCH`.
  3. Set `YASHELF_SPRACHE=fr` to view it on the PC. A test reports missing texts.
- **New texts** in the user interface are written in German inside `tr("…")` and need an English translation.
- **Tests:** `bash bau` must pass without errors. Every collection and every data source needs its own test.
- **Keep out of the repo:** real covers, blurbs, personal lists, keys. Use invented books only in tests.
- **Never change the keys of fields or collections.** Existing entries would become invisible.
- **Language:** identifiers and comments are in German. Contributions in English are welcome all the same. If you change the documentation, please update both languages.

## License of contributions

YAShelf is published under GPL-3.0. Contributions are accepted under the **MIT License**. This allows the project to be published under a more permissive license later.

Please state in your merge request: "My contribution is licensed under the MIT License." Only submit what you are entitled to pass on.
