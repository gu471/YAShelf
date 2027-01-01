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
    Header(tr("Sync over Wi-Fi"), back)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp), Arrangement.spacedBy(12.dp)) {
        Label(if (phone) tr("To sync, keep YAShelf open here and choose “Sync phone” on the PC. Both must be on the same Wi-Fi.") else tr("To sync, open YAShelf on the phone and choose “Sync phone” in the list here. Both must be on the same Wi-Fi. If the cable is connected, it is used instead."), tint = f.muted)
        statusMessage?.let { Label(it, Modifier.testTag("wlan-message"), isBold = true, tint = f.accent) }
        if (w.pairings.isEmpty() && !pairing) Label(tr("Nothing paired yet."))
        w.pairings.forEach { k -> Column(Modifier.fillMaxWidth().background(f.surface, RoundedCornerShape(12.dp)).padding(12.dp).testTag("pairing"), Arrangement.spacedBy(8.dp)) {
            Label(tr("Paired with {0}", k.name), isBold = true)
            if (revoke != k.fingerprint) Chip(tr("Unpair"), key = "clear") { revoke = k.fingerprint }
            else Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Label(tr("Really unpair?")); Chip(tr("Yes"), true, "clear-yes") { w.revoke(k.fingerprint); revoke = null; statusMessage = null }; Chip(tr("No"), key = "clear-no") { revoke = null } } } }
        Chip(if (pairing) tr("Cancel") else if (phone) tr("Pair a PC") else tr("Pair a phone"), !pairing, "pair") { pairing = !pairing; input = ""; statusMessage = null }
        if (!pairing) return@Column
        val isReady = !phone || input.isNotEmpty()
        // Leaving the page aborts, the code is then no longer valid
        if (isReady) LaunchedEffect(Unit) { val name = w.pair { input }; statusMessage = name?.let { tr("Connected to {0}.", it) } ?: if (phone) tr("The PC did not respond. Are both on the same Wi-Fi?") else tr("No phone responded. Are both on the same Wi-Fi?"); pairing = false; input = "" }
        if (phone) { if (!isReady) { Label(tr("On the PC open “Set up Wi-Fi” and “Pair a phone”, then scan the code shown there.")); w.camera!!(Modifier.fillMaxWidth().height(320.dp)) { t -> if (pairing && input.isEmpty()) { if (w.isCode(t)) { input = t; statusMessage = null } else statusMessage = tr("This is not a YAShelf code.") } } }
            else { Label(tr("Code read. Waiting for the PC …"), Modifier.testTag("wlan-waiting"), isBold = true); w.address?.let { Label(tr("If the PC does not find the phone, type this address there: {0}", it), Modifier.testTag("wlan-address"), tint = f.muted) } }
        } else { Label(tr("On the phone tap the menu, “Set up Wi-Fi” and “Pair a PC”, then scan this code. It works once and for three minutes at most."))
            w.code?.let { z -> Canvas(Modifier.size(320.dp).background(Color.White).testTag("wlan-code")) { val k = (size.width / (z.size + 8)).toInt().toFloat().coerceAtLeast(1f); val borderScan = (size.width - k * z.size) / 2
                z.forEachIndexed { y, row -> row.forEachIndexed { x, enabled -> if (enabled) drawRect(Color.Black, Offset(borderScan + x * k, borderScan + y * k), Size(k, k)) } } } }
            Label(tr("Scanned the code, but nothing happens? Type the address shown on the phone here:"), tint = f.muted); InputLine(input, "192.168. …", "wlan-input", Modifier.widthIn(max = 260.dp)) { input = it } }
    }
}
