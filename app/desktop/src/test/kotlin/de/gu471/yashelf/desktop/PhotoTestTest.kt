package de.gu471.yashelf.desktop

import de.gu471.yashelf.*
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.random.Random
import kotlin.test.*

class PhotoTestTest {
    private val b = 660; private val h = 1000
    /** Dark "cover image" with light rectangles, [borderScan] pixels of background all around (left only). */
    private fun title(leftSide: Int = 0): PixelImage { val z = Random(4); val c = IntArray(b * h) { 0xFF28202A.toInt() }
        repeat(90) { val x0 = z.nextInt(20, 590); val y0 = z.nextInt(20, 940); val br = z.nextInt(6, 50); val ho = z.nextInt(6, 40); for (y in y0 until y0 + ho) for (x in x0 until x0 + br) c[y * b + x] = 0xFFEBEBEB.toInt() }
        val w = b + leftSide; return PixelImage(IntArray(w * h) { val x = it % w - leftSide; if (x < 0) 0xFFC8AC84.toInt() else c[it / w * b + x] }, w, h) }

    @Test fun verdictNamesBadEdge() { assertEquals("ja\tRand passt", PhotoTest.verdict(title(), title())); val u = PhotoTest.verdict(title(), title(80)); assertTrue(u.startsWith("nein\tlinks 1") && "zu viel" in u, u); assertTrue(PhotoTest.verdict(null, title()).startsWith("unklar")) }

    @Test fun onlyWithKey() { val o = kotlin.io.path.createTempDirectory("fototest").toFile(); File(o, "schluessel").writeText("geheim\n"); File(o, "buecher.tsv").writeText("A\tfehlt.jpg\n"); val s = PhotoTest("127.0.0.1", 0, o).launchServer()
        try { fun call(k: String?, urlPath: String) = (URL("http://127.0.0.1:${s.address.port}$urlPath").openConnection() as HttpURLConnection).apply { k?.let { setRequestProperty("Schluessel", it) } }
            assertEquals(403, call(null, "/stand").responseCode); assertEquals(403, call("falsch", "/stand").responseCode); assertEquals("klingeln\t0\nbuch\tA", call("geheim", "/stand").inputStream.reader().readText())
            assertEquals(500, call("geheim", "/bild?id=..").responseCode) } finally { s.stop(0); o.deleteRecursively() } }
}
