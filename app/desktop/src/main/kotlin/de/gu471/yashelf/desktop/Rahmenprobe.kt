package de.gu471.yashelf.desktop

import de.gu471.yashelf.*
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import java.util.stream.Collectors
import javax.imageio.ImageIO

/**
 * Misst [Eckensuche] an den Durchgängen des Fototests (Ordner mit `foto1.jpg` …, Sucherbildern und `wahr.tsv`): größter Abstand einer Ecke vom wahren Buch, in
 * Anteilen der Bilddiagonale. Zu jedem Foto auch der beste Kandidat: Liegt er richtig, der gewählte aber nicht, ist die Bewertung schuld.
 */
private class Aufnahme(val ordner: String, val name: String, val untergrund: String, val licht: Boolean, val bild: Punkte, val wahr: List<Ecke>)

private fun faelle(o: File, namen: Regex, lang: Int): List<Aufnahme> { val a = File(o, "angaben.tsv").readText().trim().split('\t')
    return File(o, "wahr.tsv").readLines().map { it.split('\t') }.filter { it[1] != "-" && namen.matches(it[0]) }.map { z -> val b = ImageIO.read(File(o, "${z[0]}.jpg")); val f = minOf(1.0, lang / maxOf(b.width, b.height).toDouble())
        val dreh = z[0].startsWith("foto") && b.width > b.height; val br = ((if (dreh) b.height else b.width) * f).toInt(); val ho = ((if (dreh) b.width else b.height) * f).toInt()
        val k = BufferedImage(br, ho, BufferedImage.TYPE_INT_RGB); k.createGraphics().apply { setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR); scale(f, f); if (dreh) { translate(b.height, 0); rotate(Math.PI / 2) }; drawImage(b, 0, 0, null) }
        Aufnahme(o.name, z[0], a[1], a[2] == "ja", punkte(k), z[1].split(' ').map { p -> p.split(',').let { Ecke(it[0].toFloat(), it[1].toFloat()) } }) } }

fun rahmenprobe(ordner: File, ausfuehrlich: Boolean) {
    val alle = ordner.listFiles { f -> File(f, "wahr.tsv").exists() }!!.sorted()
    for ((art, muster) in listOf("Foto" to Regex("foto\\d"), "Sucher" to Regex("\\d{3}"))) {
        val f = alle.parallelStream().flatMap { faelle(it, muster, 1600).stream() }.collect(Collectors.toList())
        val e = f.parallelStream().map { x -> val t = System.nanoTime(); val gewaehlt = Eckensuche.finden(x.bild, genau = art == "Foto"); val ms = (System.nanoTime() - t) / 1_000_000
            var beste = 9f; if (ausfuehrlich) Eckensuche.finden(x.bild, genau = art == "Foto") { q, _ -> beste = minOf(beste, Verfolgung.abstand(q, x.wahr)) }
            Triple(gewaehlt?.let { Verfolgung.abstand(it, x.wahr) } ?: 9f, beste, ms) }.collect(Collectors.toList())
        fun zeile(n: String, i: List<Int>) = println("$n: ${i.size}, richtig (<2 %) ${i.count { e[it].first < .02f }}, brauchbar (<4 %) ${i.count { e[it].first < .04f }}, falsch (>8 %) ${i.count { e[it].first in .08f..8f }}, nichts ${i.count { e[it].first > 8 }}" + if (ausfuehrlich) ", unter den Kandidaten <4 %: ${i.count { e[it].second < .04f }}" else "")
        zeile("$art gesamt", f.indices.toList()); f.indices.groupBy { f[it].untergrund }.toSortedMap().forEach { (u, i) -> for (l in listOf(false, true)) zeile("  Untergrund $u ${if (l) "mit " else "ohne"} Licht", i.filter { f[it].licht == l }) }
        println("  Zeit Mitte ${e.map { it.third }.sorted()[e.size / 2]} ms (unter Last)") } }

/** Setzt alle Durchgänge zusammen und schreibt je Durchgang `<name>-voll.png`, `<name>.jpg` und `ecken.tsv` nach [aus]; die Auswertung gegen das Titelbild macht `mess/ganz.py` im Cache. */
fun ganzprobe(ordner: File, aus: File) { aus.mkdirs(); val o = ordner.listFiles { f -> File(f, "fotos.tsv").exists() }!!.sorted(); val zeilen = java.util.concurrent.ConcurrentSkipListMap<String, String>()
    java.util.concurrent.Executors.newFixedThreadPool(3).use { p -> for (d in o) p.execute { val t = System.nanoTime(); val r = try { Vorgang(d).zusammensetzen() } catch (e: Throwable) { e.printStackTrace(); null }; val ms = (System.nanoTime() - t) / 1_000_000
        if (r != null) ablegen(r, aus, d.name); zeilen[d.name] = "${d.name}\t${r?.ecken?.joinToString(" ") { "${it.x},${it.y}" } ?: "-"}\t$ms" } }
    File(aus, "ecken.tsv").writeText(zeilen.values.joinToString("\n") + "\n") }
