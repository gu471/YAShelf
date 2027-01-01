package de.gu471.yashelf.desktop

import de.gu471.yashelf.*
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.random.Random

private class ProbeCase(val kind: String, val p: PixelImage, val truth: List<Corner>)
private fun shrink(b: BufferedImage): PixelImage { val k = BufferedImage(165, 220, BufferedImage.TYPE_INT_RGB); val z = b.getScaledInstance(165, 220, java.awt.Image.SCALE_AREA_AVERAGING); k.createGraphics().drawImage(z, 0, 0, null); return PixelImage(k.getRGB(0, 0, 165, 220, null, 0, 165), 165, 220) }

/** Searches for weights for [CornerSearch] that are good both on viewfinder recordings ([folder], see [viewfinderProbe]) and on simulated covers; limited to [seconds]. */
fun weightSearch(cover: File, folder: List<File>, seconds: Int) {
    val cases = mutableListOf<ProbeCase>()
    cornerProbe(cover, null) { kind, p, e -> cases += ProbeCase(kind, shrink(BufferedImage(p.width, p.height, 1).apply { setRGB(0, 0, p.width, p.height, p.argb, 0, p.width) }), e) }
    for (o in folder) File(o, "truth.tsv").readLines().map { it.split('\t') }.filter { it[1] != "-" && it[0].all(Char::isDigit) }.let { l -> l.filterIndexed { i, _ -> i % (1 + l.size / if (File(o, "info.tsv").exists()) 8 else 40) == 0 } }.forEach { z ->
        cases += ProbeCase("Viewfinder " + (File(o, "info.tsv").takeIf { it.exists() }?.readText()?.split('\t')?.let { "U" + it[1] } ?: o.name.takeLast(2)), shrink(ImageIO.read(File(o, "%03d.jpg".format(z[0].toInt())))), z[1].split(' ').map { p -> p.split(',').let { Corner(it[0].toFloat(), it[1].toFloat()) } }) }
    val kinds = cases.map { it.kind }.distinct(); println(kinds.joinToString { a -> "$a ${cases.count { it.kind == a }}" })
    fun measure(g: CornerSearch.Weights): Map<String, Double> = cases.parallelStream().map { f -> f.kind to (CornerSearch.locate(f.p, false, g)?.let { (1 - (Tracking.distance(it, f.truth) - .02f).coerceAtLeast(0f) / .08f).coerceAtLeast(0f).toDouble() } ?: 0.0) }.toList().groupBy({ it.first }, { it.second }).mapValues { it.value.average() }
    fun totalScore(m: Map<String, Double>) = m.filterKeys { it.startsWith("Viewfinder") }.values.average() + m.filterKeys { !it.startsWith("Viewfinder") }.values.average()
    val z = Random(3); var w = doubleArrayOf(1.36, .64, .21, .31, .3, .25, .6, .6, 5.0, 25.0, .8); fun g(x: DoubleArray) = CornerSearch.Weights(x[0], x[1], x[2], x[3], x[4], x[5], x[6], x[7], x[8].toInt(), x[9], x[10])
    var m = measure(g(w)); var best = totalScore(m); val finish = System.currentTimeMillis() + seconds * 1000L; var n = 0
    fun reveal() = println("$n: ${"%.3f".format(best)} [${w.joinToString { "%.2f".format(java.util.Locale.ROOT, it) }}] ${kinds.joinToString { "$it ${"%.2f".format(m[it])}" }}")
    reveal()
    while (System.currentTimeMillis() < finish) { n++; val v = w.copyOf(); repeat(1 + z.nextInt(3)) { val i = z.nextInt(11); v[i] = when (i) { 8 -> z.nextInt(3, 10).toDouble(); 9 -> listOf(15.0, 25.0, 40.0, 60.0, 80.0).random(z); else -> (v[i] * z.nextDouble(.3, 2.2) + z.nextDouble(-.05, .1)).coerceIn(0.0, 3.0) } }
        val mv = measure(g(v)); if (totalScore(mv) > best) { best = totalScore(mv); w = v; m = mv; reveal() } }
    println("$n attempts")
}
