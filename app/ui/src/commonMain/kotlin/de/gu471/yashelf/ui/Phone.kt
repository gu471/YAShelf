package de.gu471.yashelf.ui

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

/** Image file, upright. [corners] = the book is already rectified and lies there; there is a bit of margin all around for readjusting. */
class Picture(val data: ByteArray, val corners: List<Corner>? = null)

/** What the device contributes. Empty defaults: the function is not offered. */
class Device(
    /** Camera image; calls on every recognized barcode (very often). */
    val scanner: (@Composable (Modifier, (String) -> Unit) -> Unit)? = null,
    /** Camera image that reads printed text; calls for each image with the confidently read lines. */
    val textCamera: (@Composable (Modifier, (List<String>) -> Unit) -> Unit)? = null,
    /** Phone light while scanning, switched by hand; null = the device has none. */
    val torch: MutableState<Boolean>? = null,
    /** Haptic feedback while scanning. */
    val feedback: (new: Boolean) -> Unit = {},
    /** Ways to get an image: label and call; the result is an upright image as file content. */
    val pictureSources: List<Pair<String, ((Picture) -> Unit) -> Unit>> = emptyList(),
    val toJpegBytes: ((PixelImage) -> ByteArray)? = null,
    /** The phone's back button. */
    val backHandler: @Composable (() -> Unit) -> Unit = {},
    /** Read text from an image (computer only); throws IllegalStateException with a message. */
    val ocr: (suspend (ByteArray) -> String)? = null,
    /** Sync initiated from the computer: button label and procedure (result text). */
    val syncAction: Pair<String, suspend () -> String>? = null,
    val wifi: WifiSync? = null,
    /** Store a file at a location of your choice: suggested name, content; then success with the name or an error text. Cancelling reports nothing. */
    val deposit: ((String, ByteArray, (Result<String>) -> Unit) -> Unit)? = null,
    /** Choose and read a file: name and content. Cancelling reports nothing. */
    val openAction: (((Result<Pair<String, ByteArray>>) -> Unit) -> Unit)? = null,
    /** Where the data is (computer in production only). */
    val dataLocation: DataLocation? = null,
    /** Only for prebuilt programs. */
    val updates: Updates? = null,
)
val LocalDevice = staticCompositionLocalOf { Device() }

internal data class ScanRow(val job: Int, val nr: String, val alreadyThere: Boolean)

/** One scanning session. Lives longer than the page: opening a book in between loses neither the list nor the running searches. */
internal class ScanJob(kind: CollectionType, wish: Boolean = false) {
    /** Where new things go: onto the wishlist or into the owned items. */
    var wish by mutableStateOf(wish); val removed = mutableStateOf(ReadMethod.BARCODE); var text by mutableStateOf(""); var statusMessage by mutableStateOf("")
    val batchScanner = BatchScanner(read = kind::parseNumber); val rows = mutableStateListOf<ScanRow>(); val errorText = mutableStateMapOf<String, String>()
    val start = kotlin.time.TimeSource.Monotonic.markNow()
}

internal enum class ReadMethod { BARCODE, PRINTED, TYPING }

/** [what]: what happens to the scanned items, shown above the image. Read the barcode or, when switched, the printed number; both report numbers to [recognized]. [typing]: third way instead of the camera. */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun NumberCamera(kind: CollectionType, what: String, removed: MutableState<ReadMethod> = remember { mutableStateOf(ReadMethod.BARCODE) }, typing: (@Composable () -> Unit)? = null, recognized: (String) -> Unit) { val device = LocalDevice.current; val m = Modifier.fillMaxWidth().height(260.dp)
    if (device.scanner == null) { typing?.invoke(); return }
    val text = device.textCamera?.takeIf { kind.numberInText }
    if (removed.value != ReadMethod.TYPING || typing == null) Row(Modifier.fillMaxWidth().background(LocalPalette.current.accent).padding(horizontal = 12.dp, vertical = 7.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Label(what, Modifier.weight(1f).testTag("kamera-was"), 14, true, LocalPalette.current.onAccent, 3); device.torch?.let { l -> Chip(if (l.value) tr("Licht aus") else tr("Licht an"), key = "kamera-licht") { l.value = !l.value } } }
    DisposableEffect(Unit) { onDispose { device.torch?.value = false } }   // off again next time
    if (removed.value == ReadMethod.TYPING && typing != null) typing() else if (removed.value == ReadMethod.PRINTED && text != null) text(m) { z -> kind.numberFromText(z.joinToString("\n"))?.let(recognized) } else device.scanner.invoke(m, recognized)
    if (text != null || typing != null) FlowRow(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { Chip(tr("Strichcode"), removed.value == ReadMethod.BARCODE, "lesen-code") { removed.value = ReadMethod.BARCODE }
        if (text != null) Chip(tr("Gedruckte {0}", kind.number.name), removed.value == ReadMethod.PRINTED, "lesen-text") { removed.value = ReadMethod.PRINTED }
        if (typing != null) Chip(tr("Eintippen"), removed.value == ReadMethod.TYPING, "lesen-tippen") { removed.value = ReadMethod.TYPING } }
}

/** Add: scan, read the printed number or type it in, to the owned items or onto the wishlist. The camera stays open, no tapping per book. */
@Composable internal fun BatchPage(job: ScanJob, uiScope: kotlinx.coroutines.CoroutineScope, source: Source, back: () -> Unit, withoutNumber: () -> Unit, openAction: (String) -> Unit) {
    val device = LocalDevice.current; val f = LocalPalette.current; val kind = source.collection; val batchScanner = job.batchScanner; val rows = job.rows; val errorText = job.errorText
    fun present(nr: String) = source.library.all.any { kind.number(it) == nr }
    fun record(nr: String, new: Boolean) { job.statusMessage = ""; val z = ScanRow((rows.maxOfOrNull { it.job } ?: -1) + 1, nr, !new); rows.add(0, z)
        if (new) uiScope.launch { val e = source.createEntry(nr, job.wish); if (e.id == null && !present(nr)) { rows.remove(z); job.statusMessage = e.statusMessage } else if (e.id == null || e.duplicate || source.library.all.none { kind.number(it) == nr && it.title.isNotEmpty() }) errorText[nr] = e.statusMessage } }
    fun typed() { val t = job.text.trim(); if (t.isEmpty()) return; val nr = kind.parseNumber(t) ?: t; job.text = ""; record(nr, !present(nr)) }
    Header(tr("{0} aufnehmen", kind.plural), back)
    Row(Modifier.padding(bottom = 10.dp), Arrangement.spacedBy(8.dp)) { Chip(tr("Habe ich"), !job.wish, "neu-da") { job.wish = false }; Chip(tr("Wunsch"), job.wish, "neu-wunsch") { job.wish = true } }
    NumberCamera(kind, if (job.wish) tr("Auf die Wunschliste setzen") else tr("{0} aufnehmen", kind.plural), job.removed, { Column(Modifier.widthIn(max = 520.dp), Arrangement.spacedBy(10.dp)) { Label(kind.texts.newHint, tint = f.muted)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            InputLine(job.text, kind.texts.numberExample, "isbn", Modifier.weight(1f).onPreviewKeyEvent { if (it.key == Key.Enter && it.type == KeyEventType.KeyDown) { typed(); true } else false }) { job.text = it }
            Chip(tr("Anlegen"), true, "anlegen") { typed() } }
        if (kind.workFields.isNotEmpty()) Chip(tr("Ohne {0}", kind.number.name), key = "ohne-nummer", onTap = withoutNumber) } }) { code ->
        batchScanner.seen(code, job.start.elapsedNow().inWholeMilliseconds, ::present)?.let { (nr, what) -> val new = what == BatchScanner.Kind.NEW; device.feedback(new); record(nr, new) } }
    val newCount = rows.count { !it.alreadyThere }
    Label(job.statusMessage.ifEmpty { if (rows.isNotEmpty()) tr("{0} neu, {1} schon vorhanden", newCount, rows.size - newCount) else if (device.scanner == null || job.removed.value == ReadMethod.TYPING) "" else kind.texts.scanHintText },
        Modifier.padding(vertical = 12.dp).testTag("scanstand"), tint = f.muted)
    // Newest is at the top; without this the list would stay at the previous position
    val state = rememberLazyListState(); LaunchedEffect(rows.size) { if (rows.isNotEmpty()) state.scrollToItem(0) }
    LazyColumn(Modifier.testTag("scanliste"), state) { items(rows, { it.job }) { z ->
        val b = source.library.all.firstOrNull { source.collection.number(it) == z.nr }
        Row(Modifier.fillMaxWidth().testTag("scan-${z.job}").clickable(enabled = b != null) { b?.let { openAction(it.id) } }.padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Cover(b?.cover.orEmpty(), b?.title.orEmpty(), 34.dp)
            Column(Modifier.weight(1f)) {
                Label(b?.title?.ifEmpty { null } ?: z.nr, isBold = true, rows = 2)
                Label(if (z.alreadyThere) { if (b?.wish == true) tr("Steht auf deiner Wunschliste") else tr("Schon vorhanden") } else errorText[z.nr] ?: if (b?.title.isNullOrEmpty()) tr("Wird gesucht …") else if (b?.wish == true) tr("Neu auf der Wunschliste") else tr("Neu"), large = 13, tint = if (z.alreadyThere) f.accent else f.muted)
            }
        }
        EdgeLine()
    } }
}

/** Grab the corners of the cover, then the image is rectified and cropped. */
@Composable internal fun CropPage(picture: ByteArray, text: Boolean, suggestion: List<Corner>?, cancel: () -> Unit, finished: (ByteArray) -> Unit) {
    val device = LocalDevice.current; val f = LocalPalette.current; val uiScope = rememberCoroutineScope()
    val b = remember(picture) { runCatching { picture.decodeToImageBitmap() }.getOrNull() }
    var corners by remember(picture) { mutableStateOf(suggestion ?: .06f.let { r -> listOf(Corner(r, r), Corner(1 - r, r), Corner(1 - r, 1 - r), Corner(r, 1 - r)) }) }
    var state by remember(picture) { mutableStateOf(if (b == null || text) "" else if (suggestion != null) tr("Automatisch zugeschnitten, bitte prüfen.") else tr("Sucht die Ecken …")) }; var dragging by remember { mutableStateOf<Int?>(null) }; var touched by remember(picture) { mutableStateOf(false) }
    // Proposal; whoever is already dragging keeps their corners. Not for the blurb: what is wanted is the text block, not the book border
    if (!text && suggestion == null) LaunchedEffect(b) { if (b != null) { val e = withContext(Dispatchers.Default) { val p = IntArray(b.width * b.height); b.readPixels(p); CornerSearch.locate(PixelImage(p, b.width, b.height)) }
        if (!touched && e != null) corners = e; state = if (e == null) tr("Ecken nicht sicher erkannt.") else tr("Ecken vorgeschlagen, bitte prüfen.") } }
    var computing by remember { mutableStateOf(false) }; var errorText by remember { mutableStateOf<String?>(null) }
    Header(if (text) tr("Klappentext zuschneiden") else tr("Cover zuschneiden"), cancel) { if (b != null) Chip(if (computing) tr("Rechnet …") else tr("Übernehmen"), true, "uebernehmen") { if (!computing) { computing = true
        uiScope.launch { try { finished(withContext(Dispatchers.Default) { val p = IntArray(b.width * b.height); b.readPixels(p); device.toJpegBytes!!(Dewarp.straighten(PixelImage(p, b.width, b.height), corners, if (text) 2400 else 1200)) }) }
            catch (e: IllegalArgumentException) { errorText = tr("Das geht so nicht: {0}", e.message) } finally { computing = false } } } } }
    if (b == null) { Label(tr("Dieses Bild lässt sich nicht lesen."), isBold = true, tint = f.accent); return }
    Label(errorText ?: if (text && suggestion != null) tr("Die ganze Rückseite ist ausgewählt, das genügt meist. Die vier Punkte lassen sich ziehen.") else if (text) tr("Die vier Punkte um den Textblock ziehen, ohne Bilder und Barcode.") else "$state ${tr("Die vier Punkte lassen sich ziehen.")}".trim(), Modifier.padding(bottom = 12.dp), tint = f.muted)
    BoxWithConstraints(Modifier.fillMaxSize().padding(bottom = 24.dp), Alignment.Center) {
        val factor = minOf(maxWidth.value / b.width, maxHeight.value / b.height); val w = (b.width * factor).dp; val h = (b.height * factor).dp
        val d = LocalDensity.current; val pw = with(d) { w.toPx() }; val ph = with(d) { h.toPx() }; val handleSize = 44.dp; val half = with(d) { handleSize.toPx() / 2 }
        Box(Modifier.size(w, h)) {
            Canvas(Modifier.fillMaxSize()) {
                drawImage(b, dstOffset = IntOffset.Zero, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.Medium)
                for (i in 0..3) { val a = corners[i]; val z = corners[(i + 1) % 4]; drawLine(f.accent, Offset(a.x * size.width, a.y * size.height), Offset(z.x * size.width, z.y * size.height), 3.dp.toPx()) }
            }
            corners.forEachIndexed { i, e -> Box(Modifier.offset { IntOffset((e.x * pw - half).roundToInt(), (e.y * ph - half).roundToInt()) }.size(handleSize).testTag("ecke-$i")
                .pointerInput(picture, pw, ph) { detectDragGestures({ dragging = i }, { dragging = null }, { dragging = null }) { c, dragDelta -> c.consume(); touched = true; val old = corners[i]
                    corners = corners.toMutableList().also { it[i] = Corner((old.x + dragDelta.x / pw).coerceIn(0f, 1f), (old.y + dragDelta.y / ph).coerceIn(0f, 1f)) } } }, Alignment.Center) {
                Box(Modifier.size(22.dp).background(f.accent, CircleShape).border(2.dp, Color.White, CircleShape)) } }
            // Magnifier: the finger covers the corner; it is shown three times enlarged in the opposite top corner
            dragging?.let { i -> val e = corners[i]; val gr = 130.dp
                Canvas(Modifier.align(if (e.x < .5f && e.y < .5f) Alignment.TopEnd else if (e.y < .5f) Alignment.TopStart else if (e.x < .5f) Alignment.TopEnd else Alignment.TopStart).size(gr).testTag("lupe").border(2.dp, f.accent).clipToBounds()) {
                    drawRect(Color.Black); val m = 3f; val centerCrop = size.width / 2
                    drawImage(b, dstOffset = IntOffset((centerCrop - e.x * pw * m).roundToInt(), (centerCrop - e.y * ph * m).roundToInt()), dstSize = IntSize((pw * m).roundToInt(), (ph * m).roundToInt()))
                    for (n in listOf((i + 1) % 4, (i + 3) % 4)) { val z = corners[n]; drawLine(f.accent, Offset(centerCrop, centerCrop), Offset(centerCrop + (z.x - e.x) * pw * m, centerCrop + (z.y - e.y) * ph * m), 1.5.dp.toPx()) }
                } }
        }
    }
}
