package de.gu471.yashelf

import kotlin.math.*

/** Image as ARGB pixels, row by row. */
class PixelImage(val argb: IntArray, val width: Int, val height: Int)
data class Corner(val x: Float, val y: Float)   // Fraction 0..1 from the left or top

object Dewarp {
    /** Cuts out the quadrilateral (top left, top right, bottom right, bottom left) and rectifies it; at most [maxImageHeight] pixels high or exactly [targetSize]. */
    fun straighten(q: PixelImage, corners: List<Corner>, maxImageHeight: Int = 1200, targetSize: Pair<Int, Int>? = null): PixelImage {
        val p = corners.map { it.x * (q.width - 1).toDouble() to it.y * (q.height - 1).toDouble() }
        fun span(a: Int, b: Int) = hypot(p[a].first - p[b].first, p[a].second - p[b].second)
        val b0 = max(span(0, 1), span(3, 2)); val h0 = max(span(0, 3), span(1, 2)); val f = min(1.0, maxImageHeight / h0)
        val b = targetSize?.first ?: max(1, (b0 * f).roundToInt()); val h = targetSize?.second ?: max(1, (h0 * f).roundToInt())
        // Mapping unit square → quadrilateral (projective)
        val (x0, y0) = p[0]; val (x1, y1) = p[1]; val (x2, y2) = p[2]; val (x3, y3) = p[3]
        val dx1 = x1 - x2; val dx2 = x3 - x2; val dy1 = y1 - y2; val dy2 = y3 - y2; val sx = x0 - x1 + x2 - x3; val sy = y0 - y1 + y2 - y3
        val n = dx1 * dy2 - dx2 * dy1; require(abs(n) > 1e-6) { tr("Ecken liegen auf einer Linie") }
        val g = (sx * dy2 - dx2 * sy) / n; val k = (dx1 * sy - sx * dy1) / n
        val a = x1 - x0 + g * x1; val c = x3 - x0 + k * x3; val d = y1 - y0 + g * y1; val e = y3 - y0 + k * y3
        val samplesPerPixel = max(1, ceil(1 / f).toInt()).coerceAtMost(4)   // average when scaling down, otherwise text flickers
        val output = IntArray(b * h)
        for (y in 0 until h) for (x in 0 until b) {
            var r = 0.0; var gr = 0.0; var bl = 0.0
            for (py in 0 until samplesPerPixel) for (px in 0 until samplesPerPixel) {
                val u = (x + (px + 0.5) / samplesPerPixel) / b; val v = (y + (py + 0.5) / samplesPerPixel) / h; val w = g * u + k * v + 1
                val qx = ((a * u + c * v + x0) / w).coerceIn(0.0, q.width - 1.0); val qy = ((d * u + e * v + y0) / w).coerceIn(0.0, q.height - 1.0)
                val ix = min(qx.toInt(), max(0, q.width - 2)); val iy = min(qy.toInt(), max(0, q.height - 2)); val fx = qx - ix; val fy = qy - iy
                for (j in 0..1) for (i in 0..1) {
                    val z = q.argb[min(iy + j, q.height - 1) * q.width + min(ix + i, q.width - 1)]; val t = (if (i == 0) 1 - fx else fx) * (if (j == 0) 1 - fy else fy)
                    r += (z shr 16 and 255) * t; gr += (z shr 8 and 255) * t; bl += (z and 255) * t
                }
            }
            val m = samplesPerPixel * samplesPerPixel
            output[y * b + x] = (255 shl 24) or ((r / m).roundToInt() shl 16) or ((gr / m).roundToInt() shl 8) or (bl / m).roundToInt()
        }
        return PixelImage(output, b, h)
    }
}

/** Collects text lines from many camera images; only what was read identically in two images counts. New items are at the top. */
class TextLines(private val atMost: Int = 12) {
    private val seenOnce = HashSet<String>(); var rows: List<String> = emptyList(); private set
    fun adding(isRead: List<String>) { for (z in isRead.map { it.trim() }) { val k = sortForm(z)
        if (k.count { it.isLetterOrDigit() } < 3 || k.length * 2 < z.length || rows.any { sortForm(it) == k }) continue
        if (!seenOnce.add(k)) rows = (listOf(z) + rows).take(atMost) } }
}

/** Decides during batch scanning what a recognized barcode triggers. The camera reports the same code many times per second. */
class BatchScanner(private val pauseMs: Long = 2500, private val read: (String) -> String?) {
    enum class Kind { NEW, ALREADY_THERE }
    private val lastSeen = HashMap<String, Long>(); private var candidate: String? = null
    /** null = do nothing. [isKnown]: is the number already in the list? */
    fun seen(code: String, nowTime: Long, isKnown: (String) -> Boolean): Pair<String, Kind>? {
        val nr = read(code) ?: return null
        if (candidate != nr && nr !in lastSeen) { candidate = nr; return null }   // the same twice in a row, to guard against misreads
        val before = lastSeen.put(nr, nowTime)
        if (before != null && nowTime - before < pauseMs) return null                  // still in front of the camera
        return nr to if (before != null || isKnown(nr)) Kind.ALREADY_THERE else Kind.NEW
    }
}
