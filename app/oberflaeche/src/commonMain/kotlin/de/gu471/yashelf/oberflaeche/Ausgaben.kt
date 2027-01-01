package de.gu471.yashelf.oberflaeche

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.gu471.yashelf.*
import kotlinx.coroutines.launch

/** Kennt keine Quelle die Nummer, hilft oft eine andere Ausgabe desselben Werks. Übernommen wird nur, was in jeder Ausgabe gleich ist ([Sammlung.werkFelder]). */
@Composable internal fun AusgabenSeite(b: Eintrag, quelle: Quelle, zurueck: () -> Unit, uebernehmen: (Map<Feld, String>) -> Unit) {
    val art = quelle.sammlung; val f = LocalFarben.current; val ablauf = rememberCoroutineScope()
    var titel by remember(b.id) { mutableStateOf(b.titel) }; var person by remember(b.id) { mutableStateOf(art.personen(b).firstOrNull().orEmpty()) }
    var laeuft by remember { mutableStateOf(false) }; var ergebnis by remember(b.id) { mutableStateOf<Datenquelle.Ausgaben?>(null) }
    val los = { if (!laeuft && titel.isNotBlank()) { laeuft = true; ergebnis = null; ablauf.launch { try { ergebnis = quelle.ausgaben(titel, person) } finally { laeuft = false } } } }
    val mitEnter = Modifier.fillMaxWidth().onPreviewKeyEvent { if (it.key == Key.Enter && it.type == KeyEventType.KeyDown) { los(); true } else false }
    Kopf(tr("Andere Ausgabe suchen"), zurueck)
    LazyColumn(Modifier.fillMaxSize().widthIn(max = 820.dp).testTag("ausgabenliste")) {
        item { Column(Modifier.padding(bottom = 14.dp), Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Cover(b.cover, b.titel, 110.dp)
                Column(Modifier.weight(1f), Arrangement.spacedBy(10.dp)) {
                    Eingabezeile(titel, Feld.TITEL.name, "ausgabe-titel", mitEnter) { titel = it }
                    if (art.personen != null) Eingabezeile(person, art.texte.person, "ausgabe-person", mitEnter) { person = it }
                    Schild(if (laeuft) tr("Sucht …") else tr("Suchen"), !laeuft && titel.isNotBlank(), "ausgabe-los") { los() }
                }
            }
            Schrift(tr("Antippen übernimmt, was noch leer ist: {0}. Alles andere gehört zur jeweiligen Ausgabe und bleibt frei.", art.werkFelder.joinToString(", ") { it.name }), gross = 14, farbe = f.leise)
            ergebnis?.let { e -> if (e.fehler != null || e.treffer.isEmpty()) Schrift(e.fehler?.let { tr("Keine Verbindung ({0}).", it) } ?: tr("Nichts gefunden. Titel und mehr lassen sich unter „Bearbeiten“ eintragen."), Modifier.testTag("ausgabe-stand"), fett = true) }
        } }
        items(ergebnis?.treffer.orEmpty(), { it.id }) { a ->
            Column(Modifier.fillMaxWidth().testTag("ausgabe-${a.id}").clickable { uebernehmen(art.vonAusgabe(b, a)) }) {
                Linie()
                Column(Modifier.padding(vertical = 10.dp)) {
                    Schrift(listOf(a.titel, a.untertitel).filter { it.isNotEmpty() }.joinToString(". "), gross = 17, fett = true, zeilen = 2)
                    for (z in listOf(art.personen(a).joinToString(", "), a.reiheMitBand)) if (z.isNotEmpty()) Schrift(z, gross = 14, zeilen = 2)
                    // nur zum Wiedererkennen, wird nicht übernommen
                    val ausgabe = art.felder.filter { it.info && it !in art.werkFelder && a[it].isNotEmpty() }.joinToString(" · ") { "${it.name}: ${it.anzeige(a[it])}" }
                    if (ausgabe.isNotEmpty()) Schrift(ausgabe, gross = 13, farbe = f.leise, zeilen = 2)
                }
            }
        }
    }
}
