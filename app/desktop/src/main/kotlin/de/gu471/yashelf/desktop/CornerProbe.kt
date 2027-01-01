package de.gu471.yashelf.desktop

import de.gu471.yashelf.*
import java.awt.*
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.hypot
import kotlin.random.Random

/** Measures [CornerSearch] on real covers placed at an angle on artificial backgrounds (so the true corners are known). */
fun cornerProbe(cover: File, output: File?, collectSample: ((String, PixelImage, List<Corner>) -> Unit)? = null) {
    val z = Random(7); val b = 900; val h = 1200; val near = mutableListOf<Double>(); val timings = mutableListOf<Long>(); val kind = listOf("hell", "dunkel", "Holz", "Stoff"); val good = IntArray(4); val all = IntArray(4); val nothing = IntArray(4); val bad = mutableListOf<String>()
    for (d in cover.listFiles { f -> f.extension == "jpg" }!!.sorted()) for (u in 0..3) {
        val c = ImageIO.read(d); val picture = BufferedImage(b, h, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until h) for (x in 0 until b) {
            val noise = z.nextInt(-7, 8)
            val torch = 1.0 - 0.25 * x / b
            val (r, g, bl) = when (u) { 0 -> Triple(215, 210, 200); 1 -> Triple(50, 48, 52); 2 -> { val m = (18 * Math.sin(y / 9.0 + 3 * Math.sin(x / 170.0))).toInt(); Triple(165 + m, 115 + m, 70 + m) }
                else -> { val m = if ((x / 14 + y / 14) % 2 == 0) 22 else 0; Triple(70 + m, 90 + m, 120 + m) } }
            fun v(w: Int) = ((w + noise) * torch).toInt().coerceIn(0, 255)
            picture.setRGB(x, y, (v(r) shl 16) or (v(g) shl 8) or v(bl)) }
        val br = z.nextInt(430, 640); val ho = br * c.height / c.width; val l = (b - br) / 2 + z.nextInt(-60, 60); val o = (h - ho) / 2 + z.nextInt(-60, 60); fun w() = z.nextInt(-45, 46)
        val e = listOf(l + w() to o + w(), l + br + w() to o + w(), l + br + w() to o + ho + w(), l + w() to o + ho + w())
        // Insert the cover by inverse mapping: a rectified grid yields the cover pixel for each target pixel
        val n = 1600; val gx = e.map { it.first.toDouble() }; val gy = e.map { it.second.toDouble() }
        val dx1 = gx[1] - gx[2]; val dx2 = gx[3] - gx[2]; val dy1 = gy[1] - gy[2]; val dy2 = gy[3] - gy[2]; val sx = gx[0] - gx[1] + gx[2] - gx[3]; val sy = gy[0] - gy[1] + gy[2] - gy[3]; val q = dx1 * dy2 - dx2 * dy1
        val g = (sx * dy2 - dx2 * sy) / q; val k = (dx1 * sy - sx * dy1) / q
        for (j in 0 until n) for (i in 0 until n) { val s = i / (n - 1.0); val t = j / (n - 1.0); val m = g * s + k * t + 1
            val x = ((gx[1] - gx[0] + g * gx[1]) * s + (gx[3] - gx[0] + k * gx[3]) * t + gx[0]) / m; val y = ((gy[1] - gy[0] + g * gy[1]) * s + (gy[3] - gy[0] + k * gy[3]) * t + gy[0]) / m
            if (x.toInt() in 0 until b && y.toInt() in 0 until h) picture.setRGB(x.toInt(), y.toInt(), c.getRGB((s * (c.width - 1)).toInt(), (t * (c.height - 1)).toInt())) }
        val p = PixelImage(picture.getRGB(0, 0, b, h, null, 0, b), b, h); if (collectSample != null) { collectSample(kind[u], p, e.map { Corner(it.first / b.toFloat(), it.second / h.toFloat()) }); continue }; val t0 = System.nanoTime(); val f = CornerSearch.locate(p); timings += (System.nanoTime() - t0) / 1_000_000
        all[u]++
        val distance = f?.zip(e)?.maxOf { (a, w) -> hypot(a.x * b - w.first, a.y * h - w.second) }
        distance?.let { if (it < 18) near.add(it.toDouble()) }; if (distance == null) nothing[u]++ else if (distance < 18) good[u]++ else {
            bad += "${d.name.take(18)} ${kind[u]} ${distance.toInt()} px"
            if (output != null) { output.mkdirs(); (picture.graphics as Graphics2D).apply { color = Color.GREEN; stroke = BasicStroke(5f); for (i in 0..3) drawLine((f[i].x * b).toInt(), (f[i].y * h).toInt(), (f[(i + 1) % 4].x * b).toInt(), (f[(i + 1) % 4].y * h).toInt()) }; ImageIO.write(picture, "png", File(output, "${d.name.take(18)}-${kind[u]}.png")) } }
    }
    if (collectSample != null) return
    kind.forEachIndexed { i, a -> println("$a: ${good[i]} von ${all[i]} richtig, ${nothing[i]} ohne Vorschlag, ${all[i] - good[i] - nothing[i]} falsch") }
    println("richtige: Abweichung der schlechtesten Ecke in der Mitte ${"%.1f".format(near.sorted()[near.size / 2])} Punkte (Bild 900 breit)"); println("Zeit: Mitte ${timings.sorted()[timings.size / 2]} ms, längste ${timings.max()} ms"); println(bad.joinToString("; "))
}
