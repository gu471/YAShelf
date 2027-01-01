# Data sources

*[Deutsche Fassung](DATA-SOURCES.de.md)*

## Built in

- **German National Library (DNB):** title data, blurbs, covers; the only one also searched by title and author ("Find another edition")
- **Open Library:** fills gaps, international
- **K10plus** (German library network): fills what is still missing, in many languages. Title data only, no covers

For other languages, the libraries below are further candidates. **They are not built in yet.**

## Candidates for other languages

Measured on 31 December 2026 with 8 books per language published between 2005 and 2022, looked up by ISBN, without registration. This is a small sample and only shows the general direction.

| Language | Source | found | K10plus for comparison |
|---|---|---|---|
| French | BnF | 6 of 8 | 5 of 8 |
| Spanish | BNE | 6 of 8 | 5 of 8 |
| Portuguese | PORBASE | 2 of 8 | 3 of 8 |
| Polish | Biblioteka Narodowa | 7 of 8 | 6 of 8 |
| Italian | OPAC SBN | 7 of 8 | 3 of 8 |
| Russian | none found | | 3 of 8 |
| Ukrainian | none found | | 6 of 8 |
| Bulgarian | none found | | 5 of 8 |
| Serbian | none found | | 2 of 8 |

The books were taken from Open Library, so this does not measure how good Open Library itself is. The German National Library found 2 of these 72 books.

## The sources in detail

- **K10plus** (built in): `https://sru.k10plus.de/opac-de-627`, MARC21. License CC0. Same format as the German National Library. 37 of the 72 books above could be imported. Cyrillic titles are mostly transliterated there ("Dostoevskij, Fëdor Michajlovič"). If the original is available, the app uses it.
- **BnF** (France): `https://catalogue.bnf.fr/api/SRU`, UNIMARC. Licence Ouverte: name the source. In the example it also returned a short description. One reply took 7 seconds.
- **BNE** (Spain): `https://catalogo.bne.es/view/sru/34BNE_INST`, SRU. License not clarified, the relevant pages could not be opened.
- **PORBASE** (Portugal): `http://urn.porbase.org/isbn/dc/xml?id=<ISBN>`, Dublin Core. The open data of the national library is CC0.
- **Biblioteka Narodowa** (Poland): `https://data.bn.org.pl/api/networks/bibs.json?isbnIssn=<ISBN>`, JSON. License CC0. Also returns genres.
- **OPAC SBN** (Italy): `http://opac.sbn.it/opacmobilegw/search.json?isbn=<ISBN>`, JSON. License not clarified.
- **Library of Congress** (USA): `http://lx2.loc.gov:210/LCDB`, MARC21. Dropped the connection after a few requests, so it is unsuitable for scanning a pile.

These licenses cover title data, **not covers or blurbs**.

## Adding a source

1. Write a class that implements `DataSource`. Example: `BookData.kt`.
2. The beginning of the ISBN tells you which library to ask: 978-2 French, 978-3 German, 978-5 Russia and neighbours, 978-83 Poland, 978-84 Spain, 978-88 Italy, 978-972 and 978-989 Portugal.
3. Add a minimum delay between requests in `Network.kt`.
4. Test with stored replies, not over the network.
