# YAShelf

*[Deutsche Fassung](README.de.md)*

**Y**et **A**nother **Shelf**: an app for your own book collection, for **Android and Linux**.

**Find it on [GitLab](https://gitlab.com/gu471/YAShelf) and [GitHub](https://github.com/gu471/YAShelf)**, both always at the same state. Please report bugs and ideas on [GitLab](https://gitlab.com/gu471/YAShelf/-/issues) if you can, but I read GitHub too.

**Tested on Android and Linux only.** I cannot test Windows or iOS myself. [Help is welcome](#windows-and-ios-help-wanted).

**Please note:** the author is German. The app and the documentation are available in English and German. The code, its comments and the messages of the scripts are in English.

![YAShelf on the phone: the list, a book and the dark view](images/phone-en.png)

*The books in the picture are invented.*

## What it is for

- **Know what is on your shelf.** Scan a barcode and the app looks up title, author and series. Then search, sort and tag.
- **Your data is yours.** It is stored in plain files on your devices. No account, no server, no ads.
- **A starting point for others.** Books are only the first collection. The core knows nothing about books, so music, films or games can be added. It scans the usual barcode on goods (EAN-13). Each collection decides which numbers belong to it: for books that is the ISBN, meaning an EAN starting with 978 or 979.

YAShelf is a private project, provided as is and without support. It was largely written with [Claude Code](https://claude.com/claude-code).

## What it can do

- **Scan:** single books, a whole pile, or in the bookshop ("do I already own this?")
- **No barcode:** the camera also reads a printed ISBN. Books without any ISBN are added by title and author, using results from the German National Library or by hand
- **Organise:** search, sorting, genres, tags, read or unread, rating, notes
- **Series:** previous and next volume, missing volumes
- **Wish list:** note down books you want, including missing volumes of a series. The scan in the bookshop recognises them
- **Lending:** note who has a book and since when, and see everything you have lent at a glance
- **"What is missing":** which details are still empty and whether they have been looked up
- **Find another edition:** if no source knows the ISBN, the app searches by title and author and takes over what is the same in every edition (author, series, volume, language)
- **Photograph covers:** the app guides you through four photos, straightens and combines them. This reduces reflections but does not always work. Hard shadows and very glossy covers remain difficult.
- **Photograph blurbs:** text recognition runs on the PC. Proofread the result.
- **Change several:** give many books a tag or genre at once or mark them as read, picked by scanning or ticking. A whole shelf gets the tag "Shelf 3" in one go
- **Trash:** restore deleted books, undo the last import or "Change several"
- **CSV export:** all books as a table for LibreOffice, Excel and others, including wishes and lending
- **CSV import:** your own tables and those from Goodreads, StoryGraph, Openreads and LibraryThing, with a preview. Column names are recognised in 14 languages, anything else you assign yourself
- **Sync:** phone and PC over a USB cable or encrypted over Wi-Fi, several PCs with any folder sync tool

## Technical requirements

**Phone**
- Android 11 or later
- 64-bit ARM processor (arm64-v8a)
- a camera for scanning

**PC**
- Linux on x86-64, developed on Ubuntu 26.04
- Java 21
- for text recognition: Tesseract with the English language pack (German if the app is in German). When building, the phone app takes both language packs from this PC (other location: `YASHELF_TESSDATA`); without the English one it is built without the text camera
- for syncing over the cable: `adb` from the Android SDK

**Software**
- Kotlin Multiplatform with Compose, one shared user interface for phone and PC
- The app is in German if the device is set to German, otherwise in English. You can also choose the language in the menu under "Language". English also applies wherever a translation is missing. Translations are welcome, see [Contributing](CONTRIBUTING.md).
- Everything runs on the CPU. No GPU is needed anywhere.

## Windows and iOS: help wanted

| System | Status |
|---|---|
| Android | tested, on one phone |
| Linux | tested, on Ubuntu |
| Windows | **open**, never tried |
| iOS | **open**, never tried |

I do not have the devices for Windows and iOS. I can neither build for them nor check whether a contribution works. If you use one of these systems, you are welcome to close the gap. [Contributing](CONTRIBUTING.md#windows-and-ios) explains what it would take.

## Download

Ready-made programs are in the [releases on GitLab](https://gitlab.com/gu471/YAShelf/-/releases), with the same files [on GitHub](https://github.com/gu471/YAShelf/releases).

**Phone:** download `YAShelf-….apk` and open it. The first time, Android asks whether to allow apps from this source.

**Ubuntu and Debian:** download `yashelf_…_amd64.deb`, then in the folder with the file:

```
sudo apt install ./yashelf_*_amd64.deb
```

This also installs Java and the text recognition.

**Other Linux systems:** unpack `YAShelf-…-linux-x64.tar.gz` and read `README.txt` (German and English). Java 21 or newer is required.

**Check that the files arrived intact:** download `SHA256SUMS` as well, then:

```
sha256sum --ignore-missing -c SHA256SUMS
```

**On first start** the PC app asks where your books should be stored, and both apps ask whether they may look for updates. You can change both later in the menu.

**Updating:** if you allow it, the app looks for a new version at most once a day. Otherwise it never does. Your data is kept with every update. Version 0.4.0 changes the data format, see the [Changelog](CHANGELOG.md) before you update from an older one.
- **Phone:** downloads and installs by itself, automatically when you leave the app if you like. The first time Android asks for permission, on Android 11 every time.
- **`.tar.gz`:** replaces itself on the next start. The previous version stays in the subfolder `old`.
- **`.deb`:** downloads the new package and shows the command to install it.
- **Built yourself:** no updates.

Every update is signed, and the app checks this before installing. The menu shows the installed version under "About YAShelf".

If you have built the phone app yourself so far, you need to uninstall it once, because the signature is different. **Sync first**, otherwise the data on the phone is lost.

## Build it yourself

### 1. Prerequisites

- JDK 21, on Ubuntu:

```
sudo apt install openjdk-21-jdk
```

- the Android SDK in `~/Android/sdk` with platform 37.2 and the platform tools
- if you want to photograph blurbs:

```
sudo apt install tesseract-ocr tesseract-ocr-eng
```

### 2. Try it out

Run all tests, then start the program with an empty test collection:

```
bash build
bash build :desktop:run
```

### 3. Set it up on the PC

Test the current state and keep it as your own version, then create the menu entries:

```
bash build release
bash setup.sh
```

### 4. Install it on the phone

Turn on USB debugging on the phone, connect the cable, then:

```
bash build install
```

`bash build packages` builds the packages above (APK, `.deb`, `.tar.gz`) and needs your own signing key. The version is in the file `VERSION`.

**Important:** without your own signing key, the build uses the debug key of this PC. A version built on another PC then cannot be installed over it. You would have to uninstall the app first, which also deletes the data on the phone.

### 5. Settings

All optional, as environment variables:

- `YASHELF_DATA`: folder for books and covers, takes precedence over the choice in the app. Default: `~/.local/share/yashelf/data`
- `YASHELF_DEVICE`: short name of this PC in the files. Default: host name. Do not change it later.
- `YASHELF_CACHE`: build output and test data. Default: `~/.cache/yashelf`
- `YASHELF_SIGNING_FILE`, `YASHELF_SIGNING_ALIAS`, `YASHELF_SIGNING_PASSWORD`: your own signing key (PKCS12): file, alias, password
- `YASHELF_PHONE`: search pattern for `adb devices -l` if several devices are connected
- `JAVA_HOME`, `ANDROID_HOME`, `ADB_VENDOR_KEYS`: as usual

## How to use it

1. **Add books:** choose "Add books" in the menu (☰). On the phone, hold one barcode after another in front of the camera; on the PC, type the ISBN. With "Wish", everything goes to the wish list.
   - No barcode: switch to "Printed ISBN" below the camera image.
   - Found the ISBN later: "Add ISBN" on the book's page. If the same book is there with and without an ISBN, the app offers "Merge".
   - No ISBN at all: "Add books", "Type", then "Without ISBN". The camera reads title and author best from the title page inside, often not from decorative lettering on the cover.
2. **Fill the gaps:** "Missing" shows what the search did not find. If no source knows the ISBN, try "Find another edition" on the book's page. Enter the rest by hand or photograph it.
3. **Sync:** connect the phone and click "Sync phone" on the PC.
   - Without a cable: pair once (on the PC "Set up Wi-Fi", "Pair a phone"; on the phone "Set up Wi-Fi" in the menu, "Pair a PC", then scan the code). After that it is enough to have YAShelf open on the phone. Both must be on the same Wi-Fi; guest networks often keep devices apart.
4. **Back up:** copy the data folder regularly. Everything is in there.

## Network, privacy and rights

- To look up a book, the app sends its **ISBN** to the German National Library, to Open Library and to K10plus. "Find another edition" and "Without ISBN" send the **title and author** you typed to the German National Library. Nothing else leaves your devices, and nothing is sent to the author.
- **Updates:** only if you allow it, the app asks GitLab for a new version. It sends nothing about you or your books, but like any website GitLab sees the internet address.
- Names entered for lending stay in the data files even after the book is back, because the app only ever appends there. A first name or initials are enough.
- Syncing over Wi-Fi runs directly between phone and PC, encrypted with TLS 1.3 and only between paired devices. While the app is open on a paired phone, others on the Wi-Fi can see that YAShelf is running there, but not what is in it.
- **Title data** from the German National Library and K10plus is free to use (CC0).
- **Covers and blurbs are not.** The rights belong to the publishers. Please use them for your own collection only and do not publish them. The app points this out on first start.

## Read more

- [Changelog](CHANGELOG.md)
- [Contributing](CONTRIBUTING.md)
- [Build your own collection](BUILD-A-COLLECTION.md)
- [Test and improve the photos](PHOTOTEST.md): a second app for trying out and measuring
- [Technical notes and lessons learned](INTERNALS.md)
- [Data sources, including other languages](DATA-SOURCES.md)

## License

[GPL-3.0](LICENSE), Copyright (C) 2026 gu471. The Gradle wrapper (`app/gradlew`, `app/gradle/wrapper/`) is under the Apache License 2.0.
