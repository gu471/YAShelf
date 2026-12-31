package de.gu471.yashelf

import kotlin.math.*
import kotlin.random.Random
import kotlin.test.*

/** Vier-Punkte-Foto: Am 30.12.2026 fehlten nach dem Zusammensetzen Buchstaben, weil die Fotos versetzt übereinanderlagen. */
class ZusammensetzenTest {
    private fun rgb(r: Int, g: Int, b: Int) = (255 shl 24) or (r shl 16) or (g shl 8) or b
    /** Dunkles Buch mit weißen „Buchstaben“ (Rechtecken) auf beigem Grund, rechts daneben ein Schattenstreifen bis [schatten]. */
    private val b = 900; private val h = 1200
    private fun szene(schatten: Int = 0): Punkte { val z = Random(4); val aus = IntArray(b * h) { rgb(200, 172, 132) }
        for (y in 100 until 1100) for (x in 100 until 760 + schatten) aus[y * b + x] = if (x < 760) rgb(40, 32, 42) else rgb(92, 54, 33)
        repeat(90) { val x0 = z.nextInt(130, 690); val y0 = z.nextInt(130, 1040); val br = z.nextInt(6, 50); val ho = z.nextInt(6, 40); for (y in y0 until y0 + ho) for (x in x0 until x0 + br) aus[y * b + x] = rgb(235, 235, 235) }
        return Punkte(aus, b, h) }
    private fun ecken(l: Int, o: Int, r: Int, u: Int) = listOf(Ecke(l / 899f, o / 1199f), Ecke(r / 899f, o / 1199f), Ecke(r / 899f, u / 1199f), Ecke(l / 899f, u / 1199f))

    /** Prozent der Stellen, deren Farbe sich im Umkreis von 5 Punkten nicht wiederfindet: verlorener Inhalt, nicht bloß ein Hauch Versatz im Zuschnitt. */
    private fun verloren(soll: Punkte, ist: Punkte): Double { var n = 0; var zu = 0; for (y in 12 until soll.hoehe - 12 step 3) for (x in 12 until soll.breite - 12 step 3) { n++; val g = soll.argb[y * soll.breite + x] shr 8 and 255
            if ((-5..5).none { dy -> (-5..5).any { dx -> abs((ist.argb[(y + dy) * ist.breite + x + dx] shr 8 and 255) - g) < 45 } }) zu++ }
        return zu * 100.0 / n }

    @Test fun lageAmMotivTrotzFalscherEcken() { val s = szene(); val a = Entzerren.geradeziehen(s, ecken(100, 100, 760, 1100), 1000); val c = Entzerren.geradeziehen(s, ecken(100, 100, 810, 1100), 1000)
        val l = assertNotNull(Ausrichten.finden(a, c)); for ((x, y) in listOf(.1 to .1, .9 to .5, .5 to .9)) { val (u, v) = l(x, y); assertEquals(x * 660 / 710, u, .004); assertEquals(y, v, .004) } }

    @Test fun fremdesBildWirdVerworfen() { val z = Random(8); val s = szene(); val r = Punkte(IntArray(b * h) { val k = (it % b / 30 * 7 + it / b / 30 * 13) % 17 * 13; rgb(k, z.nextInt(60), k / 2) }, b, h); assertNull(Ausrichten.finden(s, r)) }

    @Test fun schriftBleibtSpiegelungVerschwindet() { val s = szene(80); val buch = ecken(100, 100, 760, 1100); val mitSchatten = ecken(100, 100, 840, 1100)
        fun mitFleck(mx: Int, my: Int) = Punkte(IntArray(b * h) { val c = s.argb[it]; val f = (260 * exp(-((it % b - mx).toDouble().pow(2) + (it / b - my).toDouble().pow(2)) / 5000)).toInt(); fun k(w: Int): Int { return min(255, (c shr w and 255) + f) }; rgb(k(16), k(8), k(0)) }, b, h)
        val fotos = listOf(mitFleck(250, 300) to buch, mitFleck(600, 300) to mitSchatten, mitFleck(600, 900) to buch, mitFleck(250, 900) to mitSchatten)
        val r = assertNotNull(Zusammensetzen.ausFotos(4, 1000) { fotos[it] }); val fertig = Entzerren.geradeziehen(r.bild, r.ecken, 1000); val soll = Entzerren.geradeziehen(s, buch, 1000, fertig.breite to fertig.hoehe)
        assertEquals(.66f, fertig.breite / fertig.hoehe.toFloat(), .02f, "Schatten nicht abgeschnitten")
        val falsch = verloren(soll, fertig); assertTrue(falsch < 1, "$falsch % falsch") }

    @Test fun ohneSchattenBleibtDerRand() { val s = szene(); val e = ecken(100, 100, 760, 1100); assertTrue(Verfolgung.abstand(e, Schatten.ohne(s, e)) < .004f) }

    @Test fun angeschnittenesFotoVerziehtNichts() { val s = szene(); val buch = ecken(100, 100, 760, 1100); val kurz = Punkte(s.argb.copyOf(b * 1000), b, 1000)
        fun e(u: Int, ho: Int) = listOf(Ecke(100 / 899f, 100f / (ho - 1)), Ecke(760 / 899f, 100f / (ho - 1)), Ecke(760 / 899f, u / (ho - 1f)), Ecke(100 / 899f, u / (ho - 1f)))
        val fotos = listOf(kurz to e(995, 1000), s to buch, s to buch, s to buch); val r = assertNotNull(Zusammensetzen.ausFotos(4, 1000) { fotos[it] })
        val fertig = Entzerren.geradeziehen(r.bild, r.ecken, 1000); val soll = Entzerren.geradeziehen(s, buch, 1000, fertig.breite to fertig.hoehe)
        val falsch = verloren(soll, fertig); assertTrue(falsch < 1, "$falsch % falsch") }

    /** Echter Fall: Das insgesamt schärfste Foto war gedreht verwackelt, der Autorenname unten deshalb unlesbar. */
    @Test fun nurUntenVerwackeltesFotoWirdNichtHauptbild() { val s = szene(); val buch = ecken(100, 100, 760, 1100)
        fun wischen(von: Int, weit: Int) = Punkte(IntArray(b * h) { i -> val x = i % b; if (i / b < von) s.argb[i] else { var n = 0; val w = IntArray(3); for (k in max(0, x - weit)..min(b - 1, x + weit)) { val c = s.argb[i - x + k]; n++; w[0] += c shr 16 and 255; w[1] += c shr 8 and 255; w[2] += c and 255 }; rgb(w[0] / n, w[1] / n, w[2] / n) } }, b, h)
        val fotos = listOf(wischen(700, 16) to buch, wischen(0, 1) to buch, wischen(0, 1) to buch, wischen(0, 1) to buch); val r = assertNotNull(Zusammensetzen.ausFotos(4, 1000) { fotos[it] })
        val fertig = Entzerren.geradeziehen(r.bild, r.ecken, 1000); val soll = Entzerren.geradeziehen(s, buch, 1000, fertig.breite to fertig.hoehe)
        // Kantenstärke im unteren Fünftel, verglichen mit dem Original
        fun kanten(p: Punkte): Double { var k = 0.0; for (y in p.hoehe * 4 / 5 until p.hoehe - 20) for (x in 20 until p.breite - 20) k += abs((p.argb[y * p.breite + x + 1] shr 8 and 255) - (p.argb[y * p.breite + x - 1] shr 8 and 255)).toDouble().pow(2); return k }
        val anteil = kanten(fertig) / kanten(soll); assertTrue(anteil > .3, "unten nur $anteil der Kantenstärke") }

    /** Fototest 30.12.2026: Aus der Entfernung füllte das Buch nur etwa 8 % des Bilds und galt als zu klein; genommen wurde ein Stück Fußboden. */
    @Test fun kleinesBuchWirdGefunden() { val z = Random(4); val p = Punkte(IntArray(b * h) { i -> val x = i % b; val y = i / b; if (x in 330 until 560 && y in 430 until 780) rgb(40, 32, 42) else { val r = z.nextInt(-6, 7); rgb(200 + r, 172 + r, 132 + r) } }, b, h)
        val e = assertNotNull(Eckensuche.finden(p)); assertTrue(Verfolgung.abstand(e, ecken(330, 430, 560, 780)) < .01f, "$e") }

    @Test fun amBildrandWirdNichtAusgeloest() { val f = Fotofuehrung(); repeat(6) { assertFalse(f.bild(listOf(Ecke(.36f, .36f), Ecke(.8f, .36f), Ecke(.8f, .985f), Ecke(.36f, .985f)), 100.0, .75f).ausloesen) } }
}
