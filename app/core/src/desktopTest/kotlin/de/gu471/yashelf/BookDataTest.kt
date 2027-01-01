package de.gu471.yashelf

import de.gu471.yashelf.collection.books.*
import java.io.IOException
import kotlin.test.*

class BookDataTest {
    private val isbn = "9783551551672"
    private fun field(tag: String, vararg u: Pair<String, String>) = "<datafield tag=\"$tag\">" + u.joinToString("") { "<subfield code=\"${it.first}\">${it.second}</subfield>" } + "</datafield>"
    private fun marcRecord(vararg f: String) = "<record xmlns=\"http://www.loc.gov/MARC21/slim\">${f.joinToString("")}</record>"
    private fun reply(vararg s: String) = "<r xmlns=\"http://www.loc.gov/zing/srw/\"><records>${s.joinToString("") { "<record><recordData>$it</recordData></record>" }}</records></r>".encodeToByteArray()
    private val printRecord = marcRecord(field("020", "a" to isbn), field("041", "a" to "ger"), field("100", "a" to "Adam, A. B.", "4" to "aut"), field("700", "a" to "Zett, Eva", "4" to "trl"),
        field("245", "a" to "\u0098Die\u009c Probe", "b" to "Roman"), field("264", "b" to "Verlag X", "c" to "Februar 2021"), field("300", "a" to "383 Seiten"),
        field("490", "a" to "Piper", "v" to "30503"), field("800", "t" to "Probenreihe", "v" to "[Band 2]"), field("653", "a" to "(Produktform)Paperback"), field("653", "a" to "Aliens"), field("653", "a" to "Bestseller"),
        field("856", "3" to "Inhaltstext", "u" to "https://x/blurb"))
    private val online = marcRecord(field("020", "a" to isbn), field("245", "a" to "Online"), field("300", "a" to "Online-Ressource"))
    private val foreign = marcRecord(field("020", "a" to "9783423214124"), field("245", "a" to "Fremd"), field("300", "a" to "9 Seiten"))
    private val picture = ByteArray(2000).also { it[0] = 0xFF.toByte(); it[1] = 0xD8.toByte() }

    @Test fun nationalLibrary() {
        val f = BookData { u -> when { "sru" in u -> reply(foreign, online, printRecord); "blurb" in u -> "<html><head>x</head><body>A &amp; B<br/><br/>C&#8211;D<br/>Quelle/Source: <a>b</a></body></html>".encodeToByteArray(); "dnb.de/opac" in u -> picture; else -> null } }.searchFor(isbn)
        assertEquals(Book("isbn-$isbn", isbn, "Die Probe", "", listOf("A. B. Adam"), listOf("Eva Zett"), "Verlag X", "2021", 383, "de", series = "Probenreihe", volume = "2",
            description = "A & B\n\nC–D", keywords = listOf("Aliens")), f.item)
        assertContentEquals(picture, f.picture); assertTrue(f.errorText.isEmpty())
    }
    @Test fun fallbackSourceAndPlaceholderImage() {
        val ol = """{"ISBN:$isbn":{"title":"Oktave","subtitle":"Science Fiction Thriller","authors":[{"name":"T. A"}],"pagination":"212","publish_date":"Apr 06, 2018"}}"""
        val f = BookData { u -> when { "sru" in u -> reply(foreign); "api/books" in u -> ol.encodeToByteArray(); "opac" in u -> "<html>".encodeToByteArray(); else -> null } }.searchFor(isbn)
        assertEquals("Oktave", f.item.title); assertEquals(212, f.item.pages); assertEquals("2018", f.item.published); assertNull(f.picture)
    }
    @Test fun networkErrorIsNotEmptyResult() {
        val f = BookData { throw IOException("no network") }.searchFor(isbn); assertTrue(f.isBlankResult); assertEquals(5, f.errorText.size)
        val nothing = BookData { u -> if ("sru" in u) reply() else null }.searchFor(isbn); assertTrue(nothing.isBlankResult); assertTrue(nothing.errorText.isEmpty())
    }
    private fun k10(vararg s: String) = BookData { u -> if ("k10plus" in u) reply(*s) else null }.searchFor(isbn).item
    @Test fun unionCatalogTest() {
        val b = k10(marcRecord(field("020", "a" to "3551551677"), field("041", "a" to "spa"), field("100", "a" to "Adam, Zoe", "0" to "(DE-588)1"), field("700", "a" to "Zett, Eva", "e" to "HerausgeberIn"), field("700", "a" to "Bach, Udo", "e" to "VerfasserIn"),
            field("245", "a" to "Prueba"), field("264", "b" to "\"Casa\"", "c" to "2009"), field("300", "a" to "[32], 431, 8 S"), field("490", "a" to "Ensayos", "v" to "42")))
        assertEquals(Book("isbn-$isbn", isbn, "Prueba", authors = listOf("Zoe Adam", "Udo Bach"), publisher = "Casa", published = "2009", pages = 431, language = "es"), b, "publisher series does not count as series")
    }
    @Test fun originalScriptBeforeTransliteration() {
        val b = k10(marcRecord(field("020", "a" to isbn), field("100", "6" to "880-03", "a" to "Probev, Ivan", "e" to "VerfasserIn"), field("245", "6" to "880-01", "a" to "Proba"), field("264", "b" to "Dom"), field("300", "a" to "346 Seiten"),
            field("880", "6" to "100-03/Cyrl", "a" to "Пробев, Иван", "e" to "VerfasserIn"), field("880", "6" to "245-01/Cyrl", "a" to "Проба")))
        assertEquals("Проба", b.title); assertEquals(listOf("Иван Пробев"), b.authors); assertEquals("Dom", b.publisher)
    }
    @Test fun otherEdition() {
        fun volume(isbn: String, vararg surplus: String) = marcRecord(field("020", "a" to isbn), field("041", "a" to "ger"), field("100", "a" to "Adam, A. B.", "4" to "aut"), field("245", "a" to "Die Probe"), field("264", "b" to "Haus", "c" to "2024"),
            field("490", "a" to "Adam, A. B., Die Reihe", "v" to "1"), field("490", "a" to "Die Reihe / A. B. Adam", "v" to "Buch 1"), *surplus)
        var question = ""; val d = BookData { u -> question = java.net.URLDecoder.decode(u, "UTF-8"); reply(volume("9783423214124"), volume(isbn, field("300", "a" to "155 Seiten")), marcRecord(field("245", "a" to "Anderes"))) }
        val a = d.editions("Die Reihe: \"Die Probe\"", "A. B. Adam"); assertTrue("tit all \"Die Reihe Die Probe\" and per all \"A. B. Adam\"" in question, question)
        assertNull(a.errorText); assertEquals(listOf("Die Probe", "Die Probe", "Anderes"), a.hits.map { it.title }); assertEquals(listOf("Die Probe", "Anderes"), Books.uniqueWorks(a.hits).map { it.title }, "the same work only once"); assertEquals(155, a.hits[0].pages, "printed edition first")
        assertEquals(mapOf(Field.TITLE to "Die Probe", Books.AUTHORS to "A. B. Adam", Field.SERIES to "Die Reihe", Field.VOLUME to "1", Books.LANGUAGE to "de"), Books.fromEdition(Book("x", isbn = "9783000001017"), a.hits[0]), "nothing of the edition")
        assertEquals(setOf(Books.AUTHORS, Books.LANGUAGE), Books.fromEdition(Book("x", title = "Meins", series = "Eigene"), a.hits[0]).keys, "own data stays")
        val asking = mutableListOf<String>(); BookData { u -> asking += java.net.URLDecoder.decode(u, "UTF-8"); reply() }.editions("Die Probe Haus 1961", ""); assertEquals(listOf("tit all", "woe all"), asking.map { it.substringAfter("query=").take(7) }, "search everywhere without results")
        question = ""; assertTrue(d.editions(" ?", "Adam").hits.isEmpty()); assertEquals("", question, "no query without title")
        assertNotNull(BookData { throw IOException("no network") }.editions("Probe", "").errorText)
    }
    @Test fun printedIsbn() {
        for (t in listOf("ISBN 978-3-551-55167-2", "ISBN-13: 978-3-551-55167-2", "lSBN 3-551-55167-7", "ISBN-10 3 551 55167 7 DM 12,80", "Printed\n9783551551672", "ISBN 3-55l-55167-7", "ISBN 3–551–55167–7\n2. Auflage 1999")) assertEquals("9783551551672", Isbn.fromText(t), t)
        for (t in listOf("3-551-55167-7", "ISBN 3-551-55167-8", "Telefon 0355 1551672", "ISBN", "978-3-551-55167-3", "")) assertNull(Isbn.fromText(t), t)
    }
    @Test fun mergeItems() {
        val including = Book("m", isbn = isbn, title = "Die Probe", publisher = "Haus", tags = listOf("Regal"), note = "Eins", added = "2026-12-31"); val without = Book("o", title = "Die Probe", publisher = "Anders", pages = 9, isRead = true, rating = 4.5, tags = listOf("regal", "Geschenk"), note = "Zwei", added = "2026-12-01", series = "R", volume = "2")
        assertEquals(Book("m", isbn = isbn, title = "Die Probe", publisher = "Haus", pages = 9, isRead = true, rating = 4.5, tags = listOf("Regal", "Geschenk"), note = "Eins\n\nZwei", added = "2026-12-01", series = "R", volume = "2"), Books.mergedInto(including, without))
        assertEquals("o", Listing.duplicate(listOf(including, without), including, Books)?.id); assertEquals("m", Listing.duplicate(listOf(including, without), without, Books)?.id)
        assertNull(Listing.duplicate(listOf(including, Book("n", isbn = "9783000001017", title = "Die Probe")), including, Books), "two editions"); assertNull(Listing.duplicate(listOf(without, Book("o2", title = "Die Probe")), without, Books), "two copies")
    }
    @Test fun advertisingIsNoSubtitle() { fun u(t: String) = Cleanup.title("Die Probe", t, "", "").subtitle
        for (w in listOf("Roman - Das große Epos vom Autor von X", "Thriller – Der Bestseller", "Roman", "roman - x ; Thriller")) assertEquals("", u(w), w)
        for (w in listOf("Romanze - ein Versuch", "Am Rand der Wüste", "Ein Roman - in Briefen", "Roman-Biografie")) assertEquals(w, u(w)) }
    @Test fun lending() {
        for ((t, expected) in listOf("1.1.2027" to "2027-01-01", "31. 12. 2026" to "2026-12-31", "2026-2-3" to "2026-02-03", "29.2.2028" to "2028-02-29", "29.2.2027" to null, "31.4.2027" to null, "1.13.2027" to null, "0.1.2027" to null, "2027" to null, "" to null, "gestern" to null)) assertEquals(expected, parseDate(t), t)
        val a = Book("a", isbn = isbn, title = "Die Probe").including(Field.LENT_TO, "Anna").including(Field.LENT_ON, "2026-12-01"); val b = Book("b", title = "Die Probe"); val c = b.including(Field.LENT_TO, "Ben")
        assertTrue(Listing.matchesSelection(a, Filter(lent = true), Books)); assertFalse(Listing.matchesSelection(b, Filter(lent = true), Books)); assertTrue(Listing.matchesSelection(a, Filter(search = "anna"), Books)); assertEquals("", a.including(Field.WISH, "yes").lentTo)
        Books.mergedInto(b, a).let { assertEquals("Anna" to "2026-12-01", it.lentTo to it.lentOn) }; Books.mergedInto(c, a).let { assertEquals("Ben" to "", it.lentTo to it.lentOn, "not Ben's name with Anna's day") }
        assertEquals(listOf("a", "z", "b"), Listing.sortedItems(listOf(b, Book("z").including(Field.LENT_ON, "2027-01-01"), a), Sorting.LENT).map { it.id })
    }
    @Test fun csv() { var n = 0L
        fun library(vararg b: Item) = Library.of(b.flatMap { x -> x.values.map { Change(x.id, it.key.key, it.value, 1, "t", ++n) } })
        val b = library(Book("a", isbn = isbn, title = "Zwei; \"Proben\"", authors = listOf("Eva Adam", "Ben Ort"), genres = listOf("Crime"), rating = 4.5, isRead = true, published = "2025-12-31", note = "- eins\n- zwei").including(Field.COVER, "geheim.jpg").including(Field.LENT_TO, "Ben"),
            Book("w", title = "=HYPERLINK(1)").including(Field.WISH, "yes"))
        Language.choose("de"); val t = try { b.toCsv() } finally { Language.choose("en") }; assertTrue(t.startsWith("\uFEFFTitel;Untertitel;Autoren;Reihe;Band;Klappentext;")); assertFalse("geheim.jpg" in t); assertTrue("\r\n'=HYPERLINK(1);" in t, "formula defused"); assertTrue("\"Zwei; \"\"Proben\"\"\";;Eva Adam, Ben Ort;" in t); assertTrue("\"- eins\n- zwei\"" in t)
        for (w in listOf(";4,5;", ";2025-12-31;", ";Krimi;", ";Ben;")) assertTrue(w in t, w); val header = t.lines().first().split(';'); val wish = t.split("\r\n").first { "HYPERLINK" in it }.split(';'); assertEquals(header.size, wish.size); assertEquals("ja", wish[header.indexOf("Wunsch")])
        b.toCsv().let { assertTrue(it.startsWith("\uFEFFTitle,")); assertTrue("\"Eva Adam, Ben Ort\"" in it && ",Crime," in it && ",4.5," in it, it) }
    }
    @Test fun assignSeries() {
        fun t(title: String, series: String) = Cleanup.title(title, "", series, "2").title
        assertEquals("Die Probe", t("Die Probe – Adam’s Welt", "Adam's Welt-Serie")); assertEquals("Die Probe", t("Die Probe (Adams Welt)", "Adams Welt")); assertEquals("Die Probe: Teil - eins", t("Die Probe: Teil - eins", "Adams Welt"))
        assertEquals("Adams Welt: Die Probe", t("Adams Welt: Die Probe", "Adams Welt"), "stays at the front"); assertEquals("Adams Welt", t("Adams Welt", "Adams Welt"))
        val present = listOf(Book("a", title = "A", series = "Adam’s Welt"), Book("b", title = "B", series = "Eine Serie")); fun r(n: String) = Listing.harmonizeSeries(present, Book("x", series = n, volume = "2")).series
        assertEquals("Adam’s Welt", r("Adam's Welt-Serie")); assertEquals("Adams Mond", r("Adams Mond")); assertEquals("", r("")); assertEquals("Serie", r("Serie"))
    }
    @Test fun identifierWithoutIsbn() {
        val k = Books.identifierWithoutNumber("Die Probe", "Eva Adam"); assertEquals("books-without-eccd2972145eec70", k, "is written in the files, must never change")
        assertEquals(k, Books.identifierWithoutNumber("die  Probe!", "Adam, Eva")); assertNotEquals(k, Books.identifierWithoutNumber("Die Probe", "Eva Bach"))
        val a = Book("t", isbn = isbn, title = "Die Probe", authors = listOf("Eva Adam"), publisher = "Haus", pages = 9); assertEquals(Book(k, title = "Die Probe", authors = listOf("Eva Adam"), publisher = "Haus", pages = 9), Books.withoutNumber(a, true))
        assertEquals(Book(k, title = "Die Probe", authors = listOf("Eva Adam")), Books.withoutNumber(a, false))
    }
    @Test fun textLinesOnlyOnSecondTime() { val t = TextLines(2); t.adding(listOf("Die Probe", "~ —")); assertEquals(emptyList(), t.rows); t.adding(listOf("DIE PROBE", "Eva Adam")); t.adding(listOf("Eva Adam", "~ —", "Die Probe")); assertEquals(listOf("Eva Adam", "DIE PROBE"), t.rows) }
    @Test fun unionCatalogOnlyForGaps() { val asked = mutableListOf<String>(); BookData { u -> asked += u; if ("services.dnb" in u) reply(printRecord) else null }.searchFor(isbn); assertTrue(asked.none { "k10plus" in it }) }
    @Test fun completesOnlyEmptyFields() {
        val old = Book("a", title = "Meins", series = "R"); val e = Books.completedWith(old, Book("b", title = "X", pages = 5, series = "Q", volume = "9"))
        assertEquals(Book("a", title = "Meins", series = "R", pages = 5), e)
        val p = Book("a", title = "Parabel: Am Rand der Wüste"); assertEquals(p, Books.completedWith(p, Book("b", subtitle = Cleanup.title("Parabel", "am Rand der Wüste ; Roman", "", "").subtitle)))
    }
    @Test fun genres() {
        fun g(vararg f: String, genreForm: String = "", ddc: String = "830") = BookData.genres(f.toList(), listOf(genreForm), listOf(ddc, "B"))
        assertEquals(listOf("Science Fiction", "Horror"), g("(VLB-WN)2131: Taschenbuch / Belletristik/Science Fiction", "horror", "weltraumhorror"))
        assertEquals(listOf("Science Fiction", "Thriller"), g("(BISAC Subject Heading)FIC028020", "(BISAC Subject Heading)FIC015000", "(BISAC Subject Heading)PET006000", "SF", "Thriller"), "only the first BISAC code counts")
        assertEquals(listOf("Science Fiction", "Space Opera"), g("SpaceOpera")); assertEquals(listOf("Thriller"), g(genreForm = "Krimis, Thriller, Spionage"))
        assertEquals(listOf("Non-fiction"), g(ddc = "153.4")); assertEquals(emptyList(), g(genreForm = "Belletristische Darstellung"))
    }
    @Test fun fetchOnlyMissing() {
        val asked = mutableListOf<String>(); val d = BookData { asked += it; null }
        d.searchFor("9783551551672", withDetails = false); assertEquals(true, asked.isNotEmpty() && asked.none { "services.dnb.de" in it || "api/books" in it }, "$asked")
        asked.clear(); d.searchFor("9783551551672", withPicture = false); assertEquals(true, asked.none { "cover" in it }, "$asked")
    }
    @Test fun tidyRecognizedText() = assertEquals("Ein Raumschiff fliegt los.\n\nSci-Fi am Rand", tidyRecognizedText("Ein Raum-\nschiff fliegt\nlos.\n\n~ — =\n\nSci-Fi\nam Rand\n\u000c"))
    @Test fun imageRemnantsDroppedWordsKept() {
        fun w(row: Int, certain: Int, t: String, paragraph: Int = 1) = "5\t1\t1\t$paragraph\t$row\t1\t0\t0\t9\t9\t$certain\t$t"
        assertEquals("Es war Gravitation da\n\nEnde", fromTsv(listOf("level\t…", w(1, 95, "Es"), w(1, 90, "war"), w(1, 20, "Gravitation"), w(1, 40, "ur"), w(1, 96, "da"),
            w(1, 91, "Ende", 2), w(1, 25, "RER", 3), w(1, 30, "eEn", 3)).joinToString("\n")).text)
    }
    @Test fun photoGuideTriggersFourTimes() {
        val f = PhotoGuide(); val form = .75f; val opened = mutableListOf<Int>()
        fun book(mx: Float, my: Float, b: Float = .5f) = listOf(Corner(mx - b / 2, my - .3f), Corner(mx + b / 2, my - .3f), Corner(mx + b / 2, my + .3f), Corner(mx - b / 2, my + .3f))
        assertEquals(null, f.picture(null, 9.0, form).target); assertEquals("A little further away.", f.picture(book(.5f, .5f, .9f), 9.0, form).hint)
        repeat(9) { assertEquals(false, f.picture(book(.5f, .5f), 9.0, form).trigger, "the center is not a dot") }
        for ((x, y) in listOf(.6f to .62f, .4f to .62f, .4f to .38f, .6f to .38f)) { var n = 0
            while (true) { val s = f.picture(book(x, y), if (n < 5) 1.0 else 9.0, form); n++; if (s.trigger) { opened += s.target!!; f.done += s.target!!; break }; check(n < 12) { s.hint } }
            assertEquals(true, n >= 7, "blurred does not count: $n") }
        assertEquals(setOf(0, 1, 2, 3), opened.toSet()); assertEquals(false, f.picture(book(.6f, .62f), 9.0, form).trigger)
    }
}
