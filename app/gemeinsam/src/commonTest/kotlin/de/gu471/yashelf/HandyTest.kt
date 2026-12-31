package de.gu471.yashelf

import de.gu471.yashelf.sammlung.buecher.*
import kotlin.test.*

class HandyTest {
    @Test fun geradeziehen() {
        // schräges Viereck: links rot, rechts blau, außen grün
        val b = 200; val h = 300; val q = Punkte(IntArray(b * h) { val x = it % b; val y = it / b; val l = 20 + y / 10; val r = 180 - y / 15
            if (x < l || x > r || y < 30 || y > 270) 0xFF00FF00.toInt() else if (x < (l + r) / 2) 0xFFFF0000.toInt() else 0xFF0000FF.toInt() }, b, h)
        val e = Entzerren.geradeziehen(q, listOf(Ecke(25f / 199, 32f / 299), Ecke(176f / 199, 32f / 299), Ecke(160f / 199, 268f / 299), Ecke(48f / 199, 268f / 299)), 118)
        assertEquals(118, e.hoehe); assertEquals(75, e.breite, "Seitenverhältnis bleibt")
        assertTrue(e.argb.none { (it shr 8 and 255) > 60 }, "kein Rand mehr"); assertEquals(0xFFFF0000.toInt(), e.argb[59 * 75 + 5]); assertEquals(0xFF0000FF.toInt(), e.argb[59 * 75 + 70])
    }
    @Test fun kleinesBildWirdNichtVergroessert() { val e = Entzerren.geradeziehen(Punkte(IntArray(100) { -1 }, 10, 10), listOf(Ecke(0f, 0f), Ecke(1f, 0f), Ecke(1f, 1f), Ecke(0f, 1f))); assertTrue(e.hoehe <= 10) }
    @Test fun stapel() {
        val s = Stapel(lesen = Isbn::lesen); val da = mutableSetOf("9783423214124"); val a = "9783551551672"
        fun g(c: String, t: Long) = s.gesehen(c, t) { it in da }?.second
        assertNull(g("4006381333931", 0)); assertNull(g(a, 0)); assertEquals(Stapel.Art.NEU, g(a, 50)); da += a
        for (t in 100L..5000L step 100) assertNull(g(a, t), "bleibt liegen: keine zweite Meldung")
        assertEquals(Stapel.Art.SCHON_DA, g(a, 9000), "später noch einmal vorgehalten")
        assertNull(g("9783423214124", 9100)); assertEquals(Stapel.Art.SCHON_DA, g("9783423214124", 9150))
    }
}
