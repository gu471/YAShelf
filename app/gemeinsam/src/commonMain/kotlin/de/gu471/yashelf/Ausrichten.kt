package de.gu471.yashelf

import kotlin.math.*
import kotlin.random.Random

/** Projektive Abbildung der Ebene, zeilenweise 3 × 3. */
class Abbildung(private val m: DoubleArray) {
    operator fun invoke(x: Double, y: Double): Pair<Double, Double> { val w = m[6] * x + m[7] * y + m[8]; return (m[0] * x + m[1] * y + m[2]) / w to (m[3] * x + m[4] * y + m[5]) / w }

    /** Erst [vorher], dann diese. */
    infix fun nach(vorher: Abbildung): Abbildung { val o = vorher.m; return Abbildung(DoubleArray(9) { i -> val z = i / 3 * 3; val s = i % 3; m[z] * o[s] + m[z + 1] * o[s + 3] + m[z + 2] * o[s + 6] }) }
    fun umkehren(): Abbildung? { val (a, b, c, d, e) = m; val f = m[5]; val g = m[6]; val h = m[7]; val i = m[8]; val det = a * (e * i - f * h) - b * (d * i - f * g) + c * (d * h - e * g); if (abs(det) < 1e-12) return null
        return Abbildung(doubleArrayOf(e * i - f * h, c * h - b * i, b * f - c * e, f * g - d * i, a * i - c * g, c * d - a * f, d * h - e * g, b * g - a * h, a * e - b * d)) }

    companion object {
        /** Beste Abbildung durch die Paare (von x, y nach u, v), kleinste Quadrate; null = nicht bestimmbar. */
        fun durch(paare: List<DoubleArray>): Abbildung? { if (paare.size < 4) return null
            val a = Array(8) { DoubleArray(9) }
            for ((x, y, u, v) in paare) for ((z, r) in listOf(doubleArrayOf(x, y, 1.0, 0.0, 0.0, 0.0, -u * x, -u * y) to u, doubleArrayOf(0.0, 0.0, 0.0, x, y, 1.0, -v * x, -v * y) to v))
                for (i in 0..7) { for (j in 0..7) a[i][j] += z[i] * z[j]; a[i][8] += z[i] * r }
            for (s in 0..7) { val p = (s..7).maxBy { abs(a[it][s]) }; if (abs(a[p][s]) < 1e-12) return null; val t = a[p]; a[p] = a[s]; a[s] = t
                for (z in 0..7) if (z != s) { val f = a[z][s] / a[s][s]; if (f != 0.0) for (k in s..8) a[z][k] -= f * a[s][k] } }
            return Abbildung(DoubleArray(9) { if (it == 8) 1.0 else a[it][8] / a[it][it] }) }
        /** Einheitsquadrat auf ein Viereck (links oben, rechts oben, rechts unten, links unten). */
        fun auf(e: List<Ecke>) = durch(listOf(0.0 to 0.0, 1.0 to 0.0, 1.0 to 1.0, 0.0 to 1.0).zip(e) { (x, y), p -> doubleArrayOf(x, y, p.x.toDouble(), p.y.toDouble()) })
    }
}

/** Findet, wie zwei Fotos desselben Covers zueinander liegen, am Motiv selbst: Die gefundenen Buchecken sind dafür zu ungenau (mal mit, mal ohne Schatten). */
object Ausrichten {
    var protokoll: ((String) -> Unit)? = null   // nur für die Proben am PC
    private class Grau(val g: FloatArray, val b: Int, val h: Int)
    private fun grau(p: Punkte, b: Int): Grau { val h = max(1, (p.hoehe * b.toDouble() / p.breite).roundToInt()); val g = FloatArray(b * h)
        for (y in 0 until h) { val y0 = y * p.hoehe / h; val y1 = max(y0 + 1, (y + 1) * p.hoehe / h); for (x in 0 until b) { val x0 = x * p.breite / b; val x1 = max(x0 + 1, (x + 1) * p.breite / b); var s = 0
            for (j in y0 until y1) for (i in x0 until x1) { val c = p.argb[j * p.breite + i]; s += 77 * (c shr 16 and 255) + 151 * (c shr 8 and 255) + 28 * (c and 255) }
            g[y * b + x] = s / 256f / ((y1 - y0) * (x1 - x0)) } }
        return Grau(g, b, h) }

    /** Abbildung von [grund] nach [q], beide in Anteilen 0..1; null = passt nicht sicher zusammen, das Foto dann weglassen. */
    fun finden(grund: Punkte, q: Punkte): Abbildung? {
        var lage = Abbildung(doubleArrayOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0))
        for ((breite, feld, weg) in listOf(Triple(240, 24, 26), Triple(720, 48, 7))) { val a = grau(grund, breite); val c = grau(q, breite); lage = stufe(a, c, lage, feld, weg) ?: return null }
        return lage
    }

    private fun stufe(a: Grau, c: Grau, lage: Abbildung, feld: Int, weg: Int): Abbildung? {
        val paare = ArrayList<DoubleArray>(); val nx = 9; val ny = 13; val s = max(1, feld / 16)
        for (j in 0 until ny) for (i in 0 until nx) {
            val x0 = (a.b * .05 + (a.b * .9 - feld) * i / (nx - 1)).toInt(); val y0 = (a.h * .05 + (a.h * .9 - feld) * j / (ny - 1)).toInt()
            var m = 0f; var n = 0; for (y in 0 until feld step s) for (x in 0 until feld step s) { m += a.g[(y0 + y) * a.b + x0 + x]; n++ }; m /= n
            var aa = 0f; for (y in 0 until feld step s) for (x in 0 until feld step s) aa += (a.g[(y0 + y) * a.b + x0 + x] - m).pow(2); if (aa / n < 25) continue   // einfarbig
            val mx = x0 + feld / 2.0; val my = y0 + feld / 2.0; val (zu, zv) = lage(mx / a.b, my / a.h); val ox = (zu * c.b - feld / 2.0).roundToInt(); val oy = (zv * c.h - feld / 2.0).roundToInt()
            fun gleich(dx: Int, dy: Int): Float { val u0 = ox + dx; val v0 = oy + dy; if (u0 < 0 || v0 < 0 || u0 + feld > c.b || v0 + feld > c.h) return -1f
                var ab = 0f; var bs = 0f; var bb = 0f; for (y in 0 until feld step s) for (x in 0 until feld step s) { val w = c.g[(v0 + y) * c.b + u0 + x]; ab += w * (a.g[(y0 + y) * a.b + x0 + x] - m); bs += w; bb += w * w }
                return ab / sqrt(max(1f, bb - bs * bs / n) * aa) }
            var bx = 0; var by = 0; var best = -1f
            for (dy in -weg..weg step 2) for (dx in -weg..weg step 2) { val g = gleich(dx, dy); if (g > best) { best = g; bx = dx; by = dy } }
            val gx = bx; val gy = by; for (dy in gy - 1..gy + 1) for (dx in gx - 1..gx + 1) { val g = gleich(dx, dy); if (g > best) { best = g; bx = dx; by = dy } }
            if (best > .8f) paare += doubleArrayOf(mx, my, ox + bx + feld / 2.0, oy + by + feld / 2.0)
        }
        // Einzelne Felder rasten falsch ein (gleiche Buchstaben, Farbverlauf): die Abbildung nehmen, der die meisten zustimmen
        fun stimmt(l: Abbildung, p: DoubleArray, t: Double) = l(p[0], p[1]).let { (u, v) -> hypot(u - p[2], v - p[3]) < t }
        val z = Random(1); var gut = emptyList<DoubleArray>(); if (paare.size < 8) { protokoll?.invoke("    Stufe ${a.b}: nur ${paare.size} Felder"); return null }
        repeat(400) { val l = Abbildung.durch(List(4) { paare[z.nextInt(paare.size)] }) ?: return@repeat; val hier = paare.filter { stimmt(l, it, 2.5) }; if (hier.size > gut.size) gut = hier }
        repeat(3) { val l = Abbildung.durch(gut) ?: return null; gut = paare.filter { stimmt(l, it, 2.5) } }
        protokoll?.invoke("    Stufe ${a.b}: ${paare.size} Felder, ${gut.size} stimmig")
        if (gut.size < max(8, paare.size * 35 / 100)) return null
        return Abbildung.durch(gut.map { doubleArrayOf(it[0] / a.b, it[1] / a.h, it[2] / c.b, it[3] / c.h) })
    }
}
