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
    Header(if (Field.GENRES in kind.fields) tr("Tags and genres") else tr("Tags"), back)
    if (Field.GENRES in kind.fields) Row(Modifier.padding(bottom = 10.dp), Arrangement.spacedBy(8.dp)) { Chip(tr("Tags"), !genre, "organize-tags") { field = Field.TAGS; opened = null }; Chip(tr("Genres"), genre, "organize-genres") { field = Field.GENRES; opened = null } }
    val who = remember(library, field) { val m = HashMap<String, MutableList<Item>>(); library.all.forEach { e -> e.listing(field).forEach { m.getOrPut(it) { ArrayList() }.add(e) } }; m }
    val values = (if (genre) library.genres + who.keys else who.keys.toList()).distinct().sortedBy { sortForm(name(it)) }
    if (values.isEmpty()) Label(tr("No tags yet."), tint = f.muted)
    LazyColumn(Modifier.fillMaxSize().testTag("organize-list"), contentPadding = PaddingValues(bottom = 24.dp)) { items(values, { it }) { w -> val users = who[w].orEmpty(); val expanded = opened == w
        Column(Modifier.fillMaxWidth().background(if (expanded) f.surface else f.background, RoundedCornerShape(if (expanded) 12.dp else 0.dp)).padding(horizontal = if (expanded) 12.dp else 0.dp)) {
            Row(Modifier.fillMaxWidth().testTag("organize-$w").clickable { opened = if (expanded) null else w }.padding(vertical = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Label(name(w), Modifier.weight(1f), isBold = true); Label(if (users.isEmpty()) tr("not used") else tr("{0} {1:lower}", users.size, if (users.size == 1) kind.singular else kind.plural), Modifier.testTag("used-$w"), 14, tint = f.muted) }
            if (expanded) { var text by remember(w) { mutableStateOf(name(w)) }; var deleteEntry by remember(w) { mutableStateOf(false) }
                val new = text.replace('\n', ' ').trim(); val target = values.firstOrNull { it != w && sortForm(name(it)) == sortForm(new) }; val differs = new.isNotEmpty() && new != name(w)
                Column(Modifier.padding(bottom = 12.dp), Arrangement.spacedBy(10.dp)) {
                    if (!deleteEntry) { InputLine(text, "", "organize-name", Modifier.fillMaxWidth()) { text = it }
                        if (differs && target != null) Label(tr("“{0}” already exists. Both will be merged.", name(target)), Modifier.testTag("organize-notice"), 14, tint = f.accent)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (differs) Chip(if (target != null) tr("Combine") else tr("Rename"), true, "organize-rename") { opened = null; applyEdits(field, w, target ?: new) }
                            if (users.isNotEmpty()) Chip(tr("Show"), key = "organize-show") { reveal(field, w) }
                            Chip(tr("Delete …"), key = "organize-delete") { deleteEntry = true } } }
                    else { Label(if (users.isEmpty()) tr("Not used anywhere.") else tr("Careful, still in use ({0} {1:lower}): {2}", users.size, if (users.size == 1) kind.singular else kind.plural, users.take(5).joinToString(", ") { "„${kind.name(it)}“" + if (it.wish) " (${tr("Wish")})" else "" } + if (users.size > 5) " …" else ""),
                            Modifier.testTag("organize-notice"), 14, users.isNotEmpty(), if (users.isEmpty()) f.muted else f.accent)
                        if (users.isNotEmpty()) Label(if (genre) tr("Deleting removes this genre from them. Nothing else changes.") else tr("Deleting removes this tag from them. Nothing else changes."), large = 14)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip(tr("Delete"), true, "organize-delete-yes") { opened = null; applyEdits(field, w, null) }; Chip(tr("Cancel"), key = "organize-delete-no") { deleteEntry = false } } } } } }
        if (!expanded) EdgeLine() } }
}
