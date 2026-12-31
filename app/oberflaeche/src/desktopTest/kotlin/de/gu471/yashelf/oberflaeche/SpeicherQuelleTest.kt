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
