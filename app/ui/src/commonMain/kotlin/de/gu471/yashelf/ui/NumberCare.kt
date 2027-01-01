package de.gu471.yashelf.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.gu471.yashelf.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * On the page of an entry: add a missing number, and turn the same item with and without a number into one. [shown] gets the id that applies afterwards.
 * [uiScope] belongs to the app, not to this page: when the number is added, the old entry disappears and with it the page, which would cancel everything still running.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun NumberCare(b: Item, source: Source, uiScope: CoroutineScope, onBackfilled: (String) -> Unit, shown: (String) -> Unit) {
    val kind = source.collection; val f = LocalPalette.current; val device = LocalDevice.current
    var errorText by remember(b.id) { mutableStateOf<String?>(null) }; var sameNumber by remember(b.id) { mutableStateOf<String?>(null) }; var certain by remember(b.id) { mutableStateOf(false) }
    val otherItem = sameNumber?.let(source.library::item) ?: remember(source.library, b) { Listing.duplicate(source.library.sameListing(b), b, kind) }
    if (otherItem != null) Column(Modifier.fillMaxWidth().background(f.surface, RoundedCornerShape(12.dp)).padding(12.dp).testTag("doppelt"), Arrangement.spacedBy(8.dp)) {
        // the entry with the number stays: every device recognizes the item again by it
        val (keep, removed) = if (kind.number(b).isNotEmpty()) b to otherItem else otherItem to b
        Label(if (kind.number(b).isNotEmpty()) tr("Steht auch ohne {0} in der App: {1}", kind.number.name, kind.name(otherItem)) else tr("Steht auch mit {0} in der App: {1}", kind.number.name, kind.name(otherItem)), isBold = true)
        if (!certain) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Chip(tr("Zusammenführen"), true, "zusammenfuehren") { certain = true }; Chip(tr("{0} öffnen", kind.singular), key = "doppelt-oeffnen") { shown(otherItem.id) } }
        else { Label(tr("Der Eintrag mit {0} bleibt und bekommt, was ihm fehlt, dazu Tags und Anmerkungen beider. Der andere wird gelöscht.", kind.number.name), large = 14, tint = f.muted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip(tr("Ja"), true, "zusammen-ja") { errorText = source.mergeItems(keep.id, removed.id)?.let { tr("Nicht gespeichert: {0}", it) }; if (errorText == null) shown(keep.id) }; Chip(tr("Nein"), key = "zusammen-nein") { certain = false } } }
    }
    if (kind.number(b).isEmpty()) { var expanded by remember(b.id) { mutableStateOf(false) }; var text by remember(b.id) { mutableStateOf("") }; var running by remember { mutableStateOf(false) }; var camera by remember(b.id) { mutableStateOf(false) }
        val go = { if (!running && text.isNotBlank()) { running = true; camera = false; uiScope.launch { try { val e = source.backfillNumber(b.id, text); if (e.id != null && !e.duplicate) onBackfilled(e.id) else { errorText = e.statusMessage; sameNumber = e.id } } finally { running = false } } } }
        Chip(tr("{0} nachtragen", kind.number.name), expanded, "nummer-nachtragen") { expanded = !expanded; camera = false }
        if (expanded) {
            Row(Modifier.widthIn(max = 520.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                InputLine(text, kind.texts.numberExample, "nummer-feld", Modifier.weight(1f).onPreviewKeyEvent { if (it.key == Key.Enter && it.type == KeyEventType.KeyDown) { go(); true } else false }) { text = it; errorText = null; sameNumber = null }
                Chip(if (running) tr("Sucht …") else tr("Speichern"), !running && text.isNotBlank(), "nummer-speichern") { go() } }
            if (device.scanner != null) { Chip(if (camera) tr("Kamera aus") else tr("Mit der Kamera lesen"), camera, "nummer-kamera") { camera = !camera }
                // only fills the field, saving is done by hand
                if (camera) NumberCamera(kind, tr("{0} nachtragen", kind.number.name)) { code -> if (camera) kind.parseNumber(code)?.let { if (it != text) device.feedback(true); text = it; errorText = null; sameNumber = null; camera = false } } }
        }
    }
    errorText?.let { Label(it, Modifier.testTag("nummer-fehler"), isBold = true, tint = f.accent) }
}
