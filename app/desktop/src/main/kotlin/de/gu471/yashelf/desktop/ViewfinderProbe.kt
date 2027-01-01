package de.gu471.yashelf.desktop

import de.gu471.yashelf.*
import java.io.File
import javax.imageio.ImageIO

/** Measures book detection on recorded viewfinder images (folder with NNN.jpg and wahr.tsv: number, four corners). Writes gefunden.tsv next to them. */
fun viewfinderProbe(folder: File) {
    val truth = File(folder, "truth.tsv").readLines().map { it.split('\t') }.filter { it[1] != "-" }.associate { z -> z[0].toInt() to z[1].split(' ').map { p -> p.split(',').let { Corner(it[0].toFloat(), it[1].toFloat()) } } }
    val pictures = folder.listFiles { f -> Regex("\\d{3}\\.jpg").matches(f.name) }!!.sorted(); val timings = java.util.concurrent.ConcurrentLinkedQueue<Long>()
    val raw = pictures.parallelStream().map { f -> val b = ImageIO.read(f); val p = PixelImage(b.getRGB(0, 0, b.width, b.height, null, 0, b.width), b.width, b.height); val t = System.nanoTime(); CornerSearch.locate(p, exact = false).also { timings += (System.nanoTime() - t) / 1_000_000 } }.toList()
    val v = Tracking(); val steady = raw.map { v.picture(it) }
    fun evaluate(name: String, l: List<List<Corner>?>) { val d = l.withIndex().filter { it.index in truth }.map { (i, e) -> e?.let { Tracking.distance(it, truth.getValue(i)) } }; val present = d.filterNotNull().sorted()
        val s = l.zipWithNext { a, b -> if (a != null && b != null) Tracking.distance(a, b) else null }.filterNotNull().sorted()
        println("$name: found ${present.size} of ${d.size}, of these correct (< 5 %) ${present.count { it < .05f }}, wrong (> 10 %) ${present.count { it > .1f }}; median deviation ${"%.3f".format(present[present.size / 2])}; median jump ${"%.3f".format(s[s.size / 2])}, 90 % below ${"%.3f".format(s[s.size * 9 / 10])}") }
    println(folder.name); evaluate("  single", raw); evaluate("  tracked", steady); val single = pictures.filterIndexed { i, _ -> i % 12 == 0 }.map { f -> val b = ImageIO.read(f); val p = PixelImage(b.getRGB(0, 0, b.width, b.height, null, 0, b.width), b.width, b.height); val t = System.nanoTime(); CornerSearch.locate(p, exact = false); (System.nanoTime() - t) / 1_000_000 }.sorted()
    println("  median time (one core) ${single[single.size / 2]} ms")
    val guide = PhotoGuide(); val photos = mutableListOf<Int>(); val hints = mutableMapOf<String, Int>()
    pictures.forEachIndexed { i, f -> val b = ImageIO.read(f); val p = PixelImage(b.getRGB(0, 0, b.width, b.height, null, 0, b.width), b.width, b.height)
        val st = guide.picture(steady[i], PhotoGuide.sharpness(p), b.width.toFloat() / b.height); if (st.trigger && raw[i] != null) { photos += i; guide.done += st.target!! }; hints.merge(st.hint.substringBefore('(').trim(), 1, Int::plus) }
    println("  guidance replayed: triggered at image $photos; $hints")
    File(folder, "found.tsv").writeText(raw.zip(steady).withIndex().joinToString("") { (i, p) -> fun t(e: List<Corner>?) = e?.joinToString(" ") { "${it.x},${it.y}" } ?: "-"
        "$i\t${t(p.first)}\t${t(p.second)}\n" })
}
