package de.gu471.yashelf.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.gu471.yashelf.*

/** On the page of an entry: lend out, correct details, get it back. Back means: empty both fields. */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun Lending(b: Item, library: Library, today: String, expanded: Boolean, setExpanded: (Boolean) -> Unit, assign: (Map<Field, String>) -> Unit) {
    val f = LocalPalette.current; val present = b.lentTo; if (present.isEmpty() && !expanded) return
    Column(Modifier.fillMaxWidth().background(f.surface, RoundedCornerShape(12.dp)).padding(12.dp).testTag("verleih"), Arrangement.spacedBy(8.dp)) {
        if (present.isNotEmpty()) Label(if (b.lentOn.isEmpty()) tr("Verliehen an {0}", present) else tr("Verliehen an {0} seit {1}", present, formatDate(b.lentOn)), Modifier.testTag("verliehen-an"), isBold = true)
        if (!expanded) { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip(tr("Ist zurück"), true, "zurueckbekommen") { assign(mapOf(Field.LENT_TO to "", Field.LENT_ON to "")) }; Chip(tr("Ändern"), key = "verleih-aendern") { setExpanded(true) } }; return@Column }
        var name by remember { mutableStateOf(present) }; var tag by remember { mutableStateOf(formatDate(b.lentOn.ifEmpty { today })) }; var errorText by remember { mutableStateOf<String?>(null) }
        val names = library.items.map { it.lentTo }.filter { it.isNotEmpty() }.distinct().sortedBy(::sortForm)
        Label(tr("An wen?"), large = 13, tint = f.muted); InputLine(name, tr("Name oder Kürzel"), "verleih-name", Modifier.widthIn(max = 420.dp)) { name = it; errorText = null }
        if (names.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { names.forEach { n -> Chip(n, n == name, "verleih-an-$n") { name = n; errorText = null } } }
        Label(tr("Seit wann?"), large = 13, tint = f.muted); InputLine(tag, formatDate(today), "verleih-tag", Modifier.widthIn(max = 160.dp)) { tag = it; errorText = null }
        errorText?.let { Label(it, Modifier.testTag("verleih-fehler"), isBold = true, tint = f.accent) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(tr("Speichern"), name.isNotBlank(), "verleih-speichern") { val n = name.replace('\n', ' ').trim(); val since = parseDate(tag)
                if (n.isEmpty()) errorText = tr("Bitte einen Namen eintragen.") else if (since == null) errorText = tr("Bitte ein Datum wie {0} eintragen.", formatDate(today))
                else { val new = mapOf(Field.LENT_TO to (names.firstOrNull { sortForm(it) == sortForm(n) && it != present } ?: n), Field.LENT_ON to since); if (new.all { (k, w) -> b[k] == w }) setExpanded(false) else assign(new) } }
            Chip(tr("Abbrechen"), key = "verleih-abbrechen") { setExpanded(false) } }
    }
}
