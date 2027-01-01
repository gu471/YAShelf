#!/usr/bin/env python3
"""Converts a collection from data format 1 (YAShelf up to 0.3.0, German field names) to format 2.

    python3 convert-format-1.py OLD NEW [--local OLD_LOCAL NEW_LOCAL]

OLD  data folder with "pakete" and "cover"; it is only read, never changed
NEW  new data folder; must not exist yet, gets "packages" and "cover"
--local  also convert the settings of this computer (~/.local/share/yashelf/lokal → ~/.local/share/yashelf/local)

Close YAShelf on all devices and sync them before. Titles, notes, your own genres and tags, pictures, times and order stay as they are.
Afterwards everything is read back and compared. Anything unknown stops the conversion.
"""
import json, re, shutil, sys
from pathlib import Path

FIELDS = dict(titel="title", untertitel="subtitle", reihe="series", band="volume", beschreibung="description", anmerkung="note", erschienen="published", bewertung="rating",
              genres="genres", tags="tags", hinzugefuegt="added", cover="cover", schlagworte="keywords", textfoto="textphoto", gesucht="searched", wunsch="wish",
              verliehenan="lentto", verliehenam="lentsince", isbn="isbn", autoren="authors", uebersetzer="translators", verlag="publisher", seiten="pages", gelesen="read",
              sprache="language", format="format", geloescht="deleted", sammlung="collection")
YES_NO = {"wunsch", "gelesen", "geloescht"}
GENRES = {"Krimi": "Crime", "Abenteuer": "Adventure", "Klassiker": "Classics", "Sachbuch": "Non-fiction", "Unterhaltung": "General fiction", "Science-Fiction": "Science Fiction"}
HEADER = '{"format":2,"note":"YAShelf: one input per line (item, field, value, time in ms, device, running number)"}'
SETTINGS = {"datenordner": "data-folder", "updates-suchen": "updates-check", "updates-installieren": "updates-install", "updates-gesucht": "updates-checked"}
LOCAL = {"wlan-ausweis.p12": "wifi-identity.p12", "sprache": "language", "gelesen-netz": "read-network"}


def stop(text):
    sys.exit(f"convert: {text}")


def device(name):
    return "phone" if name == "handy" else name


def item(id_):
    if id_ == "genre-liste" or id_.startswith("genre-liste-"):
        return "genre-list" + id_[len("genre-liste"):].replace("buecher", "books")
    return re.sub(r"^([a-z]+)-ohne-", lambda m: {"buecher": "books"}.get(m[1], m[1]) + "-without-", id_)


def yes(value):
    if value not in ("ja", ""):
        stop(f"expected yes/no, found something else ({len(value)} characters)")
    return "yes" if value else ""


def change(o):
    """One line of a package, format 1 → 2."""
    if set(o) != {"id", "feld", "wert", "zeit", "geraet", "nummer"}:
        stop(f"unknown layout: {sorted(o)}")
    field, value = o["feld"], o["wert"]
    if o["id"].startswith("genre-liste"):
        field, value = GENRES.get(field, field), yes(value)
    elif field not in FIELDS:
        stop(f"unknown field: {field}")
    else:
        if field in YES_NO:
            value = yes(value)
        elif field == "genres":
            value = "\n".join(GENRES.get(g, g) for g in value.split("\n"))
        elif field in ("cover", "textfoto"):
            value = item(value)
        elif field == "sammlung":
            value = {"buecher": "books"}.get(value, value)
        field = FIELDS[field]
    return {"id": item(o["id"]), "field": field, "value": value, "time": o["zeit"], "device": device(o["geraet"]), "number": o["nummer"]}


def read(file, number):
    lines = file.read_text(encoding="utf-8").split("\n")
    if json.loads(lines[0]).get("format") != number:
        stop(f"{file.name} is not in format {number}")
    return [json.loads(z) for z in lines[1:] if z.strip()]


def convert(old, new):
    if not (old / "pakete").is_dir():
        stop(f"no folder \"pakete\" in {old}")
    if new.exists():
        stop(f"{new} already exists")
    packages = sorted(p for p in (old / "pakete").iterdir() if not p.name.startswith("."))
    for p in packages:
        if not re.fullmatch(r"[a-z0-9]+-\d+-\d+\.jsonl", p.name):
            stop(f"unexpected file in pakete: {p.name}")
    if any(p.name.startswith("phone-") for p in packages) and any(p.name.startswith("handy-") for p in packages):
        stop("there is a device called phone as well as handy")
    covers = sorted(p for p in (old / "cover").iterdir() if p.is_file()) if (old / "cover").is_dir() else []
    (new / "packages").mkdir(parents=True)
    (new / "cover").mkdir()
    count = 0
    for p in packages:
        name, rest = p.name.split("-", 1)
        target = new / "packages" / f"{device(name)}-{rest}"
        out = [change(o) for o in read(p, 1)]
        target.write_text("\n".join([HEADER] + [json.dumps(o, ensure_ascii=False, separators=(",", ":")) for o in out]) + "\n", encoding="utf-8")
        if read(target, 2) != out:
            stop(f"{target.name} was not written correctly")
        count += len(out)
    for c in covers:
        target = new / "cover" / item(c.name)
        shutil.copy2(c, target)
        if target.read_bytes() != c.read_bytes():
            stop(f"{target.name} was not copied correctly")
    if len(list((new / "packages").iterdir())) != len(packages) or len(list((new / "cover").iterdir())) != len(covers):
        stop("number of files differs")
    print(f"convert: {len(packages)} packages with {count} inputs and {len(covers)} pictures → {new}")


def convert_local(old, new):
    if new.exists():
        stop(f"{new} already exists")
    if any(old.glob("tagebuch-*.jsonl")):
        stop("there are inputs that are not in the data folder yet: open YAShelf 0.3.0 once more and close it")
    new.mkdir(parents=True)
    for p in sorted(old.iterdir()):
        if p.name in LOCAL:
            shutil.copy2(p, new / LOCAL[p.name])
        elif p.name == "einstellungen.tsv":
            lines = [z.split("\t", 1) for z in p.read_text(encoding="utf-8").split("\n") if "\t" in z]
            (new / "settings.tsv").write_text("".join(f"{SETTINGS.get(k, k)}\t{dict(ja='yes', nein='no').get(v, v)}\n" for k, v in lines), encoding="utf-8")
        elif p.name == "letzte-aenderung.tsv":
            z = p.read_text(encoding="utf-8").split("\t")
            (new / "last-change.tsv").write_text("\t".join({"viele": "bulk"}.get(x, x) for x in z), encoding="utf-8")
        elif p.name == "wlan-kopplungen.tsv":
            print("convert: the phone gets a new identity, please pair it again for Wi-Fi")
        elif p.name not in ("sperre", "update-gefunden"):
            print(f"convert: left out {p.name}")
    print(f"convert: settings → {new}")


if __name__ == "__main__":
    a = sys.argv[1:]
    if len(a) not in (2, 5) or len(a) == 5 and a[2] != "--local":
        sys.exit(__doc__)
    if len(a) == 5 and any(Path(a[3]).glob("tagebuch-*.jsonl")):
        stop("there are inputs that are not in the data folder yet: open YAShelf 0.3.0 once more and close it")
    convert(Path(a[0]), Path(a[1]))
    if len(a) == 5:
        convert_local(Path(a[3]), Path(a[4]))
