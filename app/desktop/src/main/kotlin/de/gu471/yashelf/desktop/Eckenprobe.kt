package de.gu471.yashelf.desktop

import de.gu471.yashelf.*
import java.awt.*
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.hypot
import kotlin.random.Random

/** Misst [Eckensuche] an echten Covern, die schräg auf künstliche Untergründe gesetzt werden (die wahren Ecken sind dann bekannt). */
fun eckenprobe(cover: File, aus: File?, sammeln: ((String, Punkte, List<Ecke>) -> Unit)? = null) {
    val z = Random(7); val b = 900; val h = 1200; val nah = mutableListOf<Double>(); val zeiten = mutableListOf<Long>(); val art = listOf("hell", "dunkel", "Holz", "Stoff"); val gut = IntArray(4); val alle = IntArray(4); val nichts = IntArray(4); val schlecht = mutableListOf<String>()
    for (d in cover.listFiles { f -> f.extension == "jpg" }!!.sorted()) for (u in 0..3) {
        val c = ImageIO.read(d); val bild = BufferedImage(b, h, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until h) for (x in 0 until b) {
            val rausch = z.nextInt(-7, 8)
            val licht = 1.0 - 0.25 * x / b
            val (r, g, bl) = when (u) { 0 -> Triple(215, 210, 200); 1 -> Triple(50, 48, 52); 2 -> { val m = (18 * Math.sin(y / 9.0 + 3 * Math.sin(x / 170.0))).toInt(); Triple(165 + m, 115 + m, 70 + m) }
                else -> { val m = if ((x / 14 + y / 14) % 2 == 0) 22 else 0; Triple(70 + m, 90 + m, 120 + m) } }
            fun v(w: Int) = ((w + rausch) * licht).toInt().coerceIn(0, 255)
            bild.setRGB(x, y, (v(r) shl 16) or (v(g) shl 8) or v(bl)) }
        val br = z.nextInt(430, 640); val ho = br * c.height / c.width; val l = (b - br) / 2 + z.nextInt(-60, 60); val o = (h - ho) / 2 + z.nextInt(-60, 60); fun w() = z.nextInt(-45, 46)
        val e = listOf(l + w() to o + w(), l + br + w() to o + w(), l + br + w() to o + ho + w(), l + w() to o + ho + w())
        // Cover per umgekehrter Abbildung einsetzen: gerade gezogenes Raster liefert je Zielpunkt den Coverpunkt
        val n = 1600; val gx = e.map { it.first.toDouble() }; val gy = e.map { it.second.toDouble() }
        val dx1 = gx[1] - gx[2]; val dx2 = gx[3] - gx[2]; val dy1 = gy[1] - gy[2]; val dy2 = gy[3] - gy[2]; val sx = gx[0] - gx[1] + gx[2] - gx[3]; val sy = gy[0] - gy[1] + gy[2] - gy[3]; val q = dx1 * dy2 - dx2 * dy1
        val g = (sx * dy2 - dx2 * sy) / q; val k = (dx1 * sy - sx * dy1) / q
        for (j in 0 until n) for (i in 0 until n) { val s = i / (n - 1.0); val t = j / (n - 1.0); val m = g * s + k * t + 1
            val x = ((gx[1] - gx[0] + g * gx[1]) * s + (gx[3] - gx[0] + k * gx[3]) * t + gx[0]) / m; val y = ((gy[1] - gy[0] + g * gy[1]) * s + (gy[3] - gy[0] + k * gy[3]) * t + gy[0]) / m
            if (x.toInt() in 0 until b && y.toInt() in 0 until h) bild.setRGB(x.toInt(), y.toInt(), c.getRGB((s * (c.width - 1)).toInt(), (t * (c.height - 1)).toInt())) }
        val p = Punkte(bild.getRGB(0, 0, b, h, null, 0, b), b, h); if (sammeln != null) { sammeln(art[u], p, e.map { Ecke(it.first / b.toFloat(), it.second / h.toFloat()) }); continue }; val t0 = System.nanoTime(); val f = Eckensuche.finden(p); zeiten += (System.nanoTime() - t0) / 1_000_000
        alle[u]++
        val abstand = f?.zip(e)?.maxOf { (a, w) -> hypot(a.x * b - w.first, a.y * h - w.second) }
        abstand?.let { if (it < 18) nah.add(it.toDouble()) }; if (abstand == null) nichts[u]++ else if (abstand < 18) gut[u]++ else {
            schlecht += "${d.name.take(18)} ${art[u]} ${abstand.toInt()} px"
            if (aus != null) { aus.mkdirs(); (bild.graphics as Graphics2D).apply { color = Color.GREEN; stroke = BasicStroke(5f); for (i in 0..3) drawLine((f[i].x * b).toInt(), (f[i].y * h).toInt(), (f[(i + 1) % 4].x * b).toInt(), (f[(i + 1) % 4].y * h).toInt()) }; ImageIO.write(bild, "png", File(aus, "${d.name.take(18)}-${art[u]}.png")) } }
    }
    if (sammeln != null) return
    art.forEachIndexed { i, a -> println("$a: ${gut[i]} von ${alle[i]} richtig, ${nichts[i]} ohne Vorschlag, ${alle[i] - gut[i] - nichts[i]} falsch") }
    println("richtige: Abweichung der schlechtesten Ecke in der Mitte ${"%.1f".format(nah.sorted()[nah.size / 2])} Punkte (Bild 900 breit)"); println("Zeit: Mitte ${zeiten.sorted()[zeiten.size / 2]} ms, längste ${zeiten.max()} ms"); println(schlecht.joinToString("; "))
}
