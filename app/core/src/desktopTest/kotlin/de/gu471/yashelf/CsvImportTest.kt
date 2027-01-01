package de.gu471.yashelf

import de.gu471.yashelf.collection.books.*
import de.gu471.yashelf.languages.COLUMNS
import java.io.File
import kotlin.test.*

/** The tables are made up based on the apps' published descriptions, not real exports. */
class CsvImportTest {
    @AfterTest fun back() = Language.choose("de")
    private val i1 = "9783000000010"; private val i2 = "9783000000027"; private val i3 = "9783000000034"
    private fun library(vararg b: Item): Library { var n = 0L; return Library.output(b.flatMap { x -> x.fieldValues.map { Change(x.id, it.key.secretKey, it.value, 1, "t", ++n) } }) }
    private fun plan(text: String, b: Library = library(), effectiveMap: Boolean = false): Importplan { val t = CsvImport.table(CsvImport.text(text.encodeToByteArray())); return CsvImport.makePlan(t, CsvImport.assignColumns(t, Books), b, effectiveMap, "2027-01-01") }

    @Test fun numbers() { for (i in listOf(i1, i2, i3)) assertEquals(i, Isbn.read(i), i) }

    @Test fun ownExportRoundTrip() {
        val b = library(Book("isbn-$i1", isbn = i1, title = "Zwei; \"Proben\"", subtitle = "Ein, Versuch", authors = listOf("Eva Adam", "Ben Ort"), genres = listOf("Krimi", "Eigenes"), tags = listOf("Regal 3"), rating = 4.5, isRead = true, published = "2025-12-31", pages = 1320, note = "- eins\n- zwei", series = "R", volume = "1.5", added = "2026-12-30").including(Field.LENT_TO, "Ben").including(Field.LENT_ON, "2026-12-31"),
            Book("buecher-ohne-00000000000000aa", title = "=Formel", authors = listOf("Platon", "Homer"), added = "2026-12-30"), Book("isbn-$i2", isbn = i2, title = "-3 Grad", added = "2026-12-30").including(Field.WISH, "ja"))
        for (language in listOf("de", "en")) { Language.choose(language); val text = b.toCsv()
            for (read in listOf("de", "en")) { Language.choose(read)
                for (effectiveMap in listOf(false, true)) plan(text, b, effectiveMap).let { assertEquals(Triple(0, 0, 3), Triple(it.new.size, it.changes.size, it.unchanged), "$language → $read: ${it.changes}"); assertEquals(emptyList(), it.skipped + it.hints) }
                plan(text).let { p -> assertEquals(emptyList(), p.skipped + p.hints); assertEquals(b.all, p.new.sortedBy { it.id }, "$language → $read, leere App") } } }
    }
    @Test fun gapsOrTable() {
        val b = library(Book("isbn-$i1", isbn = i1, title = "Alt", publisher = "", pages = 100), Book("buecher-ohne-00000000000000aa", title = "Tipfehler"))
        val t = "Titel;Verlag;Seiten;ISBN;Verliehen an;Wunsch;YAShelf-ID\nNeu;V;200;$i1;Ben;ja;isbn-$i1\nTippfehler;;;;;;buecher-ohne-00000000000000aa\n"
        plan(t, b).let { assertEquals(mapOf(Books.PUBLISHER to "V"), it.changes.single().second, "weder Titel noch Verleih noch Wunsch"); assertEquals(1, it.unchanged); assertEquals(0, it.new.size) }
        plan(t, b, true).let { assertEquals(mapOf(Field.TITLE to "Neu", Books.PUBLISHER to "V", Books.PAGES to "200", Field.LENT_TO to "Ben", Field.LENT_ON to "2027-01-01"), it.changes[0].second); assertEquals(mapOf(Field.TITLE to "Tippfehler"), it.changes[1].second) }
        assertEquals(1, plan("Titel;ISBN;Verlag\n;$i1;\n", b, true).unchanged, "leere Zellen löschen nichts")
        val g = library(Book("isbn-$i1", isbn = i1, title = "A", isRead = true)); assertEquals(mapOf(Books.READ to ""), plan("ISBN;Gelesen\n$i1;nein\n", g, true).changes.single().second); assertEquals(1, plan("ISBN;Gelesen\n$i1;nein\n", g).unchanged)
    }
    @Test fun goodreads() {
        val p = plan("Book Id,Title,Author,Author l-f,Additional Authors,ISBN,ISBN13,My Rating,Average Rating,Publisher,Binding,Number of Pages,Year Published,Original Publication Year,Date Read,Date Added,Bookshelves,Bookshelves with positions,Exclusive Shelf,My Review,Spoiler,Private Notes,Read Count,Owned Copies\n" +
            "1,\"Abgrund (Parabel, #2)\",Philine  Pohlmann,\"Pohlmann, Philine\",\"Ben Ort, Eva Adam\",\"=\"\"3000000010\"\"\",\"=\"\"$i1\"\"\",4,3.9,V,Paperback,320,2024,2001,2025/01/02,2025/01/03,\"regal, read\",,read,\"Gut<br/>Sehr <i>gut</i>\",,Notiz,1,0\n" +
            "2,Ebbe,Eva Adam,\"Adam, Eva\",,\"=\"\"\"\"\",\"=\"\"\"\"\",0,3.9,,,,,,,2025/01/03,to-read,,to-read,,,,0,0\n3,Eigenes,Eva Adam,\"Adam, Eva\",,,,0,,,,,,,,2025/01/03,to-read,,to-read,,,,0,1\n4,Gerade,Eva Adam,\"Adam, Eva\",,,,0,,,,,,,,2025/01/03,currently-reading,,currently-reading,,,,0,0\n")
        assertEquals(emptyList(), p.skipped + p.hints); val (a, e, o, g) = p.new
        assertEquals(Book("isbn-$i1", isbn = i1, title = "Abgrund", series = "Parabel", volume = "2", authors = listOf("Philine Pohlmann", "Ben Ort", "Eva Adam"), rating = 4.0, publisher = "V", format = "Paperback", pages = 320, published = "2024", added = "2025-01-03", tags = listOf("regal"), isRead = true, note = "Gut\nSehr gut\n\nNotiz"), a)
        assertEquals(listOf(true, false, false), listOf(e, o, g).map { it.wish }); assertFalse(listOf(e, o, g).any { it.isRead || it.rating != null || it.tags.isNotEmpty() })
    }
    @Test fun openreadsStorygraphLibrarything() {
        plan("title,subtitle,author,description,status,favourite,deleted,rating,pages,publication_year,isbn,olid,tags,my_review,notes,book_format,readings,date_added,date_modified\n" +
            "Abgrund,U,\"Eva Adam, Ben Ort\",Text,finished,false,false,4.5,320,2024,$i1,,a b|||||c,R,N,hardcover,,2025-01-03T10:11:12.000,\nEbbe,,Eva Adam,,planned,false,false,,,,,,,,,,,2025-01-03T10:11:12.000,\nWeg,,Eva Adam,,finished,false,true,,,,,,,,,,,,\n").let { p ->
            assertEquals(listOf("Zeile 4: in der anderen App gelöscht"), p.skipped); assertEquals(emptyList(), p.hints)
            assertEquals(Book("isbn-$i1", isbn = i1, title = "Abgrund", subtitle = "U", authors = listOf("Eva Adam", "Ben Ort"), description = "Text", rating = 4.5, pages = 320, published = "2024", tags = listOf("a b", "c"), note = "R\n\nN", format = "hardcover", isRead = true, added = "2025-01-03"), p.new[0]); assertTrue(p.new[1].wish) }
        plan("Title,Authors,Contributors,ISBN/UID,Format,Read Status,Date Added,Last Date Read,Star Rating,Review,Tags,Owned?\nAbgrund,Eva Adam,,$i1,paperback,read,2025/01/03,,4.25,,x,Yes\nEbbe,Eva Adam,,0a1b2c3d-1111-2222-3333-444455556666,digital,to-read,2025/01/03,,,,,No\nFlut,Eva Adam,,,digital,to-read,2025/01/03,,,,,Yes\n").let { p ->
            assertEquals(emptyList(), p.skipped + p.hints); assertEquals(listOf(true to false, false to true, false to false), p.new.map { it.isRead to it.wish }); assertEquals(4.25, p.new[0].rating); assertEquals("", p.new[1].isbn) }
        val lt = "Title\tPrimary Author\tSecondary Author\tISBNs\tCollections\tTags\tRating\nAbgrund\tAdam, Eva\tOrt, Ben|von Berg, Anna\t3000000010, $i1\tYour library, To read\tx, y\t4.5\nEbbe\tPohlmann, Philine P.\t\t[$i2]\tWishlist\t\t\n"
        val d = byteArrayOf(0xff.toByte(), 0xfe.toByte()) + lt.toByteArray(Charsets.UTF_16LE); val t = CsvImport.table(CsvImport.text(d)); val p = CsvImport.makePlan(t, CsvImport.assignColumns(t, Books), library(), false, "2027-01-01")
        assertEquals(listOf("Philine P. Pohlmann"), p.new[1].authors); assertEquals("Eva Adam", p.new[0].authors[0]); assertEquals(3, p.new[0].authors.size, "${p.new[0].authors}"); assertTrue("Anna von Berg" in p.new[0].authors && "Ben Ort" in p.new[0].authors, "${p.new[0].authors}"); assertEquals(listOf(false, true), p.new.map { it.wish }); assertEquals(i2, p.new[1].isbn)
    }
    @Test fun languages() {
        for ((k, w) in mapOf("fr" to "Titre;Auteur;Éditeur;Année;Pages;Note;Lu;Genre;Tome;Série;Prix|oui|Policier", "es" to "Título;Autor;Editorial;Año;Páginas;Valoración;Leído;Género;Tomo;Serie;Precio|sí|Novela negra", "it" to "Titolo;Autore;Editore;Anno;Pagine;Voto;Letto;Genere;Volume;Collana;Prezzo|sì|Giallo",
            "pt" to "Título;Autor;Editora;Ano;Páginas;Nota;Lido;Gênero;Volume;Coleção;Preço|sim|Policial", "nl" to "Titel;Schrijver;Uitgever;Jaar;Bladzijden;Waardering;Gelezen;Genre;Deel;Reeks;Prijs|ja|Misdaad", "pl" to "Tytuł;Autor;Wydawnictwo;Rok wydania;Liczba stron;Ocena;Przeczytane;Gatunek;Tom;Cykl;Cena|tak|Kryminał",
            "cs" to "Název;Autor;Nakladatelství;Rok vydání;Počet stran;Hodnocení;Přečteno;Žánr;Díl;Série;Cena|ano|Detektivka", "sv" to "Titel;Författare;Förlag;Utgivningsår;Antal sidor;Betyg;Läst;Genre;Del;Serie;Pris|ja|Deckare", "da" to "Titel;Forfatter;Forlag;Udgivelsesår;Antal sider;Vurdering;Læst;Genre;Bind;Serie;Pris|ja|Krimi",
            "no" to "Tittel;Forfatter;Forlag;Utgivelsesår;Antall sider;Karakter;Lest;Sjanger;Bind;Serie;Pris|ja|Krim", "tr" to "Kitap Adı;Yazar;Yayınevi;Yayın Yılı;Sayfa Sayısı;Puan;Okundu;Tür;Cilt;Dizi;Fiyat|evet|Polisiye", "ru" to "Название;Автор;Издательство;Год издания;Страниц;Оценка;Прочитано;Жанр;Том;Серия;Цена|да|Детектив",
            "en" to "Title;Author;Publisher;Year;Pages;Rating;Read;Genre;Volume;Series;Price|yes|Crime", "de" to "Titel;Autor;Verlag;Erscheinungsjahr;Seitenzahl;Sterne;Gelesen;Kategorie;Teil;Serie;Preis|ja|Krimi")) { val (header, ja, genre) = w.split('|')
            val p = plan("$header\nAbc;Eva Adam;V;2024;320;4,5;$ja;$genre;2;R;9,99\n"); assertEquals(emptyList(), p.skipped + p.hints, k)
            assertEquals(Book("", title = "Abc", authors = listOf("Eva Adam"), publisher = "V", published = "2024", pages = 320, rating = 4.5, isRead = true, genres = listOf("Krimi"), volume = "2", series = "R", added = "2027-01-01").fieldValues, p.new.single().fieldValues, k) }
        // same word, different meaning
        fun fields(header: String) = CsvImport.assignColumns(CsvImport.table(header), Books)
        assertEquals(Field.RATING, fields("Titre;Auteur;Note")[2]); assertEquals(Field.NOTE, fields("Titolo;Autore;Note")[2])
        // Table of names: only known fields, never two fields for one word in one language
        val isKnown = CsvImport.targetFields(Books).map { it.secretKey } + listOf("lesestatus", "besitz", "entfernt")
        for ((k, t) in COLUMNS) { val n = t.split(';', '\n').map { it.trim() }.filter { it.isNotEmpty() }.map { it.split('=').also { x -> assertEquals(2, x.size, "$k: $x") } }; assertEquals(emptyList(), n.map { it[0] }.filter { it !in isKnown }, k)
            assertEquals(emptyMap(), n.flatMap { (f, w) -> w.split('|').map { sortForm(it) to f }.distinct() }.groupBy { it.first }.filter { it.value.size > 1 }, k); assertFalse(n.any { (_, w) -> w.split('|').any { sortForm(it).isEmpty() } }, k) }
    }
    @Test fun edgeCases() {
        val p = plan("Titel;Autor;ISBN;Erschienen;Bewertung;Seiten;Gelesen;Hinzugefügt\nA;X Y;9,78E+12;;;;;\nB;X Y;9783000000011;03/04/2025;9;viele;vielleicht;\nC;X Y;300000001;1.2.2025;;1.234;;31.12.2026\n;X Y;;;;;;\nC;X Y;;;;;;\nD;X Y;;;;;;;;zu viel\n")
        assertEquals(listOf("B", "C"), p.new.map { it.title }); assertEquals(4, p.skipped.size, "${p.skipped}"); assertTrue("9,78E+12" in p.skipped[0] && p.skipped[0].startsWith("Zeile 2")); assertEquals(5, p.hints.size, "${p.hints}")
        assertEquals("2025", p.new[0].published, "Tag oder Monat unklar: nur das Jahr"); assertEquals("", p.new[0].isbn); assertEquals(1234, p.new[1].pages); assertEquals("2025-02-01", p.new[1].published); assertEquals("2026-12-31", p.new[1].added)
        fun tag(vararg d: String) = plan("Titel,Added\n" + d.withIndex().joinToString("\n") { "T${it.index},${it.value}" }).new.map { it.added }
        assertEquals(listOf("2025-03-04", "2025-03-25"), tag("03/04/2025", "03/25/2025")); assertEquals(listOf("2025-04-03", "2025-03-25"), tag("03/04/2025", "25/03/2025")); assertEquals("2027-01-01", tag("31.02.2025").single())
        // Character set, delimiters, line endings, broken files
        assertEquals("Größe – „x“", CsvImport.table(CsvImport.text("Titel;Autor\r\n\"Größe – „x“\";A\r\n".toByteArray(charset("windows-1252")))).rows.single().second[0])
        assertEquals(listOf("a \"b\" c", "x\ny"), CsvImport.table("sep=,\nTitel,Notiz\n\"a \"b\" c\",\"x\ny\"").rows.single().second); assertEquals(4, CsvImport.table("\nTitel\n\nA\n").rows.single().first)
        for (d in listOf("PK\u0003\u0004".toByteArray(), byteArrayOf(65, 0, 66), "".toByteArray(), "Titel\n\"offen\n".toByteArray())) assertFailsWith<CsvImport.Failure> { CsvImport.table(CsvImport.text(d)) }
        plan("Title,ISBN,ISBN13\nA,3000000010,$i1\nB,\"9,78E+12\",$i2\n").let { assertEquals(emptyList(), it.skipped + it.hints, "eine gültige genügt"); assertEquals(listOf(i1, i2), it.new.map { b -> b.isbn }) }
        assertEquals(listOf("Ben Ort", "Anna von Berg"), plan("Titel;Autor\nA;\"Ort, Ben; von Berg, Anna\"\n").new.single().authors)
        // with and without ISBN: the same book, not a second one
        val without = library(Book("buecher-ohne-1", title = "Abgrund", authors = listOf("Eva Adam"))); plan("Titel;Autor;ISBN\nAbgrund;Eva Adam;$i1\n", without).let { assertEquals(0, it.new.size); assertEquals(1, it.hints.size) }
        assertEquals(2, plan("Titel;Autor;Band\nComic;Eva Adam;1\nComic;Eva Adam;2\n").new.map { it.id }.distinct().size)
        // two authors with one comma are not "last name, first name"
        assertEquals(listOf("Eva Adam", "Ben Ort"), plan("Titel;Autoren\nA;\"Eva Adam, Ben Ort\"\n").new.single().authors)
    }
    @Test fun largeTable() { val n = 5000; val b = library(*Array(n) { Book("b$it", title = "Titel $it", authors = listOf("Eva Adam")) }); val text = "Titel;Autor;Verlag\n" + (0 until n * 2).joinToString("\n") { "Titel $it;Eva Adam;V" }
        plan(text, b); val s = System.nanoTime(); val p = plan(text, b); val ms = (System.nanoTime() - s) / 1_000_000; assertEquals(n to n, p.new.size to p.changes.size); println("10000 Zeilen: $ms ms"); assertTrue(ms < 5000, "$ms ms") }
}
