package de.gu471.yashelf.oberflaeche

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import de.gu471.yashelf.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Bilddatei, aufrecht. [ecken] = das Buch ist schon entzerrt und liegt dort; ringsum ist etwas Rand zum Nachziehen. */
class Bild(val daten: ByteArray, val ecken: List<Ecke>? = null)

/** Was das Gerät beisteuert. Leere Vorgaben: Funktion wird nicht angeboten. */
class Geraet(
    /** Kamerabild; ruft bei jedem erkannten Barcode auf (sehr oft). */
    val scanner: (@Composable (Modifier, (String) -> Unit) -> Unit)? = null,
    /** Kamerabild, das gedruckten Text liest; ruft je Bild mit den sicher gelesenen Zeilen auf. */
    val textkamera: (@Composable (Modifier, (List<String>) -> Unit) -> Unit)? = null,
    /** Handylicht beim Scannen, von Hand geschaltet; null = hat das Gerät nicht. */
    val licht: MutableState<Boolean>? = null,
    /** Spürbare Rückmeldung beim Scannen. */
    val rueckmeldung: (neu: Boolean) -> Unit = {},
    /** Wege zu einem Bild: Beschriftung und Aufruf; das Ergebnis ist ein aufrechtes Bild als Datei-Inhalt. */
    val bildwege: List<Pair<String, ((Bild) -> Unit) -> Unit>> = emptyList(),
    val alsJpeg: ((Punkte) -> ByteArray)? = null,
    /** Zurück-Taste des Handys. */
    val zurueckTaste: @Composable (() -> Unit) -> Unit = {},
    /** Text aus einem Bild lesen (nur Rechner); wirft IllegalStateException mit Meldung. */
    val texterkennung: (suspend (ByteArray) -> String)? = null,
    /** Abgleich vom Rechner aus: Beschriftung des Knopfs und Ablauf (Ergebnistext). */
    val abgleich: Pair<String, suspend () -> String>? = null,
    val wlan: WlanAbgleich? = null,
    /** Datei an einem selbst gewählten Ort ablegen: Namensvorschlag, Inhalt; danach Erfolg mit Name oder Fehlertext. Abbrechen meldet nichts. */
    val ablegen: ((String, ByteArray, (Result<String>) -> Unit) -> Unit)? = null,
    /** Datei wählen und lesen: Name und Inhalt. Abbrechen meldet nichts. */
    val oeffnen: (((Result<Pair<String, ByteArray>>) -> Unit) -> Unit)? = null,
    /** Wo die Daten liegen (nur Rechner im Betrieb). */
    val datenort: Datenort? = null,
    /** Nur bei fertigen Programmen. */
    val updates: Updates? = null,
)
val LocalGeraet = staticCompositionLocalOf { Geraet() }

internal data class Scanzeile(val lauf: Int, val nr: String, val schonDa: Boolean)

/** Ein Scan-Durchgang. Lebt länger als die Seite: Ein Buch zwischendurch zu öffnen verliert weder Liste noch laufende Suchen. */
internal class Scanlauf(art: Sammlung, wunsch: Boolean = false) {
    /** Wohin Neues kommt: auf die Wunschliste oder zum Bestand. */
    var wunsch by mutableStateOf(wunsch); val weg = mutableStateOf(Leseweg.STRICHCODE); var text by mutableStateOf(""); var meldung by mutableStateOf("")
    val stapel = Stapel(lesen = art::nummerLesen); val zeilen = mutableStateListOf<Scanzeile>(); val fehler = mutableStateMapOf<String, String>()
    val start = kotlin.time.TimeSource.Monotonic.markNow()
}

internal enum class Leseweg { STRICHCODE, GEDRUCKT, TIPPEN }

/** [was]: was mit dem Gescannten geschieht, steht über dem Bild. Strichcode oder, umgeschaltet, die gedruckte Nummer lesen; beides meldet Nummern an [erkannt]. [tippen]: dritter Weg statt der Kamera. */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun Nummernkamera(art: Sammlung, was: String, weg: MutableState<Leseweg> = remember { mutableStateOf(Leseweg.STRICHCODE) }, tippen: (@Composable () -> Unit)? = null, erkannt: (String) -> Unit) { val geraet = LocalGeraet.current; val m = Modifier.fillMaxWidth().height(260.dp)
    if (geraet.scanner == null) { tippen?.invoke(); return }
    val text = geraet.textkamera?.takeIf { art.nummerImText }
    if (weg.value != Leseweg.TIPPEN || tippen == null) Row(Modifier.fillMaxWidth().background(LocalFarben.current.akzent).padding(horizontal = 12.dp, vertical = 7.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Schrift(was, Modifier.weight(1f).testTag("kamera-was"), 14, true, LocalFarben.current.aufAkzent, 3); geraet.licht?.let { l -> Schild(if (l.value) tr("Licht aus") else tr("Licht an"), kennung = "kamera-licht") { l.value = !l.value } } }
    DisposableEffect(Unit) { onDispose { geraet.licht?.value = false } }   // beim nächsten Mal wieder aus
    if (weg.value == Leseweg.TIPPEN && tippen != null) tippen() else if (weg.value == Leseweg.GEDRUCKT && text != null) text(m) { z -> art.nummerAusText(z.joinToString("\n"))?.let(erkannt) } else geraet.scanner.invoke(m, erkannt)
    if (text != null || tippen != null) FlowRow(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { Schild(tr("Strichcode"), weg.value == Leseweg.STRICHCODE, "lesen-code") { weg.value = Leseweg.STRICHCODE }
        if (text != null) Schild(tr("Gedruckte {0}", art.nummer.name), weg.value == Leseweg.GEDRUCKT, "lesen-text") { weg.value = Leseweg.GEDRUCKT }
        if (tippen != null) Schild(tr("Eintippen"), weg.value == Leseweg.TIPPEN, "lesen-tippen") { weg.value = Leseweg.TIPPEN } }
}

/** Aufnehmen: scannen, gedruckte Nummer lesen oder eintippen, zum Bestand oder auf die Wunschliste. Kamera bleibt offen, kein Tippen je Buch. */
@Composable internal fun StapelSeite(lauf: Scanlauf, ablauf: kotlinx.coroutines.CoroutineScope, quelle: Quelle, zurueck: () -> Unit, ohneNummer: () -> Unit, oeffnen: (String) -> Unit) {
    val geraet = LocalGeraet.current; val f = LocalFarben.current; val art = quelle.sammlung; val stapel = lauf.stapel; val zeilen = lauf.zeilen; val fehler = lauf.fehler
    fun da(nr: String) = quelle.bestand.alle.any { art.nummer(it) == nr }
    fun aufnehmen(nr: String, neu: Boolean) { lauf.meldung = ""; val z = Scanzeile((zeilen.maxOfOrNull { it.lauf } ?: -1) + 1, nr, !neu); zeilen.add(0, z)
        if (neu) ablauf.launch { val e = quelle.anlegen(nr, lauf.wunsch); if (e.id == null && !da(nr)) { zeilen.remove(z); lauf.meldung = e.meldung } else if (e.id == null || e.doppelt || quelle.bestand.alle.none { art.nummer(it) == nr && it.titel.isNotEmpty() }) fehler[nr] = e.meldung } }
    fun getippt() { val t = lauf.text.trim(); if (t.isEmpty()) return; val nr = art.nummerLesen(t) ?: t; lauf.text = ""; aufnehmen(nr, !da(nr)) }
    Kopf(tr("{0} aufnehmen", art.mehrzahl), zurueck)
    Row(Modifier.padding(bottom = 10.dp), Arrangement.spacedBy(8.dp)) { Schild(tr("Habe ich"), !lauf.wunsch, "neu-da") { lauf.wunsch = false }; Schild(tr("Wunsch"), lauf.wunsch, "neu-wunsch") { lauf.wunsch = true } }
    Nummernkamera(art, if (lauf.wunsch) tr("Auf die Wunschliste setzen") else tr("{0} aufnehmen", art.mehrzahl), lauf.weg, { Column(Modifier.widthIn(max = 520.dp), Arrangement.spacedBy(10.dp)) { Schrift(art.texte.neuHinweis, farbe = f.leise)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Eingabezeile(lauf.text, art.texte.nummerBeispiel, "isbn", Modifier.weight(1f).onPreviewKeyEvent { if (it.key == Key.Enter && it.type == KeyEventType.KeyDown) { getippt(); true } else false }) { lauf.text = it }
            Schild(tr("Anlegen"), true, "anlegen") { getippt() } }
        if (art.werkFelder.isNotEmpty()) Schild(tr("Ohne {0}", art.nummer.name), kennung = "ohne-nummer", klick = ohneNummer) } }) { code ->
        stapel.gesehen(code, lauf.start.elapsedNow().inWholeMilliseconds, ::da)?.let { (nr, was) -> val neu = was == Stapel.Art.NEU; geraet.rueckmeldung(neu); aufnehmen(nr, neu) } }
    val neue = zeilen.count { !it.schonDa }
    Schrift(lauf.meldung.ifEmpty { if (zeilen.isNotEmpty()) tr("{0} neu, {1} schon vorhanden", neue, zeilen.size - neue) else if (geraet.scanner == null || lauf.weg.value == Leseweg.TIPPEN) "" else art.texte.scanHinweis },
        Modifier.padding(vertical = 12.dp).testTag("scanstand"), farbe = f.leise)
    // Neuestes steht oben; ohne das hielte die Liste an der bisherigen Stelle fest
    val stand = rememberLazyListState(); LaunchedEffect(zeilen.size) { if (zeilen.isNotEmpty()) stand.scrollToItem(0) }
    LazyColumn(Modifier.testTag("scanliste"), stand) { items(zeilen, { it.lauf }) { z ->
        val b = quelle.bestand.alle.firstOrNull { quelle.sammlung.nummer(it) == z.nr }
        Row(Modifier.fillMaxWidth().testTag("scan-${z.lauf}").clickable(enabled = b != null) { b?.let { oeffnen(it.id) } }.padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Cover(b?.cover.orEmpty(), b?.titel.orEmpty(), 34.dp)
            Column(Modifier.weight(1f)) {
                Schrift(b?.titel?.ifEmpty { null } ?: z.nr, fett = true, zeilen = 2)
                Schrift(if (z.schonDa) { if (b?.wunsch == true) tr("Steht auf deiner Wunschliste") else tr("Schon vorhanden") } else fehler[z.nr] ?: if (b?.titel.isNullOrEmpty()) tr("Wird gesucht …") else if (b?.wunsch == true) tr("Neu auf der Wunschliste") else tr("Neu"), gross = 13, farbe = if (z.schonDa) f.akzent else f.leise)
            }
        }
        Linie()
    } }
}

/** Ecken des Covers anfassen, dann wird das Bild gerade gezogen und zugeschnitten. */
@Composable internal fun Zuschneideseite(bild: ByteArray, text: Boolean, vorschlag: List<Ecke>?, abbrechen: () -> Unit, fertig: (ByteArray) -> Unit) {
    val geraet = LocalGeraet.current; val f = LocalFarben.current; val ablauf = rememberCoroutineScope()
    val b = remember(bild) { runCatching { bild.decodeToImageBitmap() }.getOrNull() }
    var ecken by remember(bild) { mutableStateOf(vorschlag ?: .06f.let { r -> listOf(Ecke(r, r), Ecke(1 - r, r), Ecke(1 - r, 1 - r), Ecke(r, 1 - r)) }) }
    var stand by remember(bild) { mutableStateOf(if (b == null || text) "" else if (vorschlag != null) tr("Automatisch zugeschnitten, bitte prüfen.") else tr("Sucht die Ecken …")) }; var zieht by remember { mutableStateOf<Int?>(null) }; var angefasst by remember(bild) { mutableStateOf(false) }
    // Vorschlag; wer schon zieht, behält seine Ecken. Beim Klappentext nicht: gesucht ist der Textblock, nicht der Buchrand
    if (!text && vorschlag == null) LaunchedEffect(b) { if (b != null) { val e = withContext(Dispatchers.Default) { val p = IntArray(b.width * b.height); b.readPixels(p); Eckensuche.finden(Punkte(p, b.width, b.height)) }
        if (!angefasst && e != null) ecken = e; stand = if (e == null) tr("Ecken nicht sicher erkannt.") else tr("Ecken vorgeschlagen, bitte prüfen.") } }
    var rechnet by remember { mutableStateOf(false) }; var fehler by remember { mutableStateOf<String?>(null) }
    Kopf(if (text) tr("Klappentext zuschneiden") else tr("Cover zuschneiden"), abbrechen) { if (b != null) Schild(if (rechnet) tr("Rechnet …") else tr("Übernehmen"), true, "uebernehmen") { if (!rechnet) { rechnet = true
        ablauf.launch { try { fertig(withContext(Dispatchers.Default) { val p = IntArray(b.width * b.height); b.readPixels(p); geraet.alsJpeg!!(Entzerren.geradeziehen(Punkte(p, b.width, b.height), ecken, if (text) 2400 else 1200)) }) }
            catch (e: IllegalArgumentException) { fehler = tr("Das geht so nicht: {0}", e.message) } finally { rechnet = false } } } } }
    if (b == null) { Schrift(tr("Dieses Bild lässt sich nicht lesen."), fett = true, farbe = f.akzent); return }
    Schrift(fehler ?: if (text && vorschlag != null) tr("Die ganze Rückseite ist ausgewählt, das genügt meist. Die vier Punkte lassen sich ziehen.") else if (text) tr("Die vier Punkte um den Textblock ziehen, ohne Bilder und Barcode.") else "$stand ${tr("Die vier Punkte lassen sich ziehen.")}".trim(), Modifier.padding(bottom = 12.dp), farbe = f.leise)
    BoxWithConstraints(Modifier.fillMaxSize().padding(bottom = 24.dp), Alignment.Center) {
        val faktor = minOf(maxWidth.value / b.width, maxHeight.value / b.height); val w = (b.width * faktor).dp; val h = (b.height * faktor).dp
        val d = LocalDensity.current; val pw = with(d) { w.toPx() }; val ph = with(d) { h.toPx() }; val griff = 44.dp; val halb = with(d) { griff.toPx() / 2 }
        Box(Modifier.size(w, h)) {
            Canvas(Modifier.fillMaxSize()) {
                drawImage(b, dstOffset = IntOffset.Zero, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.Medium)
                for (i in 0..3) { val a = ecken[i]; val z = ecken[(i + 1) % 4]; drawLine(f.akzent, Offset(a.x * size.width, a.y * size.height), Offset(z.x * size.width, z.y * size.height), 3.dp.toPx()) }
            }
            ecken.forEachIndexed { i, e -> Box(Modifier.offset { IntOffset((e.x * pw - halb).roundToInt(), (e.y * ph - halb).roundToInt()) }.size(griff).testTag("ecke-$i")
                .pointerInput(bild, pw, ph) { detectDragGestures({ zieht = i }, { zieht = null }, { zieht = null }) { c, zug -> c.consume(); angefasst = true; val alt = ecken[i]
                    ecken = ecken.toMutableList().also { it[i] = Ecke((alt.x + zug.x / pw).coerceIn(0f, 1f), (alt.y + zug.y / ph).coerceIn(0f, 1f)) } } }, Alignment.Center) {
                Box(Modifier.size(22.dp).background(f.akzent, CircleShape).border(2.dp, Color.White, CircleShape)) } }
            // Lupe: Der Finger verdeckt die Ecke; gezeigt wird sie dreifach vergrößert in der gegenüberliegenden oberen Ecke
            zieht?.let { i -> val e = ecken[i]; val gr = 130.dp
                Canvas(Modifier.align(if (e.x < .5f && e.y < .5f) Alignment.TopEnd else if (e.y < .5f) Alignment.TopStart else if (e.x < .5f) Alignment.TopEnd else Alignment.TopStart).size(gr).testTag("lupe").border(2.dp, f.akzent).clipToBounds()) {
                    drawRect(Color.Black); val m = 3f; val mitte = size.width / 2
                    drawImage(b, dstOffset = IntOffset((mitte - e.x * pw * m).roundToInt(), (mitte - e.y * ph * m).roundToInt()), dstSize = IntSize((pw * m).roundToInt(), (ph * m).roundToInt()))
                    for (n in listOf((i + 1) % 4, (i + 3) % 4)) { val z = ecken[n]; drawLine(f.akzent, Offset(mitte, mitte), Offset(mitte + (z.x - e.x) * pw * m, mitte + (z.y - e.y) * ph * m), 1.5.dp.toPx()) }
                } }
        }
    }
}
