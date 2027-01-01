package de.gu471.yashelf

import kotlin.math.*

/**
 * The book border is often detected together with the shadow next to it. In the rectified image the shadow is a strip at the edge: in the hue of the
 * background, darker than it, with a straight boundary to the book. If that does not hold along almost the whole length, the border stays as it is.
 */
object Shadow {
    private const val N = 60
    /** [corners]: book in the image (axis-parallel, with some surroundings all around). */
    fun without(p: PixelImage, corners: List<Corner>): List<Corner> {
        val x0 = corners[0].x * p.width; val y0 = corners[0].y * p.height; val x1 = corners[2].x * p.width; val y1 = corners[2].y * p.height
        fun tint(x: Float, y: Float): FloatArray { val r = max(1, p.width / 300); val f = FloatArray(3); var n = 0
            for (j in -r..r) for (i in -r..r) { val c = p.argb[(y + j).toInt().coerceIn(0, p.height - 1) * p.width + (x + i).toInt().coerceIn(0, p.width - 1)]; f[0] += (c shr 16 and 255).toFloat(); f[1] += (c shr 8 and 255).toFloat(); f[2] += (c and 255).toFloat(); n++ }
            return FloatArray(3) { f[it] / n } }
        // Background: median at the very outside, where it is brightest (that is where there is the least shadow)
        val pages = listOf<(Float) -> FloatArray>({ tint(x0 + (x1 - x0) * it, y0 * .3f) }, { tint(x0 + (x1 - x0) * it, p.height - y0 * .3f) }, { tint(x0 * .3f, y0 + (y1 - y0) * it) }, { tint(p.width - x0 * .3f, y0 + (y1 - y0) * it) })
        val background = pages.map { s -> val l = List(15) { s((it + .5f) / 15) }; FloatArray(3) { c -> l.map { it[c] }.sorted()[7] } }.maxBy { it.sum() }
        fun hue(f: FloatArray) = FloatArray(3) { f[it] / max(1f, f.sum()) }
        val gt = hue(background)
        fun isShadow(f: FloatArray): Boolean { val brightness = f.sum() / background.sum(); val t = hue(f)
            // Shadow in lamp light is warmer than the background: red may rise, blue fall, hardly the other way round
            return brightness in .06f..1.1f && t[0] - gt[0] in -.03f..(.2f) && t[2] - gt[2] in -.15f..(.01f) && abs(t[1] - gt[1]) < .08f }
        /** Boundary between shadow and book on one side, as the distance at the start and end of the side. */
        fun borderScan(depth: Float, probe: (Float, Float) -> FloatArray): Pair<Float, Float>? {
            val stride = max(1f, depth * .005f); val reach = depth * .24f; val depths = FloatArray(N) { k -> val t = (k + .5f) / N; var d = 0f; var differs = 0
                var lastOne = 0f; while (d < reach && differs < 3) { if (isShadow(probe(t, d))) { lastOne = d + stride; differs = 0 } else differs++; d += stride }; lastOne }
            ImageRegistration.logSink?.invoke("    Schatten: " + depths.filterIndexed { i, _ -> i % 4 == 0 }.joinToString(" ") { (it / depth * 1000).toInt().toString() })
            val tolerance = depth * .012f; var best = 0; var choice: Pair<Float, Float>? = null
            for (i in 0 until N / 2 step 2) for (j in N / 2 until N step 2) { val m = (depths[j] - depths[i]) / (j - i); val a = depths[i] - m * (i + .5f); if (abs(m * N) > depth * .1f) continue
                val n = (0 until N).count { abs(a + m * (it + .5f) - depths[it]) < tolerance }; if (n > best) { best = n; choice = a to a + m * N } }
            val (a, e) = choice ?: return null
            return if (best >= N * .7 && (a + e) / 2 in depth * .012f..depth * .2f) max(0f, a + tolerance / 3) to max(0f, e + tolerance / 3) else null }
        val b = x1 - x0; val h = y1 - y0
        val l = borderScan(b) { t, d -> tint(x0 + d, y0 + h * t) } ?: (0f to 0f); val r = borderScan(b) { t, d -> tint(x1 - d, y0 + h * t) } ?: (0f to 0f)
        val o = borderScan(h) { t, d -> tint(x0 + b * t, y0 + d) } ?: (0f to 0f); val u = borderScan(h) { t, d -> tint(x0 + b * t, y1 - d) } ?: (0f to 0f)
        return listOf(Corner((x0 + l.first) / p.width, (y0 + o.first) / p.height), Corner((x1 - r.first) / p.width, (y0 + o.second) / p.height), Corner((x1 - r.second) / p.width, (y1 - u.second) / p.height), Corner((x0 + l.second) / p.width, (y1 - u.first) / p.height))
    }
}
