package de.gu471.yashelf

import kotlin.math.*

/**
 * Der Buchrand wird oft mitsamt dem Schatten daneben gefunden. Auf dem gerade gezogenen Bild liegt der Schatten als Streifen am Rand: im Farbton der
 * Unterlage, dunkler als sie, mit gerader Grenze zum Buch. Trifft das nicht auf fast der ganzen Länge zu, bleibt der Rand, wie er ist.
 */
object Schatten {
    private const val N = 60
    /** [ecken]: Buch im Bild (achsenparallel, ringsum etwas Umgebung). */
    fun ohne(p: Punkte, ecken: List<Ecke>): List<Ecke> {
        val x0 = ecken[0].x * p.breite; val y0 = ecken[0].y * p.hoehe; val x1 = ecken[2].x * p.breite; val y1 = ecken[2].y * p.hoehe
        fun farbe(x: Float, y: Float): FloatArray { val r = max(1, p.breite / 300); val f = FloatArray(3); var n = 0
            for (j in -r..r) for (i in -r..r) { val c = p.argb[(y + j).toInt().coerceIn(0, p.hoehe - 1) * p.breite + (x + i).toInt().coerceIn(0, p.breite - 1)]; f[0] += (c shr 16 and 255).toFloat(); f[1] += (c shr 8 and 255).toFloat(); f[2] += (c and 255).toFloat(); n++ }
            return FloatArray(3) { f[it] / n } }
        // Unterlage: Median ganz außen, wo sie am hellsten ist (dort liegt am wenigsten Schatten)
        val seiten = listOf<(Float) -> FloatArray>({ farbe(x0 + (x1 - x0) * it, y0 * .3f) }, { farbe(x0 + (x1 - x0) * it, p.hoehe - y0 * .3f) }, { farbe(x0 * .3f, y0 + (y1 - y0) * it) }, { farbe(p.breite - x0 * .3f, y0 + (y1 - y0) * it) })
        val grund = seiten.map { s -> val l = List(15) { s((it + .5f) / 15) }; FloatArray(3) { c -> l.map { it[c] }.sorted()[7] } }.maxBy { it.sum() }
        fun ton(f: FloatArray) = FloatArray(3) { f[it] / max(1f, f.sum()) }
        val gt = ton(grund)
        fun schatten(f: FloatArray): Boolean { val hell = f.sum() / grund.sum(); val t = ton(f)
            // Schatten im Lampenlicht ist wärmer als die Unterlage: Rot darf steigen, Blau fallen, umgekehrt kaum
            return hell in .06f..1.1f && t[0] - gt[0] in -.03f..(.2f) && t[2] - gt[2] in -.15f..(.01f) && abs(t[1] - gt[1]) < .08f }
        /** Grenze Schatten zu Buch an einer Seite als Abstand am Anfang und Ende der Seite. */
        fun rand(tiefe: Float, probe: (Float, Float) -> FloatArray): Pair<Float, Float>? {
            val schritt = max(1f, tiefe * .005f); val weit = tiefe * .24f; val tiefen = FloatArray(N) { k -> val t = (k + .5f) / N; var d = 0f; var anders = 0
                var letzte = 0f; while (d < weit && anders < 3) { if (schatten(probe(t, d))) { letzte = d + schritt; anders = 0 } else anders++; d += schritt }; letzte }
            Ausrichten.protokoll?.invoke("    Schatten: " + tiefen.filterIndexed { i, _ -> i % 4 == 0 }.joinToString(" ") { (it / tiefe * 1000).toInt().toString() })
            val tol = tiefe * .012f; var best = 0; var wahl: Pair<Float, Float>? = null
            for (i in 0 until N / 2 step 2) for (j in N / 2 until N step 2) { val m = (tiefen[j] - tiefen[i]) / (j - i); val a = tiefen[i] - m * (i + .5f); if (abs(m * N) > tiefe * .1f) continue
                val n = (0 until N).count { abs(a + m * (it + .5f) - tiefen[it]) < tol }; if (n > best) { best = n; wahl = a to a + m * N } }
            val (a, e) = wahl ?: return null
            return if (best >= N * .7 && (a + e) / 2 in tiefe * .012f..tiefe * .2f) max(0f, a + tol / 3) to max(0f, e + tol / 3) else null }
        val b = x1 - x0; val h = y1 - y0
        val l = rand(b) { t, d -> farbe(x0 + d, y0 + h * t) } ?: (0f to 0f); val r = rand(b) { t, d -> farbe(x1 - d, y0 + h * t) } ?: (0f to 0f)
        val o = rand(h) { t, d -> farbe(x0 + b * t, y0 + d) } ?: (0f to 0f); val u = rand(h) { t, d -> farbe(x0 + b * t, y1 - d) } ?: (0f to 0f)
        return listOf(Ecke((x0 + l.first) / p.breite, (y0 + o.first) / p.hoehe), Ecke((x1 - r.first) / p.breite, (y0 + o.second) / p.hoehe), Ecke((x1 - r.second) / p.breite, (y1 - u.second) / p.hoehe), Ecke((x0 + l.second) / p.breite, (y1 - u.first) / p.hoehe))
    }
}
