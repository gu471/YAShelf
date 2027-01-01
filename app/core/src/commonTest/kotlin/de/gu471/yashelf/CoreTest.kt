package de.gu471.yashelf

import de.gu471.yashelf.collection.books.*
import kotlin.test.*

class CoreTest {
    @Test fun isbn() {
        assertEquals("9783551551672", Isbn.read("978-3-551-55167-2"))
        assertEquals("9783551551672", Isbn.read("3551551677"))
        assertNull(Isbn.read("9783551551673"), "wrong check digit")
        assertNull(Isbn.read("4006381333931"), "ordinary product code")
        assertEquals("9798000000014", Isbn.read("9798000000014"))
    }
    private fun a(field: String, value: String, timestamp: Long, g: String = "pc", n: Long = timestamp, id: String = "x") = Change(id, field, value, timestamp, g, n)

    @Test fun latestInputWinsRegardlessOfOrder() {
        val l = listOf(a("title", "alt", 1), a("title", "new", 2, "laptop"), a("read", "yes", 1, "laptop"))
        for (r in listOf(l, l.reversed())) Library.of(r).items.single().let { assertEquals("new", it.title); assertTrue(it.isRead) }
    }
    @Test fun deletedAndGenres() {
        val b = Library.of(listOf(a("title", "T", 1), a(DELETED, "yes", 2), a("Western", "yes", 1, id = GENRE_LIST), a("Horror", "", 1, id = GENRE_LIST)))
        assertTrue(b.items.isEmpty()); assertTrue("Western" in b.genres); assertFalse("Horror" in b.genres); assertTrue("General fiction" in b.genres)
    }
    private val l = listOf(
        Book("1", title = "Über den Wolken", authors = listOf("Anna Zett"), pages = 300, isbn = "9783551551672"),
        Book("2", title = "Parabel 10", series = "Parabel", volume = "10", authors = listOf("Zoe Adam")),
        Book("3", title = "Parabel 2", series = "Parabel", volume = "2", pages = 90, isRead = true, genres = listOf("Horror")))
    @Test fun onSort() {
        fun s(n: Sorting, ab: Boolean = false) = Listing.sortedItems(l, n, ab).joinToString("") { it.id }
        assertEquals("321", s(Sorting.SERIES), "volume 2 before 10, without series at the end"); assertEquals("321", s(Sorting.TITLE))
        assertEquals("213", s(Books.BY_AUTHOR)); assertEquals("312", s(Books.BY_PAGES)); assertEquals("132", s(Books.BY_PAGES, true), "without value at the end when descending too")
    }
    @Test fun titleStartsWithSeries() {
        fun p(id: String, t: String, r: String, b: String) = Book(id, title = t, series = r, volume = b)
        val l = listOf(p("3", "Parabel 3: Ebbe", "Parabel", "3"), p("1", "Parabel: Am Rand der Wüste", "Parabel", "1"), p("2", "Parabel 2: Jenseits", "Parabel", "2"),
            p("0", "Oktave", "Oktave", "1"), p("9", "Parabelwelt", "", ""), p("8", "Nabel", "Parabel", "7"))
        assertEquals("801239", Listing.sortedItems(l, Sorting.TITLE).joinToString("") { it.id })
        assertEquals("932108", Listing.sortedItems(l, Sorting.TITLE, true).joinToString("") { it.id })
    }
    @Test fun searchFor() {
        fun f(x: Filter) = l.filter { Listing.matchesSelection(it, x, Books) }.joinToString("") { it.id }
        assertEquals("1", f(Filter("wolken zett"))); assertEquals("1", f(Filter("uber"))); assertEquals("1", f(Filter("978-3-551-55167-2")))
        assertEquals("3", f(Filter("parabel", done = true))); assertEquals("3", f(Filter(genres = Selection("Horror")))); assertEquals("123", f(Filter(" ")))
    }
    @Test fun missingVolumes() = assertEquals(listOf(1, 3, 4, 5, 6, 7, 8, 9), Listing.missingVolumes(l))
    @Test fun cleanUp() {
        assertEquals(Cleanup.TitleParts("Die Kinder", "", "Moor-Saga", "1"), Cleanup.title("Die Kinder (Moor-Saga, #1)", "", "Moor Saga", "1"))
        assertEquals(Cleanup.TitleParts("Krieg", "", "The Lighthouse War", "1"), Cleanup.title("Krieg (The Lighthouse War #1)", "Roman", "", ""))
        assertEquals("Oktave 3", Cleanup.title("Oktave 3: Science Fiction Thriller (German Edition)", "", "", "").title)
        assertEquals("E. V. Bach", Cleanup.name("E.V. Bach")); assertEquals("Philine P. Pohlmann", Cleanup.name("Philine P Pohlmann"))
        assertEquals(listOf("Science Fiction", "Adventure"), Cleanup.genres("Science Fiction & Fantasy,Science Fiction,Adventure"))
    }
    @Test fun enrich() {
        val b = listOf(Book("a", isbn = "1", title = "T"))
        assertEquals(listOf("Science Fiction", "Space Opera", "Horror"), Cleanup.enrich(b, "# x\n1\tgenres\tHorror, Space Opera\tDNB\n").single().genres)
        assertFailsWith<BookshelfCsv.Failure> { Cleanup.enrich(b, "2\tvolume\t1") }; assertFailsWith<BookshelfCsv.Failure> { Cleanup.enrich(b, "1\tbnad\t1") }
    }
    private val header = "\"Book Id\",\"ISBN\",\"Title\",\"Subtitle\",\"Read\",\"Description\",\"Date added\"\n"
    @Test fun brokenQuotesAndLineBreaks() {
        val b = BookshelfCsv.read(header + "\"1\",\"9783551551672\",\"A \"\"B\"\"\",\"\",1,\"Er sagte: \"ja\", dann\n\"nein\",\"doch\"\",\"2025-12-12\"\n" +
            "\"2\",\"9783423214124\",\"C\",\"\",0,,\"2025-10-17\"\n")
        assertEquals(2, b.size); assertEquals("A \"B\"", b[0].title); assertEquals("Er sagte: \"ja\", dann\n\"nein\",\"doch\"", b[0].description)
        assertTrue(b[0].isRead); assertEquals("", b[1].description); assertEquals("2025-10-17", b[1].added)
    }
    @Test fun foreignCsvIsRejected() { assertFailsWith<BookshelfCsv.Failure> { BookshelfCsv.read("a,b\n1,2\n") } }
}
