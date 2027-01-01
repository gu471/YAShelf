# Datenquellen

*[English version](DATENQUELLEN.en.md)*

## Eingebaut

- **Deutsche Nationalbibliothek:** Titeldaten, Klappentexte, Cover; als einzige auch nach Titel und Autor („Andere Ausgabe suchen“)
- **Open Library:** füllt Lücken, international
- **K10plus** (Verbund deutscher Bibliotheken): füllt, was dann noch fehlt, in vielen Sprachen. Nur Titeldaten, keine Cover

Für andere Sprachen eignen sich außerdem die Bibliotheken unten. **Sie sind noch nicht eingebaut.**

## Kandidaten für andere Sprachen

Gemessen am 31.12.2026 mit je 8 Büchern aus den Jahren 2005 bis 2022, gesucht per ISBN, ohne Anmeldung. Das ist eine kleine Stichprobe und zeigt nur die Richtung.

| Sprache | Quelle | gefunden | K10plus zum Vergleich |
|---|---|---|---|
| Französisch | BnF | 6 von 8 | 5 von 8 |
| Spanisch | BNE | 6 von 8 | 5 von 8 |
| Portugiesisch | PORBASE | 2 von 8 | 3 von 8 |
| Polnisch | Biblioteka Narodowa | 7 von 8 | 6 von 8 |
| Italienisch | OPAC SBN | 7 von 8 | 3 von 8 |
| Russisch | keine gefunden | | 3 von 8 |
| Ukrainisch | keine gefunden | | 6 von 8 |
| Bulgarisch | keine gefunden | | 5 von 8 |
| Serbisch | keine gefunden | | 2 von 8 |

Die Bücher stammen aus Open Library. Wie gut Open Library selbst ist, lässt sich damit nicht messen. Die Deutsche Nationalbibliothek fand von diesen 72 Büchern 2.

## Die Quellen einzeln

- **K10plus** (eingebaut): `https://sru.k10plus.de/opac-de-627`, MARC21. Lizenz CC0. Dasselbe Format wie die Deutsche Nationalbibliothek. Von den 72 Büchern oben ließen sich 37 einlesen. Kyrillische Titel stehen dort meist in lateinischer Umschrift („Dostoevskij, Fëdor Michajlovič“). Gibt es das Original dazu, nimmt die App das.
- **BnF** (Frankreich): `https://catalogue.bnf.fr/api/SRU`, UNIMARC. Licence Ouverte: Herkunft nennen. Liefert im Beispiel auch eine Kurzbeschreibung. Antwortete einmal erst nach 7 Sekunden.
- **BNE** (Spanien): `https://catalogo.bne.es/view/sru/34BNE_INST`, SRU. Lizenz nicht geklärt, die Seiten dazu waren nicht abrufbar.
- **PORBASE** (Portugal): `http://urn.porbase.org/isbn/dc/xml?id=<ISBN>`, Dublin Core. Die offenen Daten der Nationalbibliothek stehen unter CC0.
- **Biblioteka Narodowa** (Polen): `https://data.bn.org.pl/api/networks/bibs.json?isbnIssn=<ISBN>`, JSON. Lizenz CC0. Liefert auch Genres.
- **OPAC SBN** (Italien): `http://opac.sbn.it/opacmobilegw/search.json?isbn=<ISBN>`, JSON. Lizenz nicht geklärt.
- **Library of Congress** (USA): `http://lx2.loc.gov:210/LCDB`, MARC21. Brach nach wenigen Abfragen die Verbindung ab, für einen Stapel also ungeeignet.

Die Lizenzen gelten für Titeldaten, **nicht für Cover und Klappentexte**.

## Einbauen

1. Eine Klasse mit `Datenquelle` schreiben. Muster: `Buchdaten.kt`.
2. Welche Bibliothek zuständig ist, verrät der Anfang der ISBN: 978-2 Französisch, 978-3 Deutsch, 978-5 Russland und Nachbarn, 978-83 Polen, 978-84 Spanien, 978-88 Italien, 978-972 und 978-989 Portugal.
3. In `Netz.kt` einen Mindestabstand zwischen den Abfragen eintragen.
4. Mit gespeicherten Antworten testen, nicht über das Netz.
