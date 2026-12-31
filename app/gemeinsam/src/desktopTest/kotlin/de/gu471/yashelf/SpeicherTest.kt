package de.gu471.yashelf

import de.gu471.yashelf.sammlung.buecher.*
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.*

class SpeicherTest {
    private val o = createTempDirectory("books").toFile(); private val pakete = File(o, "pakete"); private var zeit = 0L
    private fun s(g: String) = Speicher(File(o, g), pakete, g) { ++zeit }.also { it.laden() }
    @AfterTest fun weg() { o.deleteRecursively() }
    private val buch = Buch("isbn-9783551551672", isbn = "9783551551672", titel = "Zeile 1\nZeile 2 \"q\"", genres = listOf("Horror", "Krimi"), seiten = 5, gelesen = true)

    @Test fun hinUndZurueckUndZweiGeraete() {
        val pc = s("pc"); assertEquals(1, pc.anlegen(listOf(buch, buch)).size); assertEquals(0, pc.anlegen(listOf(buch)).size)
        assertEquals(buch, s("pc").laden().eintraege.single(), "Tagebuch übersteht Neustart")
        assertNotNull(pc.veroeffentlichen()); assertNull(pc.veroeffentlichen())
        val laptop = s("laptop"); laptop.setzen(listOf(Triple(buch.id, "tags", "Aliens"))); laptop.veroeffentlichen()
        assertEquals(buch.mit(Feld.TAGS, "Aliens"), s("pc").laden().eintraege.single())
        val t = s("pc"); t.setzen(listOf(Triple(buch.id, "titel", "neu"))); t.veroeffentlichen()
        assertEquals(3, pakete.list()!!.size); assertEquals("neu", s("laptop").laden().eintraege.single().titel)
    }
    @Test fun abgeschnitteneZeileUndNeueresFormat() {
        val t = s("pc"); t.anlegen(listOf(buch)); File(o, "pc/tagebuch-pc.jsonl").appendText("{\"id\":\"ka")
        val n = s("pc"); assertEquals(buch, n.laden().eintraege.single()); n.setzen(listOf(Triple(buch.id, "band", "2")))
        assertEquals("2", s("pc").laden().eintraege.single().band)
        File(pakete, "mini-1-1.jsonl").writeText("{\"format\":99}\n"); File(pakete, "pc-1-2 (1).jsonl").writeText("x")
        val g = s("pc"); assertTrue(g.gesperrt); assertEquals(2, g.probleme.size); assertFailsWith<IllegalStateException> { g.setzen(listOf(Triple("a", "b", "c"))) }
    }
    @Test fun geloeschtesBuchNeuAnlegenZeigtNichtsAltes() {
        val t = s("pc"); t.anlegen(listOf(buch)); assertTrue(t.setzen(listOf(Triple(buch.id, GELOESCHT, "ja"))).eintraege.isEmpty())
        val neu = Buch(buch.id, isbn = buch.isbn, titel = "N"); t.anlegen(listOf(neu)); assertEquals(neu, t.laden().eintraege.single())
    }
}
