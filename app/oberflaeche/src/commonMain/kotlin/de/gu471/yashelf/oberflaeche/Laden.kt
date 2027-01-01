package de.gu471.yashelf.oberflaeche

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.gu471.yashelf.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Ergebnis der Suche im Netz; [eintrag] null = nicht gefunden oder kein Netz. */
internal class Nachgeschlagen(val eintrag: Eintrag?)
/** Eine Runde „Im Laden prüfen“; überlebt das Öffnen eines Eintrags. Gespeichert wird nichts. */
internal class Ladenlauf(art: Sammlung) {
    val stapel = Stapel(lesen = art::nummerLesen); val nummern = mutableStateListOf<String>(); val gefunden = mutableStateMapOf<String, Nachgeschlagen>()
    val start = kotlin.time.TimeSource.Monotonic.markNow()
}

/** Scannen, ohne etwas anzulegen: Habe ich das schon? Auch eine andere Ausgabe (andere Nummer) wird erkannt, dafür braucht es Netz. */
@Composable internal fun LadenSeite(lauf: Ladenlauf, ablauf: CoroutineScope, quelle: Quelle, zurueck: () -> Unit, oeffnen: (String) -> Unit) {
    val art = quelle.sammlung; val geraet = LocalGeraet.current; val f = LocalFarben.current
    Kopf(tr("Habe ich das schon?"), zurueck)
    Nummernkamera(art, tr("Im Laden prüfen")) { code ->
        lauf.stapel.gesehen(code, lauf.start.elapsedNow().inWholeMilliseconds) { false }?.let { (nr, _) ->
            val da = quelle.bestand.eintraege.any { quelle.sammlung.nummer(it) == nr }; geraet.rueckmeldung(!da); lauf.nummern.remove(nr); lauf.nummern.add(0, nr)
            if (!da && lauf.gefunden[nr]?.eintrag == null) { lauf.gefunden.remove(nr); ablauf.launch { lauf.gefunden[nr] = Nachgeschlagen(quelle.nachschlagen(nr)) } }
        } }
    Schrift(tr("Hier wird nur geprüft. Gespeichert wird nur, was du antippst."), Modifier.padding(vertical = 12.dp), 14, farbe = f.leise)
    var fehler by remember { mutableStateOf<String?>(null) }; fehler?.let { Schrift(tr("Nicht gespeichert: {0}", it), fett = true, farbe = f.akzent) }
    val stand = rememberLazyListState(); LaunchedEffect(lauf.nummern.firstOrNull()) { if (lauf.nummern.isNotEmpty()) stand.scrollToItem(0) }
    LazyColumn(Modifier.testTag("ladenliste"), stand) { items(lauf.nummern, { it }) { nr ->
        val eigenes = quelle.bestand.alle.firstOrNull { quelle.sammlung.nummer(it) == nr }; val netz = lauf.gefunden[nr]
        val ausgabe = if (eigenes == null) netz?.eintrag?.let { Liste.andereAusgabe(quelle.bestand.eintraege, it, art) ?: Liste.andereAusgabe(quelle.bestand.wuensche, it, art) } else null; val b = eigenes ?: ausgabe
        Row(Modifier.fillMaxWidth().testTag("laden-$nr").clickable(enabled = b != null) { b?.let { oeffnen(it.id) } }.padding(vertical = 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Cover(b?.cover.orEmpty(), b?.titel ?: netz?.eintrag?.titel ?: "?", 48.dp)
            Column(Modifier.weight(1f)) {
                Schrift(when { eigenes?.wunsch == true -> tr("Steht auf deiner Wunschliste"); ausgabe?.wunsch == true -> tr("Wunschliste, andere Ausgabe"); eigenes != null -> if (eigenes.verliehenAn.isEmpty()) tr("Hast du schon") else tr("Hast du schon, verliehen an {0}", eigenes.verliehenAn); ausgabe != null -> tr("Hast du schon, andere Ausgabe"); netz == null -> tr("Diese Ausgabe hast du nicht, sucht nach anderen …")
                    netz.eintrag == null -> tr("Diese {0} hast du nicht", art.nummer.name); else -> tr("Hast du noch nicht") }, Modifier.testTag("urteil-$nr"), 18, true, if (b != null) f.akzent else f.text)
                Schrift(b?.titel ?: netz?.eintrag?.titel ?: "${art.nummer.name} $nr", zeilen = 2)
                val zusatz = when { b != null -> listOf(art.personen(b).joinToString(", "), art.zustand?.let { if (art.erledigt(b)) it.ja else it.nein }.orEmpty().lowercase(), ausgabe?.verliehenAn?.takeIf { it.isNotEmpty() }?.let { tr("verliehen an {0}", it) }.orEmpty()).filter { it.isNotEmpty() }.joinToString(" · ")
                    netz != null && netz.eintrag == null -> tr("Titel nicht gefunden oder kein Netz; andere Ausgaben sind nicht geprüft."); else -> netz?.eintrag?.let(art::personen)?.joinToString(", ").orEmpty() }
                if (zusatz.isNotEmpty()) Schrift(zusatz, gross = 14, farbe = f.leise, zeilen = 2)
                if (eigenes?.wunsch == true) Schild(tr("Habe ich jetzt"), true, "laden-erhalten-$nr") { fehler = quelle.erhalten(eigenes.id) }
                else if (b == null && netz != null) Schild(tr("Auf die Wunschliste"), kennung = "laden-wunsch-$nr") { ablauf.launch { quelle.anlegen(nr, true).let { if (it.id == null) fehler = it.meldung } } }
            }
        }
        Linie()
    } }
}
