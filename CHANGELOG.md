# Changelog

*[Deutsche Fassung](CHANGELOG.de.md)*

What changes for users, newest first. Small things are only in the commits. The app shows its version in the menu under "About YAShelf".

## 0.4.0 (1 January 2027)

**The first version with ready-made downloads.** If YAShelf is new to you, skip the rest of this section. It only matters if you have built an older version yourself.

**When updating:** this version does not read the data of older ones. First sync all devices with the old version and close YAShelf everywhere, then convert the collection and update all devices together. Version 0.3.0 does not find this update by itself: download or build it by hand.

### Changed
- **The project is now in English:** code, comments, messages of the scripts and file names. The app stays available in English and German.
- **Data format 2:** English field names. Older apps refuse the new data, and this version refuses the old. Convert an existing collection once with `python3 convert-format-1.py OLD NEW`, where `OLD` is the old data folder and `NEW` a folder that does not exist yet. The old folder is only read. With `--local` the settings of the PC are converted too; details are in the help of the script (run it without arguments).
- **New default folders:** `~/.local/share/yashelf/data` for books and covers, `~/.local/share/yashelf/local` for the settings of the PC.
- **Phone:** it starts with an empty collection and gets the books back on the first sync.
- **Wi-Fi sync:** pair the phone again.
- **Renamed commands:** `bau` is now `build`, `starten` is `start`, `entwickeln` is `develop`, `fototest` is `phototest`, `einrichten.sh` is `setup.sh`; `build freigeben`, `installieren` and `pakete` are now `build release`, `install` and `packages`. Run `bash setup.sh` once again.
- **Renamed environment variables:** `YASHELF_DATEN` is now `YASHELF_DATA`, `YASHELF_GERAET` `YASHELF_DEVICE`, `YASHELF_HANDY` `YASHELF_PHONE`, `YASHELF_AUFNAHMEN` `YASHELF_RECORDINGS`, `YASHELF_SPRACHE` `YASHELF_LANGUAGE`, `YASHELF_SIGNATUR_DATEI`, `_PW` and `_ALIAS` `YASHELF_SIGNING_FILE`, `_PASSWORD` and `_ALIAS`, `YASHELF_PROBEVERSION` `YASHELF_TRIAL_VERSION`, `YASHELF_UPDATE_ADRESSE` `YASHELF_UPDATE_URL`, `YASHELF_STARTER` `YASHELF_LAUNCHERS`.

## 0.3.0 (1 January 2027)

**When updating:** bring all devices to the new state together. Older versions show wishes like books you own. Existing data stays as it is.

### New
- **Ready-made downloads:** APK for the phone, `.deb` and `.tar.gz` for Linux.
- **First start:** on the PC you can choose the folder for your books and change it later. If it is missing, for example because a drive is not connected, the app asks.
- **Updates:** if you like, the app looks for new versions and installs them, even automatically. Nothing happens without your permission.
- **Logo** next to the name and as window icon.
- **About YAShelf:** version and licences, at the bottom of the menu.
- **Wish list:** note down books you want, including missing volumes of a series. "Check in store" recognises them.
- **Lending:** note who has a book and since when, with a view of its own for everything you have lent.
- **Sync over Wi-Fi:** pair once with a QR code, then sync without a cable. Encrypted with TLS 1.3, only between paired devices.
- **Books without a barcode:** the camera reads the printed ISBN. Books with no ISBN at all are added by title and author, on the phone also with the camera.
- **Add ISBN** and **Merge**, for when the same book is there with and without an ISBN.
- **Find another edition:** if no source knows the ISBN, searching by title and author helps.
- **Change several:** tag, genre or "Read" for many books at once, picked by scanning or ticking.
- **Filter by several tags or genres:** books with all chosen ones or with at least one of them.
- **Manage tags and genres:** rename, merge, delete. The app first shows which books still use them.
- **Scan wishes:** choose "I have it" or "Wish" while adding.
- **Choose the language:** in the menu under "Language", separately for each device.
- **Trash:** restore deleted books, undo the last import or "Change several". It first shows what was changed.
- **CSV export:** save all books as a table.
- **CSV import** with a preview that compares app and table and lets you discard single details: your own tables, Goodreads, StoryGraph, Openreads, LibraryThing and others. Recognises column names in 14 languages. The formats of other apps follow their descriptions and have not been tried with real files yet.

### Changed
- **Menu:** everything except searching, sorting and filtering is now in the menu at the top left (☰).
- **"Add books"** replaces "Scan" and "New book": barcode, printed ISBN or typing on one page.
- A line above the camera picture says what happens to scanned books. The phone's light can be switched on there, too.
- On Linux the app follows the system's light or dark setting.
- Series names from the web are matched to series you already have, even if they are spelled slightly differently.
- Advertising in the subtitle ("Roman - Das große Epos …") is no longer taken over.

## 31 December 2026

First release for Android and Linux:
- Add books by barcode. Details, blurb and cover come from the German National Library, Open Library and K10plus.
- Search, filter, sort, series with missing volumes, "Check in store", "What is missing"
- Photograph covers and blurbs
- Sync between phone and PC over the USB cable
- Interface in German and English
