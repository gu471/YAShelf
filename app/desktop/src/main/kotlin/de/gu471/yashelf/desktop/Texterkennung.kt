package de.gu471.yashelf.desktop

import de.gu471.yashelf.*
import java.awt.*
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO

/** Umkreis (Anteil der Bildbreite) und Grenze für [Beleuchtung]; null = Bild unverändert. Gewählt an zwei Blitzfotos (30.12.2026). */
val LESARTEN = listOf(null, 60 to .5, 25 to 0.0)
/** Liest das Bild in allen [LESARTEN] und nimmt das beste Ergebnis: Je nach Blitzfleck und Farbverlauf gewinnt eine andere. */
fun texterkennung(bild: ByteArray): String = LESARTEN.parallelStream().map { lesen(bild, it) }.toList().maxBy { it.guete }.text

/** Text aus einem Bild, lokal mit Tesseract (Pakete tesseract-ocr und tesseract-ocr-deu). Wirft mit verständlicher Meldung. */
fun lesen(bild: ByteArray, art: Pair<Int, Double>?): Gelesen {
    val datei = File.createTempFile("klappentext", ".bild"); try {
        val b = if (art != null) ImageIO.read(bild.inputStream()) else null
        if (b == null) datei.writeBytes(bild) else Beleuchtung.ausgleichen(Punkte(b.getRGB(0, 0, b.width, b.height, null, 0, b.width), b.width, b.height), maxOf(12, b.width / art!!.first), art.second).let { p ->
            ImageIO.write(BufferedImage(p.breite, p.hoehe, BufferedImage.TYPE_INT_RGB).apply { setRGB(0, 0, p.breite, p.hoehe, p.argb, 0, p.breite) }, "png", datei) }
        val p = try { ProcessBuilder("tesseract", datei.path, "-", "-l", if (Sprache.deutsch) "deu" else "eng", "--psm", "4", "tsv").apply { environment()["OMP_THREAD_LIMIT"] = "1" }.start() }
            catch (e: java.io.IOException) { error(tr("Tesseract fehlt (Pakete tesseract-ocr und tesseract-ocr-deu)")) }
        val fehler = StringBuilder(); val f = Thread { fehler.append(p.errorStream.bufferedReader().readText()) }.apply { start() }
        val wache = Thread { if (!p.waitFor(60, TimeUnit.SECONDS)) p.destroyForcibly() }.apply { isDaemon = true; start() }
        val aus = p.inputStream.bufferedReader().readText(); p.waitFor(); f.join(1000); wache.join(1000)
        check(p.exitValue() == 0) { fehler.lines().firstOrNull { it.isNotBlank() } ?: "Tesseract: Fehlercode ${p.exitValue()}" }
        return ausTsv(aus)
    } finally { datei.delete() }
}

/** Misst die Erkennung: bekannte Klappentexte als Rückseite gemalt (drei Farbarten, leicht schief, Rauschen), Anteil richtig gelesener Wörter. */
fun textprobe(texte: List<String>, muster: File?) {
    val arten = listOf(Triple("dunkel auf hell", Color(240, 236, 225), Color(30, 30, 30)), Triple("hell auf dunkel", Color(20, 24, 38), Color(235, 235, 235)), Triple("gelb auf blau", Color(25, 60, 110), Color(240, 210, 70)))
    fun woerter(s: String) = sortierForm(s).split(' ').filter { it.length > 1 }
    val erg = texte.flatMapIndexed { n, t -> arten.map { Triple(n, t, it) } }.parallelStream().map { (n, t, a) ->
        val z = kotlin.random.Random(n); val b = 1300; val h = 2000; val bild = BufferedImage(b, h, BufferedImage.TYPE_INT_RGB); val g = bild.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON); g.paint = GradientPaint(0f, 0f, a.second, b.toFloat(), h.toFloat(), a.second.darker()); g.fillRect(0, 0, b, h)
        g.rotate(Math.toRadians(z.nextDouble(-1.5, 1.5)), b / 2.0, h / 2.0); g.color = a.third; g.font = Font(if (n % 2 == 0) "Serif" else "SansSerif", Font.PLAIN, 34); var y = 160
        for (absatz in t.lines()) { var zeile = ""; for (w in absatz.split(' ') + "\u0000") { if (w == "\u0000" || g.fontMetrics.stringWidth("$zeile $w") > b - 240) { g.drawString(zeile, 120, y); y += 46; zeile = if (w == "\u0000") "" else w } else zeile = "$zeile $w".trim() } }
        for (i in 0 until b * h / 2) { val x = z.nextInt(b); val j = z.nextInt(h); val c = Color(bild.getRGB(x, j)); val r = z.nextInt(-14, 15); fun k(v: Int) = (v + r).coerceIn(0, 255)
            bild.setRGB(x, j, Color(k(c.red), k(c.green), k(c.blue)).rgb) }
        val d = ByteArrayOutputStream().also { ImageIO.write(bild, "jpg", it) }.toByteArray(); if (n == 0) muster?.let { File(it, "text-${a.first}.jpg").writeBytes(d) }
        val da = woerter(texterkennung(d)).groupingBy { it }.eachCount().toMutableMap(); val soll = woerter(t); a.first to soll.count { w -> (da[w] ?: 0).let { if (it > 0) { da[w] = it - 1; true } else false } } * 100.0 / soll.size
    }.toList()
    for (a in arten) erg.filter { it.first == a.first }.map { it.second }.sorted().let { println("${a.first}: ${it.size} Texte, Wörter richtig im Mittel ${"%.1f".format(it.average())} %, schlechtester ${"%.1f".format(it.first())} %") }
}
