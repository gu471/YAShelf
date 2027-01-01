package de.gu471.yashelf

import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.util.concurrent.CopyOnWriteArrayList
import javax.net.ssl.*
import kotlin.io.path.createTempDirectory
import kotlin.test.*

class WlanTest {
    private val o = createTempDirectory("wlan").toFile(); private val zu = mutableListOf<AutoCloseable>()
    @AfterTest fun weg() { zu.forEach { it.close() }; o.deleteRecursively() }
    private fun lege(f: String, t: String) = File(o, f).apply { parentFile.mkdirs(); writeText(t) }
    private fun ordner(wer: String) = linkedMapOf("cover" to File(o, "$wer/cover"), "pakete" to File(o, "$wer/pakete"))
    private inner class Pc(val n: String) { val a = Ausweis.laden(File(o, "$n/a.p12")); val k = Kopplungen(File(o, "$n/k.tsv")); fun r(port: Int) = WlanRechner(a, k, n, port) }
    private val handyK = Kopplungen(File(o, "handy/k.tsv")); private val meldungen = CopyOnWriteArrayList<String>()
    private fun handy() = WlanHandy(Ausweis.laden(File(o, "handy/a.p12")), handyK, ordner("handy"), "Telefon", 0, { lege("handy/pakete/handy-9-9.jsonl", "gerade getippt") }, { r, her, hin -> meldungen += "$r $her $hin" }).also { zu += it }
    private fun warte(was: () -> Boolean) { repeat(100) { if (was()) return; Thread.sleep(20) }; fail("nicht eingetreten") }

    @Test fun koppelnUndAbgleichen() {
        val pc = Pc("pc"); val h = handy(); val r = pc.r(h.port); val c = Koppelcode.neu(pc.a.abdruck); var name = ""
        assertNull(r.koppeln("127.0.0.1", c), "Handy hat noch nichts gescannt"); assertNull(r.abgleichen("127.0.0.1", ordner("pc")))
        h.gekoppelt = { name = it }; h.code = Koppelcode.lesen(c.text); assertEquals("Telefon", r.koppeln("127.0.0.1", c)); warte { name == "pc" }
        assertEquals(listOf("pc"), Kopplungen(File(o, "handy/k.tsv")).alle.map { it.name }); assertEquals("127.0.0.1", Kopplungen(File(o, "pc/k.tsv")).alle.single().adresse)
        assertNull(r.koppeln("127.0.0.1", c), "gilt nur einmal")
        lege("handy/pakete/handy-1-5.jsonl", "vom handy"); lege("handy/cover/alt.jpg.tmp", "Rest"); lege("pc/pakete/pc-1-2.jsonl", "neu"); lege("pc/cover/isbn-1-ab.jpg", "x".repeat(300_000)); lege("pc/pakete/x (1).jsonl", "Konflikt"); lege("pc/pakete/gleich-1-1.jsonl", "hier"); lege("handy/pakete/gleich-1-1.jsonl", "dort")
        val s = r.abgleichen("127.0.0.1", ordner("pc"))!!.second; assertEquals(2 to 2, s.zumHandy to s.vomHandy); warte { meldungen.toList() == listOf("pc 2 2") }
        assertEquals("gerade getippt", File(o, "pc/pakete/handy-9-9.jsonl").readText()); assertEquals(300_000, File(o, "handy/cover/isbn-1-ab.jpg").length()); assertEquals("dort", File(o, "handy/pakete/gleich-1-1.jsonl").readText(), "nie überschreiben")
        assertFalse(File(o, "pc/cover/alt.jpg.tmp").exists()); assertFalse(File(o, "handy/pakete/x (1).jsonl").exists()); assertTrue(File(o, "pc/pakete").list()!!.none { it.endsWith(".tmp") })
        r.abgleichen("127.0.0.1", ordner("pc"))!!.second.let { assertEquals(0, it.zumHandy + it.vomHandy) }
        // aufgehoben, erst am Handy, dann am Rechner
        handyK.entfernen(pc.a.abdruck); assertNull(r.abgleichen("127.0.0.1", ordner("pc"))); handyK.setzen(Kopplung(pc.a.abdruck, "pc")); assertNotNull(r.abgleichen("127.0.0.1", ordner("pc")))
        pc.k.entfernen(pc.k.alle.single().abdruck); assertNull(r.abgleichen("127.0.0.1", ordner("pc")))
    }
    @Test fun fremdeKommenNichtHinein() {
        val pc = Pc("pc"); val fremd = Pc("fremd"); val h = handy(); val c = Koppelcode.neu(pc.a.abdruck); h.code = c
        assertNull(fremd.r(h.port).koppeln("127.0.0.1", c), "Code gehört zu einem anderen Rechner"); assertNotNull(h.code)
        assertNull(pc.r(h.port).abgleichen("127.0.0.1", ordner("pc")), "vor dem Koppeln")
        // richtiges Gerät, falsches Geheimnis: Der Rechner merkt, dass dieses Handy seinen Code nie gesehen hat
        assertNull(pc.r(h.port).koppeln("127.0.0.1", Koppelcode.neu(pc.a.abdruck))); assertTrue(pc.k.alle.isEmpty() && handyK.alle.isEmpty())
        assertNotNull(pc.r(h.port).koppeln("127.0.0.1", c)); fremd.k.setzen(pc.k.alle.single()); assertNull(fremd.r(h.port).abgleichen("127.0.0.1", ordner("fremd"))); assertFalse(File(o, "fremd/pakete").exists())
        // ganz ohne Zertifikat
        val offen = SSLContext.getInstance("TLS").apply { init(null, arrayOf(object : X509TrustManager { override fun checkClientTrusted(a: Array<out java.security.cert.X509Certificate>?, b: String?) {}; override fun checkServerTrusted(a: Array<out java.security.cert.X509Certificate>?, b: String?) {}; override fun getAcceptedIssuers() = emptyArray<java.security.cert.X509Certificate>() }), null) }
        assertFailsWith<java.io.IOException> { (offen.socketFactory.createSocket("127.0.0.1", h.port) as SSLSocket).use { it.startHandshake(); it.inputStream.read().let { n -> if (n < 0) throw java.io.EOFException() } } }
        assertFailsWith<SSLException> { (offen.socketFactory.createSocket("127.0.0.1", h.port) as SSLSocket).use { it.enabledProtocols = arrayOf("TLSv1.2"); it.startHandshake() } }
    }
    @Test fun lauscherSiehtNichts() {
        val pc = Pc("pc"); val h = handy(); val c = Koppelcode.neu(pc.a.abdruck); h.code = c; assertNotNull(pc.r(h.port).koppeln("127.0.0.1", c)); lege("handy/pakete/handy-1-5.jsonl", "GEHEIMERTITEL".repeat(50))
        // Zwischenstation, die alles mitschreibt
        val mit = java.io.ByteArrayOutputStream(); val horch = java.net.ServerSocket(0).also { zu += it }
        fun leiten(a: Socket, b: Socket) = Thread { runCatching { val p = ByteArray(9000); while (true) { val n = a.inputStream.read(p); if (n < 0) break; synchronized(mit) { mit.write(p, 0, n) }; b.outputStream.write(p, 0, n) } }; runCatching { b.close() } }.start()
        Thread { runCatching { val a = horch.accept(); val b = Socket("127.0.0.1", h.port); leiten(a, b); leiten(b, a) } }.start()
        assertNotNull(pc.r(horch.localPort).abgleichen("127.0.0.1", ordner("pc"))); assertTrue(File(o, "pc/pakete/handy-1-5.jsonl").readText().startsWith("GEHEIM"))
        val t = synchronized(mit) { String(mit.toByteArray(), Charsets.ISO_8859_1) }; assertTrue(t.length > 1000); for (w in listOf("GEHEIM", "handy-1-5", "abgleichen")) assertFalse(w in t, w)
    }
    @Test fun abbruchHinterlaesstNichtsHalbes() {
        val ziel = File(o, "z").apply { mkdirs() }; val halb = java.io.ByteArrayOutputStream().also { java.io.DataOutputStream(it).run { writeLong(100); write(ByteArray(40)) } }.toByteArray()
        assertFailsWith<java.io.IOException> { Wlan.empfangen(java.io.DataInputStream(halb.inputStream()), ziel, "a-1-2.jsonl") }; assertEquals(0, ziel.list()!!.size)
        for (n in listOf("../x.jsonl", "a/b.jpg", ".x.jsonl", "x.sh", "a.jsonl.tmp")) assertFalse(Wlan.DATEINAME.matches(n), n)
    }
    @Test fun ausweisBleibtUndGehoertNurDemBesitzer() {
        val f = File(o, "a/a.p12"); val a = Ausweis.laden(f).abdruck; assertEquals(a, Ausweis.laden(f).abdruck); assertNotEquals(a, Ausweis.laden(File(o, "b.p12")).abdruck)
        assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(f.toPath()))); assertNull(Koppelcode.lesen("https://example.org")); assertNull(Koppelcode.lesen(Koppelcode.neu(a).text + "0"))
    }
}
