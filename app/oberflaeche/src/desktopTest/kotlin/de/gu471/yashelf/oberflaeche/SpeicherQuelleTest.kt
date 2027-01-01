package de.gu471.yashelf.oberflaeche

import de.gu471.yashelf.*
import de.gu471.yashelf.sammlung.buecher.*
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.IOException
import kotlin.io.path.createTempDirectory
import kotlin.test.*

class SpeicherQuelleTest {
    private val o = createTempDirectory("books").toFile(); @AfterTest fun weg() { o.deleteRecursively() }
    private val bild = ByteArray(2000).also { it[0] = 0xFF.toByte(); it[1] = 0xD8.toByte() }
    private var netz = true
    private fun q() = SpeicherQuelle(Speicher(File(o, "l"), File(o, "p"), "pc"), File(o, "cover"), Buchdaten { u -> if (!netz) throw IOException("kein Netz")
        when { "api/books" in u -> """{"ISBN:9783551551672":{"title":"Aus dem Netz","number_of_pages":7}}""".encodeToByteArray(); "opac/mvb" in u -> bild; else -> null } }, { "2026-12-30" })

    @Test fun netzHinweisBleibtWeggeklickt() { val a = q(); assertTrue(a.netzHinweisOffen); a.netzHinweisGelesen(); assertFalse(a.netzHinweisOffen); assertFalse(q().netzHinweisOffen, "auch nach dem Neustart") }

    @Test fun anlegenDoppeltUndUngueltig() = runBlocking {
        val q = q(); val e = q.anlegen("978-3-551-55167-2"); assertEquals("Angelegt: Aus dem Netz", e.meldung)
        assertTrue(q.anlegen("9783551551672").meldung.startsWith("Schon vorhanden")); assertNull(q.anlegen("123").id); assertEquals(1, q.bestand.eintraege.size)
        val b = q().bestand.eintraege.single(); assertEquals("2026-12-30", b.hinzugefuegt); assertContentEquals(bild, q.bild(b.cover)); assertNull(q.bild("../l/tagebuch-pc.jsonl"))
    }
    @Test fun ohneIsbnAnlegen() = runBlocking {
        val q = q(); val neu = Buecher.ohneNummer(Buch("", titel = "Die Probe", autoren = listOf("Eva Adam"), verlag = "Haus"), true); val id = q.anlegenOhneNummer(neu).id!!
        assertEquals("2026-12-30", q.bestand.eintraege.single().hinzugefuegt); assertNull(q.anlegenOhneNummer(Eintrag("x", emptyMap())).id, "ohne Titel nicht")
        val d = q.anlegenOhneNummer(neu); assertTrue(d.doppelt); assertEquals(id, d.id); assertEquals("$id-2", q.anlegenOhneNummer(neu, true).id); assertEquals(2, q.bestand.eintraege.size)
        q.setzen("isbn-9783551551672", mapOf(Buecher.ISBN to "9783551551672", Feld.TITEL to "Anderes", Buecher.AUTOREN to "Udo Bach")); assertTrue(q.anlegenOhneNummer(Buecher.ohneNummer(Buch("", titel = "Anderes", autoren = listOf("U. Bach")), false)).doppelt, "auch gegen Bücher mit ISBN")
        q.loeschen(id); q.loeschen("$id-2"); q.anlegenOhneNummer(Buecher.ohneNummer(Buch("", titel = "Die Probe", autoren = listOf("Eva Adam")), false)); assertEquals("", q().bestand.eintraege.first { it.id == id }.verlag, "Gelöschtes scheint nicht durch")
        // zweites Gerät legt dasselbe an: nach dem Abgleich eines
        val b = SpeicherQuelle(Speicher(File(o, "l2"), File(o, "p"), "handy"), File(o, "cover"), null, { "2026-12-31" }); b.anlegenOhneNummer(Buecher.ohneNummer(Buch("", titel = "Die Probe", autoren = listOf("Adam, Eva")), false)); q.speicher.veroeffentlichen(); b.speicher.veroeffentlichen(); q.neuLaden()
        assertEquals(1, q.bestand.eintraege.count { it.titel == "Die Probe" })
    }
    @Test fun warntWennSchonOhneIsbnDa() = runBlocking {
        val q = q(); q.anlegenOhneNummer(Buecher.ohneNummer(Buch("", titel = "Aus dem Netz"), false)); val e = q.anlegen("9783551551672")
        assertEquals("Angelegt: Aus dem Netz. Steht auch ohne ISBN in der App: öffnen und zusammenführen.", e.meldung); assertTrue(e.doppelt); assertEquals("isbn-9783551551672", e.id)
        val o = q.bestand.eintraege.first { it.isbn.isEmpty() }.id; q.setzen(o, mapOf(Buecher.GELESEN to "ja")); val vorher = q.speicher.veroeffentlichen(); assertNotNull(vorher); assertNull(q.zusammenfuehren(e.id!!, o)); assertNotNull(q.zusammenfuehren(e.id!!, o), "zweites Mal geht nicht")
        val b = q().bestand.eintraege.single(); assertTrue(b.gelesen && b.seiten == 7 && b.isbn == "9783551551672", "$b"); val datei = File(File(this@SpeicherQuelleTest.o, "p"), q.speicher.veroeffentlichen()!!).readLines().drop(1); assertEquals(2, datei.size, "nur Geändertes und das Löschen: $datei")
    }
    @Test fun isbnNachtragen() = runBlocking {
        val q = q(); val alt = q.anlegenOhneNummer(Buecher.ohneNummer(Buch("", titel = "Eigener Titel"), false)).id!!; q.setzen(alt, mapOf(Feld.TAGS to "Regal", Feld.GESUCHT to "2026-12-01"))
        assertNull(q.nummerNachtragen(alt, "123").id); val e = q.nummerNachtragen(alt, "3-551-55167-7"); assertEquals("isbn-9783551551672", e.id); q.ergaenzen(listOf(e.id!!)) { _, _ -> }
        val b = q().bestand.eintraege.single(); assertEquals("Eigener Titel", b.titel); assertEquals(listOf("Regal"), b.tags); assertEquals(7, b.seiten, "aus dem Netz ergänzt"); assertTrue(b.cover.isNotEmpty())
        val zwei = q.anlegenOhneNummer(Buecher.ohneNummer(Buch("", titel = "Anderes"), false)).id!!; val d = q.nummerNachtragen(zwei, "9783551551672"); assertTrue(d.doppelt); assertEquals(e.id, d.id); assertEquals(2, q.bestand.eintraege.size, "nichts geändert")
        // früher gelöscht und neu nachgetragen: Altes scheint nicht durch
        q.loeschen(e.id!!); netz = false; q.nummerNachtragen(zwei, "9783551551672"); val c = q().bestand.eintraege.single(); assertEquals("Anderes", c.titel); assertTrue(c.tags.isEmpty() && c.seiten == null, "$c")
    }
    @Test fun wunschliste() = runBlocking {
        val q = q(); assertEquals("Vorgemerkt: Aus dem Netz", q.anlegen("9783551551672", true).meldung); val id = "isbn-9783551551672"
        assertEquals(0, q.bestand.eintraege.size); assertEquals(listOf(id), q().bestand.wuensche.map { it.id }); assertTrue(q.bestand.wuensche.single().cover.isNotEmpty())
        val e = q.anlegen("9783551551672"); assertEquals("Steht auf deiner Wunschliste: Aus dem Netz", e.meldung); assertEquals(id, e.id); assertEquals(1, q.bestand.wuensche.size, "Scannen verschiebt nichts")
        val o = Buecher.ohneNummer(Buch("", titel = "Aus dem Netz"), false); assertTrue(q.anlegenOhneNummer(o).doppelt); val ohne = q.anlegenOhneNummer(o, true).id!!; assertNull(Liste.doppelt(q.bestand.gleicheListe(q.bestand.eintrag(ohne)!!), q.bestand.eintrag(ohne)!!, Buecher), "Wunsch und Vorhandenes sind nicht doppelt")
        assertNull(q.zusammenfuehren(id, ohne)); assertFalse(q.bestand.eintrag(id)!!.wunsch, "eines war da"); q.setzen(id, mapOf(Feld.WUNSCH to "ja", Feld.HINZUGEFUEGT to "2026-01-01"))
        assertNull(q.erhalten(id)); val b = q().bestand.eintraege.single(); assertEquals("2026-12-30", b.hinzugefuegt); assertTrue(q.bestand.wuensche.isEmpty())
    }
    @Test fun erfolgloseSucheWirdGemerktStoerungNicht() = runBlocking {
        netz = false; val q = q(); val id = q.anlegen("9783551551672").id!!; assertEquals("", q.bestand.eintraege.single().gesucht, "kein Netz zählt nicht als gesucht")
        netz = true; q.ergaenzen(listOf(id)) { _, _ -> }; val b = q().bestand.eintraege.single()
        assertEquals("2026-12-30", b.gesucht, "übersteht den Neustart"); assertEquals(listOf("Autoren", "Klappentext", "Genres"), Buecher.fehlt(b).map { it.name })
        q.coverSetzen(id, null); assertEquals("", q.bestand.eintraege.single().gesucht, "Cover entfernt: wieder vormerken")
    }
    @Test fun ohneNetzMerkenUndSpaeterErgaenzen() = runBlocking {
        netz = false; val q = q(); val id = q.anlegen("9783551551672").id!!; assertTrue("Fehler" in q.ergaenzen(listOf(id)) { _, _ -> }.meldung)
        q.setzen(id, mapOf(Feld.TITEL to "Eigener Titel")); netz = true
        assertEquals("0 Beschreibungen, 1 Cover und 0 Genres ergänzt (1 Bücher geprüft).", q.ergaenzen(listOf(id)) { _, _ -> }.meldung)
        val b = q.bestand.eintraege.single(); assertEquals("Eigener Titel", b.titel); assertEquals(7, b.seiten)
    }
}
