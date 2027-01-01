package de.gu471.yashelf.oberflaeche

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
 * Auf der Seite eines Eintrags: fehlende Nummer nachtragen, und dasselbe Stück mit und ohne Nummer zu einem machen. [gezeigt] bekommt die Kennung, die danach gilt.
 * [ablauf] gehört der App, nicht dieser Seite: Beim Nachtragen verschwindet der alte Eintrag und mit ihm die Seite, das bräche alles Laufende ab.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun Nummernpflege(b: Eintrag, quelle: Quelle, ablauf: CoroutineScope, nachgetragen: (String) -> Unit, gezeigt: (String) -> Unit) {
    val art = quelle.sammlung; val f = LocalFarben.current; val geraet = LocalGeraet.current
    var fehler by remember(b.id) { mutableStateOf<String?>(null) }; var gleicheNummer by remember(b.id) { mutableStateOf<String?>(null) }; var sicher by remember(b.id) { mutableStateOf(false) }
    val anderer = gleicheNummer?.let(quelle.bestand::eintrag) ?: remember(quelle.bestand, b) { Liste.doppelt(quelle.bestand.gleicheListe(b), b, art) }
    if (anderer != null) Column(Modifier.fillMaxWidth().background(f.flaeche, RoundedCornerShape(12.dp)).padding(12.dp).testTag("doppelt"), Arrangement.spacedBy(8.dp)) {
        // der Eintrag mit Nummer bleibt: An ihr erkennt jedes Gerät das Stück wieder
        val (bleibt, weg) = if (art.nummer(b).isNotEmpty()) b to anderer else anderer to b
        Schrift(if (art.nummer(b).isNotEmpty()) tr("Steht auch ohne {0} in der App: {1}", art.nummer.name, art.name(anderer)) else tr("Steht auch mit {0} in der App: {1}", art.nummer.name, art.name(anderer)), fett = true)
        if (!sicher) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Schild(tr("Zusammenführen"), true, "zusammenfuehren") { sicher = true }; Schild(tr("{0} öffnen", art.einzahl), kennung = "doppelt-oeffnen") { gezeigt(anderer.id) } }
        else { Schrift(tr("Der Eintrag mit {0} bleibt und bekommt, was ihm fehlt, dazu Tags und Anmerkungen beider. Der andere wird gelöscht.", art.nummer.name), gross = 14, farbe = f.leise)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Schild(tr("Ja"), true, "zusammen-ja") { fehler = quelle.zusammenfuehren(bleibt.id, weg.id)?.let { tr("Nicht gespeichert: {0}", it) }; if (fehler == null) gezeigt(bleibt.id) }; Schild(tr("Nein"), kennung = "zusammen-nein") { sicher = false } } }
    }
    if (art.nummer(b).isEmpty()) { var auf by remember(b.id) { mutableStateOf(false) }; var text by remember(b.id) { mutableStateOf("") }; var laeuft by remember { mutableStateOf(false) }; var kamera by remember(b.id) { mutableStateOf(false) }
        val los = { if (!laeuft && text.isNotBlank()) { laeuft = true; kamera = false; ablauf.launch { try { val e = quelle.nummerNachtragen(b.id, text); if (e.id != null && !e.doppelt) nachgetragen(e.id) else { fehler = e.meldung; gleicheNummer = e.id } } finally { laeuft = false } } } }
        Schild(tr("{0} nachtragen", art.nummer.name), auf, "nummer-nachtragen") { auf = !auf; kamera = false }
        if (auf) {
            Row(Modifier.widthIn(max = 520.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Eingabezeile(text, art.texte.nummerBeispiel, "nummer-feld", Modifier.weight(1f).onPreviewKeyEvent { if (it.key == Key.Enter && it.type == KeyEventType.KeyDown) { los(); true } else false }) { text = it; fehler = null; gleicheNummer = null }
                Schild(if (laeuft) tr("Sucht …") else tr("Speichern"), !laeuft && text.isNotBlank(), "nummer-speichern") { los() } }
            if (geraet.scanner != null) { Schild(if (kamera) tr("Kamera aus") else tr("Mit der Kamera lesen"), kamera, "nummer-kamera") { kamera = !kamera }
                // füllt nur das Feld, gespeichert wird von Hand
                if (kamera) Nummernkamera(art, tr("{0} nachtragen", art.nummer.name)) { code -> if (kamera) art.nummerLesen(code)?.let { if (it != text) geraet.rueckmeldung(true); text = it; fehler = null; gleicheNummer = null; kamera = false } } }
        }
    }
    fehler?.let { Schrift(it, Modifier.testTag("nummer-fehler"), fett = true, farbe = f.akzent) }
}
