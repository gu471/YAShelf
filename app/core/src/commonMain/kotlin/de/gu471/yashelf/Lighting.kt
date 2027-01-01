package de.gu471.yashelf

import kotlin.math.*

object Lighting {
    /**
     * For text recognition: factor out glare spot and color gradient. Each pixel is compared with its surroundings (mean and spread within
     * radius [r]); the result is dark text on a light background. [threshold] 0..1: how strongly areas without text stay calm. Completely blown-out spots stay empty.
     */
    fun equalize(q: PixelImage, r: Int, threshold: Double): PixelImage {
        val b = q.width; val h = q.height
        val g = DoubleArray(b * h) { val c = q.argb[it]; .3 * (c shr 16 and 255) + .59 * (c shr 8 and 255) + .11 * (c and 255) }
        val m = boxMean(g, b, h, r); val d = DoubleArray(b * h) { g[it] - m[it] }; val s = boxMean(DoubleArray(b * h) { d[it] * d[it] }, b, h, r * 2)
        // Don't inflate areas without text: the lower bound is a fraction of the spread found in the text lines
        val lowerEdge = max(6.0, sqrt(s.copyOf().also { it.sort() }[(s.size * .8).toInt()]) * threshold); val z = DoubleArray(b * h) { d[it] / max(lowerEdge, sqrt(s[it])) }
        val direction = if (z.sumOf { it * it * it } > 0) -1 else 1   // the rarer, strongly deviating side is the text
        return PixelImage(IntArray(b * h) { val w = (205 + direction * 75 * z[it]).coerceIn(0.0, 255.0).roundToInt(); (255 shl 24) or (w shl 16) or (w shl 8) or w }, b, h)
    }
    /** Mean over the square ±r, via a summed-area table (cost independent of r). */
    private fun boxMean(a: DoubleArray, b: Int, h: Int, r: Int): DoubleArray {
        val t = DoubleArray((b + 1) * (h + 1)); for (y in 0 until h) { var z = 0.0; for (x in 0 until b) { z += a[y * b + x]; t[(y + 1) * (b + 1) + x + 1] = t[y * (b + 1) + x + 1] + z } }
        return DoubleArray(b * h) { val x = it % b; val y = it / b; val x0 = max(0, x - r); val x1 = min(b, x + r + 1); val y0 = max(0, y - r); val y1 = min(h, y + r + 1)
            (t[y1 * (b + 1) + x1] - t[y0 * (b + 1) + x1] - t[y1 * (b + 1) + x0] + t[y0 * (b + 1) + x0]) / ((x1 - x0) * (y1 - y0)) }
    }
}
