package de.gu471.yashelf.desktop

import de.gu471.yashelf.*
import java.awt.*
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.*
import kotlin.random.Random

internal fun points(b: BufferedImage) = PixelImage(b.getRGB(0, 0, b.width, b.height, null, 0, b.width), b.width, b.height)
internal fun picture(p: PixelImage) = BufferedImage(p.width, p.height, BufferedImage.TYPE_INT_RGB).apply { setRGB(0, 0, p.width, p.height, p.argb, 0, p.width) }

private fun finished(n: Int, height: Int, f: List<Pair<PixelImage, List<Corner>>>): PixelImage { val e = Composer.fromPhotos(n, height) { f[it] }!!; return Dewarp.straighten(e.picture, e.corners, height) }

/** Recorded four-dot photos from a folder; older ones have the frames only in `uiScope.tsv`. */
class Composition(private val o: File) {
    private fun corners(t: String) = t.split(' ').map { p -> p.split(',').let { Corner(it[0].toFloat(), it[1].toFloat()) } }
    val corners = File(o, "fotos.tsv").let { f -> if (f.exists()) f.readLines().map { corners(it.split('\t')[1]) } else File(o, "ablauf.tsv").readLines().map { it.split('\t') }.filter { it.getOrNull(5) == "true" }.map { corners(it[2]) } }
    private fun photo(i: Int): PixelImage { val b = ImageIO.read(File(o, "foto${i + 1}.jpg")); val rotated = b.width > b.height; val br = if (rotated) b.height else b.width; val ho = if (rotated) b.width else b.height
        val k = BufferedImage(2400, 3200, BufferedImage.TYPE_INT_RGB); k.createGraphics().apply { setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR); scale(2400.0 / br, 3200.0 / ho); if (rotated) { translate(br, 0); rotate(PI / 2) }; drawImage(b, 0, 0, null) }; return points(k) }
    fun composePhotos(): Composer.ActionResult? { val pictures = List(corners.size) { photo(it) }; return Composer.fromPhotos(corners.size, 2000) { pictures[it] to corners[it] } }
}

/** Re-stitches recorded four-dot photos (folder `debug/<timestamp>` from the phone), for viewing: proposal drawn in and cropped. */
fun composeProbe(output: File, folder: List<File>) { output.mkdirs(); ImageRegistration.logSink = ::println
    for (o in folder) { val t = System.nanoTime(); val r = Composition(o).composePhotos()!!; println("${o.name}: ${(System.nanoTime() - t) / 1_000_000} ms, Zuschnitt ${r.corners.map { "%.3f,%.3f".format(it.x, it.y) }}"); deposit(r, output, o.name) } }

internal fun deposit(r: Composer.ActionResult, output: File, name: String): PixelImage { val finished = Dewarp.straighten(r.picture, r.corners, 2000)
    val full = picture(r.picture); full.createGraphics().apply { color = Color.GREEN; stroke = BasicStroke(3f); for (i in 0..3) { val a = r.corners[i]; val b = r.corners[(i + 1) % 4]; drawLine((a.x * full.width).toInt(), (a.y * full.height).toInt(), (b.x * full.width).toInt(), (b.y * full.height).toInt()) } }
    ImageIO.write(full, "png", File(output, "$name-voll.png")); ImageIO.write(picture(finished), "jpg", File(output, "$name.jpg")); return finished }

/** Four photos from slightly different positions, each with the glare spot in a different place, different exposure and noise. */
private fun photos(c: BufferedImage, z: Random): List<Pair<PixelImage, List<Corner>>> = (0..3).map { n ->
    val b = 1500; val h = 2000; val output = BufferedImage(b, h, BufferedImage.TYPE_INT_RGB); val brightness = z.nextDouble(.85, 1.15)
    for (y in 0 until h) for (x in 0 until b) { val m = (12 * sin(y / 11.0 + 3 * sin(x / 210.0)) + z.nextInt(-5, 6)).toInt(); output.setRGB(x, y, Color(((190 + m) * brightness).toInt().coerceIn(0, 255), ((160 + m) * brightness).toInt().coerceIn(0, 255), ((120 + m) * brightness).toInt().coerceIn(0, 255)).rgb) }
    val ho = 1240; val br = ho * c.width / c.height; val mx = b / 2 + (if (n % 2 == 0) 1 else -1) * br / 5; val my = h / 2 + (if (n < 2) 1 else -1) * ho / 5; fun w() = z.nextInt(-30, 31)
    val e = listOf(mx - br / 2 + w() to my - ho / 2 + w(), mx + br / 2 + w() to my - ho / 2 + w(), mx + br / 2 + w() to my + ho / 2 + w(), mx - br / 2 + w() to my + ho / 2 + w())
    val x = e.map { it.first.toDouble() }; val y = e.map { it.second.toDouble() }; val dx1 = x[1] - x[2]; val dx2 = x[3] - x[2]; val dy1 = y[1] - y[2]; val dy2 = y[3] - y[2]; val sx = x[0] - x[1] + x[2] - x[3]; val sy = y[0] - y[1] + y[2] - y[3]
    val q = dx1 * dy2 - dx2 * dy1; val g = (sx * dy2 - dx2 * sy) / q; val k = (dx1 * sy - sx * dy1) / q; val fx = if (n % 2 == 0) .35 else .65; val fy = if (n < 2) .35 else .65; val s1 = 1900; val s2 = 2600
    for (j in 0 until s2) for (i in 0 until s1) { val s = i / (s1 - 1.0); val t = j / (s2 - 1.0); val m = g * s + k * t + 1
        val px = (((x[1] - x[0] + g * x[1]) * s + (x[3] - x[0] + k * x[3]) * t + x[0]) / m).toInt(); val py = (((y[1] - y[0] + g * y[1]) * s + (y[3] - y[0] + k * y[3]) * t + y[0]) / m).toInt(); if (px !in 0 until b || py !in 0 until h) continue
        val v = c.getRGB((s * (c.width - 1)).toInt(), (t * (c.height - 1)).toInt()); val glareSpot = 330 * exp(-((s - fx).pow(2) + (t - fy).pow(2) / 1.6) / .012) + 18; fun f(w: Int) = ((w * brightness) + glareSpot + z.nextInt(-4, 5)).toInt().coerceIn(0, 255)
        output.setRGB(px, py, (f(v shr 16 and 255) shl 16) or (f(v shr 8 and 255) shl 8) or f(v and 255)) }
    points(output) to e.map { Corner(it.first / b.toFloat() + z.nextDouble(-.012, .012).toFloat(), it.second / h.toFloat() + z.nextDouble(-.012, .012).toFloat()) }
}

/** Measures [Composer]: mean deviation from the original on covers, words read on a painted back cover; each single photo against all four. */
fun glareProbe(cover: File, output: File?, text: String) {
    output?.mkdirs(); val single = mutableListOf<Double>(); val fours = mutableListOf<Double>(); val timestamp = mutableListOf<Long>()
    fun errorText(p: PixelImage, c: BufferedImage): Double { val r = BufferedImage(p.width, p.height, BufferedImage.TYPE_INT_RGB); r.createGraphics().apply { setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR); drawImage(c, 0, 0, p.width, p.height, null) }
        // Factor out exposure (median), then the fraction of clearly wrong pixels
        val d = (0 until p.argb.size step 13).map { (p.argb[it] shr 8 and 255) - (r.getRGB(it % p.width, it / p.width) shr 8 and 255) }; val m = d.sorted()[d.size / 2]; return d.count { abs(it - m) > 45 } * 100.0 / d.size }
    for ((n, d) in cover.listFiles { f -> f.extension == "jpg" }!!.sorted().filterIndexed { i, _ -> i % 4 == 0 }.withIndex()) { val c = ImageIO.read(d); val f = photos(c, Random(n))
        val first = finished(1, 1200, f); val t = System.nanoTime(); val all = finished(4, 1200, f); timestamp += (System.nanoTime() - t) / 1_000_000
        single += errorText(first, c); fours += errorText(all, c); if (n < 3 && output != null) { ImageIO.write(picture(first), "png", File(output, "$n-einzeln.png")); ImageIO.write(picture(all), "png", File(output, "$n-vier.png")) } }
    println("Cover, deutlich falsche Bildpunkte: ein Foto ${single.map { "%.1f".format(it) }} %\n  vier Fotos ${fours.map { "%.1f".format(it) }} %, Zeit ${timestamp.sorted()[timestamp.size / 2]} ms")
    val s = BufferedImage(1300, 2000, BufferedImage.TYPE_INT_RGB); s.createGraphics().apply { setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON); color = Color(60, 30, 50); fillRect(0, 0, 1300, 2000); color = Color(235, 235, 235); font = Font("SansSerif", Font.PLAIN, 40); var y = 300
        var row = ""; for (w in text.replace('\n', ' ').split(' ') + "\u0000") if (w == "\u0000" || fontMetrics.stringWidth("$row $w") > 1060) { drawString(row, 120, y); y += 56; row = w } else row = "$row $w".trim() }
    fun words(x: String) = sortForm(x).split(' ').filter { it.length > 1 }
    val expected = words(text)
    val f = photos(s, Random(5)); for (n in listOf(1, 4)) { val p = finished(n, 2400, f); val d = ByteArrayOutputStream().also { ImageIO.write(picture(p), "jpg", it) }.toByteArray(); output?.let { File(it, "text-$n.jpg").writeBytes(d) }
        val present = words(ocr(d)).groupingBy { it }.eachCount().toMutableMap(); println("Rückseite mit $n Foto(s): ${expected.count { w -> (present[w] ?: 0).let { if (it > 0) { present[w] = it - 1; true } else false } }} von ${expected.size} Wörtern gelesen") }
}
