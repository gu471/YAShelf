package de.gu471.yashelf.ui

import de.gu471.yashelf.*
import de.gu471.yashelf.collection.books.*
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.IOException
import kotlin.io.path.createTempDirectory
import kotlin.test.*

class StoreSourceTest {
    private val o = createTempDirectory("books").toFile(); @AfterTest fun removed() { o.deleteRecursively() }
    private val picture = ByteArray(2000).also { it[0] = 0xFF.toByte(); it[1] = 0xD8.toByte() }
    private var network = true
    private fun q() = StoreSource(Store(File(o, "l"), File(o, "p"), "pc"), File(o, "cover"), BookData { u -> if (!network) throw IOException("kein Netz")
        when { "api/books" in u -> """{"ISBN:9783551551672":{"title":"Aus dem Netz","number_of_pages":7}}""".encodeToByteArray(); "opac/mvb" in u -> picture; else -> null } }, { "2026-12-30" })

    @Test fun networkNoticeStaysDismissed() { val a = q(); assertTrue(a.networkNoticeOpen); a.networkNoticeSeen(); assertFalse(a.networkNoticeOpen); assertFalse(q().networkNoticeOpen, "auch nach dem Neustart") }

    @Test fun createDuplicateAndInvalid() = runBlocking {
        val q = q(); val e = q.createEntry("978-3-551-55167-2"); assertEquals("Angelegt: Aus dem Netz", e.statusMessage)
        assertTrue(q.createEntry("9783551551672").statusMessage.startsWith("Schon vorhanden")); assertNull(q.createEntry("123").id); assertEquals(1, q.library.items.size)
        val b = q().library.items.single(); assertEquals("2026-12-30", b.added); assertContentEquals(picture, q.picture(b.cover)); assertNull(q.picture("../l/tagebuch-pc.jsonl"))
    }
    @Test fun createWithoutIsbn() = runBlocking {
        val q = q(); val new = Books.withoutNumber(Book("", title = "Die Probe", authors = listOf("Eva Adam"), publisher = "Haus"), true); val id = q.createWithoutNumber(new).id!!
        assertEquals("2026-12-30", q.library.items.single().added); assertNull(q.createWithoutNumber(Item("x", emptyMap())).id, "ohne Titel nicht")
        val d = q.createWithoutNumber(new); assertTrue(d.duplicate); assertEquals(id, d.id); assertEquals("$id-2", q.createWithoutNumber(new, true).id); assertEquals(2, q.library.items.size)
        q.assign("isbn-9783551551672", mapOf(Books.ISBN to "9783551551672", Field.TITLE to "Anderes", Books.AUTHORS to "Udo Bach")); assertTrue(q.createWithoutNumber(Books.withoutNumber(Book("", title = "Anderes", authors = listOf("U. Bach")), false)).duplicate, "auch gegen Bücher mit ISBN")
        q.deleteEntry(id); q.deleteEntry("$id-2"); q.createWithoutNumber(Books.withoutNumber(Book("", title = "Die Probe", authors = listOf("Eva Adam")), false)); assertEquals("", q().library.items.first { it.id == id }.publisher, "Gelöschtes scheint nicht durch")
        // second device creates the same thing: one after the sync
        val b = StoreSource(Store(File(o, "l2"), File(o, "p"), "handy"), File(o, "cover"), null, { "2026-12-31" }); b.createWithoutNumber(Books.withoutNumber(Book("", title = "Die Probe", authors = listOf("Adam, Eva")), false)); q.store.publish(); b.store.publish(); q.reload()
        assertEquals(1, q.library.items.count { it.title == "Die Probe" })
    }
    @Test fun warnsIfAlreadyThereWithoutIsbn() = runBlocking {
        val q = q(); q.createWithoutNumber(Books.withoutNumber(Book("", title = "Aus dem Netz"), false)); val e = q.createEntry("9783551551672")
        assertEquals("Angelegt: Aus dem Netz. Steht auch ohne ISBN in der App: öffnen und zusammenführen.", e.statusMessage); assertTrue(e.duplicate); assertEquals("isbn-9783551551672", e.id)
        val o = q.library.items.first { it.isbn.isEmpty() }.id; q.assign(o, mapOf(Books.READ to "ja")); val before = q.store.publish(); assertNotNull(before); assertNull(q.mergeItems(e.id!!, o)); assertNotNull(q.mergeItems(e.id!!, o), "zweites Mal geht nicht")
        val b = q().library.items.single(); assertTrue(b.isRead && b.pages == 7 && b.isbn == "9783551551672", "$b"); val file = File(File(this@StoreSourceTest.o, "p"), q.store.publish()!!).readLines().drop(1); assertEquals(2, file.size, "nur Geändertes und das Löschen: $file")
    }
    @Test fun backfillIsbn() = runBlocking {
        val q = q(); val old = q.createWithoutNumber(Books.withoutNumber(Book("", title = "Eigener Titel"), false)).id!!; q.assign(old, mapOf(Field.TAGS to "Regal", Field.SEARCHED to "2026-12-01"))
        assertNull(q.backfillNumber(old, "123").id); val e = q.backfillNumber(old, "3-551-55167-7"); assertEquals("isbn-9783551551672", e.id); q.enrich(listOf(e.id!!)) { _, _ -> }
        val b = q().library.items.single(); assertEquals("Eigener Titel", b.title); assertEquals(listOf("Regal"), b.tags); assertEquals(7, b.pages, "aus dem Netz ergänzt"); assertTrue(b.cover.isNotEmpty())
        val second = q.createWithoutNumber(Books.withoutNumber(Book("", title = "Anderes"), false)).id!!; val d = q.backfillNumber(second, "9783551551672"); assertTrue(d.duplicate); assertEquals(e.id, d.id); assertEquals(2, q.library.items.size, "nichts geändert")
        // deleted earlier and added again: old data does not show through
        q.deleteEntry(e.id!!); network = false; q.backfillNumber(second, "9783551551672"); val c = q().library.items.single(); assertEquals("Anderes", c.title); assertTrue(c.tags.isEmpty() && c.pages == null, "$c")
    }
    @Test fun wishlist() = runBlocking {
        val q = q(); assertEquals("Vorgemerkt: Aus dem Netz", q.createEntry("9783551551672", true).statusMessage); val id = "isbn-9783551551672"
        assertEquals(0, q.library.items.size); assertEquals(listOf(id), q().library.wishes.map { it.id }); assertTrue(q.library.wishes.single().cover.isNotEmpty())
        val e = q.createEntry("9783551551672"); assertEquals("Steht auf deiner Wunschliste: Aus dem Netz", e.statusMessage); assertEquals(id, e.id); assertEquals(1, q.library.wishes.size, "Scannen verschiebt nichts")
        val o = Books.withoutNumber(Book("", title = "Aus dem Netz"), false); assertTrue(q.createWithoutNumber(o).duplicate); val without = q.createWithoutNumber(o, true).id!!; assertNull(Listing.duplicate(q.library.sameListing(q.library.item(without)!!), q.library.item(without)!!, Books), "Wunsch und Vorhandenes sind nicht doppelt")
        assertNull(q.mergeItems(id, without)); assertFalse(q.library.item(id)!!.wish, "eines war da"); q.assign(id, mapOf(Field.WISH to "ja", Field.ADDED to "2026-01-01"))
        assertNull(q.markReceived(id)); val b = q().library.items.single(); assertEquals("2026-12-30", b.added); assertTrue(q.library.wishes.isEmpty())
    }
    @Test fun failedSearchRememberedButNotOutage() = runBlocking {
        network = false; val q = q(); val id = q.createEntry("9783551551672").id!!; assertEquals("", q.library.items.single().wanted, "kein Netz zählt nicht als gesucht")
        network = true; q.enrich(listOf(id)) { _, _ -> }; val b = q().library.items.single()
        assertEquals("2026-12-30", b.wanted, "übersteht den Neustart"); assertEquals(listOf("Autoren", "Klappentext", "Genres"), Books.missing(b).map { it.name })
        q.setCover(id, null); assertEquals("", q.library.items.single().wanted, "Cover entfernt: wieder vormerken")
    }
    @Test fun rememberOfflineAndCompleteLater() = runBlocking {
        network = false; val q = q(); val id = q.createEntry("9783551551672").id!!; assertTrue("Fehler" in q.enrich(listOf(id)) { _, _ -> }.statusMessage)
        q.assign(id, mapOf(Field.TITLE to "Eigener Titel")); network = true
        assertEquals("0 Beschreibungen, 1 Cover und 0 Genres ergänzt (1 Bücher geprüft).", q.enrich(listOf(id)) { _, _ -> }.statusMessage)
        val b = q.library.items.single(); assertEquals("Eigener Titel", b.title); assertEquals(7, b.pages)
    }
}
