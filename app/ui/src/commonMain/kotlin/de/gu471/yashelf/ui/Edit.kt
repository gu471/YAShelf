package de.gu471.yashelf.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.*
import androidx.compose.ui.unit.dp
import de.gu471.yashelf.*

/** Draft of an entry; the button saves only the changed fields. */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun EditPage(b: Item, library: Library, back: () -> Unit, createGenre: (String) -> Boolean, deleteEntry: () -> Unit, save: (Map<Field, String>) -> Unit) {
    val f = LocalPalette.current; val kind = library.collection; val atStart = remember(b.id) { kind.fields.associateWith { b[it] } }
    var values by remember(b.id) { mutableStateOf(atStart) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var question by remember { mutableStateOf<String?>(null) }   // "discard" or "delete"
    val changed = values.filter { it.value.trim() != atStart.getValue(it.key) }.mapValues { it.value.trim() }
    fun putValue(field: Field, w: String) { values = values + (field to w); errorText = null }
    fun toggle(field: Field, item: String) { val l = values.getValue(field).asLines(); putValue(field, (if (item in l) l - item else l + item).joinedText()) }
    Header(tr("Edit"), { if (changed.isEmpty()) back() else question = "discard" }) {
        Chip(tr("Save"), changed.isNotEmpty(), "save") { errorText = changed.firstNotNullOfOrNull { (k, w) -> k.checkNow(w) }; if (errorText == null) save(changed.mapValues { (k, w) -> if (k.kind == Kind.RATING) w.replace(',', '.') else w }) } }
    errorText?.let { Label(it, Modifier.padding(bottom = 10.dp), isBold = true, tint = f.accent) }
    question?.let { what -> Row(Modifier.padding(bottom = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Label(if (what == "delete") kind.texts.deleteQuestion + " " + tr("You can restore it from the trash.") else tr("Discard changes?"), isBold = true)
        Chip(tr("Yes"), true, "confirm-yes") { if (what == "delete") deleteEntry() else back() }; Chip(tr("No"), key = "confirm-no") { question = null } } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).widthIn(max = 820.dp).padding(bottom = 24.dp), Arrangement.spacedBy(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip(tr("I have it"), values[Field.WISH].isNullOrEmpty(), "is-owned") { putValue(Field.WISH, "") }; Chip(tr("Wish"), values[Field.WISH] == "yes", "is-wish") { putValue(Field.WISH, "yes") } }
        if (Field.GENRES in kind.fields) Selection(tr("Genres"), values[Field.GENRES].orEmpty().asLines(), library.genres, "genre", tr("New genre"), { toggle(Field.GENRES, it) }, kind::genreLabel) { g -> if (createGenre(g)) toggle(Field.GENRES, g) }
        val tags = values.getValue(Field.TAGS).asLines()
        Selection(tr("Tags"), tags, library.items.flatMap { it.tags }.distinct().sortedBy(::sortForm), "tag", tr("New tag"), { toggle(Field.TAGS, it) }) { toggle(Field.TAGS, it) }
        val suggestions = b.keywords.filter { v -> (tags + values[Field.GENRES].orEmpty().asLines()).none { sortForm(it) == sortForm(v) } }
        if (suggestions.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Label(tr("Suggestions from the publisher, tap to add as a tag"), large = 13, tint = f.muted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { suggestions.forEach { v -> Chip("+ $v", key = "suggestion-$v") { toggle(Field.TAGS, v) } } }
        }
        for (field in kind.fields.filter { it.input }) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Label(field.name + field.kind.extraInfo, large = 13, tint = f.muted); InputLine(values.getValue(field), "", "field-${field.key}", Modifier.fillMaxWidth(), field.kind == Kind.MULTILINE_TEXT || field.kind == Kind.LIST) { putValue(field, it) } }
        Chip(tr("Delete {0:lower} …", kind.singular), key = "delete") { question = "delete" }
    }
}

/** Chips for selecting and deselecting, followed by a field for new ones (Enter or "+"). */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Selection(title: String, chosen: List<String>, all: List<String>, kind: String, newText: String, toggle: (String) -> Unit, displayText: (String) -> String = { it }, new: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    val createEntry = { val t = text.replace('\n', ' ').trim(); if (t.isNotEmpty()) {
        val present = (all + chosen).firstOrNull { sortForm(it) == sortForm(t) || sortForm(displayText(it)) == sortForm(t) }   // "horror" means the existing "Horror"
        if (present == null) new(t) else if (present !in chosen) toggle(present); text = "" } }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Label(title, large = 13, tint = LocalPalette.current.muted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            (all + chosen).distinct().forEach { g -> Chip(displayText(g), g in chosen, "choice-$kind-$g") { toggle(g) } }
            InputLine(text, newText, "new-$kind", Modifier.width(170.dp).onPreviewKeyEvent { if (it.key == Key.Enter && it.type == KeyEventType.KeyDown) { createEntry(); true } else false }) { text = it }
            Chip("+", key = "new-$kind-ok") { createEntry() }
        }
    }
}
