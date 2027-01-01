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
import de.gu471.yashelf.sammlung.buecher.*
import de.gu471.yashelf.oberflaeche.*
import java.io.File
import kotlin.system.exitProcess

private val HOME = File(System.getProperty("user.home"))
/** Anpassen ohne Quelltext: Umgebungsvariablen, siehe README. */
private fun umgebung(name: String) = System.getenv(name)?.takeIf { it.isNotBlank() }
private val CACHE = umgebung("YASHELF_CACHE")?.let(::File) ?: File(HOME, ".cache/yashelf")

private val BETRIEB = System.getProperty("yashelf.betrieb") == "ja"

/** Betrieb = echte Daten (nur mit -Dyashelf.betrieb=ja), sonst Entwicklung mit eigenen Daten im Cache-Ordner. */
private fun speicher(): Speicher {
    alleinSperren(LOKAL)
    return Speicher(LOKAL, File(DATEN, "pakete"), GERAET)
}

private var sperre: java.nio.channels.FileLock? = null   // festhalten, sonst gibt die Speicherbereinigung sie frei

/** Zwei offene Fenster würden dieselben laufenden Nummern vergeben und Eingaben verlieren → das zweite beendet sich (Code 3). */
private fun alleinSperren(lokal: File) {
    if (sperre != null) return
    lokal.mkdirs()
    sperre = java.io.RandomAccessFile(File(lokal, "sperre"), "rw").channel.tryLock()
    if (sperre == null) { System.err.println("YAShelf läuft schon."); exitProcess(3) }
}

/** Fensterklasse passend zu StartupWMClass im Menüeintrag, damit Leiste und Symbol zusammengehören. */
private fun fensterklasseSetzen(name: String) {
    runCatching {
        val tk = java.awt.Toolkit.getDefaultToolkit()
        tk.javaClass.getDeclaredField("awtAppClassName").apply { isAccessible = true }.set(tk, name)
    }.onFailure { System.err.println("[fenster] Fensterklasse nicht gesetzt: $it") }
}

/** Pakete und Cover. Darf in einem Ordner liegen, den ein anderes Programm zwischen Rechnern abgleicht. */
private val EINSTELLUNGEN by lazy { Einstellungen(File(HOME, ".local/share/yashelf/lokal/einstellungen.tsv")) }
/** Reihenfolge: Umgebungsvariable, in der App gewählt, Vorgabe. */
private var DATEN = if (BETRIEB) umgebung("YASHELF_DATEN")?.let(::File) ?: EINSTELLUNGEN[DATENORDNER]?.let(::File) ?: File(HOME, ".local/share/yashelf/daten") else File(CACHE, "entwicklung")
/** Gehört nur diesem Rechner: Tagebuch, Schlüssel für das WLAN. */
private val LOKAL = if (BETRIEB) File(HOME, ".local/share/yashelf/lokal") else File(DATEN, "lokal")
private val GERAET by lazy { Speicher.geraetename(umgebung("YASHELF_GERAET") ?: File("/etc/hostname").readText()) }
private fun quelle() = if (BETRIEB && EINSTELLUNGEN[DATENORDNER] != null && !ortBekannt()) error("Datenordner fehlt: $DATEN") else SpeicherQuelle(speicher(), File(DATEN, "cover"))

private fun jpeg(p: Punkte): ByteArray {
    val b = java.awt.image.BufferedImage(p.breite, p.hoehe, java.awt.image.BufferedImage.TYPE_INT_RGB).apply { setRGB(0, 0, p.breite, p.hoehe, p.argb, 0, p.breite) }
    val s = javax.imageio.ImageIO.getImageWritersByFormatName("jpg").next(); val aus = java.io.ByteArrayOutputStream()
    javax.imageio.ImageIO.createImageOutputStream(aus).use { o -> s.output = o
        s.write(null, javax.imageio.IIOImage(b, null, null), s.defaultWriteParam.apply { compressionMode = javax.imageio.ImageWriteParam.MODE_EXPLICIT; compressionQuality = .85f }) }
    s.dispose(); return aus.toByteArray()
}

/** Abgleich nur im Betrieb: Auf dem Handy liegen echte Daten, die nie mit den Testdaten zusammenkommen dürfen. */
private fun rechner(q: SpeicherQuelle, fenster: java.awt.Frame?, ort: Datenort? = null, updates: Updates? = null): Geraet { val ordner = linkedMapOf("cover" to File(DATEN, "cover"), "pakete" to File(DATEN, "pakete")); val wlan = if (BETRIEB) WlanAmRechner(LOKAL, ordner, GERAET) else null
    return Geraet(wlan = wlan, datenort = ort, updates = updates, ablegen = { name, inhalt, fertig ->
        val d = java.awt.FileDialog(fenster, tr("Tabelle speichern"), java.awt.FileDialog.SAVE).apply { file = name; isVisible = true }
        d.files.firstOrNull()?.let { f -> fertig(runCatching {
            // Nach dem Überschreiben fragt der Dialog selbst, aber nur für den eingetippten Namen. Hängen wir die Endung an, nehmen wir einen freien.
            val ziel = if (f.extension.isNotEmpty()) f else generateSequence(0) { it + 1 }.map { File(f.path + (if (it == 0) "" else "-$it") + ".csv") }.first { !it.exists() }
            ziel.writeBytes(inhalt); ziel.name }) } },
        oeffnen = { fertig -> val d = java.awt.FileDialog(fenster, tr("Tabelle wählen"), java.awt.FileDialog.LOAD).apply { setFilenameFilter { _, n -> Regex(".*\\.(csv|tsv|txt)", RegexOption.IGNORE_CASE).matches(n) }; isVisible = true }
            d.files.firstOrNull()?.let { f -> fertig(runCatching { if (f.length() > 50_000_000) throw java.io.IOException(tr("Die Datei ist zu groß.")); f.name to f.readBytes() }) } },
        alsJpeg = ::jpeg, texterkennung = { d -> kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { texterkennung(d) } },
    bildwege = listOf(tr("Datei wählen") to { fertig ->
        val d = java.awt.FileDialog(fenster, tr("Bild wählen"), java.awt.FileDialog.LOAD).apply { setFilenameFilter { _, n -> Regex(".*\\.(jpe?g|png|webp)", RegexOption.IGNORE_CASE).matches(n) }; isVisible = true }
        d.files.firstOrNull()?.let { fertig(Bild(it.readBytes())) } }),
    abgleich = if (wlan == null) null else tr("Handy abgleichen") to { try { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { q.speicher.veroeffentlichen()
        try { HandyAbgleich(Adb()).abgleichen(ordner) } catch (e: HandyAbgleich.Fehler) { if (e.keins && wlan.kopplungen.isNotEmpty()) wlan.abgleichen() else throw e } } }
        catch (e: Exception) { e.printStackTrace(); tr("Abgleich nicht fertig: {0}", e.message) } }) }

fun main(args: Array<String>) {
    Sprache.vomGeraet(umgebung("YASHELF_SPRACHE") ?: java.util.Locale.getDefault().language)
    when (args.firstOrNull()) {
        "--uebernehmen" -> {   // Bookshelf-Export einlesen; vorhandene Bücher bleiben unberührt
            val buecher = csv(args[1], args[2]); val s = speicher(); s.laden()
            val neu = s.anlegen(buecher); println("${buecher.size} gelesen, ${neu.size} neu angelegt, ${s.veroeffentlichen() ?: "kein neues Paket"}")
        }
        "--pruefliste" -> File(args[3]).writeText(pruefliste(csv(args[1], args[2])))
        "--ergaenzen" -> { val q = quelle(); println(kotlinx.coroutines.runBlocking { q.ergaenzen(q.bestand.alle.map { it.id }) { a, b -> if (a % 11 == 0) println("$a von $b") } }.meldung); q.speicher.veroeffentlichen() }
        "--abgleichen" -> { val q = quelle(); println(kotlinx.coroutines.runBlocking { rechner(q, null).abgleich?.second?.invoke() } ?: "nur im Betrieb") }
        "--textprobe" -> textprobe(quelle().bestand.eintraege.map { it.beschreibung }.filter { it.length > 300 }.take(12), args.getOrNull(1)?.let(::File))
        "--texterkennen" -> args.drop(1).forEach { d -> println("## ${d.takeLast(22)} Güte je Lesart: ${LESARTEN.map { a -> lesen(File(d).readBytes(), a).guete }}\n${texterkennung(File(d).readBytes())}\n") }
        "--spiegelprobe" -> spiegelprobe(File(args[1]), args.getOrNull(2)?.let(::File), quelle().bestand.eintraege.first { it.beschreibung.length > 700 }.beschreibung)
        "--zusammenprobe" -> zusammenprobe(File(args[1]), args.drop(2).map(::File))
        "--fototest" -> Fototest(args[1], args[2].toInt(), File(args[3])).laufen()
        "--ganzprobe" -> ganzprobe(File(args[1]), File(args[2]))
        "--rahmenprobe" -> rahmenprobe(File(args[1]), args.getOrNull(2) == "ja")
        "--sucherprobe" -> args.drop(1).forEach { sucherprobe(File(it)) }
        "--gewichte" -> gewichtsuche(File(args[1]), args.drop(3).map(::File), args[2].toInt())
        "--warum" -> for (a in args.drop(2)) { val b = javax.imageio.ImageIO.read(File(args[1], "$a.jpg")); val p = Punkte(b.getRGB(0, 0, b.width, b.height, null, 0, b.width), b.width, b.height)
            val w = File(args[1], "wahr.tsv").readLines().map { it.split('\t') }.first { it[0].toInt() == a.toInt() }[1].split(' ').map { q -> q.split(',').let { Ecke(it[0].toFloat(), it[1].toFloat()) } }
            val l = mutableListOf<Triple<Int, Float, String>>(); Eckensuche.finden(p, false, zeigen = { e, t -> l += Triple(t.substringBefore(' ').toInt(), Verfolgung.abstand(e, w), t) }); l.sortByDescending { it.first }
            println("## $a: ${l.size} Vierecke"); l.take(2).forEach { println("  beste   ${"%.3f".format(it.second)} ${it.third}") }; l.filter { it.second < .05f }.take(2).forEach { println("  richtig ${"%.3f".format(it.second)} ${it.third}") }
        }
        "--eckenprobe" -> eckenprobe(File(args[1]), args.getOrNull(2)?.let(::File))
        "--genreprobe" -> File(args[1]).listFiles { f -> f.name.endsWith(".dnb.xml") }!!.sorted().forEach { d ->   // Genre-Regeln an gespeicherten Antworten
            Buchdaten.marcLesen(d.readBytes(), d.name.take(13))?.first?.let { println("${it.titel.take(34).padEnd(35)} ${it.genres.joinToString(", ").ifEmpty { "–" }}") } }
        "--marcprobe" -> File(args[1]).listFiles { f -> f.name.endsWith(".xml") }!!.sorted().forEach { d ->   // gespeicherte K10plus-Antworten, ISBN im Dateinamen
            val i = Regex("""97[89]\d{10}""").find(d.name)!!.value; val b = Buchdaten.marcLesen(d.readBytes(), i, verbund = true)?.first
            println("$i " + (b?.let { "${it[Buecher.SPRACHE]} | ${it.titel.take(50)} | ${it.autoren.joinToString(", ")} | ${it.verlag.take(25)} | ${it.erschienen} | ${it.seiten} | ${it.reiheMitBand}" } ?: "–")) }
        "--abzug" -> File(args[2]).writeText(abzug(File(args[1])))
        "--bild" -> bilder(File(args[1]))
        else -> {
            fensterklasseSetzen(if (BETRIEB) "yashelf" else "yashelf-entwicklung")
            alleinSperren(LOKAL); val anfang = systemDunkel(); val updates = if (BETRIEB) UpdateAmRechner.falls(EINSTELLUNGEN, LOKAL, CACHE) else null
            File(LOKAL, "sprache").takeIf { it.isFile }?.readText()?.trim()?.ifEmpty { null }?.let(Sprache::waehlen)   // schon für die Fragen vor dem Öffnen
            application {
                var ordner by remember { mutableStateOf(DATEN.takeIf { ortBekannt() }) }; var fragen by remember { mutableStateOf(updates != null && updates.suchen == null) }
                var offen by remember { mutableStateOf<SpeicherQuelle?>(null) }
                Window({ runCatching { offen?.speicher?.veroeffentlichen() }.onFailure { it.printStackTrace() }; exitApplication() },
                    rememberWindowState(size = DpSize(900.dp, 900.dp)), title = if (BETRIEB) "YAShelf" else "YAShelf (Entw.)", icon = remember { if (BETRIEB) Fenstersymbol() else Fenstersymbol(androidx.compose.ui.graphics.Color(0xFFD9822B)) }) {
                    val ort = remember { if (BETRIEB) DatenortAmRechner(window, { offen }) { ordner = it } else null }
                    Thema(dunkel(anfang)) { if (ordner == null || fragen) { val ohneOrt = remember { ordner == null }; Erststart(if (ohneOrt) ort else null, updates.takeIf { fragen }, fehlt = ohneOrt && EINSTELLUNGEN[DATENORDNER] != null, nochmal = { if (ortBekannt()) ordner = DATEN }) { fragen = false } }
                        else key(ordner) { val q = remember { quelle().also { offen = it } }; val g = remember { rechner(q, window, ort, updates) }; CompositionLocalProvider(LocalGeraet provides g) { YAShelfApp(q) } } }
                }
            }
        }
    }
}

private const val DATENORDNER = "datenordner"
/** Ist klar, wo die Daten liegen? Nein beim allerersten Start und wenn der eingestellte Ordner fehlt (Laufwerk nicht angeschlossen): dann fragen statt leer anzufangen. */
private fun ortBekannt() = !BETRIEB || umgebung("YASHELF_DATEN") != null || if (EINSTELLUNGEN[DATENORDNER] != null) File(DATEN, "pakete").isDirectory else Datenordner.hatDaten(DATEN)

private class DatenortAmRechner(private val fenster: java.awt.Frame?, private val offen: () -> SpeicherQuelle?, private val gewechselt: (File) -> Unit) : Datenort {
    override val ordner get() = DATEN.path
    override val fest = umgebung("YASHELF_DATEN") != null
    override fun waehlen(anfang: String, fertig: (String) -> Unit) { val w = javax.swing.JFileChooser(generateSequence(File(anfang)) { it.parentFile }.firstOrNull { it.isDirectory } ?: HOME)
        w.fileSelectionMode = javax.swing.JFileChooser.DIRECTORIES_ONLY; w.dialogTitle = tr("Ordner wählen"); if (w.showDialog(fenster, tr("Ordner wählen")) == javax.swing.JFileChooser.APPROVE_OPTION) fertig(w.selectedFile.path) }
    override fun pruefen(eingabe: String) = runCatching { Datenordner.ziel(eingabe, HOME).let { it.path to Datenordner.hatDaten(it) } }
    override suspend fun wechseln(eingabe: String): String? = try { val ziel = Datenordner.ziel(eingabe, HOME); val q = offen()
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { if (q == null) Datenordner.anlegen(ziel) else { q.speicher.veroeffentlichen(); Datenordner.kopieren(DATEN, ziel) } }
        EINSTELLUNGEN.setzen(DATENORDNER to ziel.path); DATEN = ziel; gewechselt(ziel); null } catch (e: java.io.IOException) { e.printStackTrace(); e.message ?: e.toString() }
}

private fun csv(datei: String, ergaenzungen: String) = Bereinigung.ergaenzen(BookshelfCsv.lesen(File(datei).readText()), File(ergaenzungen).readText())

/** Tabelle zum Gegenlesen (Markdown). */
private fun pruefliste(buecher: List<Buch>) = buildString {
    appendLine("# Prüfliste zur Übernahme aus Bookshelf\n\nSo würden die ${buecher.size} Bücher angelegt. Sortiert nach Autor, dann Reihe und Band.\nÄndern: in `uebernahme-ergaenzungen.tsv` (dort steht auch, was belegt und was nur angenommen ist).\n")
    appendLine("| Titel | Autor | Reihe · Band | Genres | gelesen |\n|---|---|---|---|---|")
    for (b in Liste.sortiert(buecher, Buecher.NACH_AUTOR))
        appendLine("| ${b.titel} | ${b.autoren.joinToString(", ").ifEmpty { "**fehlt**" }} | ${b.reiheMitBand} | ${b.genres.joinToString(", ").ifEmpty { "**fehlt**" }} | ${if (b.gelesen) "ja" else ""} |")
}

/** Seiten ohne Fenster als PNG, zum Prüfen: Rechner (900 × 900) und Handygröße (412 × 915 dp). */
private fun bilder(ordner: File) {
    ordner.mkdirs(); val q = quelle(); val b = Liste.sortiert(q.bestand.eintraege.filter { it.reihe.isNotEmpty() && it.beschreibung.isNotEmpty() }, Sortierung.REIHE).firstOrNull()
    val foto = b?.let { File(DATEN, "cover/${it.cover}") }?.takeIf { it.isFile }?.readBytes()
    val seiten = listOfNotNull("liste" to Seite.Liste, "stapel" to Seite.Stapel, "ordnen" to Seite.Ordnen, "laden" to Seite.Laden, "fehlt" to Seite.Fehlt, "ueber" to Seite.Ueber, "lizenz" to Seite.Lizenz("FreeType.txt"), b?.let { "buch" to Seite.Einzeln(it.id) }, b?.let { "bearbeiten" to Seite.Bearbeiten(it.id) },
        b?.let { "reihe" to Seite.Gruppe("Reihe", it.reihe, Filter(gruppe = Feld.REIHE to it.reihe)) }, foto?.let { "zuschneiden" to Seite.Zuschneiden(b.id, it) }, foto?.let { "textfoto" to Seite.Einzeln(b.id) })
    val text = File(ordner, "text-hell auf dunkel.jpg").takeIf { it.isFile && !BETRIEB && b != null }?.readBytes()
    val handy = Geraet(scanner = { m, _ -> androidx.compose.foundation.layout.Box(m) { Schrift("(Kamerabild)") } }, bildwege = listOf("Foto aufnehmen" to {}, "Aus Galerie" to {}), alsJpeg = ::jpeg)
    // „Im Laden prüfen“ mit zwei gescannten Büchern: eigenes und fremdes
    val laden = Geraet(scanner = { m, melden -> androidx.compose.foundation.layout.Box(m) { Schrift("(Kamerabild)") }
        androidx.compose.runtime.LaunchedEffect(Unit) { for (i in listOf("9783551551672", q.bestand.eintraege.first { it.isbn.isNotEmpty() }.isbn)) repeat(3) { melden(i) } } })
    for ((art, breite, dichte) in listOf(Triple("rechner", 900, 1f), Triple("handy", 824, 2f))) for ((name, seite) in seiten) for (dunkel in listOf(false, true)) {
        if (dunkel && name != "liste") continue
        if (name == "textfoto") { if (text == null) continue; kotlinx.coroutines.runBlocking { q.textfotoSetzen(b!!.id, text) } }
        val szene = ImageComposeScene(breite, if (art == "handy") 1830 else 900, Density(dichte)) { Thema(dunkel) { CompositionLocalProvider(LocalGeraet provides if (name == "laden") laden else if (art == "handy") handy else rechner(q, null)) { YAShelfApp(q, seite) } } }
        szene.render(); if (name == "textfoto" || name == "laden") repeat(8) { Thread.sleep(400); szene.render(it * 1_000_000L) } else Thread.sleep(400); szene.render(50_000_000); File(ordner, "$art-$name${if (dunkel) "-dunkel" else ""}.png").writeBytes(szene.render(100_000_000).encodeToData()!!.bytes); szene.close(); if (name == "textfoto") q.setzen(b!!.id, mapOf(Feld.TEXTFOTO to ""))
    }
}
