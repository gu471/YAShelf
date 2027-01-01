package de.gu471.yashelf.desktop

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import de.gu471.yashelf.*
import de.gu471.yashelf.collection.books.*
import de.gu471.yashelf.ui.*
import java.io.File
import kotlin.system.exitProcess

private val HOME = File(System.getProperty("user.home"))
/** Customizing without touching the source: environment variables, see README. */
private fun env(name: String) = System.getenv(name)?.takeIf { it.isNotBlank() }
private val CACHE = env("YASHELF_CACHE")?.let(::File) ?: File(HOME, ".cache/yashelf")

private val PRODUCTION = System.getProperty("yashelf.betrieb") == "ja"

/** Production = real data (only with -Dyashelf.betrieb=ja), otherwise development with its own data in the cache folder. */
private fun store(): Store {
    lockExclusively(LOCAL_DIR)
    return Store(LOCAL_DIR, File(DATA, "pakete"), DEVICE)
}

private var fileLock: java.nio.channels.FileLock? = null   // keep a reference, otherwise the garbage collector frees them

/** Two open windows would assign the same sequence numbers and lose input → the second one exits (code 3). */
private fun lockExclusively(localDir: File) {
    if (fileLock != null) return
    localDir.mkdirs()
    fileLock = java.io.RandomAccessFile(File(localDir, "sperre"), "rw").channel.tryLock()
    if (fileLock == null) { System.err.println("YAShelf läuft schon."); exitProcess(3) }
}

/** Window class matching StartupWMClass in the menu entry, so that the taskbar and icon belong together. */
private fun setWindowClass(name: String) {
    runCatching {
        val tk = java.awt.Toolkit.getDefaultToolkit()
        tk.javaClass.getDeclaredField("awtAppClassName").apply { isAccessible = true }.set(tk, name)
    }.onFailure { System.err.println("[fenster] Fensterklasse nicht gesetzt: $it") }
}

/** Packages and covers. May be in a folder that another program syncs between computers. */
private val SETTINGS by lazy { Settings(File(HOME, ".local/share/yashelf/lokal/einstellungen.tsv")) }
/** Order: environment variable, chosen in the app, default. */
private var DATA = if (PRODUCTION) env("YASHELF_DATEN")?.let(::File) ?: SETTINGS[DATA_FOLDER]?.let(::File) ?: File(HOME, ".local/share/yashelf/daten") else File(CACHE, "entwicklung")
/** Belongs to this computer only: journal, key for Wi-Fi. */
private val LOCAL_DIR = if (PRODUCTION) File(HOME, ".local/share/yashelf/lokal") else File(DATA, "lokal")
private val DEVICE by lazy { Store.deviceName(env("YASHELF_GERAET") ?: File("/etc/hostname").readText()) }
private fun source() = if (PRODUCTION && SETTINGS[DATA_FOLDER] != null && !placeKnown()) error("Datenordner fehlt: $DATA") else StoreSource(store(), File(DATA, "cover"))

private fun jpeg(p: PixelImage): ByteArray {
    val b = java.awt.image.BufferedImage(p.width, p.height, java.awt.image.BufferedImage.TYPE_INT_RGB).apply { setRGB(0, 0, p.width, p.height, p.argb, 0, p.width) }
    val s = javax.imageio.ImageIO.getImageWritersByFormatName("jpg").next(); val output = java.io.ByteArrayOutputStream()
    javax.imageio.ImageIO.createImageOutputStream(output).use { o -> s.output = o
        s.write(null, javax.imageio.IIOImage(b, null, null), s.defaultWriteParam.apply { compressionMode = javax.imageio.ImageWriteParam.MODE_EXPLICIT; compressionQuality = .85f }) }
    s.dispose(); return output.toByteArray()
}

/** Sync in production only: the phone holds real data, which must never get mixed with the test data. */
private fun computer(q: StoreSource, windowRef: java.awt.Frame?, place: DataLocation? = null, updates: Updates? = null): Device { val folder = linkedMapOf("cover" to File(DATA, "cover"), "pakete" to File(DATA, "pakete")); val wifi = if (PRODUCTION) WifiOnComputer(LOCAL_DIR, folder, DEVICE) else null
    return Device(wifi = wifi, dataLocation = place, updates = updates, deposit = { name, contents, finished ->
        val d = java.awt.FileDialog(windowRef, tr("Tabelle speichern"), java.awt.FileDialog.SAVE).apply { file = name; isVisible = true }
        d.files.firstOrNull()?.let { f -> finished(runCatching {
            // The dialog itself asks before overwriting, but only for the typed name. If we append the extension, we pick a free one.
            val target = if (f.extension.isNotEmpty()) f else generateSequence(0) { it + 1 }.map { File(f.path + (if (it == 0) "" else "-$it") + ".csv") }.first { !it.exists() }
            target.writeBytes(contents); target.name }) } },
        openAction = { finished -> val d = java.awt.FileDialog(windowRef, tr("Tabelle wählen"), java.awt.FileDialog.LOAD).apply { setFilenameFilter { _, n -> Regex(".*\\.(csv|tsv|txt)", RegexOption.IGNORE_CASE).matches(n) }; isVisible = true }
            d.files.firstOrNull()?.let { f -> finished(runCatching { if (f.length() > 50_000_000) throw java.io.IOException(tr("Die Datei ist zu groß.")); f.name to f.readBytes() }) } },
        toJpegBytes = ::jpeg, ocr = { d -> kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { ocr(d) } },
    pictureSources = listOf(tr("Datei wählen") to { finished ->
        val d = java.awt.FileDialog(windowRef, tr("Bild wählen"), java.awt.FileDialog.LOAD).apply { setFilenameFilter { _, n -> Regex(".*\\.(jpe?g|png|webp)", RegexOption.IGNORE_CASE).matches(n) }; isVisible = true }
        d.files.firstOrNull()?.let { finished(Picture(it.readBytes())) } }),
    syncAction = if (wifi == null) null else tr("Handy abgleichen") to { try { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { q.store.publish()
        try { PhoneSync(Adb()).synchronize(folder) } catch (e: PhoneSync.Failure) { if (e.nothingFound && wifi.pairings.isNotEmpty()) wifi.synchronize() else throw e } } }
        catch (e: Exception) { e.printStackTrace(); tr("Abgleich nicht fertig: {0}", e.message) } }) }

fun main(args: Array<String>) {
    Language.fromDevice(env("YASHELF_SPRACHE") ?: java.util.Locale.getDefault().language)
    when (args.firstOrNull()) {
        "--uebernehmen" -> {   // Import a Bookshelf export; existing books remain untouched
            val books = csv(args[1], args[2]); val s = store(); s.load()
            val new = s.createEntry(books); println("${books.size} gelesen, ${new.size} neu angelegt, ${s.publish() ?: "kein neues Paket"}")
        }
        "--pruefliste" -> File(args[3]).writeText(checklist(csv(args[1], args[2])))
        "--ergaenzen" -> { val q = source(); println(kotlinx.coroutines.runBlocking { q.enrich(q.library.all.map { it.id }) { a, b -> if (a % 11 == 0) println("$a von $b") } }.statusMessage); q.store.publish() }
        "--abgleichen" -> { val q = source(); println(kotlinx.coroutines.runBlocking { computer(q, null).syncAction?.second?.invoke() } ?: "nur im Betrieb") }
        "--textprobe" -> textProbe(source().library.items.map { it.description }.filter { it.length > 300 }.take(12), args.getOrNull(1)?.let(::File))
        "--texterkennen" -> args.drop(1).forEach { d -> println("## ${d.takeLast(22)} Güte je Lesart: ${READ_VARIANTS.map { a -> read(File(d).readBytes(), a).quality }}\n${ocr(File(d).readBytes())}\n") }
        "--spiegelprobe" -> glareProbe(File(args[1]), args.getOrNull(2)?.let(::File), source().library.items.first { it.description.length > 700 }.description)
        "--zusammenprobe" -> composeProbe(File(args[1]), args.drop(2).map(::File))
        "--fototest" -> PhotoTest(args[1], args[2].toInt(), File(args[3])).runServer()
        "--ganzprobe" -> fullProbe(File(args[1]), File(args[2]))
        "--rahmenprobe" -> frameProbe(File(args[1]), args.getOrNull(2) == "ja")
        "--sucherprobe" -> args.drop(1).forEach { viewfinderProbe(File(it)) }
        "--gewichte" -> weightSearch(File(args[1]), args.drop(3).map(::File), args[2].toInt())
        "--warum" -> for (a in args.drop(2)) { val b = javax.imageio.ImageIO.read(File(args[1], "$a.jpg")); val p = PixelImage(b.getRGB(0, 0, b.width, b.height, null, 0, b.width), b.width, b.height)
            val w = File(args[1], "wahr.tsv").readLines().map { it.split('\t') }.first { it[0].toInt() == a.toInt() }[1].split(' ').map { q -> q.split(',').let { Corner(it[0].toFloat(), it[1].toFloat()) } }
            val l = mutableListOf<Triple<Int, Float, String>>(); CornerSearch.locate(p, false, reveal = { e, t -> l += Triple(t.substringBefore(' ').toInt(), Tracking.distance(e, w), t) }); l.sortByDescending { it.first }
            println("## $a: ${l.size} Vierecke"); l.take(2).forEach { println("  beste   ${"%.3f".format(it.second)} ${it.third}") }; l.filter { it.second < .05f }.take(2).forEach { println("  richtig ${"%.3f".format(it.second)} ${it.third}") }
        }
        "--eckenprobe" -> cornerProbe(File(args[1]), args.getOrNull(2)?.let(::File))
        "--genreprobe" -> File(args[1]).listFiles { f -> f.name.endsWith(".dnb.xml") }!!.sorted().forEach { d ->   // Genre rules on stored responses
            BookData.parseMarc(d.readBytes(), d.name.take(13))?.first?.let { println("${it.title.take(34).padEnd(35)} ${it.genres.joinToString(", ").ifEmpty { "–" }}") } }
        "--marcprobe" -> File(args[1]).listFiles { f -> f.name.endsWith(".xml") }!!.sorted().forEach { d ->   // stored K10plus responses, ISBN in the file name
            val i = Regex("""97[89]\d{10}""").find(d.name)!!.value; val b = BookData.parseMarc(d.readBytes(), i, unionCatalog = true)?.first
            println("$i " + (b?.let { "${it[Books.LANGUAGE]} | ${it.title.take(50)} | ${it.authors.joinToString(", ")} | ${it.publisher.take(25)} | ${it.published} | ${it.pages} | ${it.seriesWithVolume}" } ?: "–")) }
        "--abzug" -> File(args[2]).writeText(dump(File(args[1])))
        "--bild" -> pictures(File(args[1]))
        else -> {
            setWindowClass(if (PRODUCTION) "yashelf" else "yashelf-entwicklung")
            lockExclusively(LOCAL_DIR); val atStart = systemDark(); val updates = if (PRODUCTION) UpdateOnComputer.ifSupported(SETTINGS, LOCAL_DIR, CACHE) else null
            File(LOCAL_DIR, "sprache").takeIf { it.isFile }?.readText()?.trim()?.ifEmpty { null }?.let(Language::choose)   // already for the questions before opening
            application {
                var folder by remember { mutableStateOf(DATA.takeIf { placeKnown() }) }; var asking by remember { mutableStateOf(updates != null && updates.searchFor == null) }
                var opened by remember { mutableStateOf<StoreSource?>(null) }
                Window({ runCatching { opened?.store?.publish() }.onFailure { it.printStackTrace() }; exitApplication() },
                    rememberWindowState(size = DpSize(900.dp, 900.dp)), title = if (PRODUCTION) "YAShelf" else "YAShelf (Entw.)", icon = remember { if (PRODUCTION) WindowIcon() else WindowIcon(androidx.compose.ui.graphics.Color(0xFFD9822B)) }) {
                    val place = remember { if (PRODUCTION) DataLocationOnComputer(window, { opened }) { folder = it } else null }
                    AppTheme(dark(atStart)) { if (folder == null || asking) { val withoutLocation = remember { folder == null }; FirstRun(if (withoutLocation) place else null, updates.takeIf { asking }, missing = withoutLocation && SETTINGS[DATA_FOLDER] != null, retry = { if (placeKnown()) folder = DATA }) { asking = false } }
                        else key(folder) { val q = remember { source().also { opened = it } }; val g = remember { computer(q, window, place, updates) }; CompositionLocalProvider(LocalDevice provides g) { YAShelfApp(q) } } }
                }
            }
        }
    }
}

private const val DATA_FOLDER = "datenordner"
/** Is it clear where the data lives? No on the very first start and when the configured folder is missing (drive not connected): then ask instead of starting empty. */
private fun placeKnown() = !PRODUCTION || env("YASHELF_DATEN") != null || if (SETTINGS[DATA_FOLDER] != null) File(DATA, "pakete").isDirectory else DataFolder.hasData(DATA)

private class DataLocationOnComputer(private val windowRef: java.awt.Frame?, private val opened: () -> StoreSource?, private val switched: (File) -> Unit) : DataLocation {
    override val folder get() = DATA.path
    override val isFixed = env("YASHELF_DATEN") != null
    override fun choose(atStart: String, finished: (String) -> Unit) { val w = javax.swing.JFileChooser(generateSequence(File(atStart)) { it.parentFile }.firstOrNull { it.isDirectory } ?: HOME)
        w.fileSelectionMode = javax.swing.JFileChooser.DIRECTORIES_ONLY; w.dialogTitle = tr("Ordner wählen"); if (w.showDialog(windowRef, tr("Ordner wählen")) == javax.swing.JFileChooser.APPROVE_OPTION) finished(w.selectedFile.path) }
    override fun checkNow(input: String) = runCatching { DataFolder.target(input, HOME).let { it.path to DataFolder.hasData(it) } }
    override suspend fun switchTo(input: String): String? = try { val target = DataFolder.target(input, HOME); val q = opened()
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { if (q == null) DataFolder.createEntry(target) else { q.store.publish(); DataFolder.copyData(DATA, target) } }
        SETTINGS.assign(DATA_FOLDER to target.path); DATA = target; switched(target); null } catch (e: java.io.IOException) { e.printStackTrace(); e.message ?: e.toString() }
}

private fun csv(file: String, additions: String) = Cleanup.enrich(BookshelfCsv.read(File(file).readText()), File(additions).readText())

/** Table for proofreading (Markdown). */
private fun checklist(books: List<Book>) = buildString {
    appendLine("# Prüfliste zur Übernahme aus Bookshelf\n\nSo würden die ${books.size} Bücher angelegt. Sortiert nach Autor, dann Reihe und Band.\nÄndern: in `uebernahme-ergaenzungen.tsv` (dort steht auch, was belegt und was nur angenommen ist).\n")
    appendLine("| Titel | Autor | Reihe · Band | Genres | gelesen |\n|---|---|---|---|---|")
    for (b in Listing.sortedItems(books, Books.BY_AUTHOR))
        appendLine("| ${b.title} | ${b.authors.joinToString(", ").ifEmpty { "**fehlt**" }} | ${b.seriesWithVolume} | ${b.genres.joinToString(", ").ifEmpty { "**fehlt**" }} | ${if (b.isRead) "ja" else ""} |")
}

/** Pages without a window as PNG, for checking: computer (900 × 900) and phone size (412 × 915 dp). */
private fun pictures(folder: File) {
    folder.mkdirs(); val q = source(); val b = Listing.sortedItems(q.library.items.filter { it.series.isNotEmpty() && it.description.isNotEmpty() }, Sorting.SERIES).firstOrNull()
    val photo = b?.let { File(DATA, "cover/${it.cover}") }?.takeIf { it.isFile }?.readBytes()
    val pages = listOfNotNull("liste" to Page.Listing, "stapel" to Page.BatchScanner, "ordnen" to Page.Organize, "laden" to Page.Shop, "fehlt" to Page.Missing, "ueber" to Page.About, "lizenz" to Page.License("FreeType.txt"), b?.let { "buch" to Page.Single(it.id) }, b?.let { "bearbeiten" to Page.Edit(it.id) },
        b?.let { "reihe" to Page.Group("Reihe", it.series, Filter(grouping = Field.SERIES to it.series)) }, photo?.let { "zuschneiden" to Page.Cropping(b.id, it) }, photo?.let { "textfoto" to Page.Single(b.id) })
    val text = File(folder, "text-hell auf dunkel.jpg").takeIf { it.isFile && !PRODUCTION && b != null }?.readBytes()
    val phone = Device(scanner = { m, _ -> androidx.compose.foundation.layout.Box(m) { Label("(Kamerabild)") } }, pictureSources = listOf("Foto aufnehmen" to {}, "Aus Galerie" to {}), toJpegBytes = ::jpeg)
    // "Check in store" with two scanned books: one owned and one not
    val load = Device(scanner = { m, report -> androidx.compose.foundation.layout.Box(m) { Label("(Kamerabild)") }
        androidx.compose.runtime.LaunchedEffect(Unit) { for (i in listOf("9783551551672", q.library.items.first { it.isbn.isNotEmpty() }.isbn)) repeat(3) { report(i) } } })
    for ((kind, width, pixelDensity) in listOf(Triple("rechner", 900, 1f), Triple("handy", 824, 2f))) for ((name, page) in pages) for (dark in listOf(false, true)) {
        if (dark && name != "liste") continue
        if (name == "textfoto") { if (text == null) continue; kotlinx.coroutines.runBlocking { q.setTextPhoto(b!!.id, text) } }
        val scene = ImageComposeScene(width, if (kind == "handy") 1830 else 900, Density(pixelDensity)) { AppTheme(dark) { CompositionLocalProvider(LocalDevice provides if (name == "laden") load else if (kind == "handy") phone else computer(q, null)) { YAShelfApp(q, page) } } }
        scene.render(); if (name == "textfoto" || name == "laden") repeat(8) { Thread.sleep(400); scene.render(it * 1_000_000L) } else Thread.sleep(400); scene.render(50_000_000); File(folder, "$kind-$name${if (dark) "-dunkel" else ""}.png").writeBytes(scene.render(100_000_000).encodeToData()!!.bytes); scene.close(); if (name == "textfoto") q.assign(b!!.id, mapOf(Field.TEXT_PHOTO to ""))
    }
}
