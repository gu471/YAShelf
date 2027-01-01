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
    @Test fun grosseAenderungZuruecknehmen() {
        val a = Buch("a", titel = "A", verlag = "Alt", tags = listOf("x")); val b = Buch("b", titel = "B"); val t = s("pc"); t.anlegen(listOf(a, b)); assertNull(t.letzte); t.zuruecknehmen()
        t.einspielen(listOf(Buch("n", titel = "Neu")), listOf(a to mapOf(Buecher.VERLAG to "Neu", Feld.TAGS to "x\ny"), b to mapOf(Buecher.SEITEN to "9", Buecher.VERLAG to "V"))) { Letzte("import", "2027-01-01", it, 2) }
        t.setzen(listOf(Triple("b", "verlag", "Von Hand"))); t.veroeffentlichen()
        val l = s("laptop"); l.setzen(listOf(Triple("a", "tags", "z"))); l.veroeffentlichen(); assertNull(l.letzte, "nur auf dem Gerät selbst")
        val n = s("pc"); assertEquals(Letzte("import", "2027-01-01", 1, 2), n.letzte, "übersteht Neustart und Ablegen als Paket")
        assertEquals(setOf(Ruecknahme("n", GELOESCHT, "", "", false), Ruecknahme("a", "verlag", "Alt", "Neu", false), Ruecknahme("a", "tags", "x", "x\ny", true), Ruecknahme("b", "seiten", "", "9", false), Ruecknahme("b", "verlag", "", "V", true)), n.ruecknahmen().toSet()); n.zuruecknehmen(); val nach = s("pc").laden()
        assertEquals(a.mit(Feld.TAGS, "z"), nach.eintrag("a"), "Eingabe vom anderen Gerät bleibt"); assertEquals(b.mit(Buecher.VERLAG, "Von Hand"), nach.eintrag("b")); assertEquals(listOf("Neu"), nach.geloescht.map { it.titel }); assertNull(n.letzte)
        File(o, "pc/letzte-aenderung.tsv").writeText("kaputt"); assertNull(n.letzte); n.zuruecknehmen()
    }
    @Test fun genreUmbenennenUndZurueck() {
        val a = Buch("a", titel = "A", genres = listOf("Horror", "Krimi")); val w = Buch("w", titel = "W", genres = listOf("Horror")).mit(Feld.WUNSCH, "ja"); val t = s("pc"); t.anlegen(listOf(a, w)); val vorher = t.laden().genres; assertTrue("Horror" in vorher)
        fun los(alt: String, neu: String?) { val p = umbenennen(t.laden(), Feld.GENRES, alt, neu); t.einspielen(p.neu, p.aenderungen, p.genreListe) { Letzte("viele", "2027-01-01", it, p.aenderungen.size) } }
        los("Horror", "Krimi"); var n = s("pc").laden(); assertEquals(listOf("Krimi"), n.eintrag("a")!!.genres, "nicht doppelt"); assertEquals(listOf("Krimi"), n.eintrag("w")!!.genres); assertFalse("Horror" in n.genres)
        t.zuruecknehmen(); n = s("pc").laden(); assertEquals(a, n.eintrag("a")); assertEquals(w, n.eintrag("w")); assertEquals(vorher, n.genres, "auch die Liste der Genres")
        los("Krimi", null); n = s("pc").laden(); assertEquals(listOf("Horror"), n.eintrag("a")!!.genres); assertFalse("Krimi" in n.genres)
    }
    @Test fun papierkorb() {
        val t = s("pc"); t.anlegen(listOf(buch, Buch("b", titel = "B"), Buch("leer"))); for (i in listOf("b", buch.id, "leer")) t.setzen(listOf(Triple(i, GELOESCHT, "ja")))
        assertEquals(listOf(buch.id, "b"), t.bestand().geloescht.map { it.id }, "Neuestes zuerst, Namenloses nicht"); assertEquals(buch, t.setzen(listOf(Triple(buch.id, GELOESCHT, ""))).eintraege.single(), "vollständig zurück")
    }
    @Test fun handgriff() { val b = Buch("a", titel = "A", tags = listOf("x"), gelesen = true)
        assertEquals(mapOf(Feld.TAGS to "x\ny"), Handgriff(Feld.TAGS, true, "y").auf(b)); assertEquals(emptyMap(), Handgriff(Feld.TAGS, true, "x").auf(b)); assertEquals(mapOf(Feld.TAGS to ""), Handgriff(Feld.TAGS, false, "x").auf(b)); assertEquals(emptyMap(), Handgriff(Feld.TAGS, false, "q").auf(b))
        assertEquals(emptyMap(), Handgriff(Buecher.GELESEN, true).auf(b)); assertEquals(mapOf(Buecher.GELESEN to ""), Handgriff(Buecher.GELESEN, false).auf(b))
        val l = emptyList<Handgriff>().mit(Handgriff(Buecher.GELESEN, false)).mit(Handgriff(Buecher.GELESEN, true)).mit(Handgriff(Feld.TAGS, true, "y")).mit(Handgriff(Feld.TAGS, true, "z")).mit(Handgriff(Feld.TAGS, false, "x")); assertEquals(4, l.size, "Widersprüchliches ersetzt")
        assertEquals(mapOf(Feld.TAGS to "y\nz"), l.auf(b), "gelesen ist es schon"); assertEquals(mapOf(Buecher.GELESEN to "ja"), l.auf(Buch("c", tags = listOf("y", "z")))); assertEquals(emptyMap(), l.auf(b.mit(Feld.TAGS, "y\nz"))) }
    @Test fun geloeschtesBuchNeuAnlegenZeigtNichtsAltes() {
        val t = s("pc"); t.anlegen(listOf(buch)); assertTrue(t.setzen(listOf(Triple(buch.id, GELOESCHT, "ja"))).eintraege.isEmpty())
        val neu = Buch(buch.id, isbn = buch.isbn, titel = "N"); t.anlegen(listOf(neu)); assertEquals(neu, t.laden().eintraege.single())
    }
}
