package de.gu471.yashelf.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.gu471.yashelf.*

/** Rename, merge, delete tags and genres. [applyEdits]: field, previous name, new name (null = delete). */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun OrganizePage(library: Library, back: () -> Unit, reveal: (Field, String) -> Unit, applyEdits: (Field, String, String?) -> Unit) {
    val kind = library.collection; val f = LocalPalette.current; var field by remember { mutableStateOf(Field.TAGS) }; var opened by remember { mutableStateOf<String?>(null) }; val genre = field == Field.GENRES
    fun name(w: String) = if (genre) kind.genreLabel(w) else w
    Header(if (Field.GENRES in kind.fields) tr("Tags und Genres") else tr("Tags"), back)
    if (Field.GENRES in kind.fields) Row(Modifier.padding(bottom = 10.dp), Arrangement.spacedBy(8.dp)) { Chip(tr("Tags"), !genre, "ordnen-tags") { field = Field.TAGS; opened = null }; Chip(tr("Genres"), genre, "ordnen-genres") { field = Field.GENRES; opened = null } }
    val who = remember(library, field) { val m = HashMap<String, MutableList<Item>>(); library.all.forEach { e -> e.listing(field).forEach { m.getOrPut(it) { ArrayList() }.add(e) } }; m }
    val fieldValues = (if (genre) library.genres + who.keys else who.keys.toList()).distinct().sortedBy { sortForm(name(it)) }
    if (fieldValues.isEmpty()) Label(tr("Noch keine Tags."), tint = f.muted)
    LazyColumn(Modifier.fillMaxSize().testTag("ordnen-liste"), contentPadding = PaddingValues(bottom = 24.dp)) { items(fieldValues, { it }) { w -> val slot = who[w].orEmpty(); val expanded = opened == w
        Column(Modifier.fillMaxWidth().background(if (expanded) f.surface else f.background, RoundedCornerShape(if (expanded) 12.dp else 0.dp)).padding(horizontal = if (expanded) 12.dp else 0.dp)) {
            Row(Modifier.fillMaxWidth().testTag("ordnen-$w").clickable { opened = if (expanded) null else w }.padding(vertical = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Label(name(w), Modifier.weight(1f), isBold = true); Label(if (slot.isEmpty()) tr("nicht benutzt") else tr("{0} {1}", slot.size, if (slot.size == 1) kind.singular else kind.plural), Modifier.testTag("dran-$w"), 14, tint = f.muted) }
            if (expanded) { var text by remember(w) { mutableStateOf(name(w)) }; var deleteEntry by remember(w) { mutableStateOf(false) }
                val new = text.replace('\n', ' ').trim(); val target = fieldValues.firstOrNull { it != w && sortForm(name(it)) == sortForm(new) }; val differs = new.isNotEmpty() && new != name(w)
                Column(Modifier.padding(bottom = 12.dp), Arrangement.spacedBy(10.dp)) {
                    if (!deleteEntry) { InputLine(text, "", "ordnen-name", Modifier.fillMaxWidth()) { text = it }
                        if (differs && target != null) Label(tr("„{0}“ gibt es schon. Beide werden zusammengelegt.", name(target)), Modifier.testTag("ordnen-hinweis"), 14, tint = f.accent)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (differs) Chip(if (target != null) tr("Zusammenlegen") else tr("Umbenennen"), true, "ordnen-umbenennen") { opened = null; applyEdits(field, w, target ?: new) }
                            if (slot.isNotEmpty()) Chip(tr("Anzeigen"), key = "ordnen-zeigen") { reveal(field, w) }
                            Chip(tr("Löschen …"), key = "ordnen-loeschen") { deleteEntry = true } } }
                    else { Label(if (slot.isEmpty()) tr("Wird nirgends benutzt.") else tr("Achtung, noch benutzt ({0} {1}): {2}", slot.size, if (slot.size == 1) kind.singular else kind.plural, slot.take(5).joinToString(", ") { "„${kind.name(it)}“" + if (it.wish) " (${tr("Wunsch")})" else "" } + if (slot.size > 5) " …" else ""),
                            Modifier.testTag("ordnen-hinweis"), 14, slot.isNotEmpty(), if (slot.isEmpty()) f.muted else f.accent)
                        if (slot.isNotEmpty()) Label(if (genre) tr("Beim Löschen verlieren sie dieses Genre. Sonst ändert sich an ihnen nichts.") else tr("Beim Löschen verlieren sie diesen Tag. Sonst ändert sich an ihnen nichts."), large = 14)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip(tr("Löschen"), true, "ordnen-loeschen-ja") { opened = null; applyEdits(field, w, null) }; Chip(tr("Abbrechen"), key = "ordnen-loeschen-nein") { deleteEntry = false } } } } } }
        if (!expanded) EdgeLine() } }
}
