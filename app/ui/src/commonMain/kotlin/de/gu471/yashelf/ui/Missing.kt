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
    Header(tr("What is missing"), back)
    if (all.isEmpty()) { Label(tr("Nothing is missing."), Modifier.testTag("missing-nothing"), tint = f.muted); return }
    val opened = all.map { it.first }.filter { kind.completable(it) && it.searched.isEmpty() }; val alreadySet = all.map { it.first }.filter { kind.completable(it) && it.searched.isNotEmpty() }
    FlowRow(Modifier.padding(bottom = 10.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        for (field in all.flatMap { it.second }.distinct().sortedBy { kind.fields.indexOf(it) }) Chip("${field.name}: ${all.count { field in it.second }}", only == field.key, "only-${field.key}") { only = if (only == field.key) null else field.key }
        if (running) Chip(tr("Searching …"), key = "search-running") {} else {
            if (opened.isNotEmpty()) Chip(tr("Search online for {0}", opened.size), true, "open-search") { load(opened.map { it.id }) }
            if (alreadySet.isNotEmpty()) Chip(tr("Search again for {0}", alreadySet.size), key = "search-again") { load(alreadySet.map { it.id }) } }
    }
    EdgeLine()
    LazyColumn(Modifier.fillMaxSize().testTag("missing-list")) { items(all.filter { (_, l) -> only == null || l.any { it.key == only } }, { it.first.id }) { (e, gaps) ->
        Column(Modifier.fillMaxWidth().testTag("missing-${e.id}").clickable { openAction(e.id) }) {
            Row(Modifier.padding(vertical = 10.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                Cover(e.cover, e.title, 44.dp)
                Column(Modifier.weight(1f)) {
                    Label(kind.name(e), isBold = true, rows = 2)
                    Label(tr("Missing:") + " " + gaps.joinToString(", ") { if (it == Field.DESCRIPTION && e.textPhoto.isNotEmpty()) tr("{0} (photo waiting)", it.name) else it.name }, Modifier.testTag("gaps-${e.id}"), 14, tint = f.accent, rows = 2)
                    if (kind.fromNetwork) Label(when { kind.number(e).isEmpty() -> tr("No {0}, please fill in by hand", kind.number.name); e.searched.isEmpty() -> tr("Not searched yet"); else -> tr("Searched on {0}, not found online", formatDate(e.searched)) }, Modifier.testTag("status-${e.id}"), 13, tint = f.muted)
                }
            }
            EdgeLine()
        } } }
}
