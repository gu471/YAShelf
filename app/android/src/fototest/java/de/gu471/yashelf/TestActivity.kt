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
import de.gu471.yashelf.oberflaeche.*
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

/** Test-App: Buch wählen, „Starten“, vier Fotos, nächstes Buch. Gerechnet wird auf dem Rechner (../fototest); die Adresse gibt dieses Skript beim Öffnen mit. */
class TestActivity : ComponentActivity() {
    private class Lauf(val id: String, val buch: String, val untergrund: Int, val licht: Boolean)
    private val merker by lazy { getSharedPreferences("test", Context.MODE_PRIVATE) }; private val ablage by lazy { File(filesDir, "durchgaenge").apply { mkdirs() } }
    private var buecher by mutableStateOf(emptyList<String>()); private var buch by mutableStateOf<String?>(null); private var untergrund by mutableIntStateOf(1); private var licht by mutableStateOf(false)
    private val laeufe = mutableStateListOf<Lauf>(); private val urteile = mutableStateMapOf<String, Pair<String, String>>(); private var laeuft by mutableStateOf<Lauf?>(null)
    private var verbunden by mutableStateOf(false); private var probe by mutableStateOf<String?>(null); private var bild by mutableStateOf<Pair<String, ImageBitmap>?>(null); private var klingeln = -1

    private fun vibrieren(ms: Long) = getSystemService(VibratorManager::class.java).defaultVibrator.vibrate(VibrationEffect.createOneShot(ms, 255))
    private fun merken() = merker.edit().putString("buecher", buecher.joinToString("\n")).putInt("untergrund", untergrund).putBoolean("licht", licht).putString("laeufe", laeufe.joinToString("\n") { "${it.id}\t${it.buch}\t${it.untergrund}\t${it.licht}" }).apply()
    private fun adresse(i: Intent) { val a = i.getStringExtra("adresse") ?: return; merker.edit().putString("adresse", a).putString("schluessel", i.getStringExtra("schluessel")).apply() }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); adresse(intent) }

    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); enableEdgeToEdge(); adresse(intent)
        buecher = merker.getString("buecher", "")!!.lines().filter { it.isNotEmpty() }; untergrund = merker.getInt("untergrund", 1); licht = merker.getBoolean("licht", false)
        merker.getString("laeufe", "")!!.lines().map { it.split('\t') }.filter { it.size == 4 }.forEach { laeufe += Lauf(it[0], it[1], it[2].toInt(), it[3] == "true") }; naechstes()
        setContent { Thema { Box(Modifier.fillMaxSize().background(LocalFarben.current.grund).safeDrawingPadding()) { LaunchedEffect(Unit) { verkehr() }; Startseite()
            laeuft?.let { l -> key(l.id) { Fotoseite({ File(ablage, l.id).deleteRecursively(); laeuft = null }, File(ablage, l.id), l.licht) { _, _ -> laeuft = null; File(ablage, "${l.id}/fertig").createNewFile(); laeufe += l; vibrieren(250); weiter() } } } } } } }

    private fun da(b: String, u: Int = untergrund, m: Boolean = licht) = laeufe.lastOrNull { it.buch == b && it.untergrund == u && it.licht == m && urteile[it.id]?.first != "weg" }
    private fun naechstes() { buch = buecher.firstOrNull { da(it) == null } ?: buch?.takeIf { it in buecher } ?: buecher.firstOrNull() }
    /** Erst alle Bücher ohne Licht, dann alle mit; danach bleibt es stehen, bis „Neuer Untergrund“ gedrückt wird. */
    private fun weiter() { if (!licht && buecher.all { da(it) != null } && buecher.any { da(it, m = true) == null }) licht = true; naechstes(); merken() }

    // Netz
    private fun frage(pfad: String, vararg a: Pair<String, String>, senden: ((java.io.OutputStream) -> Unit)? = null): ByteArray {
        val basis = merker.getString("adresse", null) ?: error("Adresse fehlt: ./fototest mit angestecktem Handy starten")
        val v = URL("http://$basis$pfad?" + a.joinToString("&") { "${it.first}=${URLEncoder.encode(it.second, "UTF-8")}" }).openConnection() as HttpURLConnection
        try { v.connectTimeout = 3000; v.readTimeout = 30_000; v.setRequestProperty("Schluessel", merker.getString("schluessel", "")); if (senden != null) { v.requestMethod = "POST"; v.doOutput = true; v.setChunkedStreamingMode(65536); v.outputStream.use(senden) }
            check(v.responseCode == 200) { "Antwort ${v.responseCode}" }; return v.inputStream.use { it.readBytes() } } finally { v.disconnect() } }

    /** Alle zwei Sekunden: Ergebnisse holen, wartende Durchgänge schicken. Fotos bleiben auf dem Handy, bis der Rechner sie bestätigt hat. */
    private suspend fun verkehr() { while (true) { try {
        val z = withContext(Dispatchers.IO) { frage("/stand") }.decodeToString().lines().map { it.split('\t') }; verbunden = true
        val b = z.filter { it[0] == "buch" }.map { it[1] }; if (b.isNotEmpty() && b != buecher) { buecher = b; naechstes(); merken() }
        z.filter { it[0] == "urteil" && it.size > 3 }.forEach { urteile[it[1]] = it[2] to it[3] }
        val k = z.first { it[0] == "klingeln" }[1].toInt(); if (klingeln in 0 until k) { vibrieren(600); probe = "Das Terminal hat geklingelt ✓" }; klingeln = k
        val neu = laeufe.lastOrNull { urteile[it.id] != null }?.id; if (neu != null && bild?.first != neu) withContext(Dispatchers.IO) { runCatching { frage("/bild", "id" to neu).decodeToImageBitmap() }.getOrNull() }?.let { bild = neu to it }
        for (l in laeufe.toList()) { val o = File(ablage, l.id); if (!File(o, "fertig").exists()) continue
            withContext(Dispatchers.IO) { frage("/durchgang", "id" to l.id, "buch" to l.buch, "untergrund" to "${l.untergrund}", "licht" to if (l.licht) "ja" else "nein") { aus -> ZipOutputStream(aus).apply { setLevel(0) }.use { zip ->
                o.listFiles()!!.filter { it.extension in setOf("jpg", "tsv") }.sorted().forEach { f -> zip.putNextEntry(ZipEntry(f.name)); f.inputStream().use { it.copyTo(zip) }; zip.closeEntry() } } }; o.deleteRecursively() } }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { if (verbunden) Log.w("yashelf", "Rechner nicht erreichbar", e); verbunden = false }
        delay(2000) } }

    @Composable private fun Startseite() { val f = LocalFarben.current; val ablauf = rememberCoroutineScope()
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Schrift(if (verbunden) "● Mit dem Rechner verbunden" else "○ Rechner nicht zu sehen", farbe = if (verbunden) Color(0xFF2E9E5B) else Color(0xFFD0453B), fett = true)
                Schild("Verbindung prüfen") { val zahl = (1000..9999).random().toString(); probe = "Prüft …"; ablauf.launch { probe = try { withContext(Dispatchers.IO) { frage("/probe", "zahl" to zahl) }; "Zahl $zahl: Steht sie im Terminal, seht ihr euch ✓" } catch (e: Exception) { "Keine Verbindung: ${e.message}" } } } }
            probe?.let { Schrift(it, gross = 17) }
            Schrift("Untergrund $untergrund · ${if (licht) "MIT Handylicht" else "ohne Handylicht"}", gross = 20, fett = true)
            for (b in buecher) { val l = da(b); val u = l?.let { urteile[it.id] }; val an = b == buch
                Row(Modifier.fillMaxWidth().background(if (an) f.akzent else f.flaeche, RoundedCornerShape(12.dp)).border(1.dp, f.linie, RoundedCornerShape(12.dp)).clickable { buch = b }.padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Schrift(when { l == null -> "–"; u == null -> "…"; u.first == "ja" -> "✓"; u.first == "nein" -> "✗"; else -> "?" }, gross = 20, fett = true, farbe = if (an) f.aufAkzent else f.text)
                    Column { Schrift(b, gross = 18, fett = true, farbe = if (an) f.aufAkzent else f.text); if (l != null) Schrift(u?.second ?: if (File(ablage, l.id).exists()) "wartet aufs Schicken" else "Rechner arbeitet …", gross = 13, farbe = if (an) f.aufAkzent else f.leise) } } }
            buch?.let { b -> val fertig = buecher.all { da(it) != null }
                Box(Modifier.fillMaxWidth().height(84.dp).background(if (fertig) f.flaeche else Color(0xFF2E9E5B), RoundedCornerShape(16.dp)).clickable { laeuft = Lauf("${System.currentTimeMillis()}", b, untergrund, licht) }, Alignment.Center) { Schrift(if (fertig) "Noch einmal: $b" else "Starten: $b", gross = 21, fett = true, farbe = if (fertig) f.text else Color.White) }
                if (fertig) Box(Modifier.fillMaxWidth().height(84.dp).background(Color(0xFF2E9E5B), RoundedCornerShape(16.dp)).clickable { untergrund++; licht = false; naechstes(); merken() }, Alignment.Center) { Schrift("Neuer Untergrund", gross = 21, fett = true, farbe = Color.White) } }
                ?: Schrift("Die Bücher kommen vom Rechner, sobald die Verbindung steht.")
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { Schild(if (licht) "Licht: an" else "Licht: aus", licht) { licht = !licht; naechstes(); merken() }
                if (laeufe.isNotEmpty()) Schild("Letzten verwerfen") { val l = laeufe.last(); if (urteile[l.id]?.first != "weg") { laeufe.remove(l); File(ablage, l.id).deleteRecursively(); untergrund = l.untergrund; licht = l.licht; buch = l.buch; merken()
                    ablauf.launch { withContext(Dispatchers.IO) { runCatching { frage("/verwerfen", "id" to l.id) } } } } } }
            bild?.let { (id, b) -> laeufe.firstOrNull { it.id == id }?.let { l -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Image(b, null, Modifier.height(190.dp)); Column { Schrift("Zuletzt: ${l.buch}", fett = true); Schrift(urteile[id]?.second.orEmpty()) } } } }
        } }
}
