# Technical notes and lessons learned

*[Deutsche Fassung](INTERNALS.de.md)*

For everyone who works on the app. Collections: `BUILD-A-COLLECTION.md`. Run all commands in the project folder.

## Structure
| Part | Content |
|---|---|
| `app/core` | core: data, search, storage, photo processing; collections in `collection/` |
| `app/ui` | user interface for all devices (Compose Multiplatform) |
| `app/android` | camera, scanning (CameraX, zxing-cpp, EAN-13 only), photo guide |
| `app/desktop` | Linux program, sync with the phone over adb, text recognition (Tesseract), measuring tools |

## Components and versions
- Kotlin 2.4.21, Compose Multiplatform 1.12.2, Android Gradle Plugin 9.5.3, Gradle 9.9.3, JDK 21
- Android: version 11 (API 30) or later, built against API 37.2, arm64-v8a only; CameraX 1.7.0, zxing-cpp 3.2.3, Tesseract4Android 4.9.0 (Apache License, from JitPack)
- PC: Linux x86-64; Tesseract as a separate program

## Build, test, inspect
- `bash build` = all tests. With options but without a task (`bash build --console=plain`) **no** tests are run.
- `bash build :desktop:run` = program with test data (`~/.cache/yashelf/development`). Real data only with `-Dyashelf.release=yes`.
- Tools: `bash build :desktop:tool -Parguments="--screenshots|<folder>"`, arguments separated by `|`:

| Tool | shows |
|---|---|
| `--screenshots` | every page as PNG, in PC and phone size |
| `--demo` | frames for the scan animation in the README, from invented books in the development data |
| `--dump` | everything the app makes of a copy of the data, as text: compare before and after a refactoring |
| `--corner-benchmark`, `--glare-benchmark` | photo processing on images painted from covers |
| `--viewfinder-benchmark`, `--frame-benchmark`, `--stitch-all`, `--stitch-trial` | photo processing on real photos (`truth.tsv` = correct corners) |
| `--search-weights`, `--explain-corners` | search weights for the corner detection, explain a decision |
| `--text-benchmark`, `--recognize-text` | text recognition on painted and real back covers |
| `--genre-check`, `--marc-check` | read stored replies from the national library (genres) and from K10plus |

- Record the viewfinder: create an empty file `debug-on` in the app folder on the phone and open the photo view. Photos and `trace.tsv` are stored in `debug/<time>/`. Delete both afterwards.
- Include your own photos in the tests: `YASHELF_RECORDINGS=<folder>` with JPGs and `corners.tsv` (format: see `ViewfinderImagesTest.kt`).
- Timings on the phone: `adb logcat -d -s yashelf`.

## Releases and updates
- Adjust `VERSION` and both changelogs (heading `## <version> (<date>)`, the app shows the items below it as news), commit, run `bash build packages`.
- Publish on GitHub under the tag `v<version>`, with **all** files from the package folder, not as a pre-release (the app would not find it). GitLab gets the source code and the tag only.
- The app reads `…/releases/latest/download/latest.txt` and `latest.txt.sig`, and the files themselves from `…/releases/download/v<version>/`. They are checked against `update-certificate.pem`. If you distribute YAShelf under your own name, replace this certificate and the address in `app/core/build.gradle.kts`.
- Only ready-made programs get updates: recognised on the PC by the file `PACKAGE`, on the phone by the signature.
- Rehearse without publishing: build two packages with `YASHELF_TRIAL_VERSION=<version> YASHELF_UPDATE_URL=http://127.0.0.1:<port>/r` and serve the files under the paths above; on the phone also use `adb reverse`. Java does not take the home folder from `HOME`; for empty test data set `JAVA_TOOL_OPTIONS=-Duser.home=<folder>`.

## Storage and sync
- Every entry is stored as one line: `id`, `field`, `value`, `time`, `device`, `number`. For each field, the most recent one wins.
- Every device writes only its own package files, which never change afterwards. This is why syncing creates no conflict copies.
- File name: `<device>-<first number>-<last number>.jsonl`, one JSON object per line, the first line states the version of the format:

```
{"format":2,"note":"YAShelf: one input per line (item, field, value, time in ms, device, running number)"}
{"id":"isbn-9783551551672","field":"title","value":"Example","time":1767139200000,"device":"pc","number":1}
```

- Format 2 has English field names. Data in format 1 (up to 0.3.0) is refused and nothing is saved until it is converted with `convert-format-1.py`; apps that only know format 1 likewise refuse format 2.
- Predefined genres are stored with their English names and only translated for display; your own stay as typed.
- **Wi-Fi** (`Wifi.kt`): the phone listens on port 48217 while the app is visible and paired, and announces itself over mDNS as `_yashelf._tcp`. The PC makes the call, so it needs no open port. It asks from port 5353, because the answer then goes to everyone and common firewalls let it through.
- Encryption is TLS 1.3 from Java and Android. Every device has its own self-signed certificate (`local/wifi-identity.p12`, never sync it); only the fingerprint is checked. The QR code holds the fingerprint of the PC and a one-time secret, with which the phone proves that it has seen the code.
- Never change the keys of fields and collections. The app reads packages from other devices at startup and after syncing.
- Undo (`Store.revert`): `last-change.tsv` only remembers, per device, the numbers of the last big change. The old values are still in the packages and are written again; later input stays.
- Id: `isbn-…`, without an ISBN `books-without-…` made from the title and first author (`identifierWithoutNumber`). That way the same book added on two devices becomes one. Never change the calculation. "Add ISBN" and "Merge" write to the id with the ISBN and delete the other one; anything another device still writes to the deleted one before the next sync is lost.
- Wishes are normal entries with `wish` = "yes". `Library.items` leaves them out, `Library.all` includes them: count and list with `items`, look up an id or number with `all`. Versions before 1 January 2027 show them like owned books.
- Covers are immutable files with a checksum in the name. A second window closes itself (code 3), otherwise entries would be lost.

## Data sources
- **German National Library (DNB):** blurb via MARC 856 "Inhaltstext", keywords in 653. It throttles after many requests (HTTP 429, available again after a few minutes).
  Therefore: ask only for what is missing, at most 2 at a time, stop after the first refusal. Use stored replies for experiments, not the network.
- **Open Library** fills gaps. It asks for at most 1 request per second and 100 covers in 5 minutes; `Network.kt` keeps the delay. Data from the network only fills empty fields and never overwrites your own.
- **K10plus** is only asked if title, author, publisher or pages are still missing after that. The app does not take over publisher series from there.
- Other languages and countries: `DATA-SOURCES.md`.
- The rights to covers and blurbs belong to the publishers: keep them out of the repo.

## Photo processing
- Record and measure with the test app: `PHOTOTEST.md`. On the phone: simple, no GPU, no network.
- Sequence: `PhotoGuide` (four points) → `CornerSearch` (corner detection) for each photo → `ImageRegistration` and `Dewarp` (align, straighten) → `Composer` (combine, replace reflections) → `Shadow` (shadows).
- All four photos rate every frame together. Shadows and light spots move, the edge of the book does not.
- 42 real runs (7 surfaces, 3 books, with and without phone light): 30 good (frame less than 3 % off), 7 usable, 5 bad (more than 10 % off), all 5 without light. This is why the light is on by default.
- **Known limits:** a dark book next to a hard dark shadow, the shadow of the phone under a lamp, very glossy covers.
- **Reading titles from covers works poorly:** on 46 covers Tesseract read the full title on only 15 to 17 %, and on 26 % with six kinds of preprocessing combined. That is why the text camera offers lines to tap and recommends the title page inside.
- Text recognition reads three differently prepared versions (`Lighting`); the best one wins.

## Pitfalls
- **Painted test images are not enough.** They lacked shadows and wrong corners, so errors went unnoticed. Always process real photos as well.
- **A correct frame does not make a good picture.** The measurement does not see shadows on the cover; look at the results.
- Titles that begin with the series name are sorted by volume number (`titleKey`), otherwise volume 1 comes after volume 3.
- adb reports "no permissions" although the permissions are correct: an old adb server is running. Use your own with `ANDROID_ADB_SERVER_PORT=5038` and stop it afterwards.

## Similar projects (as of 30 December 2026, only the project pages were read)
Openreads (Flutter, GPL-2.0) · NeverTooManyBooks (Java, GPL-3.0) · Openshelf (Flutter, GPL-3.0, reads printed ISBNs) · Jelu (Kotlin, MIT, with server) · AndroidDocumentScanner (Kotlin, MIT, OpenCV).
