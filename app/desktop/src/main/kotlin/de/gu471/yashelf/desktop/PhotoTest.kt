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
 * Counterpart to the app "YAShelf-Test" (run: ../fototest): receives photos on the home network, stitches them together and reports the result back. The folder contains
 * `secretKey` (known only to the test app) and `books.tsv` (title, tab, reference image). Each run goes into `durchgaenge/<timestamp>/`.
 */
class PhotoTest(private val address: String, private val port: Int, private val folder: File) {
    private val secretKey = File(folder, "schluessel").readText().trim().toByteArray()
    private val books = File(folder, "buecher.tsv").readLines().filter { it.isNotBlank() && !it.startsWith("#") }.map { it.split('\t') }.associate { it[0] to it.getOrNull(1).orEmpty() }
    private val dropFolder = File(folder, "durchgaenge").apply { mkdirs() }; private val computer = Executors.newSingleThreadExecutor()
    @Volatile private var seen = 0L; @Volatile private var ringing = 0

    private fun say(t: String) = println("${LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"))}  $t")
    private fun HttpExchange.reply(code: Int, b: ByteArray) { sendResponseHeaders(code, if (b.isEmpty()) -1 else b.size.toLong()); responseBody.use { if (b.isNotEmpty()) it.write(b) } }
    private fun HttpExchange.queryParams() = requestURI.rawQuery.orEmpty().split('&').filter { '=' in it }.associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8") }

    fun launchServer(): HttpServer { val s = HttpServer.create(InetSocketAddress(address, port), 0); s.executor = Executors.newFixedThreadPool(4)
        s.createContext("/") { x -> try {
            if (!MessageDigest.isEqual(x.requestHeaders.getFirst("Schluessel").orEmpty().toByteArray(), secretKey)) { say("Abgewiesen: Anfrage ohne gültigen Schlüssel von ${x.remoteAddress.address.hostAddress}"); x.reply(403, ByteArray(0)); return@createContext }
            if (System.currentTimeMillis() - seen > 15_000) say("✓ Handy ist verbunden (${x.remoteAddress.address.hostAddress})"); seen = System.currentTimeMillis()
            val a = x.queryParams(); val id = a["id"].orEmpty(); require(id.all { it.isDigit() } && id.length < 20) { "Kennung" }
            when (x.requestURI.path) {
                "/probe" -> { say("✓ Verbindungsprobe vom Handy. Zahl auf dem Handy: ${a["zahl"].orEmpty().filter { it.isDigit() }.take(4)}"); x.reply(200, "ja".toByteArray()) }
                "/stand" -> x.reply(200, (listOf("klingeln\t$ringing") + books.keys.map { "buch\t$it" } + dropFolder.listFiles { f -> f.isDirectory }!!.sorted().takeLast(40).mapNotNull { o -> File(o, "urteil.txt").takeIf { it.exists() }?.let { "urteil\t${o.name}\t${it.readText()}" } }).joinToString("\n").toByteArray())
                "/bild" -> { val f = File(dropFolder, "$id/klein.jpg"); if (id.isNotEmpty() && f.exists()) x.reply(200, f.readBytes()) else x.reply(404, ByteArray(0)) }
                "/verwerfen" -> { val o = File(dropFolder, id); if (id.isNotEmpty() && o.exists()) { File(o, "urteil.txt").writeText("weg\tverworfen"); say("✗ ${storedValue(o)}: am Handy verworfen") }; x.reply(200, ByteArray(0)) }
                "/durchgang" -> { require(id.isNotEmpty()); acceptUpload(id, a, x); x.reply(200, ByteArray(0)) }
                else -> x.reply(404, ByteArray(0)) }
        } catch (e: Exception) { say("FEHLER ${x.requestURI.path}: $e"); runCatching { x.reply(500, ByteArray(0)) } } }
        s.start(); return s }

    private fun storedValue(o: File) = File(o, "angaben.tsv").takeIf { it.exists() }?.readText()?.trim()?.split('\t')?.let { "${it[0]} · Untergrund ${it[1]} · ${if (it[2] == "ja") "mit" else "ohne"} Licht" } ?: o.name

    private fun acceptUpload(id: String, a: Map<String, String>, x: HttpExchange) { val target = File(dropFolder, id); if (target.exists()) return   // sent twice because the reply got lost
        val new = File(dropFolder, ".$id").apply { deleteRecursively(); mkdirs() }; var large = 0L
        ZipInputStream(x.requestBody).use { z -> generateSequence { z.nextEntry }.forEach { e -> require(Regex("[a-z0-9]+\\.(jpg|tsv)").matches(e.name)) { "Dateiname ${e.name}" }
            File(new, e.name).outputStream().use { o -> val p = ByteArray(65536); while (true) { val n = z.read(p); if (n < 0) break; large += n; require(large < 300_000_000) { "zu groß" }; o.write(p, 0, n) } } } }
        File(new, "angaben.tsv").writeText(listOf(a["buch"], a["untergrund"], a["licht"]).joinToString("\t") { it.orEmpty().replace(Regex("\\s"), " ") } + "\n"); check(new.renameTo(target)) { "Ordner $id" }
        say("→ ${storedValue(target)}: ${large / 1_000_000} MB angekommen, rechnet …"); computer.execute { compute(target) } }

    private fun compute(o: File) { val t = System.nanoTime(); val rows = mutableListOf<String>(); ImageRegistration.logSink = { rows += it }
        val u = try { val v = Composition(o); val r = v.composePhotos(); if (r == null) "nein\tKein Buch gefunden" else { val f = deposit(r, o, "ergebnis"); val k = java.awt.image.BufferedImage(300 * f.width / f.height, 300, java.awt.image.BufferedImage.TYPE_INT_RGB)
            k.createGraphics().apply { setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC); drawImage(picture(f), 0, 0, k.width, 300, null) }; ImageIO.write(k, "jpg", File(o, "klein.jpg"))
            val expected = books[File(o, "angaben.tsv").readText().substringBefore('\t')]?.let(::File)?.takeIf { it.isFile }?.let { points(scaledTo1000(ImageIO.read(it))) }; verdict(expected, points(scaledTo1000(picture(f)))) } }
            catch (e: Throwable) { e.printStackTrace(); "nein\tFehler beim Rechnen: ${e.message}" }
        File(o, "protokoll.txt").writeText(rows.joinToString("\n")); if (!File(o, "urteil.txt").exists()) File(o, "urteil.txt").writeText(u)   // already discarded?
        say("${when (u.substringBefore('\t')) { "ja" -> "✓"; "nein" -> "✗"; else -> "?" }} ${storedValue(o)}: ${u.substringAfter('\t')} (${(System.nanoTime() - t) / 100_000_000 / 10.0} s)") }

    private fun scaledTo1000(b: java.awt.image.BufferedImage) = java.awt.image.BufferedImage(1000 * b.width / b.height, 1000, java.awt.image.BufferedImage.TYPE_INT_RGB).also { it.createGraphics().apply { setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC); drawImage(b, 0, 0, it.width, 1000, null) } }

    fun runServer() { launchServer(); say("Server läuft auf $address:$port, Bücher: ${books.keys.joinToString()}"); say("Eingabetaste = Handy vibriert (Gegenprobe), Strg+C = Ende"); say("Wartet auf das Handy …")
        thread(isDaemon = true) { var removed = true; while (true) { Thread.sleep(2000); val gone = System.currentTimeMillis() - seen > 15_000; if (gone && !removed) say("Handy seit 15 Sekunden nicht mehr zu sehen (App zu oder WLAN weg)"); removed = gone } }
        while (readlnOrNull() != null) { ringing++; say("Handy soll vibrieren …") }; Thread.currentThread().join() }

    companion object {
        /** Compares the cropped [actual] with the front cover image: where are its edges? `ja|noLabel|unclear`, tab, reason. */
        fun verdict(expected: PixelImage?, actual: PixelImage): String { if (expected == null) return "unklar\tkein Vergleichsbild"
            val l = ImageRegistration.locate(expected, actual) ?: return "unklar\tmit dem Titelbild nicht vergleichbar"
            val (a, b) = l(0.0, 0.0) to l(1.0, 0.0); val (c, d) = l(1.0, 1.0) to l(0.0, 1.0)
            // positive = too much border, negative = book cut off
            val r = listOf("links" to (a.first + d.first) / 2, "rechts" to 1 - (b.first + c.first) / 2, "oben" to (a.second + b.second) / 2, "unten" to 1 - (c.second + d.second) / 2).filter { abs(it.second) > .03 }
            return if (r.isEmpty()) "ja\tRand passt" else "nein\t" + r.joinToString(", ") { (w, v) -> "$w ${(abs(v) * 100).toInt()} % ${if (v > 0) "zu viel" else "abgeschnitten"}" } }
    }
}
