package de.gu471.yashelf

import de.gu471.yashelf.collection.books.*
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.*

class StoreTest {
    private val o = createTempDirectory("books").toFile(); private val packagesDir = File(o, "pakete"); private var timestamp = 0L
    private fun s(g: String) = Store(File(o, g), packagesDir, g) { ++timestamp }.also { it.load() }
    @AfterTest fun removed() { o.deleteRecursively() }
    private val book = Book("isbn-9783551551672", isbn = "9783551551672", title = "Zeile 1\nZeile 2 \"q\"", genres = listOf("Horror", "Krimi"), pages = 5, isRead = true)

    @Test fun roundTripAndTwoDevices() {
        val pc = s("pc"); assertEquals(1, pc.createEntry(listOf(book, book)).size); assertEquals(0, pc.createEntry(listOf(book)).size)
        assertEquals(book, s("pc").load().items.single(), "Tagebuch übersteht Neustart")
        assertNotNull(pc.publish()); assertNull(pc.publish())
        val laptop = s("laptop"); laptop.assign(listOf(Triple(book.id, "tags", "Aliens"))); laptop.publish()
        assertEquals(book.including(Field.TAGS, "Aliens"), s("pc").load().items.single())
        val t = s("pc"); t.assign(listOf(Triple(book.id, "titel", "neu"))); t.publish()
        assertEquals(3, packagesDir.list()!!.size); assertEquals("neu", s("laptop").load().items.single().title)
    }
    @Test fun truncatedRowAndNewerFormat() {
        val t = s("pc"); t.createEntry(listOf(book)); File(o, "pc/tagebuch-pc.jsonl").appendText("{\"id\":\"ka")
        val n = s("pc"); assertEquals(book, n.load().items.single()); n.assign(listOf(Triple(book.id, "band", "2")))
        assertEquals("2", s("pc").load().items.single().volume)
        File(packagesDir, "mini-1-1.jsonl").writeText("{\"format\":99}\n"); File(packagesDir, "pc-1-2 (1).jsonl").writeText("x")
        val g = s("pc"); assertTrue(g.locked); assertEquals(2, g.problems.size); assertFailsWith<IllegalStateException> { g.assign(listOf(Triple("a", "b", "c"))) }
    }
    @Test fun revertLargeChange() {
        val a = Book("a", title = "A", publisher = "Alt", tags = listOf("x")); val b = Book("b", title = "B"); val t = s("pc"); t.createEntry(listOf(a, b)); assertNull(t.lastOne); t.revert()
        t.install(listOf(Book("n", title = "Neu")), listOf(a to mapOf(Books.PUBLISHER to "Neu", Field.TAGS to "x\ny"), b to mapOf(Books.PAGES to "9", Books.PUBLISHER to "V"))) { LastBatch("import", "2027-01-01", it, 2) }
        t.assign(listOf(Triple("b", "verlag", "Von Hand"))); t.publish()
        val l = s("laptop"); l.assign(listOf(Triple("a", "tags", "z"))); l.publish(); assertNull(l.lastOne, "nur auf dem Gerät selbst")
        val n = s("pc"); assertEquals(LastBatch("import", "2027-01-01", 1, 2), n.lastOne, "übersteht Neustart und Ablegen als Paket")
        assertEquals(setOf(Revert("n", DELETED, "", "", false), Revert("a", "verlag", "Alt", "Neu", false), Revert("a", "tags", "x", "x\ny", true), Revert("b", "seiten", "", "9", false), Revert("b", "verlag", "", "V", true)), n.reverts().toSet()); n.revert(); val dest = s("pc").load()
        assertEquals(a.including(Field.TAGS, "z"), dest.item("a"), "Eingabe vom anderen Gerät bleibt"); assertEquals(b.including(Books.PUBLISHER, "Von Hand"), dest.item("b")); assertEquals(listOf("Neu"), dest.deleted.map { it.title }); assertNull(n.lastOne)
        File(o, "pc/letzte-aenderung.tsv").writeText("kaputt"); assertNull(n.lastOne); n.revert()
    }
    @Test fun renameGenreAndBack() {
        val a = Book("a", title = "A", genres = listOf("Horror", "Krimi")); val w = Book("w", title = "W", genres = listOf("Horror")).including(Field.WISH, "ja"); val t = s("pc"); t.createEntry(listOf(a, w)); val before = t.load().genres; assertTrue("Horror" in before)
        fun go(old: String, new: String?) { val p = renameValue(t.load(), Field.GENRES, old, new); t.install(p.new, p.changes, p.genreList) { LastBatch("viele", "2027-01-01", it, p.changes.size) } }
        go("Horror", "Krimi"); var n = s("pc").load(); assertEquals(listOf("Krimi"), n.item("a")!!.genres, "nicht doppelt"); assertEquals(listOf("Krimi"), n.item("w")!!.genres); assertFalse("Horror" in n.genres)
        t.revert(); n = s("pc").load(); assertEquals(a, n.item("a")); assertEquals(w, n.item("w")); assertEquals(before, n.genres, "auch die Liste der Genres")
        go("Krimi", null); n = s("pc").load(); assertEquals(listOf("Horror"), n.item("a")!!.genres); assertFalse("Krimi" in n.genres)
    }
    @Test fun trash() {
        val t = s("pc"); t.createEntry(listOf(book, Book("b", title = "B"), Book("leer"))); for (i in listOf("b", book.id, "leer")) t.assign(listOf(Triple(i, DELETED, "ja")))
        assertEquals(listOf(book.id, "b"), t.library().deleted.map { it.id }, "Neuestes zuerst, Namenloses nicht"); assertEquals(book, t.assign(listOf(Triple(book.id, DELETED, ""))).items.single(), "vollständig zurück")
    }
    @Test fun bulkAction() { val b = Book("a", title = "A", tags = listOf("x"), isRead = true)
        assertEquals(mapOf(Field.TAGS to "x\ny"), BulkAction(Field.TAGS, true, "y").expanded(b)); assertEquals(emptyMap(), BulkAction(Field.TAGS, true, "x").expanded(b)); assertEquals(mapOf(Field.TAGS to ""), BulkAction(Field.TAGS, false, "x").expanded(b)); assertEquals(emptyMap(), BulkAction(Field.TAGS, false, "q").expanded(b))
        assertEquals(emptyMap(), BulkAction(Books.READ, true).expanded(b)); assertEquals(mapOf(Books.READ to ""), BulkAction(Books.READ, false).expanded(b))
        val l = emptyList<BulkAction>().including(BulkAction(Books.READ, false)).including(BulkAction(Books.READ, true)).including(BulkAction(Field.TAGS, true, "y")).including(BulkAction(Field.TAGS, true, "z")).including(BulkAction(Field.TAGS, false, "x")); assertEquals(4, l.size, "Widersprüchliches ersetzt")
        assertEquals(mapOf(Field.TAGS to "y\nz"), l.expanded(b), "gelesen ist es schon"); assertEquals(mapOf(Books.READ to "ja"), l.expanded(Book("c", tags = listOf("y", "z")))); assertEquals(emptyMap(), l.expanded(b.including(Field.TAGS, "y\nz"))) }
    @Test fun recreatingDeletedBookShowsNothingOld() {
        val t = s("pc"); t.createEntry(listOf(book)); assertTrue(t.assign(listOf(Triple(book.id, DELETED, "ja"))).items.isEmpty())
        val new = Book(book.id, isbn = book.isbn, title = "N"); t.createEntry(listOf(new)); assertEquals(new, t.load().items.single())
    }
}
