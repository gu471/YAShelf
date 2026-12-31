# Fotos testen und verbessern

*[English version](FOTOTEST.en.md)*

„YAShelf-Test“ ist eine zweite, kleine App nur zum Ausprobieren der Cover-Fotos. Sie macht dieselben vier Fotos wie YAShelf und schickt sie im Heimnetz an den Rechner. Der setzt sie zusammen, meldet das Ergebnis zurück und behält alle Aufnahmen. So entsteht eine Sammlung echter Fälle, an der sich Verbesserungen messen lassen.

YAShelf selbst braucht das alles nicht und spricht nie mit diesem Rechner.

## Grundsatz: Am Handy einfach, am Rechner darf es mehr sein

- **Am Handy und Tablet** muss das Scannen und Fotografieren einfach bleiben: ohne Grafikkarte, ohne Netz, auch auf älteren Geräten.
- **Am Rechner** darf Lernen und Messen aufwendig sein, gern auch mit Grafikkarte. Ins Programm kommt nur das Ergebnis, zum Beispiel ein paar Zahlen als Gewichte.
- Zurzeit rechnet auch am Rechner alles auf dem Prozessor. Eine Unterstützung für Grafikkarten gibt es noch nicht, sie wäre ein willkommener Beitrag.

## Einrichten

1. Handy per USB anstecken und die Test-App installieren:

```
bash bau testapp
```

2. Das Programm für den Rechner bauen:

```
bash bau :desktop:freigabe -Pziel=$HOME/.cache/yashelf/fototest/lib
```

3. Die Datei `~/.cache/yashelf/fototest/buecher.tsv` anlegen. Je Zeile ein Buch: Titel, Tabulator, Pfad zu einem sauberen Bild des Covers. Ohne Bild gibt es Fotos, aber kein Urteil.

## Aufnehmen

1. Handy angesteckt lassen und starten. Beim ersten Mal bekommt die App so Adresse und Schlüssel. Danach kann das Kabel ab.

```
bash fototest
```

2. In der App ein Buch wählen und „Starten“ antippen. Erst alle Bücher ohne Licht, dann alle mit Licht. Danach „Neuer Untergrund“.
3. Im Terminal steht nach wenigen Sekunden, ob der Rand passt.

Handy und Rechner müssen im selben Netz sein, und eine Firewall muss Port 8790 durchlassen. Die Fotos gehen **unverschlüsselt** durchs Heimnetz, also nur im eigenen Netz benutzen.

## Auswerten

Jeder Durchgang liegt in `~/.cache/yashelf/fototest/durchgaenge/<zeit>/`:

- `foto1.jpg` bis `foto4.jpg`: die Fotos in voller Größe
- `000.jpg`, `010.jpg` …: Bilder des Suchers
- `ablauf.tsv`: was der Sucher zu jedem Bild erkannt hat
- `angaben.tsv`: Buch, Untergrund, Licht
- `ergebnis.jpg`, `urteil.txt`: das fertige Bild und das Urteil

Zum Messen braucht jeder Durchgang eine Datei `wahr.tsv` mit den richtigen Ecken, von Hand oder mit einem eigenen Werkzeug bestimmt. Je Zeile: Name des Bildes ohne Endung, Tabulator, vier Ecken als `x,y` von 0 bis 1. Reihenfolge: oben links, oben rechts, unten rechts, unten links. `-` heißt: kein Buch zu sehen.

```
foto1	0.21,0.18 0.79,0.19 0.80,0.84 0.20,0.83
```

Dann zählt das Messwerkzeug, wie oft der Rahmen stimmt:

```
bash bau :desktop:werkzeug "-Pangaben=--rahmenprobe|$HOME/.cache/yashelf/fototest/durchgaenge"
```

`--gewichte` sucht bessere Gewichte für die Eckensuche. Alle Werkzeuge stehen in [Technik und Erfahrungen](TECHNIK.md).

## Aufnahmen weitergeben

Fotos zeigen Titelbilder der Verlage und oft auch die eigene Wohnung. Bitte nicht ins Repo legen. Hilfreich sind stattdessen Messergebnisse oder nachgestellte Bilder.
