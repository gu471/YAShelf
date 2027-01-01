package de.gu471.yashelf.desktop

import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.*

class PhoneSyncTest {
    private val o = createTempDirectory("books").toFile(); private val here = mapOf("cover" to File(o, "hc"), "pakete" to File(o, "hp")); private val there = File(o, "dort")
    @AfterTest fun removed() { o.deleteRecursively() }
    /** Phone as a folder; only understands the commands the sync uses. */
    private inner class Sample(val devices: String = "abc\tdevice", val truncate: Boolean = false) : Adb() {
        override fun fetch(vararg a: String) = runCatching {
            val b = if (a[0] == "-s") a.drop(2) else a.toList(); fun d(p: String) = File(there, p.removePrefix(PhoneSync.BASE))
            when { b[0] == "devices" -> "List\n$devices\n".encodeToByteArray(); "pm" in b -> "package:x".encodeToByteArray(); "ls" in b -> d(b.last()).list()!!.joinToString("\n").encodeToByteArray()
                "cat" in b -> d(b.last()).readBytes().let { if (truncate) it.copyOf(1) else it }; "stat" in b -> "${d(b.last()).length()}\n".encodeToByteArray()
                b[0] == "push" -> { File(b[1]).copyTo(d(b[2])); ByteArray(0) }; "mv" in b -> { check(d(b[2]).renameTo(d(b[3]))); ByteArray(0) }; else -> ByteArray(0) } }
    }
    private fun putFile(f: File, t: String) { f.parentFile.mkdirs(); f.writeText(t) }
    private fun syncAction(p: Sample) = PhoneSync(p) {}.synchronize(here)
    @Test fun bothDirectionsWithoutOverwrite() {
        putFile(File(there, "pakete/handy-1-5.jsonl"), "vom handy"); putFile(File(there, "pakete/laptop-1-2.jsonl"), "gleich"); putFile(File(there, "cover/alt.jpg.tmp"), "Rest"); File(there, "cover").mkdirs()
        putFile(File(o, "hp/laptop-1-2.jsonl"), "gleich"); putFile(File(o, "hp/laptop-3-4.jsonl"), "neu"); putFile(File(o, "hc/isbn-1-ab.jpg"), "bild"); putFile(File(o, "hp/x (1).jsonl"), "Konflikt")
        assertEquals("Abgeglichen: 2 Dateien zum Handy, 1 vom Handy.", syncAction(Sample())); assertEquals("vom handy", File(o, "hp/handy-1-5.jsonl").readText())
        assertEquals("bild", File(there, "cover/isbn-1-ab.jpg").readText()); assertFalse(File(there, "pakete/x (1).jsonl").exists()); assertEquals("Handy ist auf demselben Stand.", syncAction(Sample()))
    }
    @Test fun partialFileAndRelease() {
        putFile(File(there, "pakete/handy-1-5.jsonl"), "vom handy"); File(there, "cover").mkdirs()
        assertTrue("unvollständig" in assertFailsWith<PhoneSync.Failure> { syncAction(Sample(truncate = true)) }.message!!); assertTrue(File(o, "hp").list()!!.isEmpty())
        assertTrue("zulassen" in assertFailsWith<PhoneSync.Failure> { syncAction(Sample("abc\tunauthorized")) }.message!!); assertTrue("Kein Handy" in assertFailsWith<PhoneSync.Failure> { syncAction(Sample("")) }.message!!)
    }
    @Test fun restartsAdbWithoutAccess() {
        fun p(before: String, afterwards: String, stopped: MutableList<String>) = object : Adb() { override fun fetch(vararg a: String) = runCatching { when {
            a[0] == "devices" -> "List\n${if (stopped.isEmpty()) before else afterwards}\n".encodeToByteArray(); a[0] == "kill-server" -> { stopped += "ja"; ByteArray(0) }; "pm" in a -> ByteArray(0); else -> ByteArray(0) } } }
        fun statusMessage(a: Adb) = assertFailsWith<PhoneSync.Failure> { PhoneSync(a) {}.synchronize(here) }.message!!
        val without = "abc\tno permissions (missing udev rules?); see [http://x]"; val n = mutableListOf<String>()
        assertTrue("fehlt die App YAShelf" in statusMessage(p(without, "abc\tdevice", n)), "nach dem Neustart erreichbar"); assertEquals(1, n.size)
        n.clear(); assertTrue("Kein Zugriff" in statusMessage(p(without, without, n)))
        n.clear(); assertTrue("Kein Zugriff" in statusMessage(p("$without\ntablet\tdevice", "", n))); assertTrue(n.isEmpty(), "anderes Gerät verbunden: adb nicht anfassen")
    }
}
