package de.gu471.yashelf

import de.gu471.yashelf.sammlung.buecher.*
import de.gu471.yashelf.sprachen.SPALTEN
import java.io.File
import kotlin.test.*

/** Die Tabellen sind nach den veröffentlichten Beschreibungen der Apps erfunden, keine echten Exporte. */
class CsvImportTest {
    @AfterTest fun zurueck() = Sprache.waehlen("de")
    private val i1 = "9783000000010"; private val i2 = "9783000000027"; private val i3 = "9783000000034"
    private fun bestand(vararg b: Eintrag): Bestand { var n = 0L; return Bestand.aus(b.flatMap { x -> x.werte.map { Aenderung(x.id, it.key.schluessel, it.value, 1, "t", ++n) } }) }
    private fun plan(text: String, b: Bestand = bestand(), gilt: Boolean = false): Importplan { val t = CsvImport.tabelle(CsvImport.text(text.encodeToByteArray())); return CsvImport.planen(t, CsvImport.zuordnen(t, Buecher), b, gilt, "2027-01-01") }

    @Test fun nummern() { for (i in listOf(i1, i2, i3)) assertEquals(i, Isbn.lesen(i), i) }

    @Test fun eigenerExportHinUndZurueck() {
        val b = bestand(Buch("isbn-$i1", isbn = i1, titel = "Zwei; \"Proben\"", untertitel = "Ein, Versuch", autoren = listOf("Eva Adam", "Ben Ort"), genres = listOf("Krimi", "Eigenes"), tags = listOf("Regal 3"), bewertung = 4.5, gelesen = true, erschienen = "2025-12-31", seiten = 1320, anmerkung = "- eins\n- zwei", reihe = "R", band = "1.5", hinzugefuegt = "2026-12-30").mit(Feld.VERLIEHEN_AN, "Ben").mit(Feld.VERLIEHEN_AM, "2026-12-31"),
            Buch("buecher-ohne-00000000000000aa", titel = "=Formel", autoren = listOf("Platon", "Homer"), hinzugefuegt = "2026-12-30"), Buch("isbn-$i2", isbn = i2, titel = "-3 Grad", hinzugefuegt = "2026-12-30").mit(Feld.WUNSCH, "ja"))
        for (sprache in listOf("de", "en")) { Sprache.waehlen(sprache); val text = b.alsCsv()
            for (lesen in listOf("de", "en")) { Sprache.waehlen(lesen)
                for (gilt in listOf(false, true)) plan(text, b, gilt).let { assertEquals(Triple(0, 0, 3), Triple(it.neu.size, it.aenderungen.size, it.unveraendert), "$sprache → $lesen: ${it.aenderungen}"); assertEquals(emptyList(), it.ausgelassen + it.hinweise) }
                plan(text).let { p -> assertEquals(emptyList(), p.ausgelassen + p.hinweise); assertEquals(b.alle, p.neu.sortedBy { it.id }, "$sprache → $lesen, leere App") } } }
    }
    @Test fun lueckenOderTabelle() {
        val b = bestand(Buch("isbn-$i1", isbn = i1, titel = "Alt", verlag = "", seiten = 100), Buch("buecher-ohne-00000000000000aa", titel = "Tipfehler"))
        val t = "Titel;Verlag;Seiten;ISBN;Verliehen an;Wunsch;YAShelf-ID\nNeu;V;200;$i1;Ben;ja;isbn-$i1\nTippfehler;;;;;;buecher-ohne-00000000000000aa\n"
        plan(t, b).let { assertEquals(mapOf(Buecher.VERLAG to "V"), it.aenderungen.single().second, "weder Titel noch Verleih noch Wunsch"); assertEquals(1, it.unveraendert); assertEquals(0, it.neu.size) }
        plan(t, b, true).let { assertEquals(mapOf(Feld.TITEL to "Neu", Buecher.VERLAG to "V", Buecher.SEITEN to "200", Feld.VERLIEHEN_AN to "Ben", Feld.VERLIEHEN_AM to "2027-01-01"), it.aenderungen[0].second); assertEquals(mapOf(Feld.TITEL to "Tippfehler"), it.aenderungen[1].second) }
        assertEquals(1, plan("Titel;ISBN;Verlag\n;$i1;\n", b, true).unveraendert, "leere Zellen löschen nichts")
        val g = bestand(Buch("isbn-$i1", isbn = i1, titel = "A", gelesen = true)); assertEquals(mapOf(Buecher.GELESEN to ""), plan("ISBN;Gelesen\n$i1;nein\n", g, true).aenderungen.single().second); assertEquals(1, plan("ISBN;Gelesen\n$i1;nein\n", g).unveraendert)
    }
    @Test fun goodreads() {
        val p = plan("Book Id,Title,Author,Author l-f,Additional Authors,ISBN,ISBN13,My Rating,Average Rating,Publisher,Binding,Number of Pages,Year Published,Original Publication Year,Date Read,Date Added,Bookshelves,Bookshelves with positions,Exclusive Shelf,My Review,Spoiler,Private Notes,Read Count,Owned Copies\n" +
            "1,\"Abgrund (Parabel, #2)\",Philine  Pohlmann,\"Pohlmann, Philine\",\"Ben Ort, Eva Adam\",\"=\"\"3000000010\"\"\",\"=\"\"$i1\"\"\",4,3.9,V,Paperback,320,2024,2001,2025/01/02,2025/01/03,\"regal, read\",,read,\"Gut<br/>Sehr <i>gut</i>\",,Notiz,1,0\n" +
            "2,Ebbe,Eva Adam,\"Adam, Eva\",,\"=\"\"\"\"\",\"=\"\"\"\"\",0,3.9,,,,,,,2025/01/03,to-read,,to-read,,,,0,0\n3,Eigenes,Eva Adam,\"Adam, Eva\",,,,0,,,,,,,,2025/01/03,to-read,,to-read,,,,0,1\n4,Gerade,Eva Adam,\"Adam, Eva\",,,,0,,,,,,,,2025/01/03,currently-reading,,currently-reading,,,,0,0\n")
        assertEquals(emptyList(), p.ausgelassen + p.hinweise); val (a, e, o, g) = p.neu
        assertEquals(Buch("isbn-$i1", isbn = i1, titel = "Abgrund", reihe = "Parabel", band = "2", autoren = listOf("Philine Pohlmann", "Ben Ort", "Eva Adam"), bewertung = 4.0, verlag = "V", format = "Paperback", seiten = 320, erschienen = "2024", hinzugefuegt = "2025-01-03", tags = listOf("regal"), gelesen = true, anmerkung = "Gut\nSehr gut\n\nNotiz"), a)
        assertEquals(listOf(true, false, false), listOf(e, o, g).map { it.wunsch }); assertFalse(listOf(e, o, g).any { it.gelesen || it.bewertung != null || it.tags.isNotEmpty() })
    }
    @Test fun openreadsStorygraphLibrarything() {
        plan("title,subtitle,author,description,status,favourite,deleted,rating,pages,publication_year,isbn,olid,tags,my_review,notes,book_format,readings,date_added,date_modified\n" +
            "Abgrund,U,\"Eva Adam, Ben Ort\",Text,finished,false,false,4.5,320,2024,$i1,,a b|||||c,R,N,hardcover,,2025-01-03T10:11:12.000,\nEbbe,,Eva Adam,,planned,false,false,,,,,,,,,,,2025-01-03T10:11:12.000,\nWeg,,Eva Adam,,finished,false,true,,,,,,,,,,,,\n").let { p ->
            assertEquals(listOf("Zeile 4: in der anderen App gelöscht"), p.ausgelassen); assertEquals(emptyList(), p.hinweise)
            assertEquals(Buch("isbn-$i1", isbn = i1, titel = "Abgrund", untertitel = "U", autoren = listOf("Eva Adam", "Ben Ort"), beschreibung = "Text", bewertung = 4.5, seiten = 320, erschienen = "2024", tags = listOf("a b", "c"), anmerkung = "R\n\nN", format = "hardcover", gelesen = true, hinzugefuegt = "2025-01-03"), p.neu[0]); assertTrue(p.neu[1].wunsch) }
        plan("Title,Authors,Contributors,ISBN/UID,Format,Read Status,Date Added,Last Date Read,Star Rating,Review,Tags,Owned?\nAbgrund,Eva Adam,,$i1,paperback,read,2025/01/03,,4.25,,x,Yes\nEbbe,Eva Adam,,0a1b2c3d-1111-2222-3333-444455556666,digital,to-read,2025/01/03,,,,,No\nFlut,Eva Adam,,,digital,to-read,2025/01/03,,,,,Yes\n").let { p ->
            assertEquals(emptyList(), p.ausgelassen + p.hinweise); assertEquals(listOf(true to false, false to true, false to false), p.neu.map { it.gelesen to it.wunsch }); assertEquals(4.25, p.neu[0].bewertung); assertEquals("", p.neu[1].isbn) }
        val lt = "Title\tPrimary Author\tSecondary Author\tISBNs\tCollections\tTags\tRating\nAbgrund\tAdam, Eva\tOrt, Ben|von Berg, Anna\t3000000010, $i1\tYour library, To read\tx, y\t4.5\nEbbe\tPohlmann, Philine P.\t\t[$i2]\tWishlist\t\t\n"
        val d = byteArrayOf(0xff.toByte(), 0xfe.toByte()) + lt.toByteArray(Charsets.UTF_16LE); val t = CsvImport.tabelle(CsvImport.text(d)); val p = CsvImport.planen(t, CsvImport.zuordnen(t, Buecher), bestand(), false, "2027-01-01")
        assertEquals(listOf("Philine P. Pohlmann"), p.neu[1].autoren); assertEquals("Eva Adam", p.neu[0].autoren[0]); assertEquals(3, p.neu[0].autoren.size, "${p.neu[0].autoren}"); assertTrue("Anna von Berg" in p.neu[0].autoren && "Ben Ort" in p.neu[0].autoren, "${p.neu[0].autoren}"); assertEquals(listOf(false, true), p.neu.map { it.wunsch }); assertEquals(i2, p.neu[1].isbn)
    }
    @Test fun sprachen() {
        for ((k, w) in mapOf("fr" to "Titre;Auteur;Éditeur;Année;Pages;Note;Lu;Genre;Tome;Série;Prix|oui|Policier", "es" to "Título;Autor;Editorial;Año;Páginas;Valoración;Leído;Género;Tomo;Serie;Precio|sí|Novela negra", "it" to "Titolo;Autore;Editore;Anno;Pagine;Voto;Letto;Genere;Volume;Collana;Prezzo|sì|Giallo",
            "pt" to "Título;Autor;Editora;Ano;Páginas;Nota;Lido;Gênero;Volume;Coleção;Preço|sim|Policial", "nl" to "Titel;Schrijver;Uitgever;Jaar;Bladzijden;Waardering;Gelezen;Genre;Deel;Reeks;Prijs|ja|Misdaad", "pl" to "Tytuł;Autor;Wydawnictwo;Rok wydania;Liczba stron;Ocena;Przeczytane;Gatunek;Tom;Cykl;Cena|tak|Kryminał",
            "cs" to "Název;Autor;Nakladatelství;Rok vydání;Počet stran;Hodnocení;Přečteno;Žánr;Díl;Série;Cena|ano|Detektivka", "sv" to "Titel;Författare;Förlag;Utgivningsår;Antal sidor;Betyg;Läst;Genre;Del;Serie;Pris|ja|Deckare", "da" to "Titel;Forfatter;Forlag;Udgivelsesår;Antal sider;Vurdering;Læst;Genre;Bind;Serie;Pris|ja|Krimi",
            "no" to "Tittel;Forfatter;Forlag;Utgivelsesår;Antall sider;Karakter;Lest;Sjanger;Bind;Serie;Pris|ja|Krim", "tr" to "Kitap Adı;Yazar;Yayınevi;Yayın Yılı;Sayfa Sayısı;Puan;Okundu;Tür;Cilt;Dizi;Fiyat|evet|Polisiye", "ru" to "Название;Автор;Издательство;Год издания;Страниц;Оценка;Прочитано;Жанр;Том;Серия;Цена|да|Детектив",
            "en" to "Title;Author;Publisher;Year;Pages;Rating;Read;Genre;Volume;Series;Price|yes|Crime", "de" to "Titel;Autor;Verlag;Erscheinungsjahr;Seitenzahl;Sterne;Gelesen;Kategorie;Teil;Serie;Preis|ja|Krimi")) { val (kopf, ja, genre) = w.split('|')
            val p = plan("$kopf\nAbc;Eva Adam;V;2024;320;4,5;$ja;$genre;2;R;9,99\n"); assertEquals(emptyList(), p.ausgelassen + p.hinweise, k)
            assertEquals(Buch("", titel = "Abc", autoren = listOf("Eva Adam"), verlag = "V", erschienen = "2024", seiten = 320, bewertung = 4.5, gelesen = true, genres = listOf("Krimi"), band = "2", reihe = "R", hinzugefuegt = "2027-01-01").werte, p.neu.single().werte, k) }
        // gleiches Wort, andere Bedeutung
        fun felder(kopf: String) = CsvImport.zuordnen(CsvImport.tabelle(kopf), Buecher)
        assertEquals(Feld.BEWERTUNG, felder("Titre;Auteur;Note")[2]); assertEquals(Feld.ANMERKUNG, felder("Titolo;Autore;Note")[2])
        // Tabelle der Namen: nur bekannte Felder, in einer Sprache nie zwei Felder für ein Wort
        val bekannt = CsvImport.ziele(Buecher).map { it.schluessel } + listOf("lesestatus", "besitz", "entfernt")
        for ((k, t) in SPALTEN) { val n = t.split(';', '\n').map { it.trim() }.filter { it.isNotEmpty() }.map { it.split('=').also { x -> assertEquals(2, x.size, "$k: $x") } }; assertEquals(emptyList(), n.map { it[0] }.filter { it !in bekannt }, k)
            assertEquals(emptyMap(), n.flatMap { (f, w) -> w.split('|').map { sortierForm(it) to f }.distinct() }.groupBy { it.first }.filter { it.value.size > 1 }, k); assertFalse(n.any { (_, w) -> w.split('|').any { sortierForm(it).isEmpty() } }, k) }
    }
    @Test fun grenzfaelle() {
        val p = plan("Titel;Autor;ISBN;Erschienen;Bewertung;Seiten;Gelesen;Hinzugefügt\nA;X Y;9,78E+12;;;;;\nB;X Y;9783000000011;03/04/2025;9;viele;vielleicht;\nC;X Y;300000001;1.2.2025;;1.234;;31.12.2026\n;X Y;;;;;;\nC;X Y;;;;;;\nD;X Y;;;;;;;;zu viel\n")
        assertEquals(listOf("B", "C"), p.neu.map { it.titel }); assertEquals(4, p.ausgelassen.size, "${p.ausgelassen}"); assertTrue("9,78E+12" in p.ausgelassen[0] && p.ausgelassen[0].startsWith("Zeile 2")); assertEquals(5, p.hinweise.size, "${p.hinweise}")
        assertEquals("2025", p.neu[0].erschienen, "Tag oder Monat unklar: nur das Jahr"); assertEquals("", p.neu[0].isbn); assertEquals(1234, p.neu[1].seiten); assertEquals("2025-02-01", p.neu[1].erschienen); assertEquals("2026-12-31", p.neu[1].hinzugefuegt)
        fun tag(vararg d: String) = plan("Titel,Added\n" + d.withIndex().joinToString("\n") { "T${it.index},${it.value}" }).neu.map { it.hinzugefuegt }
        assertEquals(listOf("2025-03-04", "2025-03-25"), tag("03/04/2025", "03/25/2025")); assertEquals(listOf("2025-04-03", "2025-03-25"), tag("03/04/2025", "25/03/2025")); assertEquals("2027-01-01", tag("31.02.2025").single())
        // Zeichensatz, Trennzeichen, Zeilenenden, kaputte Dateien
        assertEquals("Größe – „x“", CsvImport.tabelle(CsvImport.text("Titel;Autor\r\n\"Größe – „x“\";A\r\n".toByteArray(charset("windows-1252")))).zeilen.single().second[0])
        assertEquals(listOf("a \"b\" c", "x\ny"), CsvImport.tabelle("sep=,\nTitel,Notiz\n\"a \"b\" c\",\"x\ny\"").zeilen.single().second); assertEquals(4, CsvImport.tabelle("\nTitel\n\nA\n").zeilen.single().first)
        for (d in listOf("PK\u0003\u0004".toByteArray(), byteArrayOf(65, 0, 66), "".toByteArray(), "Titel\n\"offen\n".toByteArray())) assertFailsWith<CsvImport.Fehler> { CsvImport.tabelle(CsvImport.text(d)) }
        plan("Title,ISBN,ISBN13\nA,3000000010,$i1\nB,\"9,78E+12\",$i2\n").let { assertEquals(emptyList(), it.ausgelassen + it.hinweise, "eine gültige genügt"); assertEquals(listOf(i1, i2), it.neu.map { b -> b.isbn }) }
        assertEquals(listOf("Ben Ort", "Anna von Berg"), plan("Titel;Autor\nA;\"Ort, Ben; von Berg, Anna\"\n").neu.single().autoren)
        // mit und ohne ISBN: dasselbe Buch, kein zweites
        val ohne = bestand(Buch("buecher-ohne-1", titel = "Abgrund", autoren = listOf("Eva Adam"))); plan("Titel;Autor;ISBN\nAbgrund;Eva Adam;$i1\n", ohne).let { assertEquals(0, it.neu.size); assertEquals(1, it.hinweise.size) }
        assertEquals(2, plan("Titel;Autor;Band\nComic;Eva Adam;1\nComic;Eva Adam;2\n").neu.map { it.id }.distinct().size)
        // zwei Autoren mit einem Komma sind keine „Nachname, Vorname“
        assertEquals(listOf("Eva Adam", "Ben Ort"), plan("Titel;Autoren\nA;\"Eva Adam, Ben Ort\"\n").neu.single().autoren)
    }
    @Test fun grosseTabelle() { val n = 5000; val b = bestand(*Array(n) { Buch("b$it", titel = "Titel $it", autoren = listOf("Eva Adam")) }); val text = "Titel;Autor;Verlag\n" + (0 until n * 2).joinToString("\n") { "Titel $it;Eva Adam;V" }
        plan(text, b); val s = System.nanoTime(); val p = plan(text, b); val ms = (System.nanoTime() - s) / 1_000_000; assertEquals(n to n, p.neu.size to p.aenderungen.size); println("10000 Zeilen: $ms ms"); assertTrue(ms < 5000, "$ms ms") }
}
