package de.gu471.yashelf.desktop

import de.gu471.yashelf.*
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import java.util.stream.Collectors
import javax.imageio.ImageIO

/**
 * Measures [CornerSearch] on the runs of the photo test (folders with `foto1.jpg` …, viewfinder images and `truth.tsv`): largest distance of a corner from the true book, as
 * fractions of the image diagonal. Also the best candidate for each photo: if that one is right but the chosen one is not, the scoring is to blame.
 */
private class Shot(val folder: String, val name: String, val backdrop: String, val torch: Boolean, val picture: PixelImage, val truth: List<Corner>)

private fun cases(o: File, names: Regex, longSide: Int): List<Shot> { val a = File(o, "info.tsv").readText().trim().split('\t')
    return File(o, "truth.tsv").readLines().map { it.split('\t') }.filter { it[1] != "-" && names.matches(it[0]) }.map { z -> val b = ImageIO.read(File(o, "${z[0]}.jpg")); val f = minOf(1.0, longSide / maxOf(b.width, b.height).toDouble())
        val rotated = z[0].startsWith("photo") && b.width > b.height; val br = ((if (rotated) b.height else b.width) * f).toInt(); val ho = ((if (rotated) b.width else b.height) * f).toInt()
        val k = BufferedImage(br, ho, BufferedImage.TYPE_INT_RGB); k.createGraphics().apply { setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR); scale(f, f); if (rotated) { translate(b.height, 0); rotate(Math.PI / 2) }; drawImage(b, 0, 0, null) }
        Shot(o.name, z[0], a[1], a[2] == "yes", points(k), z[1].split(' ').map { p -> p.split(',').let { Corner(it[0].toFloat(), it[1].toFloat()) } }) } }

fun frameProbe(folder: File, detailed: Boolean) {
    val all = folder.listFiles { f -> File(f, "truth.tsv").exists() }!!.sorted()
    for ((kind, pattern) in listOf("Photo" to Regex("photo\\d"), "Viewfinder" to Regex("\\d{3}"))) {
        val f = all.parallelStream().flatMap { cases(it, pattern, 1600).stream() }.collect(Collectors.toList())
        val e = f.parallelStream().map { x -> val t = System.nanoTime(); val chosen = CornerSearch.locate(x.picture, exact = kind == "Photo"); val ms = (System.nanoTime() - t) / 1_000_000
            var bestOne = 9f; if (detailed) CornerSearch.locate(x.picture, exact = kind == "Photo") { q, _ -> bestOne = minOf(bestOne, Tracking.distance(q, x.truth)) }
            Triple(chosen?.let { Tracking.distance(it, x.truth) } ?: 9f, bestOne, ms) }.collect(Collectors.toList())
        fun row(n: String, i: List<Int>) = println("$n: ${i.size}, correct (<2 %) ${i.count { e[it].first < .02f }}, usable (<4 %) ${i.count { e[it].first < .04f }}, wrong (>8 %) ${i.count { e[it].first in .08f..8f }}, nothing ${i.count { e[it].first > 8 }}" + if (detailed) ", among the candidates <4 %: ${i.count { e[it].second < .04f }}" else "")
        row("$kind total", f.indices.toList()); f.indices.groupBy { f[it].backdrop }.toSortedMap().forEach { (u, i) -> for (l in listOf(false, true)) row("  background $u ${if (l) "with " else "none"} light", i.filter { f[it].torch == l }) }
        println("  median time ${e.map { it.third }.sorted()[e.size / 2]} ms (under load)") } }

/** Stitches all runs and writes `<name>-full.png`, `<name>.jpg` and `corners.tsv` for each run to [output]; `mess/wholePlan.py` in the cache does the evaluation against the front cover image. */
fun fullProbe(folder: File, output: File) { output.mkdirs(); val o = folder.listFiles { f -> File(f, "photos.tsv").exists() }!!.sorted(); val rows = java.util.concurrent.ConcurrentSkipListMap<String, String>()
    java.util.concurrent.Executors.newFixedThreadPool(3).use { p -> for (d in o) p.execute { val t = System.nanoTime(); val r = try { Composition(d).composePhotos() } catch (e: Throwable) { e.printStackTrace(); null }; val ms = (System.nanoTime() - t) / 1_000_000
        if (r != null) deposit(r, output, d.name); rows[d.name] = "${d.name}\t${r?.corners?.joinToString(" ") { "${it.x},${it.y}" } ?: "-"}\t$ms" } }
    File(output, "corners.tsv").writeText(rows.values.joinToString("\n") + "\n") }
