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
    private val o = createTempDirectory("update").toFile(); @AfterTest fun weg() { o.deleteRecursively() }
    /** Schlüssel nur für den Test, mit keytool aus dem JDK. */
    private val p12 = File(o, "k.p12").also { f -> check(ProcessBuilder(System.getProperty("java.home") + "/bin/keytool", "-genkeypair", "-keystore", f.path, "-storetype", "PKCS12", "-storepass", "geheim", "-alias", "t", "-keyalg", "RSA", "-dname", "CN=Test").redirectErrorStream(true).start().run { inputStream.readBytes(); waitFor() } == 0) }
    private val speicher = KeyStore.getInstance("PKCS12").apply { p12.inputStream().use { load(it, "geheim".toCharArray()) } }
    private val pem = "-----BEGIN CERTIFICATE-----\n" + Base64.getMimeEncoder().encodeToString(speicher.getCertificate("t").encoded) + "\n-----END CERTIFICATE-----\n"
    private fun sig(t: ByteArray) = Base64.getEncoder().encode(Signature.getInstance("SHA256withRSA").run { initSign(speicher.getKey("t", "geheim".toCharArray()) as PrivateKey); update(t); sign() })
    private fun summe(d: ByteArray) = MessageDigest.getInstance("SHA-256").digest(d).joinToString("") { "%02x".format(it) }
    private val inhalt = ByteArray(200_000) { it.toByte() }
    private fun text(version: String = "0.3.0", name: String = "a.tar.gz") = "YAShelf-Update 1\nversion\t$version\ndatei\ttar\t$name\t${inhalt.size}\t${summe(inhalt)}\nneu-de\tNeues\nneu-en\tNews\n".encodeToByteArray()

    @Test fun nurMitUnterschrift() { val t = text(); val u = Update.lesen(t, sig(t), pem); assertEquals("0.3.0", u.version); assertEquals("a.tar.gz", u.dateien.getValue("tar").name); assertEquals(listOf("News"), u.neu["en"])
        val falsch = text("0.9.0"); assertFailsWith<IOException> { Update.lesen(falsch, sig(t), pem) }; assertFailsWith<IOException> { Update.lesen(t, ByteArray(0), pem) }; assertFailsWith<IOException>("fremder Schlüssel") { Update.lesen(t, sig(t)) }
        for (b in listOf(text(name = "../x"), text("1.0"), "Anderes\nversion\t1.0.0\n".encodeToByteArray())) assertFailsWith<IOException> { Update.lesen(b, sig(b), pem) } }
    @Test fun eigenesZertifikatLesbar() { assertEquals("CN=YAShelf", Update.zertifikat(UPDATE_ZERTIFIKAT).subjectX500Principal.name) }
    @Test fun vergleichen() { assertTrue(Update.neuer("0.10.0", "0.9.9")); assertTrue(Update.neuer("1.0.0", "0.99.99")); assertFalse(Update.neuer("0.2.0", "0.2.0")); assertFalse(Update.neuer("0.1.9", "0.2.0")) }

    @Test fun holenUndPruefen() { val s = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0); val antwort = HashMap<String, ByteArray>()
        s.createContext("/") { x -> val d = antwort[x.requestURI.path]; x.sendResponseHeaders(if (d == null) 404 else 200, if (d == null) -1 else d.size.toLong()); d?.let { x.responseBody.write(it) }; x.close() }; s.start()
        try { val q = Updatequelle("http://127.0.0.1:${s.address.port}/r"); assertNull(q.neueste(), "noch nichts veröffentlicht")
            val t = text(); antwort["/r/permalink/latest/downloads/aktuell.txt"] = t; assertFailsWith<IOException>("ohne Unterschrift") { q.neueste() }; antwort["/r/permalink/latest/downloads/aktuell.txt.sig"] = sig(t)
            val u = q.neueste()!!.let { Update.lesen(it.first, it.second, pem) }; val d = u.dateien.getValue("tar"); val ziel = File(o, "z/a.tar.gz")
            assertFailsWith<IOException> { q.laden(u, d, ziel) }
            antwort["/r/v0.3.0/downloads/a.tar.gz"] = inhalt.copyOf().also { it[7] = 99 }; assertFailsWith<IOException>("verändert") { q.laden(u, d, ziel) }; antwort["/r/v0.3.0/downloads/a.tar.gz"] = inhalt + 1; assertFailsWith<IOException>("zu lang") { q.laden(u, d, ziel) }
            assertEquals(emptyList(), ziel.parentFile.list()!!.toList(), "nichts Halbes bleibt liegen")
            antwort["/r/v0.3.0/downloads/a.tar.gz"] = inhalt; var p = 0; q.laden(u, d, ziel) { p = it }; assertEquals(100, p); assertContentEquals(inhalt, ziel.readBytes()); antwort.clear(); q.laden(u, d, ziel) } finally { s.stop(0) } }
}
