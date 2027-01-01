package de.gu471.yashelf

import kotlin.math.*

/**
 * Finds the book in the middle of the image without AI: scale down, determine color steps (area against area, thin lines and text hardly count), search for long
 * nearly vertical and horizontal lines and take the quadrilateral whose sides separate different colors inside and outside all around.
 * Pure edge detection is not enough: fabric patterns and furniture edges produce lines too (recordings from 30.12.2026). null = nothing certain.
 */
object CornerSearch {
    private const val LONG_SIDE = 220; private const val FINDER = 130; private const val FINE = 800
    private const val TOP_EDGE = 60.0   // weak edges count too: dark cover on a dark table
    /** Weights of the scoring, determined by searching on viewfinder recordings and simulated covers (`--gewichte`). */
    class Weights(val edge: Double = 1.36, val edgeMin: Double = .55, val surface: Double = .38, val further: Double = .87, val form: Double = 1.41, val skew: Double = .25,
                   val tint: Double = 1.51, val colorMin: Double = .17, val stripes: Int = 7, val full: Double = 80.0, val background: Double = .8)
    private class EdgeLine(val a: Double, val b: Double, val value: Double, val near: Double = 0.0)   // vertical: x top/bottom, horizontal: y left/right

    private class Crossing(val edgeLine: EdgeLine, val leftSide: Pair<Double, Double>, val rightSide: Pair<Double, Double>, val value: Double)

    fun locate(q: PixelImage, exact: Boolean = true, g: Weights = Weights(), reveal: ((List<Corner>, String) -> Unit)? = null): List<Corner>? = Search(q, exact, g).let { it.locate(reveal)?.let(it::refine) }

    /** Everything computed about an image: prepare once, then search for candidates ([candidates]) and score any frames ([value]). Corners in fractions of the image. */
    class Search(private val q: PixelImage, private val exact: Boolean = true, private val g: Weights = Weights()) {
        private val f = max(1.0, max(q.width, q.height) / (if (exact) LONG_SIDE else FINDER).toDouble()); private val b = max(1, (q.width / f).toInt()); private val h = max(1, (q.height / f).toInt()); private val tooSmall = b < 40 || h < 40
        private val edge = edges(q, b, h, f); private val tint = soften(downscale(q, b, h, f), b, h); private val level = gradients(tint, b, h)
        private val thresholds = DoubleArray(b * h) { max(level.first[it], level.second[it]) }.also { it.sort() }.let { (it[(it.size * 0.90).toInt()] * 0.8).coerceIn(6.0, 22.0) }
        private val sx = DoubleArray(b * h) { if (level.first[it] >= level.second[it] * 0.8) min(1.0, level.first[it] / thresholds) else 0.0 }; private val sy = DoubleArray(b * h) { if (level.second[it] >= level.first[it] * 0.8) min(1.0, level.second[it] / thresholds) else 0.0 }
        private fun wx(x: Double, y: Double): Double { val i = x.roundToInt(); val j = y.roundToInt(); if (j !in 0 until h) return 0.0; var m = 0.0; for (d in -1..1) if (i + d in 0 until b) m = max(m, sx[j * b + i + d]); return m }
        private fun wy(x: Double, y: Double): Double { val i = x.roundToInt(); val j = y.roundToInt(); if (i !in 0 until b) return 0.0; var m = 0.0; for (d in -1..1) if (j + d in 0 until h) m = max(m, sy[(j + d) * b + i]); return m }
        private fun segmentScore(a: Pair<Double, Double>, c: Pair<Double, Double>, w: (Double, Double) -> Double, from: Double = .03, upTo: Double = .97): Double { var s = 0.0
            for (n in 0 until 24) { val t = from + (upTo - from) * n / 23; s += w(a.first + (c.first - a.first) * t, a.second + (c.second - a.second) * t) }; return s / 24 }
        private fun dest(p: List<Pair<Double, Double>>) = p.map { Corner((it.first / b).toFloat(), (it.second / h).toFloat()) }
        private fun from(e: List<Corner>) = e.map { it.x.toDouble() * b to it.y.toDouble() * h }
        /** The best frames of this image, at most ten, no two almost identical. */
        var candidates = emptyList<List<Corner>>(); private set

        /** How well the sides of [p] match a book border, certain from about 2; null = none. [atLeast]: aborts if the value can no longer be reached. */
        private fun score(p: List<Pair<Double, Double>>, strict: Boolean, atLeast: Double, reveal: ((List<Corner>, String) -> Unit)?): Double? {
            fun span(i: Int, j: Int) = hypot(p[i].first - p[j].first, p[i].second - p[j].second)
            val wide = (span(0, 1) + span(3, 2)) / 2; val tall = (span(0, 3) + span(1, 2)) / 2; val form = wide / tall
            val surface = wide * tall / (b * h); if (surface < .04 || form !in .4..1.3 || !containsCenter(p, b, h)) return null
            fun page(i: Int, j: Int, w: (Double, Double) -> Double, from: Double = .03, upTo: Double = .97) = segmentScore(p[i], p[j], w, from, upTo)
            val s = listOf(page(0, 1, ::wy), page(1, 2, ::wx), page(3, 2, ::wy), page(0, 3, ::wx)); val min = s.min(); if (strict && min < .4) return null
            // A book is rectangular; held at an angle, opposite sides differ only slightly from each other
            fun sideways(i: Int, j: Int) = (p[j].second - p[i].second) / (p[j].first - p[i].first)
            fun lengthwise(i: Int, j: Int) = (p[j].first - p[i].first) / (p[j].second - p[i].second)
            val nl = lengthwise(0, 3); val nr = lengthwise(1, 2); val no = sideways(0, 1); val nu = sideways(3, 2); val skew = abs(nl - nr) + abs(no - nu) + .5 * abs((nl + nr) / 2 + (no + nu) / 2)
            val without = s.average() * g.edge + min * g.edgeMin + sqrt(surface) * g.surface - abs(form - .65).coerceAtLeast(.1) * g.form - skew * g.skew
            if (reveal == null && without + g.tint + g.colorMin <= atLeast) return null
            // A cover's edge stops beyond the corners; lines running across the image (table edge, bars in the artwork) continue
            val further = (page(0, 1, ::wy, 1.04, 1.2) + page(0, 1, ::wy, -.2, -.04) + page(3, 2, ::wy, 1.04, 1.2) + page(3, 2, ::wy, -.2, -.04) +
                page(0, 3, ::wx, 1.04, 1.2) + page(0, 3, ::wx, -.2, -.04) + page(1, 2, ::wx, 1.04, 1.2) + page(1, 2, ::wx, -.2, -.04)) / 8
            val provisional = without - further * g.further; if (reveal == null && provisional + g.tint + g.colorMin <= atLeast) return null
            val (t, foreign) = separation(tint, p, b, h, g); if (strict && t.min() < .2) return null
            val value = provisional + t.average() * g.tint + t.min() * g.colorMin - foreign * g.background
            reveal?.invoke(dest(p), "${(value * 1000).toInt()} edges ${s.map { (it * 100).toInt() }} beyond ${(further * 100).toInt()} shape ${(form * 100).toInt()} skew ${(skew * 100).toInt()} colour ${t.map { (it * 100).toInt() }} foreign ${(foreign * 100).toInt()}")
            return value }

        /** Score of an arbitrary frame; null if it cannot be a book or extends outside the image. */
        fun value(e: List<Corner>): Double? = if (tooSmall || e.any { it.x !in -.01f..1.01f || it.y !in -.01f..1.01f }) null else score(from(e), false, -9.0, null)

        /** Best frame, still rough; [leeway] = ones that much worse also make it into the [candidates]. */
        fun locate(reveal: ((List<Corner>, String) -> Unit)? = null, leeway: Double = 0.0): List<Corner>? { if (tooSmall) return null
            val (leftSide, rightSide) = fitLines(b, h) { x, y -> wx(x, y) }; val (upperEdge, lowerEdge) = fitLines(h, b) { y, x -> wy(x, y) }
            val good = ArrayList<Pair<Double, List<Pair<Double, Double>>>>(); var bestValue = -9.0
            for (l in leftSide) for (r in rightSide) { if (r.a - l.a < b * .15 || r.b - l.b < b * .15) continue
                // Top and bottom depend on only three lines: compute once instead of for every pairing
                fun sideways(li: List<EdgeLine>) = li.mapNotNull { x -> val a = intersection(l, x, b, h); val c = intersection(r, x, b, h)
                    if (listOf(a, c).any { it.first < -2 || it.first > b + 1 || it.second < -2 || it.second > h + 1 }) null else { val s = segmentScore(a, c, ::wy); if (s < .4) null else Crossing(x, a, c, s) } }
                val topHere = sideways(upperEdge); val bottomHere = sideways(lowerEdge)
                for (oq in topHere) for (uq in bottomHere) { val o = oq.edgeLine; val u = uq.edgeLine; if (u.a - o.a < h * .15 || u.b - o.b < h * .15) continue
                    val threshold = bestValue - leeway; if (reveal == null && (oq.value + uq.value + 2) / 4 * g.edge + min(oq.value, uq.value) * g.edgeMin + g.surface + g.tint + g.colorMin <= threshold) continue
                    val p = listOf(oq.leftSide, oq.rightSide, uq.rightSide, uq.leftSide); val w = score(p, true, threshold, reveal) ?: continue
                    if (w > threshold) { good += w to p; bestValue = max(bestValue, w) } } }
            val output = ArrayList<List<Corner>>(); for ((_, p) in good.sortedByDescending { it.first }) { if (output.size == (if (leeway > 0) 10 else 1)) break; val e = dest(snapCorners(p)); if (output.none { Tracking.distance(it, e) < .015f }) output += e }
            candidates = output; return output.firstOrNull() }
        private fun snapCorners(coarse: List<Pair<Double, Double>>): List<Pair<Double, Double>> { val isFixed = snap(coarse, level.first, level.second, b, h)
            // Snap only if there is still background all around: otherwise, on a dark surface, a line in the artwork is stronger than the book border
            val (t0, f0) = separation(tint, coarse, b, h, g); val (t1, f1) = separation(tint, isFixed, b, h, g); return if (t1.min() >= t0.min() - .05 && f1 <= f0 + .03) isFixed else coarse }
        /** Pull an approximately known frame exactly onto the edges. */
        fun refine(e: List<Corner>) = polish(q, from(e), edge.first, edge.second, b, h, f, exact)
    }

    /** Moves each side to the strongest color step nearby. Up to here only the presence of an edge counted; this way the book edge wins. */
    private fun snap(p: List<Pair<Double, Double>>, tx: DoubleArray, ty: DoubleArray, b: Int, h: Int): List<Pair<Double, Double>> {
        var q = p; val removed = max(b, h) / 20
        repeat(2) {
            fun page(i: Int, j: Int, isVertical: Boolean): EdgeLine { val (ax, ay) = q[i]; val (bx, by) = q[j]; var best = -1e9; var bu = 0; var bv = 0
                for (u in -removed..removed) for (v in -removed..removed) { var s = 0.0
                    for (n in 0 until 24) { val t = .04 + .92 * n / 23; val d = u + (v - u) * t; val x = (ax + (bx - ax) * t + if (isVertical) d else 0.0).roundToInt(); val y = (ay + (by - ay) * t + if (isVertical) 0.0 else d).roundToInt()
                        if (x in 0 until b && y in 0 until h) s += min(120.0, (if (isVertical) tx else ty)[y * b + x]) }
                    s = s / 24 - (abs(u) + abs(v)) * .5
                    if (s > best) { best = s; bu = u; bv = v } }
                // extend from image border to image border, as schnitt() expects
                return if (isVertical) { val x0 = ax + bu; val m = (bx + bv - x0) / (by - ay); EdgeLine(x0 - m * ay, x0 + m * (h - 1 - ay), 0.0) } else { val y0 = ay + bu; val m = (by + bv - y0) / (bx - ax); EdgeLine(y0 - m * ax, y0 + m * (b - 1 - ax), 0.0) } }
            val o = page(0, 1, false); val r = page(1, 2, true); val u = page(3, 2, false); val l = page(0, 3, true)
            q = listOf(intersection(l, o, b, h), intersection(r, o, b, h), intersection(r, u, b, h), intersection(l, u, b, h)) }
        return q
    }

    private fun containsCenter(p: List<Pair<Double, Double>>, b: Int, h: Int): Boolean { val x = b / 2.0; val y = h / 2.0
        return (0..3).all { i -> val (ax, ay) = p[i]; val (bx, by) = p[(i + 1) % 4]; (bx - ax) * (y - ay) - (by - ay) * (x - ax) > 0 } }

    /**
     * For each side: fraction of the sections where the color just inside and just outside differs clearly. Also how foreign the ground outside the
     * most conspicuous side is compared with the ground all around: if a side lies on a line in the artwork, there is still book outside it instead of background.
     */
    private fun separation(k: List<DoubleArray>, p: List<Pair<Double, Double>>, b: Int, h: Int, g: Weights): Pair<List<Double>, Double> {
        val n = 14; val background = Array(k.size) { DoubleArray(4 * n) }
        val t = (0..3).map { i ->
            val (ax, ay) = p[i]; val (bx, by) = p[(i + 1) % 4]; val l = hypot(bx - ax, by - ay); val nx = -(by - ay) / l; val ny = (bx - ax) / l; var total = 0.0   // Normal points inward
            for (m in 0 until n) { val t = .06 + .88 * m / (n - 1); val x = ax + (bx - ax) * t; val y = ay + (by - ay) * t; var bestOne = 0.0
                for ((ci, c) in k.withIndex()) { var inwardSum = 0.0; var externalDir = 0.0
                    for (d in 2..g.stripes) { inwardSum += c[(y + ny * d).roundToInt().coerceIn(0, h - 1) * b + (x + nx * d).roundToInt().coerceIn(0, b - 1)]; externalDir += c[(y - ny * d).roundToInt().coerceIn(0, h - 1) * b + (x - nx * d).roundToInt().coerceIn(0, b - 1)] }
                    background[ci][i * n + m] = externalDir / (g.stripes - 1); bestOne = max(bestOne, abs(inwardSum - externalDir) / (g.stripes - 1)) }
                total += min(1.0, bestOne / g.full) }
            total / n }
        val centerCrop = background.map { it.sortedArray()[2 * n] }
        val foreign = (0..3).maxOf { i -> (0 until n).sumOf { m -> min(1.0, background.indices.maxOf { c -> abs(background[c][i * n + m] - centerCrop[c]) } / 80) } / n }
        return t to foreign }

    /** Color step across and up: mean of a patch in front against one behind (4 × 3 pixels each). */
    private fun gradients(k: List<DoubleArray>, b: Int, h: Int): Pair<DoubleArray, DoubleArray> { val tx = DoubleArray(b * h); val ty = DoubleArray(b * h); val w = b + 1
        for (c in k) { val t = DoubleArray(w * (h + 1)); for (y in 0 until h) { var z = 0.0; for (x in 0 until b) { z += c[y * b + x]; t[(y + 1) * w + x + 1] = t[y * w + x + 1] + z } }
            fun m(x: Int, y: Int, br: Int, ho: Int) = (t[(y + ho) * w + x + br] - t[y * w + x + br] - t[(y + ho) * w + x] + t[y * w + x]) / (br * ho)
            for (y in 4 until h - 5) for (x in 4 until b - 5) { val i = y * b + x
                tx[i] = max(tx[i], abs(m(x + 1, y - 1, 4, 3) - m(x - 4, y - 1, 4, 3))); ty[i] = max(ty[i], abs(m(x - 1, y + 1, 3, 4) - m(x - 1, y - 4, 3, 4))) } }
        return tx to ty }

    /** Pull approximately known corners (e.g. from the viewfinder) onto the edges in the photo. */
    fun tighten(q: PixelImage, e: List<Corner>): List<Corner> { val f = max(1.0, max(q.width, q.height) / LONG_SIDE.toDouble()); val b = (q.width / f).toInt(); val h = (q.height / f).toInt(); val (gx, gy) = edges(q, b, h, f)
        return polish(q, e.map { it.x * b - .5 to it.y * h - .5 }, gx, gy, b, h, f, true) }

    /** First in the small image, then ([exact]) at a finer resolution. */
    private fun polish(q: PixelImage, start: List<Pair<Double, Double>>, gx: DoubleArray, gy: DoubleArray, b: Int, h: Int, f: Double, exact: Boolean): List<Corner> {
        var p = grind(start, gx, gy, b, h, listOf(2.0, 1.0, .5, .25), 5.0); var fb = b; var fh = h; val f2 = max(1.0, max(q.width, q.height) / FINE.toDouble())
        if (exact && f2 < f) { fb = (q.width / f2).toInt(); fh = (q.height / f2).toInt(); val (x2, y2) = edges(q, fb, fh, f2); val m = fb.toDouble() / b; val n = fh.toDouble() / h
            p = grind(p.map { (it.first + .5) * m - .5 to (it.second + .5) * n - .5 }, x2, y2, fb, fh, listOf(3.0, 1.5, .75, .4), 9.0) }
        return p.map { Corner(((it.first + .5) / fb).toFloat().coerceIn(0f, 1f), ((it.second + .5) / fh).toFloat().coerceIn(0f, 1f)) }
    }

    /** Move each corner in small steps to where its two sides lie exactly on the edge; at most [removed] pixels. */
    private fun grind(start: List<Pair<Double, Double>>, gx: DoubleArray, gy: DoubleArray, b: Int, h: Int, strides: List<Double>, removed: Double): List<Pair<Double, Double>> {
        fun refine(k: DoubleArray, x: Double, y: Double): Double { val i = floor(x).toInt(); val j = floor(y).toInt(); if (i < 0 || j < 0 || i >= b - 1 || j >= h - 1) return 0.0; val u = x - i; val v = y - j
            return min(TOP_EDGE * 3, (k[j * b + i] * (1 - u) + k[j * b + i + 1] * u) * (1 - v) + (k[(j + 1) * b + i] * (1 - u) + k[(j + 1) * b + i + 1] * u) * v) }
        fun placement(p: List<Pair<Double, Double>>): Double { var s = 0.0; for (i in 0..3) { val a = p[i]; val z = p[(i + 1) % 4]; val k = if (i % 2 == 0) gy else gx
            for (n in 0 until 80) { val t = .02 + .96 * n / 79; s += refine(k, a.first + (z.first - a.first) * t, a.second + (z.second - a.second) * t) } }; return s }
        var p = start; var w = placement(p)
        for (stride in strides) { var lap = 0; do { var improved = false
            for (i in 0..3) for (dx in -1..1) for (dy in -1..1) { val n = p.toMutableList().also { it[i] = p[i].first + dx * stride to p[i].second + dy * stride }
                if (abs(n[i].first - start[i].first) > removed || abs(n[i].second - start[i].second) > removed) continue; val v = placement(n); if (v > w + 1e-6) { w = v; p = n; improved = true } } } while (improved && ++lap < 12) }
        return p
    }

    /** Edge strength across and up, the strongest color channel for each pixel. */
    private fun edges(q: PixelImage, b: Int, h: Int, f: Double): Pair<DoubleArray, DoubleArray> {
        val gx = DoubleArray(b * h); val gy = DoubleArray(b * h)
        for (k in soften(downscale(q, b, h, f), b, h)) for (y in 1 until h - 1) for (x in 1 until b - 1) { val i = y * b + x
            val dx = abs(k[i - b + 1] + 2 * k[i + 1] + k[i + b + 1] - k[i - b - 1] - 2 * k[i - 1] - k[i + b - 1]); val dy = abs(k[i + b - 1] + 2 * k[i + b] + k[i + b + 1] - k[i - b - 1] - 2 * k[i - b] - k[i - b + 1])
            if (dx > gx[i]) gx[i] = dx; if (dy > gy[i]) gy[i] = dy }
        return gx to gy
    }

    /**
     * Best lines (n pixels across, m steps long), at most about 15° off axis, 14 each before and after the middle, at most two per position. Only the
     * piece that is connected as seen from the image center counts: the book contains the center, so long lines elsewhere (fabric, furniture edge) don't crowd it out.
     * For half of the selection, length only counts up to the usual book size and closeness to the center counts a bit more.
     */
    private fun fitLines(n: Int, m: Int, w: (Double, Double) -> Double): Pair<List<EdgeLine>, List<EdgeLine>> {
        val slant = (m * .27).toInt(); val raw = ArrayList<EdgeLine>()
        for (a in -slant / 2 until n + slant / 2) for (d in -slant..slant step 2) {
            fun piece(stride: Int): Double { var s = 0.0; var best = 0.0; var t = m / 2; while (t in 0 until m) { s += w(a + d * t / (m - 1.0), t.toDouble()) - .45; if (s > best) best = s else if (s < best - 4) break; t += stride }; return best }
            val s = piece(-2) + piece(2); if (s * 2 > m * .08) { val farness = abs(a + d / 2.0 - n / 2.0) / (n / 2.0); raw += EdgeLine(a.toDouble(), (a + d).toDouble(), s, min(s, m * .11) * (1 - .5 * farness)) } }
        // half the longest, half those near the center: the former finds large covers with lines in the artwork, the latter small ones on a busy background
        fun bestOne(l: List<EdgeLine>): List<EdgeLine> { val output = ArrayList<EdgeLine>()
            fun adding(sortedItems: List<EdgeLine>, upTo: Int) { for (x in sortedItems) { if (output.size >= upTo) break; val here = output.count { abs(it.a + it.b - x.a - x.b) < 12 }; if (here < 2 && output.none { abs(it.a - x.a) + abs(it.b - x.b) < 7 }) output += x } }
            adding(l.sortedByDescending { it.value }, 7); adding(l.sortedByDescending { it.near }, 14); return output }
        return raw.partition { it.a + it.b < n }.let { (provisional, dest) -> bestOne(provisional) to bestOne(dest) }
    }
    private fun intersection(s: EdgeLine, w: EdgeLine, b: Int, h: Int): Pair<Double, Double> {   // x = s.a + ds·y, y = w.a + dw·x
        val ds = (s.b - s.a) / (h - 1); val dw = (w.b - w.a) / (b - 1); val x = (s.a + ds * w.a) / (1 - ds * dw); return x to w.a + dw * x }
    private fun downscale(q: PixelImage, b: Int, h: Int, f: Double): List<DoubleArray> {
        val k = List(3) { DoubleArray(b * h) }
        for (y in 0 until h) for (x in 0 until b) { val x0 = (x * f).toInt(); val x1 = max(x0 + 1, min(q.width, ((x + 1) * f).toInt())); val y0 = (y * f).toInt(); val y1 = max(y0 + 1, min(q.height, ((y + 1) * f).toInt()))
            var r = 0; var g = 0; var bl = 0; for (j in y0 until y1) for (i in x0 until x1) { val c = q.argb[j * q.width + i]; r += c shr 16 and 255; g += c shr 8 and 255; bl += c and 255 }
            val n = ((x1 - x0) * (y1 - y0)).toDouble(); k[0][y * b + x] = r / n; k[1][y * b + x] = g / n; k[2][y * b + x] = bl / n }
        return k
    }
    private fun soften(k: List<DoubleArray>, b: Int, h: Int) = k.map { q -> val z = q.copyOf()
        for (y in 1 until h - 1) for (x in 1 until b - 1) { var s = 0.0; for (j in -1..1) for (i in -1..1) s += q[(y + j) * b + x + i]; z[y * b + x] = s / 9 }; z }
}
