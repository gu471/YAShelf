package de.gu471.yashelf.desktop

import de.gu471.yashelf.*
import java.awt.*
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO

/** Radius (fraction of the image width) and limit for [Lighting]; null = image unchanged. Chosen on two flash photos (30.12.2026). */
val READ_VARIANTS = listOf(null, 60 to .5, 25 to 0.0)
/** Reads the image in all [READ_VARIANTS] and takes the best result: depending on glare spot and color gradient, a different one wins. */
fun ocr(picture: ByteArray): String = READ_VARIANTS.parallelStream().map { read(picture, it) }.toList().maxBy { it.quality }.text

/** Text from an image, locally with Tesseract (packages tesseract-ocr and tesseract-ocr-deu). Throws with an understandable message. */
fun read(picture: ByteArray, kind: Pair<Int, Double>?): ReadResult {
    val file = File.createTempFile("klappentext", ".bild"); try {
        val b = if (kind != null) ImageIO.read(picture.inputStream()) else null
        if (b == null) file.writeBytes(picture) else Lighting.equalize(PixelImage(b.getRGB(0, 0, b.width, b.height, null, 0, b.width), b.width, b.height), maxOf(12, b.width / kind!!.first), kind.second).let { p ->
            ImageIO.write(BufferedImage(p.width, p.height, BufferedImage.TYPE_INT_RGB).apply { setRGB(0, 0, p.width, p.height, p.argb, 0, p.width) }, "png", file) }
        val p = try { ProcessBuilder("tesseract", file.path, "-", "-l", if (Language.isGerman) "deu" else "eng", "--psm", "4", "tsv").apply { environment()["OMP_THREAD_LIMIT"] = "1" }.start() }
            catch (e: java.io.IOException) { error(tr("Tesseract fehlt (Pakete tesseract-ocr und tesseract-ocr-deu)")) }
        val errorText = StringBuilder(); val f = Thread { errorText.append(p.errorStream.bufferedReader().readText()) }.apply { start() }
        val watchdog = Thread { if (!p.waitFor(60, TimeUnit.SECONDS)) p.destroyForcibly() }.apply { isDaemon = true; start() }
        val output = p.inputStream.bufferedReader().readText(); p.waitFor(); f.join(1000); watchdog.join(1000)
        check(p.exitValue() == 0) { errorText.lines().firstOrNull { it.isNotBlank() } ?: "Tesseract: Fehlercode ${p.exitValue()}" }
        return fromTsv(output)
    } finally { file.delete() }
}

/** Measures recognition: known blurbs painted as back covers (three color schemes, slightly tilted, noise), fraction of words read correctly. */
fun textProbe(texts: List<String>, pattern: File?) {
    val kinds = listOf(Triple("dunkel auf hell", Color(240, 236, 225), Color(30, 30, 30)), Triple("hell auf dunkel", Color(20, 24, 38), Color(235, 235, 235)), Triple("gelb auf blau", Color(25, 60, 110), Color(240, 210, 70)))
    fun words(s: String) = sortForm(s).split(' ').filter { it.length > 1 }
    val results = texts.flatMapIndexed { n, t -> kinds.map { Triple(n, t, it) } }.parallelStream().map { (n, t, a) ->
        val z = kotlin.random.Random(n); val b = 1300; val h = 2000; val picture = BufferedImage(b, h, BufferedImage.TYPE_INT_RGB); val g = picture.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON); g.paint = GradientPaint(0f, 0f, a.second, b.toFloat(), h.toFloat(), a.second.darker()); g.fillRect(0, 0, b, h)
        g.rotate(Math.toRadians(z.nextDouble(-1.5, 1.5)), b / 2.0, h / 2.0); g.color = a.third; g.font = Font(if (n % 2 == 0) "Serif" else "SansSerif", Font.PLAIN, 34); var y = 160
        for (paragraph in t.lines()) { var row = ""; for (w in paragraph.split(' ') + "\u0000") { if (w == "\u0000" || g.fontMetrics.stringWidth("$row $w") > b - 240) { g.drawString(row, 120, y); y += 46; row = if (w == "\u0000") "" else w } else row = "$row $w".trim() } }
        for (i in 0 until b * h / 2) { val x = z.nextInt(b); val j = z.nextInt(h); val c = Color(picture.getRGB(x, j)); val r = z.nextInt(-14, 15); fun k(v: Int) = (v + r).coerceIn(0, 255)
            picture.setRGB(x, j, Color(k(c.red), k(c.green), k(c.blue)).rgb) }
        val d = ByteArrayOutputStream().also { ImageIO.write(picture, "jpg", it) }.toByteArray(); if (n == 0) pattern?.let { File(it, "text-${a.first}.jpg").writeBytes(d) }
        val present = words(ocr(d)).groupingBy { it }.eachCount().toMutableMap(); val expected = words(t); a.first to expected.count { w -> (present[w] ?: 0).let { if (it > 0) { present[w] = it - 1; true } else false } } * 100.0 / expected.size
    }.toList()
    for (a in kinds) results.filter { it.first == a.first }.map { it.second }.sorted().let { println("${a.first}: ${it.size} Texte, Wörter richtig im Mittel ${"%.1f".format(it.average())} %, schlechtester ${"%.1f".format(it.first())} %") }
}
