package de.gu471.yashelf.desktop

import de.gu471.yashelf.*
import java.io.File
import javax.imageio.ImageIO

/** Misst die Bucherkennung an aufgezeichneten Sucherbildern (Ordner mit NNN.jpg und wahr.tsv: Nummer, vier Ecken). Schreibt gefunden.tsv daneben. */
fun sucherprobe(ordner: File) {
    val wahr = File(ordner, "wahr.tsv").readLines().map { it.split('\t') }.filter { it[1] != "-" }.associate { z -> z[0].toInt() to z[1].split(' ').map { p -> p.split(',').let { Ecke(it[0].toFloat(), it[1].toFloat()) } } }
    val bilder = ordner.listFiles { f -> Regex("\\d{3}\\.jpg").matches(f.name) }!!.sorted(); val zeiten = java.util.concurrent.ConcurrentLinkedQueue<Long>()
    val roh = bilder.parallelStream().map { f -> val b = ImageIO.read(f); val p = Punkte(b.getRGB(0, 0, b.width, b.height, null, 0, b.width), b.width, b.height); val t = System.nanoTime(); Eckensuche.finden(p, genau = false).also { zeiten += (System.nanoTime() - t) / 1_000_000 } }.toList()
    val v = Verfolgung(); val ruhig = roh.map { v.bild(it) }
    fun werten(name: String, l: List<List<Ecke>?>) { val d = l.withIndex().filter { it.index in wahr }.map { (i, e) -> e?.let { Verfolgung.abstand(it, wahr.getValue(i)) } }; val da = d.filterNotNull().sorted()
        val s = l.zipWithNext { a, b -> if (a != null && b != null) Verfolgung.abstand(a, b) else null }.filterNotNull().sorted()
        println("$name: gefunden ${da.size} von ${d.size}, davon richtig (< 5 %) ${da.count { it < .05f }}, falsch (> 10 %) ${da.count { it > .1f }}; Abweichung Mitte ${"%.3f".format(da[da.size / 2])}; Sprung Mitte ${"%.3f".format(s[s.size / 2])}, 90 % unter ${"%.3f".format(s[s.size * 9 / 10])}") }
    println(ordner.name); werten("  einzeln", roh); werten("  verfolgt", ruhig); val einzeln = bilder.filterIndexed { i, _ -> i % 12 == 0 }.map { f -> val b = ImageIO.read(f); val p = Punkte(b.getRGB(0, 0, b.width, b.height, null, 0, b.width), b.width, b.height); val t = System.nanoTime(); Eckensuche.finden(p, genau = false); (System.nanoTime() - t) / 1_000_000 }.sorted()
    println("  Zeit Mitte (ein Kern) ${einzeln[einzeln.size / 2]} ms")
    val fuehrung = Fotofuehrung(); val fotos = mutableListOf<Int>(); val hinweise = mutableMapOf<String, Int>()
    bilder.forEachIndexed { i, f -> val b = ImageIO.read(f); val p = Punkte(b.getRGB(0, 0, b.width, b.height, null, 0, b.width), b.width, b.height)
        val st = fuehrung.bild(ruhig[i], Fotofuehrung.schaerfe(p), b.width.toFloat() / b.height); if (st.ausloesen && roh[i] != null) { fotos += i; fuehrung.erledigt += st.ziel!! }; hinweise.merge(st.hinweis.substringBefore('(').trim(), 1, Int::plus) }
    println("  Führung nachgespielt: ausgelöst bei Bild $fotos; $hinweise")
    File(ordner, "gefunden.tsv").writeText(roh.zip(ruhig).withIndex().joinToString("") { (i, p) -> fun t(e: List<Ecke>?) = e?.joinToString(" ") { "${it.x},${it.y}" } ?: "-"
        "$i\t${t(p.first)}\t${t(p.second)}\n" })
}
