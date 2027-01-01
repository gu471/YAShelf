package de.gu471.yashelf

import kotlin.math.*
import kotlin.random.Random

/** Projective mapping of the plane, 3 × 3 row by row. */
class Mapping(private val m: DoubleArray) {
    operator fun invoke(x: Double, y: Double): Pair<Double, Double> { val w = m[6] * x + m[7] * y + m[8]; return (m[0] * x + m[1] * y + m[2]) / w to (m[3] * x + m[4] * y + m[5]) / w }

    /** First [before], then this one. */
    infix fun after(before: Mapping): Mapping { val o = before.m; return Mapping(DoubleArray(9) { i -> val z = i / 3 * 3; val s = i % 3; m[z] * o[s] + m[z + 1] * o[s + 3] + m[z + 2] * o[s + 6] }) }
    fun inverse(): Mapping? { val (a, b, c, d, e) = m; val f = m[5]; val g = m[6]; val h = m[7]; val i = m[8]; val det = a * (e * i - f * h) - b * (d * i - f * g) + c * (d * h - e * g); if (abs(det) < 1e-12) return null
        return Mapping(doubleArrayOf(e * i - f * h, c * h - b * i, b * f - c * e, f * g - d * i, a * i - c * g, c * d - a * f, d * h - e * g, b * g - a * h, a * e - b * d)) }

    companion object {
        /** Best mapping through the pairs (from x, y to u, v), least squares; null = cannot be determined. */
        fun through(pairsList: List<DoubleArray>): Mapping? { if (pairsList.size < 4) return null
            val a = Array(8) { DoubleArray(9) }
            for ((x, y, u, v) in pairsList) for ((z, r) in listOf(doubleArrayOf(x, y, 1.0, 0.0, 0.0, 0.0, -u * x, -u * y) to u, doubleArrayOf(0.0, 0.0, 0.0, x, y, 1.0, -v * x, -v * y) to v))
                for (i in 0..7) { for (j in 0..7) a[i][j] += z[i] * z[j]; a[i][8] += z[i] * r }
            for (s in 0..7) { val p = (s..7).maxBy { abs(a[it][s]) }; if (abs(a[p][s]) < 1e-12) return null; val t = a[p]; a[p] = a[s]; a[s] = t
                for (z in 0..7) if (z != s) { val f = a[z][s] / a[s][s]; if (f != 0.0) for (k in s..8) a[z][k] -= f * a[s][k] } }
            return Mapping(DoubleArray(9) { if (it == 8) 1.0 else a[it][8] / a[it][it] }) }
        /** Unit square onto a quadrilateral (top left, top right, bottom right, bottom left). */
        fun expanded(e: List<Corner>) = through(listOf(0.0 to 0.0, 1.0 to 0.0, 1.0 to 1.0, 0.0 to 1.0).zip(e) { (x, y), p -> doubleArrayOf(x, y, p.x.toDouble(), p.y.toDouble()) })
    }
}

/** Finds how two photos of the same cover relate to each other, using the artwork itself: the detected book corners are too imprecise for this (sometimes with, sometimes without shadow). */
object ImageRegistration {
    var logSink: ((String) -> Unit)? = null   // only for the probes on the PC
    private class Gray(val g: FloatArray, val b: Int, val h: Int)
    private fun toGray(p: PixelImage, b: Int): Gray { val h = max(1, (p.height * b.toDouble() / p.width).roundToInt()); val g = FloatArray(b * h)
        for (y in 0 until h) { val y0 = y * p.height / h; val y1 = max(y0 + 1, (y + 1) * p.height / h); for (x in 0 until b) { val x0 = x * p.width / b; val x1 = max(x0 + 1, (x + 1) * p.width / b); var s = 0
            for (j in y0 until y1) for (i in x0 until x1) { val c = p.argb[j * p.width + i]; s += 77 * (c shr 16 and 255) + 151 * (c shr 8 and 255) + 28 * (c and 255) }
            g[y * b + x] = s / 256f / ((y1 - y0) * (x1 - x0)) } }
        return Gray(g, b, h) }

    /** Mapping from [background] to [q], both in fractions 0..1; null = does not match reliably, then leave the photo out. */
    fun locate(background: PixelImage, q: PixelImage): Mapping? {
        var placement = Mapping(doubleArrayOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0))
        for ((width, field, removed) in listOf(Triple(240, 24, 26), Triple(720, 48, 7))) { val a = toGray(background, width); val c = toGray(q, width); placement = level(a, c, placement, field, removed) ?: return null }
        return placement
    }

    private fun level(a: Gray, c: Gray, placement: Mapping, field: Int, removed: Int): Mapping? {
        val pairsList = ArrayList<DoubleArray>(); val nx = 9; val ny = 13; val s = max(1, field / 16)
        for (j in 0 until ny) for (i in 0 until nx) {
            val x0 = (a.b * .05 + (a.b * .9 - field) * i / (nx - 1)).toInt(); val y0 = (a.h * .05 + (a.h * .9 - field) * j / (ny - 1)).toInt()
            var m = 0f; var n = 0; for (y in 0 until field step s) for (x in 0 until field step s) { m += a.g[(y0 + y) * a.b + x0 + x]; n++ }; m /= n
            var aa = 0f; for (y in 0 until field step s) for (x in 0 until field step s) aa += (a.g[(y0 + y) * a.b + x0 + x] - m).pow(2); if (aa / n < 25) continue   // single-colored
            val mx = x0 + field / 2.0; val my = y0 + field / 2.0; val (close, zv) = placement(mx / a.b, my / a.h); val ox = (close * c.b - field / 2.0).roundToInt(); val oy = (zv * c.h - field / 2.0).roundToInt()
            fun correlation(dx: Int, dy: Int): Float { val u0 = ox + dx; val v0 = oy + dy; if (u0 < 0 || v0 < 0 || u0 + field > c.b || v0 + field > c.h) return -1f
                var ab = 0f; var bs = 0f; var bb = 0f; for (y in 0 until field step s) for (x in 0 until field step s) { val w = c.g[(v0 + y) * c.b + u0 + x]; ab += w * (a.g[(y0 + y) * a.b + x0 + x] - m); bs += w; bb += w * w }
                return ab / sqrt(max(1f, bb - bs * bs / n) * aa) }
            var bx = 0; var by = 0; var best = -1f
            for (dy in -removed..removed step 2) for (dx in -removed..removed step 2) { val g = correlation(dx, dy); if (g > best) { best = g; bx = dx; by = dy } }
            val gx = bx; val gy = by; for (dy in gy - 1..gy + 1) for (dx in gx - 1..gx + 1) { val g = correlation(dx, dy); if (g > best) { best = g; bx = dx; by = dy } }
            if (best > .8f) pairsList += doubleArrayOf(mx, my, ox + bx + field / 2.0, oy + by + field / 2.0)
        }
        // Individual patches lock onto the wrong spot (identical letters, color gradient): take the mapping that most of them agree with
        fun agrees(l: Mapping, p: DoubleArray, t: Double) = l(p[0], p[1]).let { (u, v) -> hypot(u - p[2], v - p[3]) < t }
        val z = Random(1); var good = emptyList<DoubleArray>(); if (pairsList.size < 8) { logSink?.invoke("    Level ${a.b}: only ${pairsList.size} tiles"); return null }
        repeat(400) { val l = Mapping.through(List(4) { pairsList[z.nextInt(pairsList.size)] }) ?: return@repeat; val here = pairsList.filter { agrees(l, it, 2.5) }; if (here.size > good.size) good = here }
        repeat(3) { val l = Mapping.through(good) ?: return null; good = pairsList.filter { agrees(l, it, 2.5) } }
        logSink?.invoke("    Level ${a.b}: ${pairsList.size} tiles, ${good.size} consistent")
        if (good.size < max(8, pairsList.size * 35 / 100)) return null
        return Mapping.through(good.map { doubleArrayOf(it[0] / a.b, it[1] / a.h, it[2] / c.b, it[3] / c.h) })
    }
}
