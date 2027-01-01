package de.gu471.yashelf

import kotlin.math.*

/** Turns several rectified, equally sized photos of the same cover into one without reflections. */
object Composer {
    private const val R = 4           // Search range for the remainder after [ImageRegistration] (half resolution): jackets bulge
    private const val BORDER_RATIO = .04      // this much of the surroundings is included in the image all around

    /** [corners]: proposal for the crop, without the shadow strip. */
    class ActionResult(val picture: PixelImage, val corners: List<Corner>)

    /**
     * Finished image from photos with their corners found in the viewfinder; null = the book cannot be found on any photo. The photos are aligned to each
     * other using the artwork; whatever does not fit reliably is dropped. Where the book is, they all decide together: individual frames sit wrong or include shadow.
     * [photo] is called twice per image so that they are never all in memory at once.
     */
    fun fromPhotos(amount: Int, maxImageHeight: Int, photo: (Int) -> Pair<PixelImage, List<Corner>>): ActionResult? {
        class Placement(val nr: Int, val corners: List<Corner>, val straightened: PixelImage, val search: CornerSearch.Search)
        val placements = (0 until amount).mapNotNull { i -> val (p, viewfinderSharpness) = photo(i); val search = CornerSearch.Search(p); val e = further(search.locate(leeway = .3)?.let(search::refine) ?: CornerSearch.tighten(p, viewfinderSharpness))
            runCatching { Placement(i, e, Dewarp.straighten(p, e, 1000), search) }.getOrNull() }
        if (placements.isEmpty()) return null
        // The reference is the photo that most others match, on a tie the sharpest one; aus = mapping from the reference into the respective photo
        class Matched(val placement: Placement, val output: Mapping)
        fun matchesFor(g: Placement) = placements.mapNotNull { l -> val b = Mapping.expanded(l.corners) ?: return@mapNotNull null; if (l === g) Matched(l, b) else ImageRegistration.locate(g.straightened, l.straightened)?.let { a -> Matched(l, b dest a) } }
        var grouping = emptyList<Matched>()
        for (g in placements.sortedByDescending { PhotoGuide.sharpness(it.straightened) }) { val here = matchesFor(g); if (here.size > grouping.size) grouping = here; if (grouping.size > placements.size / 2) break }
        if (grouping.isEmpty()) return null
        // Every candidate from every photo is scored in all photos: light spots, shadows and seams lie differently relative to the book everywhere, the border never does
        fun targetCorners(e: List<Corner>, a: Mapping) = e.map { val (x, y) = a(it.x.toDouble(), it.y.toDouble()); Corner(x.toFloat(), y.toFloat()) }
        val outbound = grouping.map { it to it.output.inverse() }.filter { it.second != null }
        val chosen = outbound.flatMap { (q, z) -> q.placement.search.candidates.map { targetCorners(it, z!!) } }.map { k -> val w = outbound.mapNotNull { (q, _) -> q.placement.search.value(targetCorners(k, q.output)) }; k to (if (w.size * 2 < outbound.size) -9.0 else w.average()) }.maxByOrNull { it.second }
        // Pull this frame exactly onto the edges in every photo; for each corner the middle value counts
        val tight = BORDER_RATIO / (1 + 2 * BORDER_RATIO); val frame = outbound.map { (q, z) -> chosen?.takeIf { it.second > -9 }?.let { k -> targetCorners(k.first, q.output) }?.takeIf { k -> k.all { it.x in 0f..1f && it.y in 0f..1f } }?.let { targetCorners(q.placement.search.refine(it), z!!) }
            ?: chosen?.takeIf { it.second > -9 }?.first ?: targetCorners(Mapping.expanded(q.placement.corners)!!.let { v -> listOf(tight to tight, 1 - tight to tight, 1 - tight to 1 - tight, tight to 1 - tight).map { (x, y) -> v(x, y).let { Corner(it.first.toFloat(), it.second.toFloat()) } } }, z!!) }.map { l -> l.map { it.x.toDouble() to it.y.toDouble() } }
        if (frame.isEmpty()) return null
        fun centerCrop(v: List<Double>) = v.sorted().let { (it[(it.size - 1) / 2] + it[it.size / 2]) / 2 }
        val book = further(List(4) { k -> Corner(centerCrop(frame.map { it[k].first }).toFloat(), centerCrop(frame.map { it[k].second }).toFloat()) })
        ImageRegistration.logSink?.invoke("  ${grouping.size} von $amount Fotos passen: ${grouping.map { it.placement.nr + 1 }}; Rahmen ${frame.map { q -> q.map { (x, y) -> "${(x * 100).toInt()},${(y * 100).toInt()}" } }}")
        var targetSize: Pair<Int, Int>? = null
        val pictures = grouping.mapNotNull { q -> val e = book.map { val (x, y) = q.output(it.x.toDouble(), it.y.toDouble()); Corner(x.toFloat(), y.toFloat()) }; val p = photo(q.placement.nr).first
            runCatching { Piece(Dewarp.straighten(p, e, maxImageHeight, targetSize), missing(e, p)) }.getOrNull()?.also { targetSize = it.picture.width to it.picture.height } }
        if (pictures.isEmpty()) return null
        val finished = merged(pictures); val expected = inwardSum(); val exact = CornerSearch.tighten(finished, expected)
        // Outward only: inward, the cut would easily jump onto a line in the cover image.
        val near = exact.zip(expected) { g, c -> fun output(a: Float, b: Float) = if (abs(a - b) > .03f) b else if (b < .5f) min(a, b) else max(a, b)
            Corner(output(g.x, c.x), output(g.y, c.y)) }
        return ActionResult(finished, Shadow.without(finished, near))
    }
    /** Rectified photo; [missing] tells for a position (fractions 0..1) whether it was outside the photo. */
    private class Piece(val picture: PixelImage, val missing: (Float, Float) -> Boolean)
    private fun missing(e: List<Corner>, p: PixelImage): (Float, Float) -> Boolean { val a = Mapping.expanded(e); val rx = 2.0 / p.width; val ry = 2.0 / p.height
        if (a == null || e.all { it.x in 0f..1f && it.y in 0f..1f }) return { _, _ -> false }
        return { x, y -> val (u, v) = a(x.toDouble(), y.toDouble()); u < rx || v < ry || u > 1 - rx || v > 1 - ry } }
    private fun inwardSum(): List<Corner> { val r = (BORDER_RATIO / (1 + 2 * BORDER_RATIO)).toFloat(); return listOf(Corner(r, r), Corner(1 - r, r), Corner(1 - r, 1 - r), Corner(r, 1 - r)) }
    private fun further(e: List<Corner>): List<Corner> { val a = Mapping.expanded(e) ?: return e; val r = BORDER_RATIO
        return listOf(-r to -r, 1 + r to -r, 1 + r to 1 + r, -r to 1 + r).map { (x, y) -> val (u, v) = a(x, y); Corner(u.toFloat(), v.toFloat()) } }

    /** Fully aligned, equally sized photos into one without reflections. */
    fun withoutGlare(photos: List<PixelImage>) = merged(photos.map { Piece(it) { _, _ -> false } })

    /** Takes light out of the main image where the background is brighter than on two other photos (light text is not an area and stays); where there is a lot of reflection or something is missing, the spot comes from another one. */
    private fun merged(pieces: List<Piece>): PixelImage {
        if (pieces.size == 1) return pieces[0].picture
        val b = pieces[0].picture.width; val h = pieces[0].picture.height
        val gap = pieces.map { t -> BooleanArray(b * h) { t.missing((it % b + .5f) / b, (it / b + .5f) / h) } }; val full = pieces.indices.maxBy { k -> -gap[k].count { it } * 1e6 + PhotoGuide.sharpness(pieces[k].picture) }
        val background = pieces[full].picture; val bh = half(background)
        val all = pieces.mapIndexed { k, t -> if (k == full) background else harmonize(alignPictures(bh, background, t.picture), background) }
        val floorLevel = all.mapIndexed { k, p -> backdrop(p).also { u -> for (i in u.indices) if (gap[k][i]) u[i] = 999f } }
        val textMask = all.mapIndexed { k, p -> val g = soften(p, max(2, b / 300)); soften(FloatArray(b * h) { if (gap[k][it]) 0f else max(0f, g[it] - floorLevel[k][it]) }, b, h, b / 50) }   // how much fine bright detail there is here
        // The main image is the sharpest one with little reflection and few gaps, then the least has to be replaced
        val sharp = sharpnesses(all)
        val primary = all.indices.maxBy { k -> var close = 0; var n = 0; for (i in 0 until b * h step 37) { n++; if (floorLevel[k][i] - floorLevel.minOf { it[i] } > 20) close++ }
            ImageRegistration.logSink?.invoke("  Bild $k: Schärfe ${(sharp[k] * 100).toInt()} %, gespiegelt ${close * 100 / n} %, fehlt ${gap[k].count { it } * 100 / (b * h)} %"); sharp[k] * (1 - min(.95, 4.0 * close / n)) }
        val rank = min(1, all.size - 2); val rest = all.indices.filter { it != primary }; val output = IntArray(b * h); val sequence = IntArray(rest.size)
        for (i in output.indices) {
            for (k in sequence.indices) { var j = k; while (j > 0 && floorLevel[sequence[j - 1]][i] > floorLevel[rest[k]][i]) { sequence[j] = sequence[j - 1]; j-- }; sequence[j] = rest[k] }
            val k = if (floorLevel[sequence[rank]][i] > 900f) sequence[0] else sequence[rank]; val surplus = floorLevel[primary][i] - floorLevel[k][i]; val surface = ((surplus - 5) / 12f).coerceIn(0f, 1f); val strong = ((surplus - 45) / 15f).coerceIn(0f, 1f)
            val w = ((textMask[k][i] - 5) / 8f).coerceIn(0f, 1f); val t = surface * (1 - w) + strong * w
            // On text, a faint veil is only subtracted, and the text stays from one photo: mixing would give double edges. On areas, replacing is cleaner
            val clearColor = if (surplus > 0f) darken(all[primary].argb[i], surplus.roundToInt()) else all[primary].argb[i]; output[i] = if (t == 0f) clearColor else blend(clearColor, all[k].argb[i], t)
        }
        return PixelImage(output, b, h)
    }
    /**
     * Sharpness per photo, 0..1: compared with the others in every patch, the worst quarter counts. Photos blurred by rotation are only blurry at the edge and
     * may even be the sharpest in the middle. Horizontal and vertical count separately, because shake
     * usually goes in only one direction. Slightly smoothed beforehand, otherwise the photo that was not resampled would have an advantage.
     */
    private fun sharpnesses(p: List<PixelImage>): List<Double> { val b = p[0].width; val h = p[0].height; val nx = 5; val ny = 8; val d = max(2, b / 400)
        val fields = p.map { q -> val g = soften(q, 1); DoubleArray(2 * nx * ny) { r -> val f = r / 2; val m = if (r % 2 == 0) d else d * b; val x0 = max(d, b * (f % nx) / nx); val x1 = min(b - d, b * (f % nx + 1) / nx); val y0 = max(d, h * (f / nx) / ny); val y1 = min(h - d, h * (f / nx + 1) / ny); var s = 0.0; var n = 0
            for (y in y0 until y1 step 2) for (x in x0 until x1 step 2) { val i = y * b + x; val w = 2 * g[i] - g[i - m] - g[i + m]; s += w * w; n++ }; s / max(1, n) } }
        val best = DoubleArray(2 * nx * ny) { f -> fields.maxOf { it[f] } }; val important = best.indices.sortedByDescending { best[it] }.take(nx * ny)   // Patches with text and edges
        return fields.map { f -> important.map { f[it] / max(1e-6, best[it]) }.sorted().take(important.size / 4).average() } }

    /** Brightness of the background: darkest value in the neighborhood, then the brightest of those (otherwise the areas shrink and a fringe remains), then softened. Text and narrow bright lines disappear, reflections stay. */
    private fun backdrop(p: PixelImage): FloatArray { val b = p.width; val h = p.height; val r = max(4, b / 80); val g = soften(p, max(2, b / 300))   // smooth first: reflections on paper are grainy
        fun minFilter(from: FloatArray, n: Int, m: Int, i: (Int, Int) -> Int): FloatArray { val output = FloatArray(from.size); val series = IntArray(n)
            for (z in 0 until m) { var header = 0; var finish = 0
                for (x in 0 until n + r) { if (x < n) { val w = from[i(x, z)]; while (finish > header && from[i(series[finish - 1], z)] >= w) finish--; series[finish++] = x }
                    if (series[header] < x - 2 * r) header++; if (x >= r) output[i(x - r, z)] = from[i(series[header], z)] } }
            return output }
        fun neighborhoodMin(v: FloatArray) = minFilter(minFilter(v, b, h) { x, z -> z * b + x }, h, b) { x, z -> x * b + z }
        val shrink = neighborhoodMin(g); for (i in shrink.indices) shrink[i] = -shrink[i]; val expanded = neighborhoodMin(shrink); for (i in expanded.indices) expanded[i] = -expanded[i]
        return soften(expanded, b, h, r) }

    private fun toGray(c: Int) = (77 * (c shr 16 and 255) + 151 * (c shr 8 and 255) + 28 * (c and 255)) shr 8
    private fun blend(a: Int, b: Int, t: Float): Int { fun k(s: Int) = ((a shr s and 255) * (1 - t) + (b shr s and 255) * t).roundToInt() shl s
        return (255 shl 24) or k(16) or k(8) or k(0) }
    private fun darken(c: Int, d: Int): Int { val w = d.coerceAtMost(60); return (255 shl 24) or (max(0, (c shr 16 and 255) - w) shl 16) or (max(0, (c shr 8 and 255) - w) shl 8) or max(0, (c and 255) - w) }
    /** Fraction of almost white pixels. */
    private fun brightness(p: PixelImage): Double { var n = 0; for (i in p.argb.indices step 7) if (toGray(p.argb[i]) > 248) n++; return n * 7.0 / p.argb.size }
    private class Gray(val g: IntArray, val b: Int, val h: Int) { /** Blown out: don't count during alignment. */ val whiteMask = soften(g, b, h, 8).let { w -> BooleanArray(w.size) { w[it] > 215 } } }
    private fun half(p: PixelImage): Gray { val b = p.width / 2; val h = p.height / 2; return Gray(IntArray(b * h) { val i = it / b * 2 * p.width + it % b * 2; (toGray(p.argb[i]) + toGray(p.argb[i + 1]) + toGray(p.argb[i + p.width]) + toGray(p.argb[i + p.width + 1])) / 4 }, b, h) }

    /** Shifts [q] patch by patch onto [background]: corners are only accurate to a few pixels and jackets bulge. */
    private fun alignPictures(gh: Gray, background: PixelImage, q: PixelImage): PixelImage {
        val qh = half(q); val nx = 8; val ny = 12; val fx = gh.b / nx; val fy = gh.h / ny; val vx = FloatArray(nx * ny) { Float.NaN }; val vy = FloatArray(nx * ny)
        for (j in 0 until ny) for (i in 0 until nx) {
            val x0 = i * fx; val y0 = j * fy; var mg = 0.0; var n = 0; for (y in y0 until y0 + fy step 2) for (x in x0 until x0 + fx step 2) { if (gh.whiteMask[y * gh.b + x]) continue; mg += gh.g[y * gh.b + x]; n++ }; if (n < fx * fy / 10) continue; mg /= n
            var variance = 0.0; for (y in y0 until y0 + fy step 2) for (x in x0 until x0 + fx step 2) if (!gh.whiteMask[y * gh.b + x]) variance += (gh.g[y * gh.b + x] - mg).pow(2)
            if (variance / n < 60) continue                       // single-colored: nothing can be aligned here
            fun quality(dx: Int, dy: Int, s: Int): Double { var ab = 0.0; var bb = 1.0; var mb = 0.0; var a = 0.0; var m = 0; var gg = 1.0
                for (y in y0 until y0 + fy step s) for (x in x0 until x0 + fx step s) { val u = x + dx; val v = y + dy; if (u < 0 || v < 0 || u >= qh.b || v >= qh.h || gh.whiteMask[y * gh.b + x] || qh.whiteMask[v * qh.b + u]) continue; val w = qh.g[v * qh.b + u]; val g = gh.g[y * gh.b + x]; ab += w * (g - mg); a += g - mg; gg += (g - mg) * (g - mg); mb += w; bb += w.toDouble() * w; m++ }
                if (m < fx * fy / (s * s * 10)) return -1.0; mb /= m; return (ab - mb * a) / sqrt(max(1.0, bb - m * mb * mb) * max(1.0, gg - a * a / m)) }
            var bx = 0; var by = 0; var best = -1e9
            for (dy in -R..R) for (dx in -R..R) { val w = quality(dx, dy, 3); if (w > best) { best = w; bx = dx; by = dy } }
            if (best > .75) { vx[j * nx + i] = bx * 2f; vy[j * nx + i] = by * 2f }
        }
        val certain = vx.indices.filter { !vx[it].isNaN() }; if (certain.isEmpty()) return q
        // Gaps and outliers: median of the nearest reliable patches
        fun smooth(v: FloatArray) = FloatArray(nx * ny) { k -> certain.sortedBy { hypot((it % nx - k % nx).toDouble(), (it / nx - k / nx).toDouble()) }.take(5).map { v[it] }.sorted().let { it[it.size / 2] } }
        val sx = smooth(vx); val sy = smooth(vy); val b = background.width; val h = background.height
        return PixelImage(IntArray(b * h) { val x = it % b; val y = it / b
            val gx = ((x / 2f) / fx - .5f).coerceIn(0f, nx - 1.001f); val gy = ((y / 2f) / fy - .5f).coerceIn(0f, ny - 1.001f); val i = gx.toInt(); val j = gy.toInt(); val u = gx - i; val v = gy - j; val k = j * nx + i
            fun m(a: FloatArray) = (a[k] * (1 - u) + a[k + 1] * u) * (1 - v) + (a[k + nx] * (1 - u) + a[k + nx + 1] * u) * v
            val px = (x + m(sx)).coerceIn(0f, b - 1.001f); val py = (y + m(sy)).coerceIn(0f, h - 1.001f); val ix = px.toInt(); val iy = py.toInt(); val n = iy * b + ix
            if (px == ix.toFloat() && py == iy.toFloat()) q.argb[n] else blend(blend(q.argb[n], q.argb[n + 1], px - ix), blend(q.argb[n + b], q.argb[n + b + 1], px - ix), py - iy) }, b, h)
    }

    /** Match exposure and color cast to [background] (median of the ratios, reflections don't disturb this). */
    private fun harmonize(q: PixelImage, background: PixelImage): PixelImage {
        val f = listOf(16, 8, 0).map { s -> val v = ArrayList<Float>(); for (i in q.argb.indices step 211) { val a = background.argb[i] shr s and 255; val c = q.argb[i] shr s and 255; if (a in 15..235 && c in 15..235) v += a.toFloat() / c }
            if (v.size < 50) 1f else v.sorted()[v.size / 2].coerceIn(.5f, 2f) }
        return PixelImage(IntArray(q.argb.size) { val c = q.argb[it]; fun k(s: Int, n: Int) = min(255, ((c shr s and 255) * f[n]).roundToInt()) shl s
            (255 shl 24) or k(16, 0) or k(8, 1) or k(0, 2) }, q.width, q.height)
    }

    private fun soften(p: PixelImage, r: Int) = soften(IntArray(p.argb.size) { toGray(p.argb[it]) }, p.width, p.height, r)
    private fun soften(g: IntArray, b: Int, h: Int, r: Int) = soften(FloatArray(g.size) { g[it].toFloat() }, b, h, r)
    private fun soften(g: FloatArray, b: Int, h: Int, r: Int): FloatArray { val zw = FloatArray(b * h); val output = FloatArray(b * h)
        for (y in 0 until h) { var s = 0f; for (x in -r..r) s += g[y * b + x.coerceIn(0, b - 1)]; for (x in 0 until b) { zw[y * b + x] = s / (2f * r + 1); s += g[y * b + min(b - 1, x + r + 1)] - g[y * b + max(0, x - r)] } }
        for (x in 0 until b) { var s = 0f; for (y in -r..r) s += zw[y.coerceIn(0, h - 1) * b + x]; for (y in 0 until h) { output[y * b + x] = s / (2f * r + 1); s += zw[min(h - 1, y + r + 1) * b + x] - zw[max(0, y - r) * b + x] } }
        return output }
}
