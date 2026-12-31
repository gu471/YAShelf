package de.gu471.yashelf.desktop

import de.gu471.yashelf.*
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.random.Random
import kotlin.test.*

class FototestTest {
    private val b = 660; private val h = 1000
    /** Dunkles „Titelbild“ mit hellen Rechtecken, ringsum [rand] Punkte Untergrund (nur links). */
    private fun titel(links: Int = 0): Punkte { val z = Random(4); val c = IntArray(b * h) { 0xFF28202A.toInt() }
        repeat(90) { val x0 = z.nextInt(20, 590); val y0 = z.nextInt(20, 940); val br = z.nextInt(6, 50); val ho = z.nextInt(6, 40); for (y in y0 until y0 + ho) for (x in x0 until x0 + br) c[y * b + x] = 0xFFEBEBEB.toInt() }
        val w = b + links; return Punkte(IntArray(w * h) { val x = it % w - links; if (x < 0) 0xFFC8AC84.toInt() else c[it / w * b + x] }, w, h) }

    @Test fun urteilNenntDieSchlechteKante() { assertEquals("ja\tRand passt", Fototest.urteil(titel(), titel())); val u = Fototest.urteil(titel(), titel(80)); assertTrue(u.startsWith("nein\tlinks 1") && "zu viel" in u, u); assertTrue(Fototest.urteil(null, titel()).startsWith("unklar")) }

    @Test fun nurMitSchluessel() { val o = kotlin.io.path.createTempDirectory("fototest").toFile(); File(o, "schluessel").writeText("geheim\n"); File(o, "buecher.tsv").writeText("A\tfehlt.jpg\n"); val s = Fototest("127.0.0.1", 0, o).starten()
        try { fun ruf(k: String?, pfad: String) = (URL("http://127.0.0.1:${s.address.port}$pfad").openConnection() as HttpURLConnection).apply { k?.let { setRequestProperty("Schluessel", it) } }
            assertEquals(403, ruf(null, "/stand").responseCode); assertEquals(403, ruf("falsch", "/stand").responseCode); assertEquals("klingeln\t0\nbuch\tA", ruf("geheim", "/stand").inputStream.reader().readText())
            assertEquals(500, ruf("geheim", "/bild?id=..").responseCode) } finally { s.stop(0); o.deleteRecursively() } }
}
