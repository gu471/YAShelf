package de.gu471.yashelf

import de.gu471.yashelf.collection.books.*
import kotlin.test.*

class PhoneTest {
    @Test fun straighten() {
        // skewed quadrilateral: left red, right blue, outside green
        val b = 200; val h = 300; val q = PixelImage(IntArray(b * h) { val x = it % b; val y = it / b; val l = 20 + y / 10; val r = 180 - y / 15
            if (x < l || x > r || y < 30 || y > 270) 0xFF00FF00.toInt() else if (x < (l + r) / 2) 0xFFFF0000.toInt() else 0xFF0000FF.toInt() }, b, h)
        val e = Dewarp.straighten(q, listOf(Corner(25f / 199, 32f / 299), Corner(176f / 199, 32f / 299), Corner(160f / 199, 268f / 299), Corner(48f / 199, 268f / 299)), 118)
        assertEquals(118, e.height); assertEquals(75, e.width, "Seitenverhältnis bleibt")
        assertTrue(e.argb.none { (it shr 8 and 255) > 60 }, "kein Rand mehr"); assertEquals(0xFFFF0000.toInt(), e.argb[59 * 75 + 5]); assertEquals(0xFF0000FF.toInt(), e.argb[59 * 75 + 70])
    }
    @Test fun smallPictureIsNotEnlarged() { val e = Dewarp.straighten(PixelImage(IntArray(100) { -1 }, 10, 10), listOf(Corner(0f, 0f), Corner(1f, 0f), Corner(1f, 1f), Corner(0f, 1f))); assertTrue(e.height <= 10) }
    @Test fun batchScanner() {
        val s = BatchScanner(read = Isbn::read); val present = mutableSetOf("9783423214124"); val a = "9783551551672"
        fun g(c: String, t: Long) = s.seen(c, t) { it in present }?.second
        assertNull(g("4006381333931", 0)); assertNull(g(a, 0)); assertEquals(BatchScanner.Kind.NEW, g(a, 50)); present += a
        for (t in 100L..5000L step 100) assertNull(g(a, t), "bleibt liegen: keine zweite Meldung")
        assertEquals(BatchScanner.Kind.ALREADY_THERE, g(a, 9000), "später noch einmal vorgehalten")
        assertNull(g("9783423214124", 9100)); assertEquals(BatchScanner.Kind.ALREADY_THERE, g("9783423214124", 9150))
    }
}
