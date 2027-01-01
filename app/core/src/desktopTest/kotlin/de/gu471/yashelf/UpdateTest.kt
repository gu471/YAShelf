package de.gu471.yashelf

import com.sun.net.httpserver.HttpServer
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.security.*
import java.util.Base64
import kotlin.io.path.createTempDirectory
import kotlin.test.*

class UpdateTest {
    private val o = createTempDirectory("update").toFile(); @AfterTest fun removed() { o.deleteRecursively() }
    /** Key for the test only, made with keytool from the JDK. */
    private val p12 = File(o, "k.p12").also { f -> check(ProcessBuilder(System.getProperty("java.home") + "/bin/keytool", "-genkeypair", "-keystore", f.path, "-storetype", "PKCS12", "-storepass", "geheim", "-alias", "t", "-keyalg", "RSA", "-dname", "CN=Test").redirectErrorStream(true).start().run { inputStream.readBytes(); waitFor() } == 0) }
    private val store = KeyStore.getInstance("PKCS12").apply { p12.inputStream().use { load(it, "geheim".toCharArray()) } }
    private val pem = "-----BEGIN CERTIFICATE-----\n" + Base64.getMimeEncoder().encodeToString(store.getCertificate("t").encoded) + "\n-----END CERTIFICATE-----\n"
    private fun sig(t: ByteArray) = Base64.getEncoder().encode(Signature.getInstance("SHA256withRSA").run { initSign(store.getKey("t", "geheim".toCharArray()) as PrivateKey); update(t); sign() })
    private fun total(d: ByteArray) = MessageDigest.getInstance("SHA-256").digest(d).joinToString("") { "%02x".format(it) }
    private val contents = ByteArray(200_000) { it.toByte() }
    private fun text(version: String = "0.3.0", name: String = "a.tar.gz") = "YAShelf-Update 1\nversion\t$version\ndatei\ttar\t$name\t${contents.size}\t${total(contents)}\nneu-de\tNeues\nneu-en\tNews\n".encodeToByteArray()

    @Test fun onlyWithSignature() { val t = text(); val u = Update.read(t, sig(t), pem); assertEquals("0.3.0", u.version); assertEquals("a.tar.gz", u.files.getValue("tar").name); assertEquals(listOf("News"), u.new["en"])
        val wrongShare = text("0.9.0"); assertFailsWith<IOException> { Update.read(wrongShare, sig(t), pem) }; assertFailsWith<IOException> { Update.read(t, ByteArray(0), pem) }; assertFailsWith<IOException>("fremder Schlüssel") { Update.read(t, sig(t)) }
        for (b in listOf(text(name = "../x"), text("1.0"), "Anderes\nversion\t1.0.0\n".encodeToByteArray())) assertFailsWith<IOException> { Update.read(b, sig(b), pem) } }
    @Test fun ownCertificateReadable() { assertEquals("CN=YAShelf", Update.certificate(UPDATE_CERTIFICATE).subjectX500Principal.name) }
    @Test fun comparing() { assertTrue(Update.isNewer("0.10.0", "0.9.9")); assertTrue(Update.isNewer("1.0.0", "0.99.99")); assertFalse(Update.isNewer("0.2.0", "0.2.0")); assertFalse(Update.isNewer("0.1.9", "0.2.0")) }

    @Test fun fetchAndVerify() { val s = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0); val reply = HashMap<String, ByteArray>()
        s.createContext("/") { x -> val d = reply[x.requestURI.path]; x.sendResponseHeaders(if (d == null) 404 else 200, if (d == null) -1 else d.size.toLong()); d?.let { x.responseBody.write(it) }; x.close() }; s.start()
        try { val q = UpdateSource("http://127.0.0.1:${s.address.port}/r"); assertNull(q.latest(), "noch nichts veröffentlicht")
            val t = text(); reply["/r/permalink/latest/downloads/aktuell.txt"] = t; assertFailsWith<IOException>("ohne Unterschrift") { q.latest() }; reply["/r/permalink/latest/downloads/aktuell.txt.sig"] = sig(t)
            val u = q.latest()!!.let { Update.read(it.first, it.second, pem) }; val d = u.files.getValue("tar"); val target = File(o, "z/a.tar.gz")
            assertFailsWith<IOException> { q.load(u, d, target) }
            reply["/r/v0.3.0/downloads/a.tar.gz"] = contents.copyOf().also { it[7] = 99 }; assertFailsWith<IOException>("verändert") { q.load(u, d, target) }; reply["/r/v0.3.0/downloads/a.tar.gz"] = contents + 1; assertFailsWith<IOException>("zu lang") { q.load(u, d, target) }
            assertEquals(emptyList(), target.parentFile.list()!!.toList(), "nichts Halbes bleibt liegen")
            reply["/r/v0.3.0/downloads/a.tar.gz"] = contents; var p = 0; q.load(u, d, target) { p = it }; assertEquals(100, p); assertContentEquals(contents, target.readBytes()); reply.clear(); q.load(u, d, target) } finally { s.stop(0) } }
}
