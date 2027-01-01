package de.gu471.yashelf.ui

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

/** Sync over Wi-Fi. The computer shows a code ([camera] = null), the phone scans it. */
interface WifiSync {
    val pairings: List<Pairing>
    /** Phone only: its own address on the Wi-Fi. */
    val address: String? get() = null
    /** Computer only, during pairing: QR code as rows. */
    val code: List<BooleanArray>? get() = null
    val camera: (@Composable (Modifier, (String) -> Unit) -> Unit)? get() = null
    fun isCode(text: String): Boolean = false
    /** Waits for the other side and returns its name; null = timed out. [input]: on the phone the scanned code, on the computer the typed address or empty. */
    suspend fun pair(input: () -> String): String?
    fun revoke(fingerprint: String)
}

@Composable internal fun WifiPage(w: WifiSync, back: () -> Unit) {
    val f = LocalPalette.current; val phone = w.camera != null
    var pairing by remember { mutableStateOf(false) }; var input by remember { mutableStateOf("") }; var statusMessage by remember { mutableStateOf<String?>(null) }; var revoke by remember { mutableStateOf<String?>(null) }
    Header(tr("Abgleich per WLAN"), back)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp), Arrangement.spacedBy(12.dp)) {
        Label(if (phone) tr("Zum Abgleichen YAShelf hier offen lassen und am Rechner „Handy abgleichen“ antippen. Beide müssen im selben WLAN sein.") else tr("Zum Abgleichen YAShelf am Handy öffnen und hier in der Liste „Handy abgleichen“ antippen. Beide müssen im selben WLAN sein. Steckt das Kabel, läuft es darüber."), tint = f.muted)
        statusMessage?.let { Label(it, Modifier.testTag("wlan-meldung"), isBold = true, tint = f.accent) }
        if (w.pairings.isEmpty() && !pairing) Label(tr("Noch nichts gekoppelt."))
        w.pairings.forEach { k -> Column(Modifier.fillMaxWidth().background(f.surface, RoundedCornerShape(12.dp)).padding(12.dp).testTag("kopplung"), Arrangement.spacedBy(8.dp)) {
            Label(tr("Gekoppelt mit {0}", k.name), isBold = true)
            if (revoke != k.fingerprint) Chip(tr("Kopplung aufheben"), key = "aufheben") { revoke = k.fingerprint }
            else Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Label(tr("Wirklich aufheben?")); Chip(tr("Ja"), true, "aufheben-ja") { w.revoke(k.fingerprint); revoke = null; statusMessage = null }; Chip(tr("Nein"), key = "aufheben-nein") { revoke = null } } } }
        Chip(if (pairing) tr("Abbrechen") else if (phone) tr("Rechner koppeln") else tr("Handy koppeln"), !pairing, "koppeln") { pairing = !pairing; input = ""; statusMessage = null }
        if (!pairing) return@Column
        val isReady = !phone || input.isNotEmpty()
        // Leaving the page aborts, the code is then no longer valid
        if (isReady) LaunchedEffect(Unit) { val name = w.pair { input }; statusMessage = name?.let { tr("Verbunden mit {0}.", it) } ?: if (phone) tr("Der Rechner hat sich nicht gemeldet. Sind beide im selben WLAN?") else tr("Kein Handy hat sich gemeldet. Sind beide im selben WLAN?"); pairing = false; input = "" }
        if (phone) { if (!isReady) { Label(tr("Am Rechner „WLAN einrichten“ und „Handy koppeln“ öffnen, dann den Code dort scannen.")); w.camera!!(Modifier.fillMaxWidth().height(320.dp)) { t -> if (pairing && input.isEmpty()) { if (w.isCode(t)) { input = t; statusMessage = null } else statusMessage = tr("Das ist kein Code von YAShelf.") } } }
            else { Label(tr("Code gelesen. Wartet auf den Rechner …"), Modifier.testTag("wlan-wartet"), isBold = true); w.address?.let { Label(tr("Findet der Rechner das Handy nicht, dort diese Adresse eintippen: {0}", it), Modifier.testTag("wlan-adresse"), tint = f.muted) } }
        } else { Label(tr("Am Handy das Menü, „WLAN einrichten“ und „Rechner koppeln“ antippen, dann diesen Code scannen. Er gilt einmal und höchstens drei Minuten."))
            w.code?.let { z -> Canvas(Modifier.size(320.dp).background(Color.White).testTag("wlan-code")) { val k = (size.width / (z.size + 8)).toInt().toFloat().coerceAtLeast(1f); val borderScan = (size.width - k * z.size) / 2
                z.forEachIndexed { y, row -> row.forEachIndexed { x, enabled -> if (enabled) drawRect(Color.Black, Offset(borderScan + x * k, borderScan + y * k), Size(k, k)) } } } }
            Label(tr("Code gescannt, aber es geht nicht weiter? Dann hier die Adresse eintippen, die das Handy anzeigt:"), tint = f.muted); InputLine(input, "192.168. …", "wlan-eingabe", Modifier.widthIn(max = 260.dp)) { input = it } }
    }
}
