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
import de.gu471.yashelf.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import zxingcpp.BarcodeReader
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.Executors

/** Books on the phone. Packages and covers are in Android/data/…/files, where the computer picks them up via adb. */
class PhoneActivity : ComponentActivity() {
    private lateinit var source: StoreSource
    private lateinit var wifi: WifiOnPhone
    private var updates: UpdateOnPhone? = null; private var asking by mutableStateOf(false)
    /** Set = camera is open for a photo; receives the file of a single photo or the finished image made from four photos. */
    private var photoRequest by mutableStateOf<((File?, Picture?) -> Unit)?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); enableEdgeToEdge(); Language.fromDevice(java.util.Locale.getDefault().language)
        val externalDir = checkNotNull(getExternalFilesDir(null)) { "Speicher nicht verfügbar" }
        source = StoreSource(Store(File(filesDir, "lokal"), File(externalDir, "pakete"), "handy"), File(externalDir, "cover").apply { mkdirs() })
        wifi = WifiOnPhone(this, File(filesDir, "lokal"), linkedMapOf("cover" to File(externalDir, "cover"), "pakete" to File(externalDir, "pakete")), { source.store.publish() },
            { computer, inbound, outbound -> runOnUiThread { if (inbound > 0) source.reload(); android.widget.Toast.makeText(this, if (inbound + outbound == 0) tr("{0}: auf demselben Stand.", computer) else tr("Abgeglichen mit {0}: {1} Dateien erhalten, {2} gesendet.", computer, inbound, outbound), android.widget.Toast.LENGTH_LONG).show() } }) { m, recognized -> CameraView(m, recognized, qr = true) }
        updates = if (UpdateOnPhone.possible(this)) UpdateOnPhone(this, Settings(File(filesDir, "lokal/einstellungen.tsv"))) else null; asking = updates?.let { it.searchFor == null } ?: false
        setContent { AppTheme { Box(Modifier.fillMaxSize().background(LocalPalette.current.background).safeDrawingPadding()) { CompositionLocalProvider(LocalDevice provides phone()) { if (asking) FirstRun(null, updates) { asking = false } else YAShelfApp(source) }; photoRequest?.let { finished -> PhotoPage({ photoRequest = null }) { d, b -> photoRequest = null; finished(d, b) } } } } }
    }

    /** When leaving the app, store everything as a package so that the sync finds it. */
    override fun onStart() { super.onStart(); wifi.visible(true); val reveal = { i: android.content.Intent -> startActivity(i) }; Installation.reveal = reveal; Installation.opened?.let { Installation.opened = null; reveal(it) } }
    override fun onStop() { super.onStop(); wifi.visible(false); try { source.store.publish() } catch (e: Exception) { Log.e("yashelf", "Paket nicht geschrieben", e) }; Installation.reveal = null; if (!isChangingConfigurations) updates?.onLeave() }

    @Composable private fun phone(): Device {
        val uiScope = rememberCoroutineScope(); var target by remember { mutableStateOf<((Picture) -> Unit)?>(null) }
        fun read(uri: Uri) { val z = target ?: return; uiScope.launch { withContext(Dispatchers.IO) { runCatching { upright(uri) }.onFailure { Log.e("yashelf", "Bild nicht lesbar", it) }.getOrDefault(ByteArray(0)) }.let { d -> z(Picture(d)) } } }
        val choose = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(::read) }
        var pendingDeposit by remember { mutableStateOf<Pair<ByteArray, (Result<String>) -> Unit>?>(null) }
        val deposit = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri -> val (contents, finished) = pendingDeposit ?: return@rememberLauncherForActivityResult; pendingDeposit = null
            if (uri != null) uiScope.launch { finished(withContext(Dispatchers.IO) { runCatching { checkNotNull(contentResolver.openOutputStream(uri, "wt")).use { it.write(contents) }
                contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "CSV" }.onFailure { Log.e("yashelf", "CSV nicht geschrieben", it) } }) } }
        var isRead by remember { mutableStateOf<((Result<Pair<String, ByteArray>>) -> Unit)?>(null) }
        // Every app reports CSV with a different file type, so offer everything; the import says what is not a table
        val openAction = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> val finished = isRead ?: return@rememberLauncherForActivityResult; isRead = null
            if (uri != null) uiScope.launch { finished(withContext(Dispatchers.IO) { runCatching { val d = checkNotNull(contentResolver.openInputStream(uri)).use { it.readNBytes(50_000_001) }; if (d.size > 50_000_000) throw java.io.IOException(tr("Die Datei ist zu groß."))
                (contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "CSV") to d }.onFailure { Log.e("yashelf", "CSV nicht gelesen", it) } }) } }
        val vibration = remember { getSystemService(VibratorManager::class.java).defaultVibrator }
        return remember { Device(wifi = wifi, updates = updates, deposit = { name, contents, finished -> pendingDeposit = contents to finished; deposit.launch(name) }, openAction = { finished -> isRead = finished; openAction.launch(arrayOf("*/*")) },
            scanner = { m, recognized -> CameraView(m, recognized, torch = scanTorch) }, textCamera = if (TextReader.possible(this)) { m, rows -> CameraView(m, {}, rows, torch = scanTorch) } else null, torch = scanTorch.takeIf { packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH) },
            feedback = { new -> vibration.vibrate(if (new) VibrationEffect.createOneShot(80, 255) else VibrationEffect.createWaveform(longArrayOf(0, 120, 90, 160), -1)) },
            pictureSources = listOf(
                tr("Foto aufnehmen") to { z -> target = z; photoRequest = { d, b -> if (b != null) z(b) else if (d != null) read(Uri.fromFile(d)) } },
                tr("Aus Galerie") to { z -> target = z; choose.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }),
            toJpegBytes = { p -> jpeg(Bitmap.createBitmap(p.argb, p.width, p.height, Bitmap.Config.ARGB_8888), 85) },
            backHandler = { BackHandler(onBack = it) }) }
    }
}

internal fun jpeg(b: Bitmap, quality: Int) = ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()

/** Image scaled down and rotated according to how it was taken. */
private fun ComponentActivity.bitmap(uri: Uri, max: Int) = ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri)) { d, info, _ ->
    d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE; val longSide = maxOf(info.size.width, info.size.height)
    if (longSide > max) d.setTargetSize(info.size.width * max / longSide, info.size.height * max / longSide) }
private fun ComponentActivity.upright(uri: Uri): ByteArray = jpeg(bitmap(uri, 2400), 95)
/** Photo at the size of the viewfinder image, to compare sharpness. */
internal fun ComponentActivity.viewfinderSized(d: File): PixelImage { val b = bitmap(Uri.fromFile(d), 1300); val k = Bitmap.createScaledBitmap(b, 480, 640, true); return PixelImage(IntArray(480 * 640).also { k.getPixels(it, 0, 480, 0, 0, 480, 640) }, 480, 640) }
internal fun ComponentActivity.points(d: File): PixelImage = bitmap(Uri.fromFile(d), 3200).let { b -> PixelImage(IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }, b.width, b.height).also { b.recycle() } }

private val scanTorch = mutableStateOf(false)
@Composable private fun CameraView(modifier: Modifier, recognized: (String) -> Unit, rows: ((List<String>) -> Unit)? = null, qr: Boolean = false, torch: MutableState<Boolean>? = null) {
    val c = LocalContext.current as ComponentActivity; val report by rememberUpdatedState(recognized); val reportText by rememberUpdatedState(rows)
    var allowed by remember { mutableStateOf(ContextCompat.checkSelfPermission(c, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var camera by remember { mutableStateOf<Camera?>(null) }; LaunchedEffect(camera, torch?.value) { torch?.let { camera?.cameraControl?.enableTorch(it.value) } }
    // In the background the light goes off by itself; the button must not claim the opposite afterwards
    DisposableEffect(Unit) { val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) torch?.value = false }; c.lifecycle.addObserver(o); onDispose { c.lifecycle.removeObserver(o) } }
    val asking = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    LaunchedEffect(Unit) { if (!allowed) asking.launch(Manifest.permission.CAMERA) }
    if (!allowed || errorText != null) { Column(modifier, Arrangement.Center, Alignment.CenterHorizontally) {
        Label(errorText ?: tr("Zum Scannen braucht die App die Kamera.")); if (!allowed) Chip(tr("Kamera erlauben")) { asking.launch(Manifest.permission.CAMERA) } }; return }
    // COMPATIBLE: The default draws into its own layer, which Compose does not clip; the image then covered the buttons above it
    val previewView = remember { PreviewView(c).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE } }
    DisposableEffect(Unit) {
        c.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val worker = Executors.newSingleThreadExecutor(); val primary = ContextCompat.getMainExecutor(c); val future = ProcessCameraProvider.getInstance(c); var removed = false; var closeReader: (() -> Unit)? = null
        // EAN-13 only (or the pairing code); tryRotate reads books held sideways
        val barcodeReader = BarcodeReader(BarcodeReader.Options().apply { formats = setOf(if (qr) BarcodeReader.Format.QR_CODE else BarcodeReader.Format.EAN_13); tryRotate = true; tryHarder = true; tryInvert = false })
        future.addListener({ if (!removed) try {
            val picture = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
            val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setResolutionSelector(ResolutionSelector.Builder().setResolutionStrategy(ResolutionStrategy(if (rows == null) Size(1280, 720) else Size(1920, 1080), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build()).build()
            if (rows != null) { var text: TextReader? = null; var broken = false
                analysis.setAnalyzer(worker) { b -> b.use { i -> if (!broken) try { val t = text ?: TextReader(c).also { text = it; closeReader = it::shutdownReader }; val z = t.read(i); primary.execute { if (!removed) reportText?.invoke(z) } }
                    catch (e: Throwable) { if (e !is Exception && e !is LinkageError) throw e; Log.e("yashelf", "Textkamera", e); if (text == null) { broken = true; primary.execute { if (!removed) errorText = tr("Texterkennung startet nicht.") } } } } }
            } else analysis.setAnalyzer(worker) { b -> b.use { i -> try { barcodeReader.read(i).forEach { r -> r.text?.let { t -> primary.execute { if (!removed) report(t) } } } } catch (e: Exception) { Log.e("yashelf", "Barcode", e) } } }
            future.get().unbindAll(); camera = future.get().bindToLifecycle(c, CameraSelector.DEFAULT_BACK_CAMERA, picture, analysis)
        } catch (e: Exception) { Log.e("yashelf", "Kamera", e); errorText = tr("Kamera startet nicht: {0}", e.message) } }, primary)
        onDispose { removed = true; if (future.isDone) runCatching { future.get().unbindAll() }; worker.execute { closeReader?.invoke() }; worker.shutdown(); c.window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    AndroidView({ previewView }, modifier.clipToBounds())
}

/**
 * Photo of a front or back cover, without flash (which blows out glossy jackets). Four dots guide the camera to four positions
 * ([PhotoGuide]), the shutter fires by itself; the result is a straight image without reflections ([Composer]).
 * For the test app: with [photosOnlyDir] everything goes into this folder, nothing is processed, and [finished] gets null both times; [withTorch] = phone light on from the start (the default since the photo test showed: failures only without light).
 */
@Composable internal fun PhotoPage(cancel: () -> Unit, photosOnlyDir: File? = null, withTorch: Boolean = true, finished: (File?, Picture?) -> Unit) {
    val c = LocalContext.current as ComponentActivity; val f = LocalPalette.current; val primary = remember { ContextCompat.getMainExecutor(c) }; val uiScope = rememberCoroutineScope()
    var allowed by remember { mutableStateOf(ContextCompat.checkSelfPermission(c, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val guide = remember { PhotoGuide() }; val tracking = remember { Tracking() }; val photos = remember { mutableStateListOf<Pair<File, List<Corner>>>() }
    var hint by remember { mutableStateOf<String?>(null) }; var state by remember { mutableStateOf<PhotoGuide.Progress?>(null) }; var corners by remember { mutableStateOf<List<Corner>?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }; var torch by remember { mutableStateOf(withTorch) }; var camera by remember { mutableStateOf<Camera?>(null) }
    var capturing by remember { mutableStateOf(false) }; var computing by remember { mutableStateOf(false) }
    val recording = remember { photosOnlyDir?.let { Recording(it.apply { mkdirs() }) } ?: Recording.ifRequested(c) }
    val asking = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    val previewView = remember { PreviewView(c).apply { scaleType = PreviewView.ScaleType.FIT_CENTER; implementationMode = PreviewView.ImplementationMode.COMPATIBLE } }
    fun format() = ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
    val capture = remember { ImageCapture.Builder().setFlashMode(ImageCapture.FLASH_MODE_OFF).setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).setResolutionSelector(format().build()).build() }
    fun record(name: String, afterwards: (File) -> Unit) { capturing = true; val d = File(c.cacheDir, "fotos/$name.jpg").apply { parentFile!!.mkdirs() }
        capture.takePicture(ImageCapture.OutputFileOptions.Builder(d).build(), primary, object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(r: ImageCapture.OutputFileResults) { capturing = false; afterwards(d) }
            override fun onError(e: ImageCaptureException) { Log.e("yashelf", "Foto", e); capturing = false; errorText = tr("Foto fehlgeschlagen: {0}", e.message) } }) }
    fun composePhotos() { if (computing) return; computing = true; if (photosOnlyDir != null) { finished(null, null); return }; val listing = photos.toList(); val t = System.nanoTime()
        uiScope.launch { val b = withContext(Dispatchers.Default) { try { Composer.fromPhotos(listing.size, 2000) { i -> c.points(listing[i].first) to listing[i].second }?.let { r -> val p = r.picture; Picture(jpeg(Bitmap.createBitmap(p.argb, p.width, p.height, Bitmap.Config.ARGB_8888), 92), r.corners) } }
            catch (e: Exception) { Log.e("yashelf", "Zusammensetzen", e); null } catch (e: OutOfMemoryError) { Log.e("yashelf", "Zusammensetzen", e); null } }
            Log.i("yashelf", "Zusammengesetzt aus ${listing.size} Fotos: ${(System.nanoTime() - t) / 1_000_000} ms, ${b != null}")
            if (b != null) finished(null, b) else finished(listing[0].first, null) } }   // otherwise crop the first photo by hand
    BackHandler(onBack = cancel); LaunchedEffect(Unit) { if (!allowed) asking.launch(Manifest.permission.CAMERA) }
    LaunchedEffect(camera) { if (torch) camera?.cameraControl?.enableTorch(true) }
    if (allowed && !computing) DisposableEffect(Unit) {
        c.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val future = ProcessCameraProvider.getInstance(c); var removed = false; val worker = Executors.newSingleThreadExecutor(); var count = 0; val vibration = c.getSystemService(VibratorManager::class.java).defaultVibrator
        val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888).setOutputImageRotationEnabled(true)
            .setResolutionSelector(format().setResolutionStrategy(ResolutionStrategy(Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build()).build()
        analysis.setAnalyzer(worker) { b -> try { val t = System.nanoTime(); val p = b.use { viewfinderImage(it) }; val raw = CornerSearch.locate(p, exact = false); val s = PhotoGuide.sharpness(p); val nr = recording?.picture(p) { q -> jpeg(Bitmap.createBitmap(q.argb, q.width, q.height, Bitmap.Config.ARGB_8888), 85) }
            if (count++ % 15 == 0) Log.i("yashelf", "Sucher ${p.width}x${p.height}: ${(System.nanoTime() - t) / 1_000_000} ms, Buch ${if (raw == null) "nicht " else ""}gefunden, Schärfe ${s.toInt()}")
            primary.execute { if (!removed && !capturing && !computing) { val e = tracking.picture(raw); corners = e; val st = guide.picture(e, s, p.width.toFloat() / p.height); state = st; recording?.row(nr, e, s, st)
                if (st.trigger && e != null && raw != null) record("foto${photos.size}") { d -> capturing = true; uiScope.launch {
                    // Shaken while taking the shot? Then the photo doesn't count and the dot stays open
                    val bad = withContext(Dispatchers.Default) { runCatching { PhotoGuide.blurred(c.viewfinderSized(d), s) }.getOrDefault(false) }; capturing = false
                    if (bad) { hint = tr("Verwackelt, gleich noch einmal: ruhig halten."); Log.i("yashelf", "Foto verwackelt, Schärfe im Sucher ${s.toInt()}") }
                    else { hint = null; photos += d to e; recording?.photo(d, photos.size, e); guide.done += st.target!!; vibration.vibrate(VibrationEffect.createOneShot(60, 255)); if (photos.size == 4) composePhotos() } } } } }
        } catch (x: Exception) { Log.e("yashelf", "Sucher", x) } }
        future.addListener({ if (!removed) try { val picture = Preview.Builder().setResolutionSelector(format().build()).build().also { it.surfaceProvider = previewView.surfaceProvider }
            future.get().unbindAll(); camera = future.get().bindToLifecycle(c, CameraSelector.DEFAULT_BACK_CAMERA, picture, capture, analysis)
        } catch (e: Exception) { Log.e("yashelf", "Kamera", e); errorText = tr("Kamera startet nicht: {0}", e.message) } }, primary)
        onDispose { removed = true; if (future.isDone) runCatching { future.get().unbindAll() }; worker.shutdown(); c.window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    Column(Modifier.fillMaxSize().background(f.background).pointerInput(Unit) { detectTapGestures {} }.padding(16.dp), Arrangement.spacedBy(12.dp)) {
        Label(when { !allowed -> tr("Zum Fotografieren braucht die App die Kamera."); computing -> tr("Setzt {0} Fotos zusammen …", photos.size); capturing -> tr("Nimmt auf, ruhig halten …"); else -> errorText ?: hint ?: state?.hint ?: tr("Kamera startet …") },
            Modifier.heightIn(min = 48.dp), isBold = true, rows = 2)
        Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) { if (allowed && !computing) Box(Modifier.aspectRatio(3f / 4f)) {
            AndroidView({ previewView }, Modifier.fillMaxSize())
            Canvas(Modifier.fillMaxSize()) {
                fun o(e: Corner) = Offset(e.x * size.width, e.y * size.height)
                corners?.let { e -> for (i in 0..3) drawLine(f.accent, o(e[i]), o(e[(i + 1) % 4]), 3.dp.toPx())
                    for (i in 0..3) { val p = o(PhotoGuide.point(e, i)); val present = i in guide.done
                        drawCircle(if (present) Color(0xFF2E9E5B) else Color.White, (if (i == state?.target) 13 else 9).dp.toPx(), p); if (!present) drawCircle(f.accent, (if (i == state?.target) 13 else 9).dp.toPx(), p, style = Stroke(3.dp.toPx())) } }
                drawCircle(Color.Black, 23.dp.toPx(), center, style = Stroke(6.dp.toPx())); drawCircle(Color.White, 23.dp.toPx(), center, style = Stroke(3.dp.toPx()))
            } } }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Chip(tr("Abbrechen"), onTap = cancel)
            if (!allowed) Chip(tr("Kamera erlauben"), true) { asking.launch(Manifest.permission.CAMERA) } else if (!computing) {
                Chip(if (torch) tr("Licht aus") else tr("Licht an"), torch) { torch = !torch; camera?.cameraControl?.enableTorch(torch) }
                if (photos.size >= 2) Chip(tr("Reicht so"), true) { if (!capturing) composePhotos() } else if (photosOnlyDir == null) Chip(tr("Einzelfoto")) { if (!capturing && camera != null) record("einzeln") { d -> finished(d, null) } } }
        }
    }
}

/** Camera image (RGBA, already rotated upright) as pixels. */
private fun viewfinderImage(b: ImageProxy): PixelImage { val e = b.planes[0]; val bufferData = e.buffer.order(java.nio.ByteOrder.LITTLE_ENDIAN); val row = e.rowStride; val output = IntArray(b.width * b.height)
    for (y in 0 until b.height) for (x in 0 until b.width) { val v = bufferData.getInt(y * row + x * 4); output[y * b.width + x] = (255 shl 24) or ((v and 255) shl 16) or (v and 0xFF00) or (v shr 16 and 255) }
    return PixelImage(output, b.width, b.height) }

/** Debugging: if the file `debug-enabled` is in the app folder, viewfinder images, corners and photos go into `debug/`. Create and fetch via adb. */
private class Recording(private val folder: File) {
    private var count = 0; private val start = System.nanoTime(); private val listing = File(folder, "ablauf.tsv")
    /** Number of the image; only every tenth one is saved, otherwise recording slows down the viewfinder. null = limit reached. */
    fun picture(p: PixelImage, jpeg: (PixelImage) -> ByteArray): Int? { if (count >= 4000) return null; val n = count++; if (n % 10 == 0) File(folder, "%03d.jpg".format(n)).writeBytes(jpeg(p)); return n }
    fun row(nr: Int?, e: List<Corner>?, sharpness: Double, st: PhotoGuide.Progress) { if (nr != null) listing.appendText("$nr\t${(System.nanoTime() - start) / 1_000_000}\t${e?.joinToString(" ") { "${it.x},${it.y}" } ?: "-"}\t${sharpness.toInt()}\t${st.target}\t${st.trigger}\t${st.hint}\n") }
    /** Photo plus frame; `uiScope.tsv` would also contain the shots that were repeated because they were blurred by shaking. */
    fun photo(d: File, n: Int, e: List<Corner>) { d.copyTo(File(folder, "foto$n.jpg"), overwrite = true); File(folder, "fotos.tsv").appendText("$n\t${e.joinToString(" ") { "${it.x},${it.y}" }}\n") }
    companion object { fun ifRequested(c: ComponentActivity): Recording? { val f = c.getExternalFilesDir(null) ?: return null; if (!File(f, "debug-an").exists()) return null
        return Recording(File(f, "debug/${System.currentTimeMillis() / 1000}").apply { mkdirs() }) } }
}
