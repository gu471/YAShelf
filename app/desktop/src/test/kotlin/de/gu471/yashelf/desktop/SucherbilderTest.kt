package de.gu471.yashelf.desktop

import de.gu471.yashelf.*
import java.awt.*
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.random.Random
import kotlin.random.asJavaRandom
import kotlin.test.*

/** Sucherbilder mit allem, was den Rahmen schon verspringen ließ: bestickter Stoff, ein helles Tuch, eine Möbelkante und ein Horizont im Titelbild. */
class SucherbilderTest {
    private fun pruefen(name: String, b: BufferedImage, wahr: List<Ecke>) {
        val e = Eckensuche.finden(Punkte(b.getRGB(0, 0, b.width, b.height, null, 0, b.width), b.width, b.height), genau = false)
        val d = Verfolgung.abstand(assertNotNull(e, "$name: nichts gefunden"), wahr); assertTrue(d < .07f, "$name: Ecke $d daneben") }

    private fun gemalt(ecken: List<Pair<Int, Int>>, samen: Int): Pair<BufferedImage, List<Ecke>> {
        val b = BufferedImage(380, 507, BufferedImage.TYPE_INT_RGB); val g = b.createGraphics(); val z = Random(samen); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.color = Color(168, 150, 122); g.fillRect(0, 0, 380, 507)
        g.stroke = BasicStroke(2f); repeat(60) { g.color = Color(120 + z.nextInt(40), 70 + z.nextInt(40), 60); val x = z.nextInt(380); val y = z.nextInt(507); g.drawArc(x, y, 10 + z.nextInt(26), 10 + z.nextInt(26), z.nextInt(360), 200) }
        g.color = Color(70, 60, 52); g.fillRect(0, 440, 380, 67)                                   // Möbelkante
        g.color = Color(205, 200, 190); g.fillPolygon(intArrayOf(0, 70, 40, 0), intArrayOf(0, 0, 507, 507), 4)   // Tuch
        val form = Polygon(ecken.map { it.first }.toIntArray(), ecken.map { it.second }.toIntArray(), 4); g.color = Color(24, 34, 58); g.fillPolygon(form)
        g.clip = form; val (oben, unten) = ecken.minOf { it.second } to ecken.maxOf { it.second }; val horizont = oben + (unten - oben) * 3 / 5
        g.color = Color(86, 52, 40); g.fillRect(0, horizont, 380, 507)
        g.color = Color(232, 226, 210); g.font = Font(Font.SANS_SERIF, Font.BOLD, 20); g.drawString("TESTBUCH", ecken[0].first + 14, oben + 50); g.dispose()
        val r = z.asJavaRandom(); for (y in 0 until 507) for (x in 0 until 380) { val c = Color(b.getRGB(x, y)); val k = (r.nextGaussian() * 5).toInt(); val w = { v: Int -> (v + k).coerceIn(0, 255) }; b.setRGB(x, y, Color(w(c.red), w(c.green), w(c.blue)).rgb) }
        return b to ecken.map { Ecke(it.first / 379f, it.second / 506f) } }

    @Test fun gemalteBuecher() { for ((i, e) in listOf(listOf(168 to 69, 306 to 72, 317 to 292, 158 to 288), listOf(140 to 77, 267 to 70, 287 to 272, 146 to 279), listOf(110 to 110, 262 to 114, 270 to 338, 104 to 342)).withIndex()) gemalt(e, i).let { (b, w) -> pruefen("Bild $i", b, w) } }

    /** Eigene Aufnahmen, die nicht ins Repo gehören: Ordner mit JPGs und `ecken.tsv` (Name, Tabulator, vier Ecken „x,y“ von 0 bis 1). */
    @Test fun eigeneAufnahmen() { val o = System.getenv("YASHELF_AUFNAHMEN")?.let(::File)?.takeIf { it.isDirectory } ?: return
        val zeilen = File(o, "ecken.tsv").readLines().filter { it.isNotBlank() }; assertTrue(zeilen.isNotEmpty())
        for (z in zeilen) { val (n, e) = z.split('\t'); pruefen(n, ImageIO.read(File(o, "$n.jpg")), e.split(' ').map { p -> p.split(',').let { Ecke(it[0].toFloat(), it[1].toFloat()) } }) } }
}
