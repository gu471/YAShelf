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
    Column(Modifier.fillMaxWidth().background(f.surface, RoundedCornerShape(12.dp)).padding(12.dp).testTag("lending"), Arrangement.spacedBy(8.dp)) {
        if (present.isNotEmpty()) Label(if (b.lentOn.isEmpty()) tr("Lent to {0}", present) else tr("Lent to {0} since {1}", present, formatDate(b.lentOn)), Modifier.testTag("lent-to"), isBold = true)
        if (!expanded) { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip(tr("It is back"), true, "got-back") { assign(mapOf(Field.LENT_TO to "", Field.LENT_ON to "")) }; Chip(tr("Change"), key = "lending-change") { setExpanded(true) } }; return@Column }
        var name by remember { mutableStateOf(present) }; var tag by remember { mutableStateOf(formatDate(b.lentOn.ifEmpty { today })) }; var errorText by remember { mutableStateOf<String?>(null) }
        val names = library.items.map { it.lentTo }.filter { it.isNotEmpty() }.distinct().sortedBy(::sortForm)
        Label(tr("To whom?"), large = 13, tint = f.muted); InputLine(name, tr("Name or initials"), "lending-name", Modifier.widthIn(max = 420.dp)) { name = it; errorText = null }
        if (names.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { names.forEach { n -> Chip(n, n == name, "lending-to-$n") { name = n; errorText = null } } }
        Label(tr("Since when?"), large = 13, tint = f.muted); InputLine(tag, formatDate(today), "lending-day", Modifier.widthIn(max = 160.dp)) { tag = it; errorText = null }
        errorText?.let { Label(it, Modifier.testTag("lending-error"), isBold = true, tint = f.accent) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(tr("Save"), name.isNotBlank(), "lending-save") { val n = name.replace('\n', ' ').trim(); val since = parseDate(tag)
                if (n.isEmpty()) errorText = tr("Please enter a name.") else if (since == null) errorText = tr("Please enter a date like {0}.", formatDate(today))
                else { val new = mapOf(Field.LENT_TO to (names.firstOrNull { sortForm(it) == sortForm(n) && it != present } ?: n), Field.LENT_ON to since); if (new.all { (k, w) -> b[k] == w }) setExpanded(false) else assign(new) } }
            Chip(tr("Cancel"), key = "lending-cancel") { setExpanded(false) } }
    }
}
