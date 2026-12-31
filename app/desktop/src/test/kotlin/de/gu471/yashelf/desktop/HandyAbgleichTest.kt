package de.gu471.yashelf.desktop

import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.*

class HandyAbgleichTest {
    private val o = createTempDirectory("books").toFile(); private val hier = mapOf("cover" to File(o, "hc"), "pakete" to File(o, "hp")); private val dort = File(o, "dort")
    @AfterTest fun weg() { o.deleteRecursively() }
    /** Handy als Ordner; versteht nur die Befehle, die der Abgleich nutzt. */
    private inner class Probe(val geraete: String = "abc\tdevice", val kuerzen: Boolean = false) : Adb() {
        override fun holen(vararg a: String) = runCatching {
            val b = if (a[0] == "-s") a.drop(2) else a.toList(); fun d(p: String) = File(dort, p.removePrefix(HandyAbgleich.BASIS))
            when { b[0] == "devices" -> "List\n$geraete\n".encodeToByteArray(); "pm" in b -> "package:x".encodeToByteArray(); "ls" in b -> d(b.last()).list()!!.joinToString("\n").encodeToByteArray()
                "cat" in b -> d(b.last()).readBytes().let { if (kuerzen) it.copyOf(1) else it }; "stat" in b -> "${d(b.last()).length()}\n".encodeToByteArray()
                b[0] == "push" -> { File(b[1]).copyTo(d(b[2])); ByteArray(0) }; "mv" in b -> { check(d(b[2]).renameTo(d(b[3]))); ByteArray(0) }; else -> ByteArray(0) } }
    }
    private fun lege(f: File, t: String) { f.parentFile.mkdirs(); f.writeText(t) }
    private fun abgleich(p: Probe) = HandyAbgleich(p) {}.abgleichen(hier)
    @Test fun beideRichtungenOhneUeberschreiben() {
        lege(File(dort, "pakete/handy-1-5.jsonl"), "vom handy"); lege(File(dort, "pakete/laptop-1-2.jsonl"), "gleich"); lege(File(dort, "cover/alt.jpg.tmp"), "Rest"); File(dort, "cover").mkdirs()
        lege(File(o, "hp/laptop-1-2.jsonl"), "gleich"); lege(File(o, "hp/laptop-3-4.jsonl"), "neu"); lege(File(o, "hc/isbn-1-ab.jpg"), "bild"); lege(File(o, "hp/x (1).jsonl"), "Konflikt")
        assertEquals("Abgeglichen: 2 Dateien zum Handy, 1 vom Handy.", abgleich(Probe())); assertEquals("vom handy", File(o, "hp/handy-1-5.jsonl").readText())
        assertEquals("bild", File(dort, "cover/isbn-1-ab.jpg").readText()); assertFalse(File(dort, "pakete/x (1).jsonl").exists()); assertEquals("Handy ist auf demselben Stand.", abgleich(Probe()))
    }
    @Test fun halbeDateiUndFreigabe() {
        lege(File(dort, "pakete/handy-1-5.jsonl"), "vom handy"); File(dort, "cover").mkdirs()
        assertTrue("unvollständig" in assertFailsWith<HandyAbgleich.Fehler> { abgleich(Probe(kuerzen = true)) }.message!!); assertTrue(File(o, "hp").list()!!.isEmpty())
        assertTrue("zulassen" in assertFailsWith<HandyAbgleich.Fehler> { abgleich(Probe("abc\tunauthorized")) }.message!!); assertTrue("Kein Handy" in assertFailsWith<HandyAbgleich.Fehler> { abgleich(Probe("")) }.message!!)
    }
    @Test fun ohneZugriffStartetAdbNeu() {
        fun p(vorher: String, danach: String, gestoppt: MutableList<String>) = object : Adb() { override fun holen(vararg a: String) = runCatching { when {
            a[0] == "devices" -> "List\n${if (gestoppt.isEmpty()) vorher else danach}\n".encodeToByteArray(); a[0] == "kill-server" -> { gestoppt += "ja"; ByteArray(0) }; "pm" in a -> ByteArray(0); else -> ByteArray(0) } } }
        fun meldung(a: Adb) = assertFailsWith<HandyAbgleich.Fehler> { HandyAbgleich(a) {}.abgleichen(hier) }.message!!
        val ohne = "abc\tno permissions (missing udev rules?); see [http://x]"; val n = mutableListOf<String>()
        assertTrue("fehlt die App YAShelf" in meldung(p(ohne, "abc\tdevice", n)), "nach dem Neustart erreichbar"); assertEquals(1, n.size)
        n.clear(); assertTrue("Kein Zugriff" in meldung(p(ohne, ohne, n)))
        n.clear(); assertTrue("Kein Zugriff" in meldung(p("$ohne\ntablet\tdevice", "", n))); assertTrue(n.isEmpty(), "anderes Gerät verbunden: adb nicht anfassen")
    }
}
