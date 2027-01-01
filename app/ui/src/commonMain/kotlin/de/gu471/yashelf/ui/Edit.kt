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
    var fieldValues by remember(b.id) { mutableStateOf(atStart) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var question by remember { mutableStateOf<String?>(null) }   // "verwerfen" or "loeschen"
    val changed = fieldValues.filter { it.value.trim() != atStart.getValue(it.key) }.mapValues { it.value.trim() }
    fun putValue(field: Field, w: String) { fieldValues = fieldValues + (field to w); errorText = null }
    fun toggle(field: Field, item: String) { val l = fieldValues.getValue(field).asLines(); putValue(field, (if (item in l) l - item else l + item).joinedText()) }
    Header(tr("Bearbeiten"), { if (changed.isEmpty()) back() else question = "verwerfen" }) {
        Chip(tr("Speichern"), changed.isNotEmpty(), "speichern") { errorText = changed.firstNotNullOfOrNull { (k, w) -> k.checkNow(w) }; if (errorText == null) save(changed.mapValues { (k, w) -> if (k.kind == Kind.RATING) w.replace(',', '.') else w }) } }
    errorText?.let { Label(it, Modifier.padding(bottom = 10.dp), isBold = true, tint = f.accent) }
    question?.let { what -> Row(Modifier.padding(bottom = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Label(if (what == "loeschen") kind.texts.deleteQuestion + " " + tr("Zurückholen geht über den Papierkorb.") else tr("Änderungen verwerfen?"), isBold = true)
        Chip(tr("Ja"), true, "frage-ja") { if (what == "loeschen") deleteEntry() else back() }; Chip(tr("Nein"), key = "frage-nein") { question = null } } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).widthIn(max = 820.dp).padding(bottom = 24.dp), Arrangement.spacedBy(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip(tr("Habe ich"), fieldValues[Field.WISH].isNullOrEmpty(), "ist-da") { putValue(Field.WISH, "") }; Chip(tr("Wunsch"), fieldValues[Field.WISH] == "ja", "ist-wunsch") { putValue(Field.WISH, "ja") } }
        if (Field.GENRES in kind.fields) Selection(tr("Genres"), fieldValues[Field.GENRES].orEmpty().asLines(), library.genres, "genre", tr("Neues Genre"), { toggle(Field.GENRES, it) }, kind::genreLabel) { g -> if (createGenre(g)) toggle(Field.GENRES, g) }
        val tags = fieldValues.getValue(Field.TAGS).asLines()
        Selection(tr("Tags"), tags, library.items.flatMap { it.tags }.distinct().sortedBy(::sortForm), "tag", tr("Neuer Tag"), { toggle(Field.TAGS, it) }) { toggle(Field.TAGS, it) }
        val suggestions = b.keywords.filter { v -> (tags + fieldValues[Field.GENRES].orEmpty().asLines()).none { sortForm(it) == sortForm(v) } }
        if (suggestions.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Label(tr("Vorschläge vom Verlag, antippen übernimmt als Tag"), large = 13, tint = f.muted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { suggestions.forEach { v -> Chip("+ $v", key = "vorschlag-$v") { toggle(Field.TAGS, v) } } }
        }
        for (field in kind.fields.filter { it.input }) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Label(field.name + field.kind.extraInfo, large = 13, tint = f.muted); InputLine(fieldValues.getValue(field), "", "feld-${field.secretKey}", Modifier.fillMaxWidth(), field.kind == Kind.MULTILINE_TEXT || field.kind == Kind.LIST) { putValue(field, it) } }
        Chip(tr("{0} löschen …", kind.singular), key = "loeschen") { question = "loeschen" }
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
            (all + chosen).distinct().forEach { g -> Chip(displayText(g), g in chosen, "wahl-$kind-$g") { toggle(g) } }
            InputLine(text, newText, "neu-$kind", Modifier.width(170.dp).onPreviewKeyEvent { if (it.key == Key.Enter && it.type == KeyEventType.KeyDown) { createEntry(); true } else false }) { text = it }
            Chip("+", key = "neu-$kind-ok") { createEntry() }
        }
    }
}
