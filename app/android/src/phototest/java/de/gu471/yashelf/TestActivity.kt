package de.gu471.yashelf

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.VibrationEffect
import android.os.VibratorManager
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.decodeToImageBitmap
import androidx.compose.ui.unit.dp
import de.gu471.yashelf.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Test app: choose a book, "Start", four photos, next book. Processing happens on the computer (../phototest); that script passes in its address when opening the app. */
class TestActivity : ComponentActivity() {
    private class Job(val id: String, val book: String, val backdrop: Int, val torch: Boolean)
    private val marker by lazy { getSharedPreferences("test", Context.MODE_PRIVATE) }; private val dropFolder by lazy { File(filesDir, "runs").apply { mkdirs() } }
    private var books by mutableStateOf(emptyList<String>()); private var book by mutableStateOf<String?>(null); private var backdrop by mutableIntStateOf(1); private var torch by mutableStateOf(false)
    private val jobs = mutableStateListOf<Job>(); private val verdicts = mutableStateMapOf<String, Pair<String, String>>(); private var running by mutableStateOf<Job?>(null)
    private var connected by mutableStateOf(false); private var probe by mutableStateOf<String?>(null); private var picture by mutableStateOf<Pair<String, ImageBitmap>?>(null); private var ringing = -1

    private fun vibratePhone(ms: Long) = getSystemService(VibratorManager::class.java).defaultVibrator.vibrate(VibrationEffect.createOneShot(ms, 255))
    private fun remember() = marker.edit().putString("books", books.joinToString("\n")).putInt("background", backdrop).putBoolean("light", torch).putString("runs", jobs.joinToString("\n") { "${it.id}\t${it.book}\t${it.backdrop}\t${it.torch}" }).apply()
    private fun address(i: Intent) { val a = i.getStringExtra("address") ?: return; marker.edit().putString("address", a).putString("key", i.getStringExtra("key")).apply() }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); address(intent) }

    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); enableEdgeToEdge(); address(intent)
        books = marker.getString("books", "")!!.lines().filter { it.isNotEmpty() }; backdrop = marker.getInt("background", 1); torch = marker.getBoolean("light", false)
        marker.getString("runs", "")!!.lines().map { it.split('\t') }.filter { it.size == 4 }.forEach { jobs += Job(it[0], it[1], it[2].toInt(), it[3] == "true") }; advance()
        setContent { AppTheme { Box(Modifier.fillMaxSize().background(LocalPalette.current.background).safeDrawingPadding()) { LaunchedEffect(Unit) { traffic() }; StartPage()
            running?.let { l -> key(l.id) { PhotoPage({ File(dropFolder, l.id).deleteRecursively(); running = null }, File(dropFolder, l.id), l.torch) { _, _ -> running = null; File(dropFolder, "${l.id}/done").createNewFile(); jobs += l; vibratePhone(250); further() } } } } } } }

    private fun present(b: String, u: Int = backdrop, m: Boolean = torch) = jobs.lastOrNull { it.book == b && it.backdrop == u && it.torch == m && verdicts[it.id]?.first != "remove" }
    private fun advance() { book = books.firstOrNull { present(it) == null } ?: book?.takeIf { it in books } ?: books.firstOrNull() }
    /** First all books without the light, then all with it; after that it stays put until "New background" is pressed. */
    private fun further() { if (!torch && books.all { present(it) != null } && books.any { present(it, m = true) == null }) torch = true; advance(); remember() }

    // Network
    private fun question(urlPath: String, vararg a: Pair<String, String>, sendFile: ((java.io.OutputStream) -> Unit)? = null): ByteArray {
        val baseUrl = marker.getString("address", null) ?: error("Address missing: start ./fototest with the phone plugged in")
        val v = URL("http://$baseUrl$urlPath?" + a.joinToString("&") { "${it.first}=${URLEncoder.encode(it.second, "UTF-8")}" }).openConnection() as HttpURLConnection
        try { v.connectTimeout = 3000; v.readTimeout = 30_000; v.setRequestProperty("Key", marker.getString("key", "")); if (sendFile != null) { v.requestMethod = "POST"; v.doOutput = true; v.setChunkedStreamingMode(65536); v.outputStream.use(sendFile) }
            check(v.responseCode == 200) { "Response ${v.responseCode}" }; return v.inputStream.use { it.readBytes() } } finally { v.disconnect() } }

    /** Every two seconds: fetch results, send pending runs. Photos stay on the phone until the computer has confirmed them. */
    private suspend fun traffic() { while (true) { try {
        val z = withContext(Dispatchers.IO) { question("/status") }.decodeToString().lines().map { it.split('\t') }; connected = true
        val b = z.filter { it[0] == "book" }.map { it[1] }; if (b.isNotEmpty() && b != books) { books = b; advance(); remember() }
        z.filter { it[0] == "verdict" && it.size > 3 }.forEach { verdicts[it[1]] = it[2] to it[3] }
        val k = z.first { it[0] == "ring" }[1].toInt(); if (ringing in 0 until k) { vibratePhone(600); probe = "The terminal rang ✓" }; ringing = k
        val new = jobs.lastOrNull { verdicts[it.id] != null }?.id; if (new != null && picture?.first != new) withContext(Dispatchers.IO) { runCatching { question("/image", "id" to new).decodeToImageBitmap() }.getOrNull() }?.let { picture = new to it }
        for (l in jobs.toList()) { val o = File(dropFolder, l.id); if (!File(o, "done").exists()) continue
            withContext(Dispatchers.IO) { question("/run", "id" to l.id, "book" to l.book, "background" to "${l.backdrop}", "light" to if (l.torch) "yes" else "no") { output -> ZipOutputStream(output).apply { setLevel(0) }.use { zip ->
                o.listFiles()!!.filter { it.extension in setOf("jpg", "tsv") }.sorted().forEach { f -> zip.putNextEntry(ZipEntry(f.name)); f.inputStream().use { it.copyTo(zip) }; zip.closeEntry() } } }; o.deleteRecursively() } }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { if (connected) Log.w("yashelf", "PC not reachable", e); connected = false }
        delay(2000) } }

    @Composable private fun StartPage() { val f = LocalPalette.current; val uiScope = rememberCoroutineScope()
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Label(if (connected) "● Connected to the PC" else "○ PC not visible", tint = if (connected) Color(0xFF2E9E5B) else Color(0xFFD0453B), isBold = true)
                Chip("Check connection") { val count = (1000..9999).random().toString(); probe = "Checking …"; uiScope.launch { probe = try { withContext(Dispatchers.IO) { question("/probe", "number" to count) }; "Number $count: If it shows up in the terminal, you can see each other ✓" } catch (e: Exception) { "No connection: ${e.message}" } } } }
            probe?.let { Label(it, large = 17) }
            Label("Background $backdrop · ${if (torch) "WITH phone light" else "without phone light"}", large = 20, isBold = true)
            for (b in books) { val l = present(b); val u = l?.let { verdicts[it.id] }; val enabled = b == book
                Row(Modifier.fillMaxWidth().background(if (enabled) f.accent else f.surface, RoundedCornerShape(12.dp)).border(1.dp, f.edgeLine, RoundedCornerShape(12.dp)).clickable { book = b }.padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Label(when { l == null -> "–"; u == null -> "…"; u.first == "yes" -> "✓"; u.first == "no" -> "✗"; else -> "?" }, large = 20, isBold = true, tint = if (enabled) f.onAccent else f.text)
                    Column { Label(b, large = 18, isBold = true, tint = if (enabled) f.onAccent else f.text); if (l != null) Label(u?.second ?: if (File(dropFolder, l.id).exists()) "waiting to be sent" else "PC is working …", large = 13, tint = if (enabled) f.onAccent else f.muted) } } }
            book?.let { b -> val finished = books.all { present(it) != null }
                Box(Modifier.fillMaxWidth().height(84.dp).background(if (finished) f.surface else Color(0xFF2E9E5B), RoundedCornerShape(16.dp)).clickable { running = Job("${System.currentTimeMillis()}", b, backdrop, torch) }, Alignment.Center) { Label(if (finished) "Once more: $b" else "Start: $b", large = 21, isBold = true, tint = if (finished) f.text else Color.White) }
                if (finished) Box(Modifier.fillMaxWidth().height(84.dp).background(Color(0xFF2E9E5B), RoundedCornerShape(16.dp)).clickable { backdrop++; torch = false; advance(); remember() }, Alignment.Center) { Label("New background", large = 21, isBold = true, tint = Color.White) } }
                ?: Label("The books come from the PC as soon as the connection is up.")
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { Chip(if (torch) "Light: on" else "Light: off", torch) { torch = !torch; advance(); remember() }
                if (jobs.isNotEmpty()) Chip("Discard last") { val l = jobs.last(); if (verdicts[l.id]?.first != "remove") { jobs.remove(l); File(dropFolder, l.id).deleteRecursively(); backdrop = l.backdrop; torch = l.torch; book = l.book; remember()
                    uiScope.launch { withContext(Dispatchers.IO) { runCatching { question("/discard", "id" to l.id) } } } } } }
            picture?.let { (id, b) -> jobs.firstOrNull { it.id == id }?.let { l -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Image(b, null, Modifier.height(190.dp)); Column { Label("Last: ${l.book}", isBold = true); Label(verdicts[id]?.second.orEmpty()) } } } }
        } }
}
