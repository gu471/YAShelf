package de.gu471.yashelf.ui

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

/** Which entries have gaps, and has the network already been searched? Searching happens only at the press of a button; the result is kept ([Field.SEARCHED]). */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun MissingPage(library: Library, running: Boolean, back: () -> Unit, openAction: (String) -> Unit, load: (List<String>) -> Unit) {
    val kind = library.collection; val f = LocalPalette.current; var only by rememberSaveable { mutableStateOf<String?>(null) }
    val all = remember(library) { Listing.sortedItems(library.items.filter { kind.missing(it).isNotEmpty() }, Sorting.TITLE).map { it to kind.missing(it) } }
    Header(tr("Was fehlt"), back)
    if (all.isEmpty()) { Label(tr("Es fehlt nichts."), Modifier.testTag("fehlt-nichts"), tint = f.muted); return }
    val opened = all.map { it.first }.filter { kind.completable(it) && it.wanted.isEmpty() }; val alreadySet = all.map { it.first }.filter { kind.completable(it) && it.wanted.isNotEmpty() }
    FlowRow(Modifier.padding(bottom = 10.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        for (field in all.flatMap { it.second }.distinct().sortedBy { kind.fields.indexOf(it) }) Chip("${field.name}: ${all.count { field in it.second }}", only == field.secretKey, "nur-${field.secretKey}") { only = if (only == field.secretKey) null else field.secretKey }
        if (running) Chip(tr("Sucht …"), key = "suche-laeuft") {} else {
            if (opened.isNotEmpty()) Chip(tr("{0} im Netz suchen", opened.size), true, "offene-suchen") { load(opened.map { it.id }) }
            if (alreadySet.isNotEmpty()) Chip(tr("{0} erneut suchen", alreadySet.size), key = "erneut-suchen") { load(alreadySet.map { it.id }) } }
    }
    EdgeLine()
    LazyColumn(Modifier.fillMaxSize().testTag("fehltliste")) { items(all.filter { (_, l) -> only == null || l.any { it.secretKey == only } }, { it.first.id }) { (e, gaps) ->
        Column(Modifier.fillMaxWidth().testTag("fehlt-${e.id}").clickable { openAction(e.id) }) {
            Row(Modifier.padding(vertical = 10.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                Cover(e.cover, e.title, 44.dp)
                Column(Modifier.weight(1f)) {
                    Label(kind.name(e), isBold = true, rows = 2)
                    Label(tr("Fehlt:") + " " + gaps.joinToString(", ") { if (it == Field.DESCRIPTION && e.textPhoto.isNotEmpty()) tr("{0} (Foto wartet)", it.name) else it.name }, Modifier.testTag("luecken-${e.id}"), 14, tint = f.accent, rows = 2)
                    if (kind.fromNetwork) Label(when { kind.number(e).isEmpty() -> tr("Ohne {0}, bitte von Hand ergänzen", kind.number.name); e.wanted.isEmpty() -> tr("Noch nicht gesucht"); else -> tr("Am {0} gesucht, im Netz nicht gefunden", formatDate(e.wanted)) }, Modifier.testTag("stand-${e.id}"), 13, tint = f.muted)
                }
            }
            EdgeLine()
        } } }
}
