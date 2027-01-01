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

class WifiTest {
    private val o = createTempDirectory("wlan").toFile(); private val close = mutableListOf<AutoCloseable>()
    @AfterTest fun removed() { close.forEach { it.close() }; o.deleteRecursively() }
    private fun putFile(f: String, t: String) = File(o, f).apply { parentFile.mkdirs(); writeText(t) }
    private fun folder(who: String) = linkedMapOf("cover" to File(o, "$who/cover"), "pakete" to File(o, "$who/pakete"))
    private inner class Pc(val n: String) { val a = Identity.load(File(o, "$n/a.p12")); val k = Pairings(File(o, "$n/k.tsv")); fun r(port: Int) = WifiClient(a, k, n, port) }
    private val phonePairings = Pairings(File(o, "handy/k.tsv")); private val messages = CopyOnWriteArrayList<String>()
    private fun phone() = WifiServer(Identity.load(File(o, "handy/a.p12")), phonePairings, folder("handy"), "Telefon", 0, { putFile("handy/pakete/handy-9-9.jsonl", "gerade getippt") }, { r, inbound, outbound -> messages += "$r $inbound $outbound" }).also { close += it }
    private fun awaitCondition(what: () -> Boolean) { repeat(100) { if (what()) return; Thread.sleep(20) }; fail("nicht eingetreten") }

    @Test fun pairAndSync() {
        val pc = Pc("pc"); val h = phone(); val r = pc.r(h.port); val c = PairingCode.new(pc.a.fingerprint); var name = ""
        assertNull(r.pair("127.0.0.1", c), "Handy hat noch nichts gescannt"); assertNull(r.synchronize("127.0.0.1", folder("pc")))
        h.paired = { name = it }; h.code = PairingCode.read(c.text); assertEquals("Telefon", r.pair("127.0.0.1", c)); awaitCondition { name == "pc" }
        assertEquals(listOf("pc"), Pairings(File(o, "handy/k.tsv")).all.map { it.name }); assertEquals("127.0.0.1", Pairings(File(o, "pc/k.tsv")).all.single().address)
        assertNull(r.pair("127.0.0.1", c), "gilt nur einmal")
        putFile("handy/pakete/handy-1-5.jsonl", "vom handy"); putFile("handy/cover/alt.jpg.tmp", "Rest"); putFile("pc/pakete/pc-1-2.jsonl", "neu"); putFile("pc/cover/isbn-1-ab.jpg", "x".repeat(300_000)); putFile("pc/pakete/x (1).jsonl", "Konflikt"); putFile("pc/pakete/gleich-1-1.jsonl", "hier"); putFile("handy/pakete/gleich-1-1.jsonl", "dort")
        val s = r.synchronize("127.0.0.1", folder("pc"))!!.second; assertEquals(2 to 2, s.toPhone to s.fromPhone); awaitCondition { messages.toList() == listOf("pc 2 2") }
        assertEquals("gerade getippt", File(o, "pc/pakete/handy-9-9.jsonl").readText()); assertEquals(300_000, File(o, "handy/cover/isbn-1-ab.jpg").length()); assertEquals("dort", File(o, "handy/pakete/gleich-1-1.jsonl").readText(), "nie überschreiben")
        assertFalse(File(o, "pc/cover/alt.jpg.tmp").exists()); assertFalse(File(o, "handy/pakete/x (1).jsonl").exists()); assertTrue(File(o, "pc/pakete").list()!!.none { it.endsWith(".tmp") })
        r.synchronize("127.0.0.1", folder("pc"))!!.second.let { assertEquals(0, it.toPhone + it.fromPhone) }
        // saved, first on the phone, then on the computer
        phonePairings.unpair(pc.a.fingerprint); assertNull(r.synchronize("127.0.0.1", folder("pc"))); phonePairings.assign(Pairing(pc.a.fingerprint, "pc")); assertNotNull(r.synchronize("127.0.0.1", folder("pc")))
        pc.k.unpair(pc.k.all.single().fingerprint); assertNull(r.synchronize("127.0.0.1", folder("pc")))
    }
    @Test fun strangersCannotGetIn() {
        val pc = Pc("pc"); val foreign = Pc("fremd"); val h = phone(); val c = PairingCode.new(pc.a.fingerprint); h.code = c
        assertNull(foreign.r(h.port).pair("127.0.0.1", c), "Code gehört zu einem anderen Rechner"); assertNotNull(h.code)
        assertNull(pc.r(h.port).synchronize("127.0.0.1", folder("pc")), "vor dem Koppeln")
        // right device, wrong secret: the computer notices that this phone has never seen its code
        assertNull(pc.r(h.port).pair("127.0.0.1", PairingCode.new(pc.a.fingerprint))); assertTrue(pc.k.all.isEmpty() && phonePairings.all.isEmpty())
        assertNotNull(pc.r(h.port).pair("127.0.0.1", c)); foreign.k.assign(pc.k.all.single()); assertNull(foreign.r(h.port).synchronize("127.0.0.1", folder("fremd"))); assertFalse(File(o, "fremd/pakete").exists())
        // without any certificate
        val opened = SSLContext.getInstance("TLS").apply { init(null, arrayOf(object : X509TrustManager { override fun checkClientTrusted(a: Array<out java.security.cert.X509Certificate>?, b: String?) {}; override fun checkServerTrusted(a: Array<out java.security.cert.X509Certificate>?, b: String?) {}; override fun getAcceptedIssuers() = emptyArray<java.security.cert.X509Certificate>() }), null) }
        assertFailsWith<java.io.IOException> { (opened.socketFactory.createSocket("127.0.0.1", h.port) as SSLSocket).use { it.startHandshake(); it.inputStream.read().let { n -> if (n < 0) throw java.io.EOFException() } } }
        assertFailsWith<SSLException> { (opened.socketFactory.createSocket("127.0.0.1", h.port) as SSLSocket).use { it.enabledProtocols = arrayOf("TLSv1.2"); it.startHandshake() } }
    }
    @Test fun eavesdropperSeesNothing() {
        val pc = Pc("pc"); val h = phone(); val c = PairingCode.new(pc.a.fingerprint); h.code = c; assertNotNull(pc.r(h.port).pair("127.0.0.1", c)); putFile("handy/pakete/handy-1-5.jsonl", "GEHEIMERTITEL".repeat(50))
        // man in the middle that records everything
        val including = java.io.ByteArrayOutputStream(); val listener = java.net.ServerSocket(0).also { close += it }
        fun relay(a: Socket, b: Socket) = Thread { runCatching { val p = ByteArray(9000); while (true) { val n = a.inputStream.read(p); if (n < 0) break; synchronized(including) { including.write(p, 0, n) }; b.outputStream.write(p, 0, n) } }; runCatching { b.close() } }.start()
        Thread { runCatching { val a = listener.accept(); val b = Socket("127.0.0.1", h.port); relay(a, b); relay(b, a) } }.start()
        assertNotNull(pc.r(listener.localPort).synchronize("127.0.0.1", folder("pc"))); assertTrue(File(o, "pc/pakete/handy-1-5.jsonl").readText().startsWith("GEHEIM"))
        val t = synchronized(including) { String(including.toByteArray(), Charsets.ISO_8859_1) }; assertTrue(t.length > 1000); for (w in listOf("GEHEIM", "handy-1-5", "abgleichen")) assertFalse(w in t, w)
    }
    @Test fun abortLeavesNothingHalfDone() {
        val target = File(o, "z").apply { mkdirs() }; val half = java.io.ByteArrayOutputStream().also { java.io.DataOutputStream(it).run { writeLong(100); write(ByteArray(40)) } }.toByteArray()
        assertFailsWith<java.io.IOException> { Wifi.receiveFile(java.io.DataInputStream(half.inputStream()), target, "a-1-2.jsonl") }; assertEquals(0, target.list()!!.size)
        for (n in listOf("../x.jsonl", "a/b.jpg", ".x.jsonl", "x.sh", "a.jsonl.tmp")) assertFalse(Wifi.FILE_NAME.matches(n), n)
    }
    @Test fun identityPersistsAndBelongsOnlyToOwner() {
        val f = File(o, "a/a.p12"); val a = Identity.load(f).fingerprint; assertEquals(a, Identity.load(f).fingerprint); assertNotEquals(a, Identity.load(File(o, "b.p12")).fingerprint)
        assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(f.toPath()))); assertNull(PairingCode.read("https://example.org")); assertNull(PairingCode.read(PairingCode.new(a).text + "0"))
    }
}
