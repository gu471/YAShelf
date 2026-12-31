package de.gu471.yashelf

import kotlin.math.*

object Beleuchtung {
    /**
     * Für die Texterkennung: Blitzfleck und Farbverlauf herausrechnen. Jeder Punkt wird mit seiner Umgebung verglichen (Mittel und Streuung im
     * Umkreis [r]); heraus kommt dunkle Schrift auf hellem Grund. [grenze] 0..1: wie stark Flächen ohne Schrift ruhig bleiben. Völlig überstrahlte Stellen bleiben leer.
     */
    fun ausgleichen(q: Punkte, r: Int, grenze: Double): Punkte {
        val b = q.breite; val h = q.hoehe
        val g = DoubleArray(b * h) { val c = q.argb[it]; .3 * (c shr 16 and 255) + .59 * (c shr 8 and 255) + .11 * (c and 255) }
        val m = mittel(g, b, h, r); val d = DoubleArray(b * h) { g[it] - m[it] }; val s = mittel(DoubleArray(b * h) { d[it] * d[it] }, b, h, r * 2)
        // Flächen ohne Schrift nicht aufblasen: Untergrenze ist ein Teil der Streuung, die in den Textzeilen herrscht
        val unten = max(6.0, sqrt(s.copyOf().also { it.sort() }[(s.size * .8).toInt()]) * grenze); val z = DoubleArray(b * h) { d[it] / max(unten, sqrt(s[it])) }
        val richtung = if (z.sumOf { it * it * it } > 0) -1 else 1   // die seltenere, stark abweichende Seite ist die Schrift
        return Punkte(IntArray(b * h) { val w = (205 + richtung * 75 * z[it]).coerceIn(0.0, 255.0).roundToInt(); (255 shl 24) or (w shl 16) or (w shl 8) or w }, b, h)
    }
    /** Mittelwert im Quadrat ±r, über Summentabelle (Aufwand unabhängig von r). */
    private fun mittel(a: DoubleArray, b: Int, h: Int, r: Int): DoubleArray {
        val t = DoubleArray((b + 1) * (h + 1)); for (y in 0 until h) { var z = 0.0; for (x in 0 until b) { z += a[y * b + x]; t[(y + 1) * (b + 1) + x + 1] = t[y * (b + 1) + x + 1] + z } }
        return DoubleArray(b * h) { val x = it % b; val y = it / b; val x0 = max(0, x - r); val x1 = min(b, x + r + 1); val y0 = max(0, y - r); val y1 = min(h, y + r + 1)
            (t[y1 * (b + 1) + x1] - t[y0 * (b + 1) + x1] - t[y1 * (b + 1) + x0] + t[y0 * (b + 1) + x0]) / ((x1 - x0) * (y1 - y0)) }
    }
}
