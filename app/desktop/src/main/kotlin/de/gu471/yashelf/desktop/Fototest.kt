package de.gu471.yashelf.desktop

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import de.gu471.yashelf.*
import java.io.File
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.security.MessageDigest
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors
import java.util.zip.ZipInputStream
import javax.imageio.ImageIO
import kotlin.concurrent.thread
import kotlin.math.abs

/**
 * Gegenstück zur App „YAShelf-Test“ (Aufruf: ../fototest): nimmt Fotos im Heimnetz an, setzt sie zusammen und meldet das Ergebnis zurück. Der Ordner enthält
 * `schluessel` (kennt nur die Test-App) und `buecher.tsv` (Titel, Tabulator, Vergleichsbild). Jeder Durchgang landet in `durchgaenge/<zeit>/`.
 */
class Fototest(private val adresse: String, private val port: Int, private val ordner: File) {
    private val schluessel = File(ordner, "schluessel").readText().trim().toByteArray()
    private val buecher = File(ordner, "buecher.tsv").readLines().filter { it.isNotBlank() && !it.startsWith("#") }.map { it.split('\t') }.associate { it[0] to it.getOrNull(1).orEmpty() }
    private val ablage = File(ordner, "durchgaenge").apply { mkdirs() }; private val rechner = Executors.newSingleThreadExecutor()
    @Volatile private var gesehen = 0L; @Volatile private var klingeln = 0

    private fun sag(t: String) = println("${LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"))}  $t")
    private fun HttpExchange.antwort(code: Int, b: ByteArray) { sendResponseHeaders(code, if (b.isEmpty()) -1 else b.size.toLong()); responseBody.use { if (b.isNotEmpty()) it.write(b) } }
    private fun HttpExchange.angaben() = requestURI.rawQuery.orEmpty().split('&').filter { '=' in it }.associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8") }

    fun starten(): HttpServer { val s = HttpServer.create(InetSocketAddress(adresse, port), 0); s.executor = Executors.newFixedThreadPool(4)
        s.createContext("/") { x -> try {
            if (!MessageDigest.isEqual(x.requestHeaders.getFirst("Schluessel").orEmpty().toByteArray(), schluessel)) { sag("Abgewiesen: Anfrage ohne gültigen Schlüssel von ${x.remoteAddress.address.hostAddress}"); x.antwort(403, ByteArray(0)); return@createContext }
            if (System.currentTimeMillis() - gesehen > 15_000) sag("✓ Handy ist verbunden (${x.remoteAddress.address.hostAddress})"); gesehen = System.currentTimeMillis()
            val a = x.angaben(); val id = a["id"].orEmpty(); require(id.all { it.isDigit() } && id.length < 20) { "Kennung" }
            when (x.requestURI.path) {
                "/probe" -> { sag("✓ Verbindungsprobe vom Handy. Zahl auf dem Handy: ${a["zahl"].orEmpty().filter { it.isDigit() }.take(4)}"); x.antwort(200, "ja".toByteArray()) }
                "/stand" -> x.antwort(200, (listOf("klingeln\t$klingeln") + buecher.keys.map { "buch\t$it" } + ablage.listFiles { f -> f.isDirectory }!!.sorted().takeLast(40).mapNotNull { o -> File(o, "urteil.txt").takeIf { it.exists() }?.let { "urteil\t${o.name}\t${it.readText()}" } }).joinToString("\n").toByteArray())
                "/bild" -> { val f = File(ablage, "$id/klein.jpg"); if (id.isNotEmpty() && f.exists()) x.antwort(200, f.readBytes()) else x.antwort(404, ByteArray(0)) }
                "/verwerfen" -> { val o = File(ablage, id); if (id.isNotEmpty() && o.exists()) { File(o, "urteil.txt").writeText("weg\tverworfen"); sag("✗ ${angabe(o)}: am Handy verworfen") }; x.antwort(200, ByteArray(0)) }
                "/durchgang" -> { require(id.isNotEmpty()); annehmen(id, a, x); x.antwort(200, ByteArray(0)) }
                else -> x.antwort(404, ByteArray(0)) }
        } catch (e: Exception) { sag("FEHLER ${x.requestURI.path}: $e"); runCatching { x.antwort(500, ByteArray(0)) } } }
        s.start(); return s }

    private fun angabe(o: File) = File(o, "angaben.tsv").takeIf { it.exists() }?.readText()?.trim()?.split('\t')?.let { "${it[0]} · Untergrund ${it[1]} · ${if (it[2] == "ja") "mit" else "ohne"} Licht" } ?: o.name

    private fun annehmen(id: String, a: Map<String, String>, x: HttpExchange) { val ziel = File(ablage, id); if (ziel.exists()) return   // doppelt geschickt, weil die Antwort verloren ging
        val neu = File(ablage, ".$id").apply { deleteRecursively(); mkdirs() }; var gross = 0L
        ZipInputStream(x.requestBody).use { z -> generateSequence { z.nextEntry }.forEach { e -> require(Regex("[a-z0-9]+\\.(jpg|tsv)").matches(e.name)) { "Dateiname ${e.name}" }
            File(neu, e.name).outputStream().use { o -> val p = ByteArray(65536); while (true) { val n = z.read(p); if (n < 0) break; gross += n; require(gross < 300_000_000) { "zu groß" }; o.write(p, 0, n) } } } }
        File(neu, "angaben.tsv").writeText(listOf(a["buch"], a["untergrund"], a["licht"]).joinToString("\t") { it.orEmpty().replace(Regex("\\s"), " ") } + "\n"); check(neu.renameTo(ziel)) { "Ordner $id" }
        sag("→ ${angabe(ziel)}: ${gross / 1_000_000} MB angekommen, rechnet …"); rechner.execute { rechnen(ziel) } }

    private fun rechnen(o: File) { val t = System.nanoTime(); val zeilen = mutableListOf<String>(); Ausrichten.protokoll = { zeilen += it }
        val u = try { val v = Vorgang(o); val r = v.zusammensetzen(); if (r == null) "nein\tKein Buch gefunden" else { val f = ablegen(r, o, "ergebnis"); val k = java.awt.image.BufferedImage(300 * f.breite / f.hoehe, 300, java.awt.image.BufferedImage.TYPE_INT_RGB)
            k.createGraphics().apply { setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC); drawImage(bild(f), 0, 0, k.width, 300, null) }; ImageIO.write(k, "jpg", File(o, "klein.jpg"))
            val soll = buecher[File(o, "angaben.tsv").readText().substringBefore('\t')]?.let(::File)?.takeIf { it.isFile }?.let { punkte(auf1000(ImageIO.read(it))) }; urteil(soll, punkte(auf1000(bild(f)))) } }
            catch (e: Throwable) { e.printStackTrace(); "nein\tFehler beim Rechnen: ${e.message}" }
        File(o, "protokoll.txt").writeText(zeilen.joinToString("\n")); if (!File(o, "urteil.txt").exists()) File(o, "urteil.txt").writeText(u)   // schon verworfen?
        sag("${when (u.substringBefore('\t')) { "ja" -> "✓"; "nein" -> "✗"; else -> "?" }} ${angabe(o)}: ${u.substringAfter('\t')} (${(System.nanoTime() - t) / 100_000_000 / 10.0} s)") }

    private fun auf1000(b: java.awt.image.BufferedImage) = java.awt.image.BufferedImage(1000 * b.width / b.height, 1000, java.awt.image.BufferedImage.TYPE_INT_RGB).also { it.createGraphics().apply { setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC); drawImage(b, 0, 0, it.width, 1000, null) } }

    fun laufen() { starten(); sag("Server läuft auf $adresse:$port, Bücher: ${buecher.keys.joinToString()}"); sag("Eingabetaste = Handy vibriert (Gegenprobe), Strg+C = Ende"); sag("Wartet auf das Handy …")
        thread(isDaemon = true) { var weg = true; while (true) { Thread.sleep(2000); val fort = System.currentTimeMillis() - gesehen > 15_000; if (fort && !weg) sag("Handy seit 15 Sekunden nicht mehr zu sehen (App zu oder WLAN weg)"); weg = fort } }
        while (readlnOrNull() != null) { klingeln++; sag("Handy soll vibrieren …") }; Thread.currentThread().join() }

    companion object {
        /** Vergleicht das zugeschnittene [ist] mit dem Titelbild: Wo liegen dessen Kanten? `ja|nein|unklar`, Tabulator, Begründung. */
        fun urteil(soll: Punkte?, ist: Punkte): String { if (soll == null) return "unklar\tkein Vergleichsbild"
            val l = Ausrichten.finden(soll, ist) ?: return "unklar\tmit dem Titelbild nicht vergleichbar"
            val (a, b) = l(0.0, 0.0) to l(1.0, 0.0); val (c, d) = l(1.0, 1.0) to l(0.0, 1.0)
            // positiv = Rand zu viel, negativ = Buch abgeschnitten
            val r = listOf("links" to (a.first + d.first) / 2, "rechts" to 1 - (b.first + c.first) / 2, "oben" to (a.second + b.second) / 2, "unten" to 1 - (c.second + d.second) / 2).filter { abs(it.second) > .03 }
            return if (r.isEmpty()) "ja\tRand passt" else "nein\t" + r.joinToString(", ") { (w, v) -> "$w ${(abs(v) * 100).toInt()} % ${if (v > 0) "zu viel" else "abgeschnitten"}" } }
    }
}
