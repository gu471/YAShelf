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

/** Test app: choose a book, "Start", four photos, next book. Processing happens on the computer (../fototest); that script passes in its address when opening the app. */
class TestActivity : ComponentActivity() {
    private class Job(val id: String, val book: String, val backdrop: Int, val torch: Boolean)
    private val marker by lazy { getSharedPreferences("test", Context.MODE_PRIVATE) }; private val dropFolder by lazy { File(filesDir, "durchgaenge").apply { mkdirs() } }
    private var books by mutableStateOf(emptyList<String>()); private var book by mutableStateOf<String?>(null); private var backdrop by mutableIntStateOf(1); private var torch by mutableStateOf(false)
    private val jobs = mutableStateListOf<Job>(); private val verdicts = mutableStateMapOf<String, Pair<String, String>>(); private var running by mutableStateOf<Job?>(null)
    private var connected by mutableStateOf(false); private var probe by mutableStateOf<String?>(null); private var picture by mutableStateOf<Pair<String, ImageBitmap>?>(null); private var ringing = -1

    private fun vibratePhone(ms: Long) = getSystemService(VibratorManager::class.java).defaultVibrator.vibrate(VibrationEffect.createOneShot(ms, 255))
    private fun remember() = marker.edit().putString("buecher", books.joinToString("\n")).putInt("untergrund", backdrop).putBoolean("licht", torch).putString("laeufe", jobs.joinToString("\n") { "${it.id}\t${it.book}\t${it.backdrop}\t${it.torch}" }).apply()
    private fun address(i: Intent) { val a = i.getStringExtra("adresse") ?: return; marker.edit().putString("adresse", a).putString("schluessel", i.getStringExtra("schluessel")).apply() }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); address(intent) }

    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); enableEdgeToEdge(); address(intent)
        books = marker.getString("buecher", "")!!.lines().filter { it.isNotEmpty() }; backdrop = marker.getInt("untergrund", 1); torch = marker.getBoolean("licht", false)
        marker.getString("laeufe", "")!!.lines().map { it.split('\t') }.filter { it.size == 4 }.forEach { jobs += Job(it[0], it[1], it[2].toInt(), it[3] == "true") }; advance()
        setContent { AppTheme { Box(Modifier.fillMaxSize().background(LocalPalette.current.background).safeDrawingPadding()) { LaunchedEffect(Unit) { traffic() }; StartPage()
            running?.let { l -> key(l.id) { PhotoPage({ File(dropFolder, l.id).deleteRecursively(); running = null }, File(dropFolder, l.id), l.torch) { _, _ -> running = null; File(dropFolder, "${l.id}/fertig").createNewFile(); jobs += l; vibratePhone(250); further() } } } } } } }

    private fun present(b: String, u: Int = backdrop, m: Boolean = torch) = jobs.lastOrNull { it.book == b && it.backdrop == u && it.torch == m && verdicts[it.id]?.first != "weg" }
    private fun advance() { book = books.firstOrNull { present(it) == null } ?: book?.takeIf { it in books } ?: books.firstOrNull() }
    /** First all books without the light, then all with it; after that it stays put until "New background" is pressed. */
    private fun further() { if (!torch && books.all { present(it) != null } && books.any { present(it, m = true) == null }) torch = true; advance(); remember() }

    // Network
    private fun question(urlPath: String, vararg a: Pair<String, String>, sendFile: ((java.io.OutputStream) -> Unit)? = null): ByteArray {
        val baseUrl = marker.getString("adresse", null) ?: error("Adresse fehlt: ./fototest mit angestecktem Handy starten")
        val v = URL("http://$baseUrl$urlPath?" + a.joinToString("&") { "${it.first}=${URLEncoder.encode(it.second, "UTF-8")}" }).openConnection() as HttpURLConnection
        try { v.connectTimeout = 3000; v.readTimeout = 30_000; v.setRequestProperty("Schluessel", marker.getString("schluessel", "")); if (sendFile != null) { v.requestMethod = "POST"; v.doOutput = true; v.setChunkedStreamingMode(65536); v.outputStream.use(sendFile) }
            check(v.responseCode == 200) { "Antwort ${v.responseCode}" }; return v.inputStream.use { it.readBytes() } } finally { v.disconnect() } }

    /** Every two seconds: fetch results, send pending runs. Photos stay on the phone until the computer has confirmed them. */
    private suspend fun traffic() { while (true) { try {
        val z = withContext(Dispatchers.IO) { question("/stand") }.decodeToString().lines().map { it.split('\t') }; connected = true
        val b = z.filter { it[0] == "buch" }.map { it[1] }; if (b.isNotEmpty() && b != books) { books = b; advance(); remember() }
        z.filter { it[0] == "urteil" && it.size > 3 }.forEach { verdicts[it[1]] = it[2] to it[3] }
        val k = z.first { it[0] == "klingeln" }[1].toInt(); if (ringing in 0 until k) { vibratePhone(600); probe = "Das Terminal hat geklingelt ✓" }; ringing = k
        val new = jobs.lastOrNull { verdicts[it.id] != null }?.id; if (new != null && picture?.first != new) withContext(Dispatchers.IO) { runCatching { question("/bild", "id" to new).decodeToImageBitmap() }.getOrNull() }?.let { picture = new to it }
        for (l in jobs.toList()) { val o = File(dropFolder, l.id); if (!File(o, "fertig").exists()) continue
            withContext(Dispatchers.IO) { question("/durchgang", "id" to l.id, "buch" to l.book, "untergrund" to "${l.backdrop}", "licht" to if (l.torch) "ja" else "nein") { output -> ZipOutputStream(output).apply { setLevel(0) }.use { zip ->
                o.listFiles()!!.filter { it.extension in setOf("jpg", "tsv") }.sorted().forEach { f -> zip.putNextEntry(ZipEntry(f.name)); f.inputStream().use { it.copyTo(zip) }; zip.closeEntry() } } }; o.deleteRecursively() } }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { if (connected) Log.w("yashelf", "Rechner nicht erreichbar", e); connected = false }
        delay(2000) } }

    @Composable private fun StartPage() { val f = LocalPalette.current; val uiScope = rememberCoroutineScope()
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Label(if (connected) "● Mit dem Rechner verbunden" else "○ Rechner nicht zu sehen", tint = if (connected) Color(0xFF2E9E5B) else Color(0xFFD0453B), isBold = true)
                Chip("Verbindung prüfen") { val count = (1000..9999).random().toString(); probe = "Prüft …"; uiScope.launch { probe = try { withContext(Dispatchers.IO) { question("/probe", "zahl" to count) }; "Zahl $count: Steht sie im Terminal, seht ihr euch ✓" } catch (e: Exception) { "Keine Verbindung: ${e.message}" } } } }
            probe?.let { Label(it, large = 17) }
            Label("Untergrund $backdrop · ${if (torch) "MIT Handylicht" else "ohne Handylicht"}", large = 20, isBold = true)
            for (b in books) { val l = present(b); val u = l?.let { verdicts[it.id] }; val enabled = b == book
                Row(Modifier.fillMaxWidth().background(if (enabled) f.accent else f.surface, RoundedCornerShape(12.dp)).border(1.dp, f.edgeLine, RoundedCornerShape(12.dp)).clickable { book = b }.padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Label(when { l == null -> "–"; u == null -> "…"; u.first == "ja" -> "✓"; u.first == "nein" -> "✗"; else -> "?" }, large = 20, isBold = true, tint = if (enabled) f.onAccent else f.text)
                    Column { Label(b, large = 18, isBold = true, tint = if (enabled) f.onAccent else f.text); if (l != null) Label(u?.second ?: if (File(dropFolder, l.id).exists()) "wartet aufs Schicken" else "Rechner arbeitet …", large = 13, tint = if (enabled) f.onAccent else f.muted) } } }
            book?.let { b -> val finished = books.all { present(it) != null }
                Box(Modifier.fillMaxWidth().height(84.dp).background(if (finished) f.surface else Color(0xFF2E9E5B), RoundedCornerShape(16.dp)).clickable { running = Job("${System.currentTimeMillis()}", b, backdrop, torch) }, Alignment.Center) { Label(if (finished) "Noch einmal: $b" else "Starten: $b", large = 21, isBold = true, tint = if (finished) f.text else Color.White) }
                if (finished) Box(Modifier.fillMaxWidth().height(84.dp).background(Color(0xFF2E9E5B), RoundedCornerShape(16.dp)).clickable { backdrop++; torch = false; advance(); remember() }, Alignment.Center) { Label("Neuer Untergrund", large = 21, isBold = true, tint = Color.White) } }
                ?: Label("Die Bücher kommen vom Rechner, sobald die Verbindung steht.")
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { Chip(if (torch) "Licht: an" else "Licht: aus", torch) { torch = !torch; advance(); remember() }
                if (jobs.isNotEmpty()) Chip("Letzten verwerfen") { val l = jobs.last(); if (verdicts[l.id]?.first != "weg") { jobs.remove(l); File(dropFolder, l.id).deleteRecursively(); backdrop = l.backdrop; torch = l.torch; book = l.book; remember()
                    uiScope.launch { withContext(Dispatchers.IO) { runCatching { question("/verwerfen", "id" to l.id) } } } } } }
            picture?.let { (id, b) -> jobs.firstOrNull { it.id == id }?.let { l -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Image(b, null, Modifier.height(190.dp)); Column { Label("Zuletzt: ${l.book}", isBold = true); Label(verdicts[id]?.second.orEmpty()) } } } }
        } }
}
