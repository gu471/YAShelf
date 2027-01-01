package de.gu471.yashelf.desktop

import de.gu471.yashelf.*
import java.awt.*
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.random.Random
import kotlin.random.asJavaRandom
import kotlin.test.*

/** Viewfinder images with everything that has already made the frame jump: embroidered fabric, a light cloth, a furniture edge and a horizon in the cover image. */
class ViewfinderImagesTest {
    private fun checkNow(name: String, b: BufferedImage, truth: List<Corner>) {
        val e = CornerSearch.locate(PixelImage(b.getRGB(0, 0, b.width, b.height, null, 0, b.width), b.width, b.height), exact = false)
        val d = Tracking.distance(assertNotNull(e, "$name: nothing found"), truth); assertTrue(d < .07f, "$name: corner $d off") }

    private fun painted(corners: List<Pair<Int, Int>>, seed: Int): Pair<BufferedImage, List<Corner>> {
        val b = BufferedImage(380, 507, BufferedImage.TYPE_INT_RGB); val g = b.createGraphics(); val z = Random(seed); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.color = Color(168, 150, 122); g.fillRect(0, 0, 380, 507)
        g.stroke = BasicStroke(2f); repeat(60) { g.color = Color(120 + z.nextInt(40), 70 + z.nextInt(40), 60); val x = z.nextInt(380); val y = z.nextInt(507); g.drawArc(x, y, 10 + z.nextInt(26), 10 + z.nextInt(26), z.nextInt(360), 200) }
        g.color = Color(70, 60, 52); g.fillRect(0, 440, 380, 67)                                   // Furniture edge
        g.color = Color(205, 200, 190); g.fillPolygon(intArrayOf(0, 70, 40, 0), intArrayOf(0, 0, 507, 507), 4)   // Cloth
        val form = Polygon(corners.map { it.first }.toIntArray(), corners.map { it.second }.toIntArray(), 4); g.color = Color(24, 34, 58); g.fillPolygon(form)
        g.clip = form; val (upperEdge, lowerEdge) = corners.minOf { it.second } to corners.maxOf { it.second }; val horizon = upperEdge + (lowerEdge - upperEdge) * 3 / 5
        g.color = Color(86, 52, 40); g.fillRect(0, horizon, 380, 507)
        g.color = Color(232, 226, 210); g.font = Font(Font.SANS_SERIF, Font.BOLD, 20); g.drawString("TESTBUCH", corners[0].first + 14, upperEdge + 50); g.dispose()
        val r = z.asJavaRandom(); for (y in 0 until 507) for (x in 0 until 380) { val c = Color(b.getRGB(x, y)); val k = (r.nextGaussian() * 5).toInt(); val w = { v: Int -> (v + k).coerceIn(0, 255) }; b.setRGB(x, y, Color(w(c.red), w(c.green), w(c.blue)).rgb) }
        return b to corners.map { Corner(it.first / 379f, it.second / 506f) } }

    @Test fun paintedBooks() { for ((i, e) in listOf(listOf(168 to 69, 306 to 72, 317 to 292, 158 to 288), listOf(140 to 77, 267 to 70, 287 to 272, 146 to 279), listOf(110 to 110, 262 to 114, 270 to 338, 104 to 342)).withIndex()) painted(e, i).let { (b, w) -> checkNow("Image $i", b, w) } }

    /** Own recordings that don't belong in the repo: folder with JPGs and `corners.tsv` (name, tab, four corners "x,y" from 0 to 1). */
    @Test fun ownShots() { val o = System.getenv("YASHELF_RECORDINGS")?.let(::File)?.takeIf { it.isDirectory } ?: return
        val rows = File(o, "corners.tsv").readLines().filter { it.isNotBlank() }; assertTrue(rows.isNotEmpty())
        for (z in rows) { val (n, e) = z.split('\t'); checkNow(n, ImageIO.read(File(o, "$n.jpg")), e.split(' ').map { p -> p.split(',').let { Corner(it[0].toFloat(), it[1].toFloat()) } }) } }
}
