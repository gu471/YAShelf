package de.gu471.yashelf.desktop

import de.gu471.yashelf.*
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.random.Random

private class Fall(val art: String, val p: Punkte, val wahr: List<Ecke>)
private fun klein(b: BufferedImage): Punkte { val k = BufferedImage(165, 220, BufferedImage.TYPE_INT_RGB); val z = b.getScaledInstance(165, 220, java.awt.Image.SCALE_AREA_AVERAGING); k.createGraphics().drawImage(z, 0, 0, null); return Punkte(k.getRGB(0, 0, 165, 220, null, 0, 165), 165, 220) }

/** Sucht Gewichte für [Eckensuche], die an Sucheraufnahmen ([ordner], siehe [sucherprobe]) und an nachgestellten Covern zugleich gut sind; begrenzt auf [sekunden]. */
fun gewichtsuche(cover: File, ordner: List<File>, sekunden: Int) {
    val faelle = mutableListOf<Fall>()
    eckenprobe(cover, null) { art, p, e -> faelle += Fall(art, klein(BufferedImage(p.breite, p.hoehe, 1).apply { setRGB(0, 0, p.breite, p.hoehe, p.argb, 0, p.breite) }), e) }
    for (o in ordner) File(o, "wahr.tsv").readLines().map { it.split('\t') }.filter { it[1] != "-" && it[0].all(Char::isDigit) }.let { l -> l.filterIndexed { i, _ -> i % (1 + l.size / if (File(o, "angaben.tsv").exists()) 8 else 40) == 0 } }.forEach { z ->
        faelle += Fall("Sucher " + (File(o, "angaben.tsv").takeIf { it.exists() }?.readText()?.split('\t')?.let { "U" + it[1] } ?: o.name.takeLast(2)), klein(ImageIO.read(File(o, "%03d.jpg".format(z[0].toInt())))), z[1].split(' ').map { p -> p.split(',').let { Ecke(it[0].toFloat(), it[1].toFloat()) } }) }
    val arten = faelle.map { it.art }.distinct(); println(arten.joinToString { a -> "$a ${faelle.count { it.art == a }}" })
    fun messen(g: Eckensuche.Gewichte): Map<String, Double> = faelle.parallelStream().map { f -> f.art to (Eckensuche.finden(f.p, false, g)?.let { (1 - (Verfolgung.abstand(it, f.wahr) - .02f).coerceAtLeast(0f) / .08f).coerceAtLeast(0f).toDouble() } ?: 0.0) }.toList().groupBy({ it.first }, { it.second }).mapValues { it.value.average() }
    fun gesamt(m: Map<String, Double>) = m.filterKeys { it.startsWith("Sucher") }.values.average() + m.filterKeys { !it.startsWith("Sucher") }.values.average()
    val z = Random(3); var w = doubleArrayOf(1.36, .64, .21, .31, .3, .25, .6, .6, 5.0, 25.0, .8); fun g(x: DoubleArray) = Eckensuche.Gewichte(x[0], x[1], x[2], x[3], x[4], x[5], x[6], x[7], x[8].toInt(), x[9], x[10])
    var m = messen(g(w)); var best = gesamt(m); val ende = System.currentTimeMillis() + sekunden * 1000L; var n = 0
    fun zeigen() = println("$n: ${"%.3f".format(best)} [${w.joinToString { "%.2f".format(java.util.Locale.ROOT, it) }}] ${arten.joinToString { "$it ${"%.2f".format(m[it])}" }}")
    zeigen()
    while (System.currentTimeMillis() < ende) { n++; val v = w.copyOf(); repeat(1 + z.nextInt(3)) { val i = z.nextInt(11); v[i] = when (i) { 8 -> z.nextInt(3, 10).toDouble(); 9 -> listOf(15.0, 25.0, 40.0, 60.0, 80.0).random(z); else -> (v[i] * z.nextDouble(.3, 2.2) + z.nextDouble(-.05, .1)).coerceIn(0.0, 3.0) } }
        val mv = messen(g(v)); if (gesamt(mv) > best) { best = gesamt(mv); w = v; m = mv; zeigen() } }
    println("$n Versuche")
}
