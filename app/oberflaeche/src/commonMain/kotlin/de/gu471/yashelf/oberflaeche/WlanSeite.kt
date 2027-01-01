package de.gu471.yashelf.oberflaeche

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.gu471.yashelf.*

/** Abgleich per WLAN. Der Rechner zeigt einen Code ([kamera] = null), das Handy scannt ihn. */
interface WlanAbgleich {
    val kopplungen: List<Kopplung>
    /** Nur Handy: eigene Adresse im WLAN. */
    val adresse: String? get() = null
    /** Nur Rechner, während des Koppelns: QR-Code als Zeilen. */
    val code: List<BooleanArray>? get() = null
    val kamera: (@Composable (Modifier, (String) -> Unit) -> Unit)? get() = null
    fun istCode(text: String): Boolean = false
    /** Wartet auf die Gegenseite und gibt ihren Namen; null = Zeit abgelaufen. [eingabe]: am Handy der gescannte Code, am Rechner die eingetippte Adresse oder leer. */
    suspend fun koppeln(eingabe: () -> String): String?
    fun aufheben(abdruck: String)
}

@Composable internal fun WlanSeite(w: WlanAbgleich, zurueck: () -> Unit) {
    val f = LocalFarben.current; val handy = w.kamera != null
    var koppelt by remember { mutableStateOf(false) }; var eingabe by remember { mutableStateOf("") }; var meldung by remember { mutableStateOf<String?>(null) }; var aufheben by remember { mutableStateOf<String?>(null) }
    Kopf(tr("Abgleich per WLAN"), zurueck)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp), Arrangement.spacedBy(12.dp)) {
        Schrift(if (handy) tr("Zum Abgleichen YAShelf hier offen lassen und am Rechner „Handy abgleichen“ antippen. Beide müssen im selben WLAN sein.") else tr("Zum Abgleichen YAShelf am Handy öffnen und hier in der Liste „Handy abgleichen“ antippen. Beide müssen im selben WLAN sein. Steckt das Kabel, läuft es darüber."), farbe = f.leise)
        meldung?.let { Schrift(it, Modifier.testTag("wlan-meldung"), fett = true, farbe = f.akzent) }
        if (w.kopplungen.isEmpty() && !koppelt) Schrift(tr("Noch nichts gekoppelt."))
        w.kopplungen.forEach { k -> Column(Modifier.fillMaxWidth().background(f.flaeche, RoundedCornerShape(12.dp)).padding(12.dp).testTag("kopplung"), Arrangement.spacedBy(8.dp)) {
            Schrift(tr("Gekoppelt mit {0}", k.name), fett = true)
            if (aufheben != k.abdruck) Schild(tr("Kopplung aufheben"), kennung = "aufheben") { aufheben = k.abdruck }
            else Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Schrift(tr("Wirklich aufheben?")); Schild(tr("Ja"), true, "aufheben-ja") { w.aufheben(k.abdruck); aufheben = null; meldung = null }; Schild(tr("Nein"), kennung = "aufheben-nein") { aufheben = null } } } }
        Schild(if (koppelt) tr("Abbrechen") else if (handy) tr("Rechner koppeln") else tr("Handy koppeln"), !koppelt, "koppeln") { koppelt = !koppelt; eingabe = ""; meldung = null }
        if (!koppelt) return@Column
        val bereit = !handy || eingabe.isNotEmpty()
        // Verlassen der Seite bricht ab, der Code gilt dann nicht mehr
        if (bereit) LaunchedEffect(Unit) { val name = w.koppeln { eingabe }; meldung = name?.let { tr("Verbunden mit {0}.", it) } ?: if (handy) tr("Der Rechner hat sich nicht gemeldet. Sind beide im selben WLAN?") else tr("Kein Handy hat sich gemeldet. Sind beide im selben WLAN?"); koppelt = false; eingabe = "" }
        if (handy) { if (!bereit) { Schrift(tr("Am Rechner „WLAN einrichten“ und „Handy koppeln“ öffnen, dann den Code dort scannen.")); w.kamera!!(Modifier.fillMaxWidth().height(320.dp)) { t -> if (koppelt && eingabe.isEmpty()) { if (w.istCode(t)) { eingabe = t; meldung = null } else meldung = tr("Das ist kein Code von YAShelf.") } } }
            else { Schrift(tr("Code gelesen. Wartet auf den Rechner …"), Modifier.testTag("wlan-wartet"), fett = true); w.adresse?.let { Schrift(tr("Findet der Rechner das Handy nicht, dort diese Adresse eintippen: {0}", it), Modifier.testTag("wlan-adresse"), farbe = f.leise) } }
        } else { Schrift(tr("Am Handy das Menü, „WLAN einrichten“ und „Rechner koppeln“ antippen, dann diesen Code scannen. Er gilt einmal und höchstens drei Minuten."))
            w.code?.let { z -> Canvas(Modifier.size(320.dp).background(Color.White).testTag("wlan-code")) { val k = (size.width / (z.size + 8)).toInt().toFloat().coerceAtLeast(1f); val rand = (size.width - k * z.size) / 2
                z.forEachIndexed { y, zeile -> zeile.forEachIndexed { x, an -> if (an) drawRect(Color.Black, Offset(rand + x * k, rand + y * k), Size(k, k)) } } } }
            Schrift(tr("Code gescannt, aber es geht nicht weiter? Dann hier die Adresse eintippen, die das Handy anzeigt:"), farbe = f.leise); Eingabezeile(eingabe, "192.168. …", "wlan-eingabe", Modifier.widthIn(max = 260.dp)) { eingabe = it } }
    }
}
