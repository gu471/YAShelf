package de.gu471.yashelf

import java.io.File
import java.io.IOException
import kotlin.io.path.createTempDirectory
import kotlin.test.*

class DatenordnerTest {
    private val o = createTempDirectory("ordner").toFile(); @AfterTest fun weg() { o.setWritable(true); o.deleteRecursively() }
    private fun datei(p: String, t: String) = File(o, p).apply { parentFile.mkdirs(); writeText(t) }

    @Test fun zielErkennen() { assertEquals(File(o, "neu"), Datenordner.ziel(" ~/neu ", o)); assertFailsWith<IOException> { Datenordner.ziel("neu", o) }; assertFailsWith<IOException> { Datenordner.ziel(datei("d", "x").path, o) }
        datei("voll/brief.txt", "x"); assertEquals(File(o, "voll/YAShelf"), Datenordner.ziel("${o.path}/voll", o)); datei("alt/pakete/pc-1-2.jsonl", "x"); datei("alt/brief.txt", "x"); assertEquals(File(o, "alt"), Datenordner.ziel("${o.path}/alt", o)); assertTrue(Datenordner.hatDaten(File(o, "alt"))) }

    @Test fun kopierenOhneVerlust() { datei("a/pakete/pc-1-2.jsonl", "eins"); datei("a/cover/b-1.jpg", "bild"); datei("a/pakete/.pc-3-4.jsonl.tmp", "halb"); datei("b/pakete/handy-1-1.jsonl", "zwei"); val a = File(o, "a"); val b = File(o, "b")
        assertEquals(2, Datenordner.kopieren(a, b)); assertEquals(setOf("pc-1-2.jsonl", "handy-1-1.jsonl"), File(b, "pakete").list()!!.toSet()); assertEquals("bild", File(b, "cover/b-1.jpg").readText()); assertEquals("eins", File(a, "pakete/pc-1-2.jsonl").readText()); assertEquals(0, Datenordner.kopieren(a, b)); assertEquals(0, Datenordner.kopieren(a, a)) }
    @Test fun fremdeSammlungBleibtUnberuehrt() { datei("a/pakete/pc-1-2.jsonl", "eins"); datei("a/cover/b-1.jpg", "bild"); datei("b/pakete/pc-1-2.jsonl", "ganz anders"); assertFailsWith<IOException> { Datenordner.kopieren(File(o, "a"), File(o, "b")) }; assertEquals("ganz anders", File(o, "b/pakete/pc-1-2.jsonl").readText()); assertFalse(File(o, "b/cover/b-1.jpg").exists()) }
    @Test fun nichtBeschreibbar() { val z = File(o, "zu").apply { mkdirs(); setWritable(false) }; if (!z.canWrite()) assertFailsWith<IOException> { Datenordner.anlegen(z) }; z.setWritable(true) }

    @Test fun einstellungenBleiben() { val f = File(o, "l/einstellungen.tsv"); Einstellungen(f).apply { assertNull(get("a")); setzen("a" to "1", "b" to "x = y") }; Einstellungen(f).apply { assertEquals("x = y", get("b")); setzen("a" to "2") }; assertEquals("2", Einstellungen(f)["a"]); assertEquals("x = y", Einstellungen(f)["b"]) }
}
