package de.gu471.yashelf

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Bundle
import android.os.VibrationEffect
import android.os.VibratorManager
import android.util.Log
import android.util.Size
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Camera
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import de.gu471.yashelf.oberflaeche.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import zxingcpp.BarcodeReader
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.Executors

/** Bücher auf dem Handy. Pakete und Cover liegen in Android/data/…/files, dort holt sie der Rechner per adb ab. */
class HandyActivity : ComponentActivity() {
    private lateinit var quelle: SpeicherQuelle
    private lateinit var wlan: WlanAmHandy
    private var updates: UpdateAmHandy? = null; private var fragen by mutableStateOf(false)
    /** Gesetzt = Kamera für ein Foto ist offen; bekommt die Datei eines einzelnen Fotos oder das fertige Bild aus vier Fotos. */
    private var fotoAn by mutableStateOf<((File?, Bild?) -> Unit)?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); enableEdgeToEdge(); Sprache.vomGeraet(java.util.Locale.getDefault().language)
        val aussen = checkNotNull(getExternalFilesDir(null)) { "Speicher nicht verfügbar" }
        quelle = SpeicherQuelle(Speicher(File(filesDir, "lokal"), File(aussen, "pakete"), "handy"), File(aussen, "cover").apply { mkdirs() })
        wlan = WlanAmHandy(this, File(filesDir, "lokal"), linkedMapOf("cover" to File(aussen, "cover"), "pakete" to File(aussen, "pakete")), { quelle.speicher.veroeffentlichen() },
            { rechner, her, hin -> runOnUiThread { if (her > 0) quelle.neuLaden(); android.widget.Toast.makeText(this, if (her + hin == 0) tr("{0}: auf demselben Stand.", rechner) else tr("Abgeglichen mit {0}: {1} Dateien erhalten, {2} gesendet.", rechner, her, hin), android.widget.Toast.LENGTH_LONG).show() } }) { m, erkannt -> Kamera(m, erkannt, qr = true) }
        updates = if (UpdateAmHandy.moeglich(this)) UpdateAmHandy(this, Einstellungen(File(filesDir, "lokal/einstellungen.tsv"))) else null; fragen = updates?.let { it.suchen == null } ?: false
        setContent { Thema { Box(Modifier.fillMaxSize().background(LocalFarben.current.grund).safeDrawingPadding()) { CompositionLocalProvider(LocalGeraet provides handy()) { if (fragen) Erststart(null, updates) { fragen = false } else YAShelfApp(quelle) }; fotoAn?.let { fertig -> Fotoseite({ fotoAn = null }) { d, b -> fotoAn = null; fertig(d, b) } } } } }
    }

    /** Beim Verlassen der App alles als Paket ablegen, damit der Abgleich es findet. */
    override fun onStart() { super.onStart(); wlan.sichtbar(true); val zeigen = { i: android.content.Intent -> startActivity(i) }; Installation.zeigen = zeigen; Installation.offen?.let { Installation.offen = null; zeigen(it) } }
    override fun onStop() { super.onStop(); wlan.sichtbar(false); try { quelle.speicher.veroeffentlichen() } catch (e: Exception) { Log.e("yashelf", "Paket nicht geschrieben", e) }; Installation.zeigen = null; if (!isChangingConfigurations) updates?.beimVerlassen() }

    @Composable private fun handy(): Geraet {
        val ablauf = rememberCoroutineScope(); var ziel by remember { mutableStateOf<((Bild) -> Unit)?>(null) }
        fun lesen(uri: Uri) { val z = ziel ?: return; ablauf.launch { withContext(Dispatchers.IO) { runCatching { aufrecht(uri) }.onFailure { Log.e("yashelf", "Bild nicht lesbar", it) }.getOrDefault(ByteArray(0)) }.let { d -> z(Bild(d)) } } }
        val waehlen = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(::lesen) }
        var abzulegen by remember { mutableStateOf<Pair<ByteArray, (Result<String>) -> Unit>?>(null) }
        val ablegen = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri -> val (inhalt, fertig) = abzulegen ?: return@rememberLauncherForActivityResult; abzulegen = null
            if (uri != null) ablauf.launch { fertig(withContext(Dispatchers.IO) { runCatching { checkNotNull(contentResolver.openOutputStream(uri, "wt")).use { it.write(inhalt) }
                contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "CSV" }.onFailure { Log.e("yashelf", "CSV nicht geschrieben", it) } }) } }
        var gelesen by remember { mutableStateOf<((Result<Pair<String, ByteArray>>) -> Unit)?>(null) }
        // Jede App meldet CSV mit einem anderen Dateityp, deshalb alles zur Wahl stellen; was keine Tabelle ist, sagt der Import
        val oeffnen = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> val fertig = gelesen ?: return@rememberLauncherForActivityResult; gelesen = null
            if (uri != null) ablauf.launch { fertig(withContext(Dispatchers.IO) { runCatching { val d = checkNotNull(contentResolver.openInputStream(uri)).use { it.readNBytes(50_000_001) }; if (d.size > 50_000_000) throw java.io.IOException(tr("Die Datei ist zu groß."))
                (contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "CSV") to d }.onFailure { Log.e("yashelf", "CSV nicht gelesen", it) } }) } }
        val vibration = remember { getSystemService(VibratorManager::class.java).defaultVibrator }
        return remember { Geraet(wlan = wlan, updates = updates, ablegen = { name, inhalt, fertig -> abzulegen = inhalt to fertig; ablegen.launch(name) }, oeffnen = { fertig -> gelesen = fertig; oeffnen.launch(arrayOf("*/*")) },
            scanner = { m, erkannt -> Kamera(m, erkannt, licht = scanlicht) }, textkamera = if (Textleser.moeglich(this)) { m, zeilen -> Kamera(m, {}, zeilen, licht = scanlicht) } else null, licht = scanlicht.takeIf { packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH) },
            rueckmeldung = { neu -> vibration.vibrate(if (neu) VibrationEffect.createOneShot(80, 255) else VibrationEffect.createWaveform(longArrayOf(0, 120, 90, 160), -1)) },
            bildwege = listOf(
                tr("Foto aufnehmen") to { z -> ziel = z; fotoAn = { d, b -> if (b != null) z(b) else if (d != null) lesen(Uri.fromFile(d)) } },
                tr("Aus Galerie") to { z -> ziel = z; waehlen.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }),
            alsJpeg = { p -> jpeg(Bitmap.createBitmap(p.argb, p.breite, p.hoehe, Bitmap.Config.ARGB_8888), 85) },
            zurueckTaste = { BackHandler(onBack = it) }) }
    }
}

internal fun jpeg(b: Bitmap, guete: Int) = ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, guete, it) }.toByteArray()

/** Bild verkleinert und nach Aufnahmelage gedreht. */
private fun ComponentActivity.bitmap(uri: Uri, max: Int) = ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri)) { d, info, _ ->
    d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE; val lang = maxOf(info.size.width, info.size.height)
    if (lang > max) d.setTargetSize(info.size.width * max / lang, info.size.height * max / lang) }
private fun ComponentActivity.aufrecht(uri: Uri): ByteArray = jpeg(bitmap(uri, 2400), 95)
/** Foto in der Größe des Sucherbilds, um die Schärfe zu vergleichen. */
internal fun ComponentActivity.sucherklein(d: File): Punkte { val b = bitmap(Uri.fromFile(d), 1300); val k = Bitmap.createScaledBitmap(b, 480, 640, true); return Punkte(IntArray(480 * 640).also { k.getPixels(it, 0, 480, 0, 0, 480, 640) }, 480, 640) }
internal fun ComponentActivity.punkte(d: File): Punkte = bitmap(Uri.fromFile(d), 3200).let { b -> Punkte(IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }, b.width, b.height).also { b.recycle() } }

private val scanlicht = mutableStateOf(false)
@Composable private fun Kamera(modifier: Modifier, erkannt: (String) -> Unit, zeilen: ((List<String>) -> Unit)? = null, qr: Boolean = false, licht: MutableState<Boolean>? = null) {
    val c = LocalContext.current as ComponentActivity; val melden by rememberUpdatedState(erkannt); val textMelden by rememberUpdatedState(zeilen)
    var erlaubt by remember { mutableStateOf(ContextCompat.checkSelfPermission(c, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var fehler by remember { mutableStateOf<String?>(null) }
    var kamera by remember { mutableStateOf<Camera?>(null) }; LaunchedEffect(kamera, licht?.value) { licht?.let { kamera?.cameraControl?.enableTorch(it.value) } }
    // Im Hintergrund geht das Licht von selbst aus; der Knopf soll danach nicht das Gegenteil behaupten
    DisposableEffect(Unit) { val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) licht?.value = false }; c.lifecycle.addObserver(o); onDispose { c.lifecycle.removeObserver(o) } }
    val fragen = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { erlaubt = it }
    LaunchedEffect(Unit) { if (!erlaubt) fragen.launch(Manifest.permission.CAMERA) }
    if (!erlaubt || fehler != null) { Column(modifier, Arrangement.Center, Alignment.CenterHorizontally) {
        Schrift(fehler ?: tr("Zum Scannen braucht die App die Kamera.")); if (!erlaubt) Schild(tr("Kamera erlauben")) { fragen.launch(Manifest.permission.CAMERA) } }; return }
    // COMPATIBLE: Die Vorgabe zeichnet in eine eigene Ebene, die Compose nicht abschneidet; das Bild verdeckte dann die Knöpfe darüber
    val vorschau = remember { PreviewView(c).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE } }
    DisposableEffect(Unit) {
        c.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val faden = Executors.newSingleThreadExecutor(); val haupt = ContextCompat.getMainExecutor(c); val zukunft = ProcessCameraProvider.getInstance(c); var weg = false; var leserZu: (() -> Unit)? = null
        // Nur EAN-13 (oder der Koppelcode); quer gehaltene Bücher liest tryRotate
        val leser = BarcodeReader(BarcodeReader.Options().apply { formats = setOf(if (qr) BarcodeReader.Format.QR_CODE else BarcodeReader.Format.EAN_13); tryRotate = true; tryHarder = true; tryInvert = false })
        zukunft.addListener({ if (!weg) try {
            val bild = Preview.Builder().build().also { it.surfaceProvider = vorschau.surfaceProvider }
            val analyse = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setResolutionSelector(ResolutionSelector.Builder().setResolutionStrategy(ResolutionStrategy(if (zeilen == null) Size(1280, 720) else Size(1920, 1080), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build()).build()
            if (zeilen != null) { var text: Textleser? = null; var kaputt = false
                analyse.setAnalyzer(faden) { b -> b.use { i -> if (!kaputt) try { val t = text ?: Textleser(c).also { text = it; leserZu = it::schliessen }; val z = t.lesen(i); haupt.execute { if (!weg) textMelden?.invoke(z) } }
                    catch (e: Throwable) { if (e !is Exception && e !is LinkageError) throw e; Log.e("yashelf", "Textkamera", e); if (text == null) { kaputt = true; haupt.execute { if (!weg) fehler = tr("Texterkennung startet nicht.") } } } } }
            } else analyse.setAnalyzer(faden) { b -> b.use { i -> try { leser.read(i).forEach { r -> r.text?.let { t -> haupt.execute { if (!weg) melden(t) } } } } catch (e: Exception) { Log.e("yashelf", "Barcode", e) } } }
            zukunft.get().unbindAll(); kamera = zukunft.get().bindToLifecycle(c, CameraSelector.DEFAULT_BACK_CAMERA, bild, analyse)
        } catch (e: Exception) { Log.e("yashelf", "Kamera", e); fehler = tr("Kamera startet nicht: {0}", e.message) } }, haupt)
        onDispose { weg = true; if (zukunft.isDone) runCatching { zukunft.get().unbindAll() }; faden.execute { leserZu?.invoke() }; faden.shutdown(); c.window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    AndroidView({ vorschau }, modifier.clipToBounds())
}

/**
 * Foto eines Covers oder einer Rückseite, ohne Blitz (der überstrahlt glänzende Umschläge). Vier Punkte führen die Kamera an vier Stellen
 * ([Fotofuehrung]), ausgelöst wird von selbst; daraus entsteht ein gerades Bild ohne Spiegelungen ([Zusammensetzen]).
 * Für die Test-App: Mit [nurFotos] landet alles in diesem Ordner, gerechnet wird nicht, und [fertig] bekommt beide Male null; [mitLicht] = Handylicht von Anfang an (Vorgabe, seit der Fototest zeigte: Fehlschläge nur ohne Licht).
 */
@Composable internal fun Fotoseite(abbrechen: () -> Unit, nurFotos: File? = null, mitLicht: Boolean = true, fertig: (File?, Bild?) -> Unit) {
    val c = LocalContext.current as ComponentActivity; val f = LocalFarben.current; val haupt = remember { ContextCompat.getMainExecutor(c) }; val ablauf = rememberCoroutineScope()
    var erlaubt by remember { mutableStateOf(ContextCompat.checkSelfPermission(c, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val fuehrung = remember { Fotofuehrung() }; val verfolgung = remember { Verfolgung() }; val fotos = remember { mutableStateListOf<Pair<File, List<Ecke>>>() }
    var hinweis by remember { mutableStateOf<String?>(null) }; var stand by remember { mutableStateOf<Fotofuehrung.Stand?>(null) }; var ecken by remember { mutableStateOf<List<Ecke>?>(null) }
    var fehler by remember { mutableStateOf<String?>(null) }; var licht by remember { mutableStateOf(mitLicht) }; var kamera by remember { mutableStateOf<Camera?>(null) }
    var nimmtAuf by remember { mutableStateOf(false) }; var rechnet by remember { mutableStateOf(false) }
    val aufzeichnung = remember { nurFotos?.let { Aufzeichnung(it.apply { mkdirs() }) } ?: Aufzeichnung.wennGewuenscht(c) }
    val fragen = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { erlaubt = it }
    val vorschau = remember { PreviewView(c).apply { scaleType = PreviewView.ScaleType.FIT_CENTER; implementationMode = PreviewView.ImplementationMode.COMPATIBLE } }
    fun format() = ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
    val aufnahme = remember { ImageCapture.Builder().setFlashMode(ImageCapture.FLASH_MODE_OFF).setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).setResolutionSelector(format().build()).build() }
    fun aufnehmen(name: String, danach: (File) -> Unit) { nimmtAuf = true; val d = File(c.cacheDir, "fotos/$name.jpg").apply { parentFile!!.mkdirs() }
        aufnahme.takePicture(ImageCapture.OutputFileOptions.Builder(d).build(), haupt, object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(r: ImageCapture.OutputFileResults) { nimmtAuf = false; danach(d) }
            override fun onError(e: ImageCaptureException) { Log.e("yashelf", "Foto", e); nimmtAuf = false; fehler = tr("Foto fehlgeschlagen: {0}", e.message) } }) }
    fun zusammensetzen() { if (rechnet) return; rechnet = true; if (nurFotos != null) { fertig(null, null); return }; val liste = fotos.toList(); val t = System.nanoTime()
        ablauf.launch { val b = withContext(Dispatchers.Default) { try { Zusammensetzen.ausFotos(liste.size, 2000) { i -> c.punkte(liste[i].first) to liste[i].second }?.let { r -> val p = r.bild; Bild(jpeg(Bitmap.createBitmap(p.argb, p.breite, p.hoehe, Bitmap.Config.ARGB_8888), 92), r.ecken) } }
            catch (e: Exception) { Log.e("yashelf", "Zusammensetzen", e); null } catch (e: OutOfMemoryError) { Log.e("yashelf", "Zusammensetzen", e); null } }
            Log.i("yashelf", "Zusammengesetzt aus ${liste.size} Fotos: ${(System.nanoTime() - t) / 1_000_000} ms, ${b != null}")
            if (b != null) fertig(null, b) else fertig(liste[0].first, null) } }   // sonst das erste Foto von Hand zuschneiden
    BackHandler(onBack = abbrechen); LaunchedEffect(Unit) { if (!erlaubt) fragen.launch(Manifest.permission.CAMERA) }
    LaunchedEffect(kamera) { if (licht) kamera?.cameraControl?.enableTorch(true) }
    if (erlaubt && !rechnet) DisposableEffect(Unit) {
        c.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val zukunft = ProcessCameraProvider.getInstance(c); var weg = false; val faden = Executors.newSingleThreadExecutor(); var zahl = 0; val vibration = c.getSystemService(VibratorManager::class.java).defaultVibrator
        val analyse = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888).setOutputImageRotationEnabled(true)
            .setResolutionSelector(format().setResolutionStrategy(ResolutionStrategy(Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build()).build()
        analyse.setAnalyzer(faden) { b -> try { val t = System.nanoTime(); val p = b.use { sucherbild(it) }; val roh = Eckensuche.finden(p, genau = false); val s = Fotofuehrung.schaerfe(p); val nr = aufzeichnung?.bild(p) { q -> jpeg(Bitmap.createBitmap(q.argb, q.breite, q.hoehe, Bitmap.Config.ARGB_8888), 85) }
            if (zahl++ % 15 == 0) Log.i("yashelf", "Sucher ${p.breite}x${p.hoehe}: ${(System.nanoTime() - t) / 1_000_000} ms, Buch ${if (roh == null) "nicht " else ""}gefunden, Schärfe ${s.toInt()}")
            haupt.execute { if (!weg && !nimmtAuf && !rechnet) { val e = verfolgung.bild(roh); ecken = e; val st = fuehrung.bild(e, s, p.breite.toFloat() / p.hoehe); stand = st; aufzeichnung?.zeile(nr, e, s, st)
                if (st.ausloesen && e != null && roh != null) aufnehmen("foto${fotos.size}") { d -> nimmtAuf = true; ablauf.launch {
                    // Beim Auslösen gewackelt? Dann zählt das Foto nicht und der Punkt bleibt offen
                    val schlecht = withContext(Dispatchers.Default) { runCatching { Fotofuehrung.verwackelt(c.sucherklein(d), s) }.getOrDefault(false) }; nimmtAuf = false
                    if (schlecht) { hinweis = tr("Verwackelt, gleich noch einmal: ruhig halten."); Log.i("yashelf", "Foto verwackelt, Schärfe im Sucher ${s.toInt()}") }
                    else { hinweis = null; fotos += d to e; aufzeichnung?.foto(d, fotos.size, e); fuehrung.erledigt += st.ziel!!; vibration.vibrate(VibrationEffect.createOneShot(60, 255)); if (fotos.size == 4) zusammensetzen() } } } } }
        } catch (x: Exception) { Log.e("yashelf", "Sucher", x) } }
        zukunft.addListener({ if (!weg) try { val bild = Preview.Builder().setResolutionSelector(format().build()).build().also { it.surfaceProvider = vorschau.surfaceProvider }
            zukunft.get().unbindAll(); kamera = zukunft.get().bindToLifecycle(c, CameraSelector.DEFAULT_BACK_CAMERA, bild, aufnahme, analyse)
        } catch (e: Exception) { Log.e("yashelf", "Kamera", e); fehler = tr("Kamera startet nicht: {0}", e.message) } }, haupt)
        onDispose { weg = true; if (zukunft.isDone) runCatching { zukunft.get().unbindAll() }; faden.shutdown(); c.window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    Column(Modifier.fillMaxSize().background(f.grund).pointerInput(Unit) { detectTapGestures {} }.padding(16.dp), Arrangement.spacedBy(12.dp)) {
        Schrift(when { !erlaubt -> tr("Zum Fotografieren braucht die App die Kamera."); rechnet -> tr("Setzt {0} Fotos zusammen …", fotos.size); nimmtAuf -> tr("Nimmt auf, ruhig halten …"); else -> fehler ?: hinweis ?: stand?.hinweis ?: tr("Kamera startet …") },
            Modifier.heightIn(min = 48.dp), fett = true, zeilen = 2)
        Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) { if (erlaubt && !rechnet) Box(Modifier.aspectRatio(3f / 4f)) {
            AndroidView({ vorschau }, Modifier.fillMaxSize())
            Canvas(Modifier.fillMaxSize()) {
                fun o(e: Ecke) = Offset(e.x * size.width, e.y * size.height)
                ecken?.let { e -> for (i in 0..3) drawLine(f.akzent, o(e[i]), o(e[(i + 1) % 4]), 3.dp.toPx())
                    for (i in 0..3) { val p = o(Fotofuehrung.punkt(e, i)); val da = i in fuehrung.erledigt
                        drawCircle(if (da) Color(0xFF2E9E5B) else Color.White, (if (i == stand?.ziel) 13 else 9).dp.toPx(), p); if (!da) drawCircle(f.akzent, (if (i == stand?.ziel) 13 else 9).dp.toPx(), p, style = Stroke(3.dp.toPx())) } }
                drawCircle(Color.Black, 23.dp.toPx(), center, style = Stroke(6.dp.toPx())); drawCircle(Color.White, 23.dp.toPx(), center, style = Stroke(3.dp.toPx()))
            } } }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Schild(tr("Abbrechen"), klick = abbrechen)
            if (!erlaubt) Schild(tr("Kamera erlauben"), true) { fragen.launch(Manifest.permission.CAMERA) } else if (!rechnet) {
                Schild(if (licht) tr("Licht aus") else tr("Licht an"), licht) { licht = !licht; kamera?.cameraControl?.enableTorch(licht) }
                if (fotos.size >= 2) Schild(tr("Reicht so"), true) { if (!nimmtAuf) zusammensetzen() } else if (nurFotos == null) Schild(tr("Einzelfoto")) { if (!nimmtAuf && kamera != null) aufnehmen("einzeln") { d -> fertig(d, null) } } }
        }
    }
}

/** Kamerabild (RGBA, schon aufrecht gedreht) als Punkte. */
private fun sucherbild(b: ImageProxy): Punkte { val e = b.planes[0]; val puffer = e.buffer.order(java.nio.ByteOrder.LITTLE_ENDIAN); val zeile = e.rowStride; val aus = IntArray(b.width * b.height)
    for (y in 0 until b.height) for (x in 0 until b.width) { val v = puffer.getInt(y * zeile + x * 4); aus[y * b.width + x] = (255 shl 24) or ((v and 255) shl 16) or (v and 0xFF00) or (v shr 16 and 255) }
    return Punkte(aus, b.width, b.height) }

/** Fehlersuche: Liegt die Datei `debug-an` im App-Ordner, landen Sucherbilder, Ecken und Fotos in `debug/`. Anlegen und Abholen per adb. */
private class Aufzeichnung(private val ordner: File) {
    private var zahl = 0; private val start = System.nanoTime(); private val liste = File(ordner, "ablauf.tsv")
    /** Nummer des Bilds; gespeichert wird nur jedes zehnte, sonst bremst die Aufzeichnung den Sucher. null = Grenze erreicht. */
    fun bild(p: Punkte, jpeg: (Punkte) -> ByteArray): Int? { if (zahl >= 4000) return null; val n = zahl++; if (n % 10 == 0) File(ordner, "%03d.jpg".format(n)).writeBytes(jpeg(p)); return n }
    fun zeile(nr: Int?, e: List<Ecke>?, schaerfe: Double, st: Fotofuehrung.Stand) { if (nr != null) liste.appendText("$nr\t${(System.nanoTime() - start) / 1_000_000}\t${e?.joinToString(" ") { "${it.x},${it.y}" } ?: "-"}\t${schaerfe.toInt()}\t${st.ziel}\t${st.ausloesen}\t${st.hinweis}\n") }
    /** Foto samt Rahmen; in `ablauf.tsv` stünden auch die Auslösungen, die als verwackelt wiederholt wurden. */
    fun foto(d: File, n: Int, e: List<Ecke>) { d.copyTo(File(ordner, "foto$n.jpg"), overwrite = true); File(ordner, "fotos.tsv").appendText("$n\t${e.joinToString(" ") { "${it.x},${it.y}" }}\n") }
    companion object { fun wennGewuenscht(c: ComponentActivity): Aufzeichnung? { val f = c.getExternalFilesDir(null) ?: return null; if (!File(f, "debug-an").exists()) return null
        return Aufzeichnung(File(f, "debug/${System.currentTimeMillis() / 1000}").apply { mkdirs() }) } }
}
