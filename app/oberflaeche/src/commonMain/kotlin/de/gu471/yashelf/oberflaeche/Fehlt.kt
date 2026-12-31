package de.gu471.yashelf.oberflaeche

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.gu471.yashelf.*

/** Welche Einträge haben Lücken, und wurde im Netz schon gesucht? Gesucht wird nur auf Knopfdruck; das Ergebnis bleibt gespeichert ([Feld.GESUCHT]). */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun FehltSeite(bestand: Bestand, laeuft: Boolean, zurueck: () -> Unit, oeffnen: (String) -> Unit, laden: (List<String>) -> Unit) {
    val art = bestand.sammlung; val f = LocalFarben.current; var nur by rememberSaveable { mutableStateOf<String?>(null) }
    val alle = remember(bestand) { Liste.sortiert(bestand.eintraege.filter { art.fehlt(it).isNotEmpty() }, Sortierung.TITEL).map { it to art.fehlt(it) } }
    Kopf(tr("Was fehlt"), zurueck)
    if (alle.isEmpty()) { Schrift(tr("Es fehlt nichts."), Modifier.testTag("fehlt-nichts"), farbe = f.leise); return }
    val offen = alle.map { it.first }.filter { art.ergaenzbar(it) && it.gesucht.isEmpty() }; val schon = alle.map { it.first }.filter { art.ergaenzbar(it) && it.gesucht.isNotEmpty() }
    FlowRow(Modifier.padding(bottom = 10.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        for (feld in alle.flatMap { it.second }.distinct().sortedBy { art.felder.indexOf(it) }) Schild("${feld.name}: ${alle.count { feld in it.second }}", nur == feld.schluessel, "nur-${feld.schluessel}") { nur = if (nur == feld.schluessel) null else feld.schluessel }
        if (laeuft) Schild(tr("Sucht …"), kennung = "suche-laeuft") {} else {
            if (offen.isNotEmpty()) Schild(tr("{0} im Netz suchen", offen.size), true, "offene-suchen") { laden(offen.map { it.id }) }
            if (schon.isNotEmpty()) Schild(tr("{0} erneut suchen", schon.size), kennung = "erneut-suchen") { laden(schon.map { it.id }) } }
    }
    Linie()
    LazyColumn(Modifier.fillMaxSize().testTag("fehltliste")) { items(alle.filter { (_, l) -> nur == null || l.any { it.schluessel == nur } }, { it.first.id }) { (e, luecken) ->
        Column(Modifier.fillMaxWidth().testTag("fehlt-${e.id}").clickable { oeffnen(e.id) }) {
            Row(Modifier.padding(vertical = 10.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                Cover(e.cover, e.titel, 44.dp)
                Column(Modifier.weight(1f)) {
                    Schrift(art.name(e), fett = true, zeilen = 2)
                    Schrift(tr("Fehlt:") + " " + luecken.joinToString(", ") { if (it == Feld.BESCHREIBUNG && e.textfoto.isNotEmpty()) tr("{0} (Foto wartet)", it.name) else it.name }, Modifier.testTag("luecken-${e.id}"), 14, farbe = f.akzent, zeilen = 2)
                    if (art.ausDemNetz) Schrift(when { art.nummer(e).isEmpty() -> tr("Ohne {0}, bitte von Hand ergänzen", art.nummer.name); e.gesucht.isEmpty() -> tr("Noch nicht gesucht"); else -> tr("Am {0} gesucht, im Netz nicht gefunden", datum(e.gesucht)) }, Modifier.testTag("stand-${e.id}"), 13, farbe = f.leise)
                }
            }
            Linie()
        } } }
}
