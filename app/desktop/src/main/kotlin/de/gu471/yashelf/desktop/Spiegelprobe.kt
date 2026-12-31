package de.gu471.yashelf.desktop

import de.gu471.yashelf.*
import java.awt.*
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.*
import kotlin.random.Random

internal fun punkte(b: BufferedImage) = Punkte(b.getRGB(0, 0, b.width, b.height, null, 0, b.width), b.width, b.height)
internal fun bild(p: Punkte) = BufferedImage(p.breite, p.hoehe, BufferedImage.TYPE_INT_RGB).apply { setRGB(0, 0, p.breite, p.hoehe, p.argb, 0, p.breite) }

private fun fertig(n: Int, hoehe: Int, f: List<Pair<Punkte, List<Ecke>>>): Punkte { val e = Zusammensetzen.ausFotos(n, hoehe) { f[it] }!!; return Entzerren.geradeziehen(e.bild, e.ecken, hoehe) }

/** Aufgezeichnete Vier-Punkte-Fotos aus einem Ordner; ältere haben die Rahmen nur in `ablauf.tsv`. */
class Vorgang(private val o: File) {
    private fun ecken(t: String) = t.split(' ').map { p -> p.split(',').let { Ecke(it[0].toFloat(), it[1].toFloat()) } }
    val ecken = File(o, "fotos.tsv").let { f -> if (f.exists()) f.readLines().map { ecken(it.split('\t')[1]) } else File(o, "ablauf.tsv").readLines().map { it.split('\t') }.filter { it.getOrNull(5) == "true" }.map { ecken(it[2]) } }
    private fun foto(i: Int): Punkte { val b = ImageIO.read(File(o, "foto${i + 1}.jpg")); val dreh = b.width > b.height; val br = if (dreh) b.height else b.width; val ho = if (dreh) b.width else b.height
        val k = BufferedImage(2400, 3200, BufferedImage.TYPE_INT_RGB); k.createGraphics().apply { setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR); scale(2400.0 / br, 3200.0 / ho); if (dreh) { translate(br, 0); rotate(PI / 2) }; drawImage(b, 0, 0, null) }; return punkte(k) }
    fun zusammensetzen(): Zusammensetzen.Ergebnis? { val bilder = List(ecken.size) { foto(it) }; return Zusammensetzen.ausFotos(ecken.size, 2000) { bilder[it] to ecken[it] } }
}

/** Setzt aufgezeichnete Vier-Punkte-Fotos (Ordner `debug/<zeit>` vom Handy) neu zusammen, zum Ansehen: Vorschlag eingezeichnet und zugeschnitten. */
fun zusammenprobe(aus: File, ordner: List<File>) { aus.mkdirs(); Ausrichten.protokoll = ::println
    for (o in ordner) { val t = System.nanoTime(); val r = Vorgang(o).zusammensetzen()!!; println("${o.name}: ${(System.nanoTime() - t) / 1_000_000} ms, Zuschnitt ${r.ecken.map { "%.3f,%.3f".format(it.x, it.y) }}"); ablegen(r, aus, o.name) } }

internal fun ablegen(r: Zusammensetzen.Ergebnis, aus: File, name: String): Punkte { val fertig = Entzerren.geradeziehen(r.bild, r.ecken, 2000)
    val voll = bild(r.bild); voll.createGraphics().apply { color = Color.GREEN; stroke = BasicStroke(3f); for (i in 0..3) { val a = r.ecken[i]; val b = r.ecken[(i + 1) % 4]; drawLine((a.x * voll.width).toInt(), (a.y * voll.height).toInt(), (b.x * voll.width).toInt(), (b.y * voll.height).toInt()) } }
    ImageIO.write(voll, "png", File(aus, "$name-voll.png")); ImageIO.write(bild(fertig), "jpg", File(aus, "$name.jpg")); return fertig }

/** Vier Fotos aus leicht verschiedenen Lagen, je mit Spiegelfleck an anderer Stelle, anderer Belichtung und Rauschen. */
private fun fotos(c: BufferedImage, z: Random): List<Pair<Punkte, List<Ecke>>> = (0..3).map { n ->
    val b = 1500; val h = 2000; val aus = BufferedImage(b, h, BufferedImage.TYPE_INT_RGB); val hell = z.nextDouble(.85, 1.15)
    for (y in 0 until h) for (x in 0 until b) { val m = (12 * sin(y / 11.0 + 3 * sin(x / 210.0)) + z.nextInt(-5, 6)).toInt(); aus.setRGB(x, y, Color(((190 + m) * hell).toInt().coerceIn(0, 255), ((160 + m) * hell).toInt().coerceIn(0, 255), ((120 + m) * hell).toInt().coerceIn(0, 255)).rgb) }
    val ho = 1240; val br = ho * c.width / c.height; val mx = b / 2 + (if (n % 2 == 0) 1 else -1) * br / 5; val my = h / 2 + (if (n < 2) 1 else -1) * ho / 5; fun w() = z.nextInt(-30, 31)
    val e = listOf(mx - br / 2 + w() to my - ho / 2 + w(), mx + br / 2 + w() to my - ho / 2 + w(), mx + br / 2 + w() to my + ho / 2 + w(), mx - br / 2 + w() to my + ho / 2 + w())
    val x = e.map { it.first.toDouble() }; val y = e.map { it.second.toDouble() }; val dx1 = x[1] - x[2]; val dx2 = x[3] - x[2]; val dy1 = y[1] - y[2]; val dy2 = y[3] - y[2]; val sx = x[0] - x[1] + x[2] - x[3]; val sy = y[0] - y[1] + y[2] - y[3]
    val q = dx1 * dy2 - dx2 * dy1; val g = (sx * dy2 - dx2 * sy) / q; val k = (dx1 * sy - sx * dy1) / q; val fx = if (n % 2 == 0) .35 else .65; val fy = if (n < 2) .35 else .65; val s1 = 1900; val s2 = 2600
    for (j in 0 until s2) for (i in 0 until s1) { val s = i / (s1 - 1.0); val t = j / (s2 - 1.0); val m = g * s + k * t + 1
        val px = (((x[1] - x[0] + g * x[1]) * s + (x[3] - x[0] + k * x[3]) * t + x[0]) / m).toInt(); val py = (((y[1] - y[0] + g * y[1]) * s + (y[3] - y[0] + k * y[3]) * t + y[0]) / m).toInt(); if (px !in 0 until b || py !in 0 until h) continue
        val v = c.getRGB((s * (c.width - 1)).toInt(), (t * (c.height - 1)).toInt()); val fleck = 330 * exp(-((s - fx).pow(2) + (t - fy).pow(2) / 1.6) / .012) + 18; fun f(w: Int) = ((w * hell) + fleck + z.nextInt(-4, 5)).toInt().coerceIn(0, 255)
        aus.setRGB(px, py, (f(v shr 16 and 255) shl 16) or (f(v shr 8 and 255) shl 8) or f(v and 255)) }
    punkte(aus) to e.map { Ecke(it.first / b.toFloat() + z.nextDouble(-.012, .012).toFloat(), it.second / h.toFloat() + z.nextDouble(-.012, .012).toFloat()) }
}

/** Misst [Zusammensetzen]: mittlere Abweichung vom Original an Covern, gelesene Wörter an einer gemalten Rückseite; je einzelnes Foto gegen alle vier. */
fun spiegelprobe(cover: File, aus: File?, text: String) {
    aus?.mkdirs(); val einzeln = mutableListOf<Double>(); val vier = mutableListOf<Double>(); val zeit = mutableListOf<Long>()
    fun fehler(p: Punkte, c: BufferedImage): Double { val r = BufferedImage(p.breite, p.hoehe, BufferedImage.TYPE_INT_RGB); r.createGraphics().apply { setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR); drawImage(c, 0, 0, p.breite, p.hoehe, null) }
        // Belichtung herausrechnen (Median), dann Anteil deutlich falscher Punkte
        val d = (0 until p.argb.size step 13).map { (p.argb[it] shr 8 and 255) - (r.getRGB(it % p.breite, it / p.breite) shr 8 and 255) }; val m = d.sorted()[d.size / 2]; return d.count { abs(it - m) > 45 } * 100.0 / d.size }
    for ((n, d) in cover.listFiles { f -> f.extension == "jpg" }!!.sorted().filterIndexed { i, _ -> i % 4 == 0 }.withIndex()) { val c = ImageIO.read(d); val f = fotos(c, Random(n))
        val eins = fertig(1, 1200, f); val t = System.nanoTime(); val alle = fertig(4, 1200, f); zeit += (System.nanoTime() - t) / 1_000_000
        einzeln += fehler(eins, c); vier += fehler(alle, c); if (n < 3 && aus != null) { ImageIO.write(bild(eins), "png", File(aus, "$n-einzeln.png")); ImageIO.write(bild(alle), "png", File(aus, "$n-vier.png")) } }
    println("Cover, deutlich falsche Bildpunkte: ein Foto ${einzeln.map { "%.1f".format(it) }} %\n  vier Fotos ${vier.map { "%.1f".format(it) }} %, Zeit ${zeit.sorted()[zeit.size / 2]} ms")
    val s = BufferedImage(1300, 2000, BufferedImage.TYPE_INT_RGB); s.createGraphics().apply { setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON); color = Color(60, 30, 50); fillRect(0, 0, 1300, 2000); color = Color(235, 235, 235); font = Font("SansSerif", Font.PLAIN, 40); var y = 300
        var zeile = ""; for (w in text.replace('\n', ' ').split(' ') + "\u0000") if (w == "\u0000" || fontMetrics.stringWidth("$zeile $w") > 1060) { drawString(zeile, 120, y); y += 56; zeile = w } else zeile = "$zeile $w".trim() }
    fun woerter(x: String) = sortierForm(x).split(' ').filter { it.length > 1 }
    val soll = woerter(text)
    val f = fotos(s, Random(5)); for (n in listOf(1, 4)) { val p = fertig(n, 2400, f); val d = ByteArrayOutputStream().also { ImageIO.write(bild(p), "jpg", it) }.toByteArray(); aus?.let { File(it, "text-$n.jpg").writeBytes(d) }
        val da = woerter(texterkennung(d)).groupingBy { it }.eachCount().toMutableMap(); println("Rückseite mit $n Foto(s): ${soll.count { w -> (da[w] ?: 0).let { if (it > 0) { da[w] = it - 1; true } else false } }} von ${soll.size} Wörtern gelesen") }
}
