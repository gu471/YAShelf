package de.gu471.yashelf.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.gu471.yashelf.*

/** Preview of an import: look first, assign columns, then apply. Nothing is saved until then. */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun CsvPage(name: String, table: Table, library: Library, today: String, back: () -> Unit, adopt: (Importplan) -> Unit) {
    val f = LocalPalette.current; val kind = library.collection
    var columns by remember(table) { mutableStateOf(CsvImport.assignColumns(table, kind)) }; var tableWins by remember { mutableStateOf(false) }; var opened by remember { mutableStateOf<Int?>(null) }; var all by remember { mutableStateOf(false) }
    val initial = remember(table) { columns }
    val wholePlan = remember(table, library, columns, tableWins) { CsvImport.makePlan(table, columns, library, tableWins, today) }
    var discarded by remember(table) { mutableStateOf(emptySet<Pair<String, Field?>>()) }; val plan = remember(wholePlan, discarded) { wholePlan.without(discarded) }
    fun choose(what: Collection<Pair<String, Field?>>, takeOver: Boolean) { discarded = if (takeOver) discarded - what.toSet() else discarded + what }
    Header(tr("CSV import"), back) { if (!plan.isBlankResult) Chip(tr("Use"), true, "csv-use") { adopt(plan) } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp), Arrangement.spacedBy(10.dp)) {
        Label(tr("{0}: {1} rows. Nothing is saved until you tap “Use”.", name, table.rows.size), tint = f.muted)
        val wishes = plan.new.count { it.wish }
        Label(listOfNotNull(if (wishes > 0) tr("{0} new, {1} of them wishes", plan.new.size, wishes) else tr("{0} new", plan.new.size), tr("{0} with changes", plan.changes.size), tr("{0} unchanged", plan.unchanged),
            if (plan.skipped.isEmpty()) null else tr("{0} skipped", plan.skipped.size),
            (wholePlan.new.size - plan.new.size + wholePlan.changes.sumOf { it.second.size } - plan.changes.sumOf { it.second.size }).let { if (it == 0) null else tr("{0} discarded", it) }).joinToString("\n"), Modifier.testTag("csv-status"), isBold = true)
        Label(tr("What is already in the app:"), tint = f.muted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Chip(tr("Only fill gaps"), !tableWins, "csv-gaps") { tableWins = false }; Chip(tr("Table wins"), tableWins, "csv-table-wins") { tableWins = true } }
        Label(if (tableWins) tr("Differing details are overwritten. Empty cells delete nothing.") else tr("Existing details stay as they are. “Table wins” also shows what differs."), large = 13, tint = f.muted)
        Piece(tr("Skipped"), plan.skipped, "csv-skipped"); Piece(tr("Hints"), plan.hints, "csv-notes")

        EdgeLine(); Label(tr("Columns"), isBold = true)
        @Composable fun column(i: Int) { val example = table.rows.firstNotNullOfOrNull { (_, z) -> z.getOrNull(i)?.trim()?.ifEmpty { null } }.orEmpty().replace('\n', ' ')
            Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) { Label("„${table.header[i]}“" + if (example.isEmpty()) "" else "  $example", large = 14, rows = 1)
                Chip("→ " + (columns[i]?.name ?: tr("leave out")), columns[i] != null, "column-$i") { opened = if (opened == i) null else i }
                if (opened == i) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    fun assign(z: Field?) { columns = columns.toMutableList().also { it[i] = z }; opened = null }
                    Chip(tr("leave out"), key = "target-leave-out") { assign(null) }; CsvImport.targetFields(kind).forEach { z -> Chip(z.name, key = "target-${z.key}") { assign(z) } } } } }
        // Unknown ones first and always visible; recognized ones only on request
        val (recognized, foreign) = table.header.indices.partition { initial[it] != null }
        if (foreign.isNotEmpty()) Label(tr("Not recognised. Tap to choose a field:"), tint = f.muted); foreign.forEach { column(it) }
        if (recognized.isNotEmpty()) Chip(tr("Recognised: {0}", recognized.size), all, "csv-recognized") { all = !all }
        if (all) recognized.forEach { column(it) }

        if (wholePlan.changes.isNotEmpty()) { EdgeLine(); val allChanges = wholePlan.changes.flatMap { (e, w) -> w.keys.map { e.id to it } }; val noneLeft = allChanges.all { it in discarded }
            Label(tr("Changes") + " (${wholePlan.changes.size})", isBold = true); Label(tr("Tap what should apply."), tint = f.muted)
            Chip(if (noneLeft) tr("Use all") else tr("Discard all"), key = "changes-all") { choose(allChanges, noneLeft) } }
        Paged(wholePlan.changes, "csv-changes") { (e, w) -> val fields = w.keys.map { e.id to it }; val removed = fields.all { it in discarded }
            Column(Modifier.fillMaxWidth().background(f.surface, RoundedCornerShape(12.dp)).padding(12.dp), Arrangement.spacedBy(8.dp)) { Label(kind.name(e), isBold = true)
                w.forEach { (field, new) -> val takeOver = (e.id to field) !in discarded; val (a, b) = compareText(field.readable(e[field], kind), field.readable(new, kind))
                    // Name and date of a loan only apply together
                    val including = if (field == Field.LENT_TO || field == Field.LENT_ON) fields.filter { it.second == Field.LENT_TO || it.second == Field.LENT_ON } else listOf(e.id to field)
                    Label(field.name, large = 13, tint = f.muted); ChoiceOption(tr("App"), a, !takeOver, "app-${e.id}-$field") { choose(including, false) }; ChoiceOption(tr("Table"), b, takeOver, "table-${e.id}-$field") { choose(including, true) } }
                if (w.size > 1) Chip(if (removed) tr("Use everything") else tr("Discard everything"), key = "discard-${e.id}") { choose(fields, removed) } } }

        if (wholePlan.new.isNotEmpty()) { EdgeLine(); Label(tr("New") + " (${wholePlan.new.size})", isBold = true) }
        Paged(wholePlan.new, "csv-new") { e -> val takeOver = (e.id to null) !in discarded
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Label(kind.name(e), tint = if (takeOver) f.text else f.muted, rows = 2); kind.peopleField(e).joinToString(", ").let { if (it.isNotEmpty()) Label(it, large = 13, tint = f.muted, rows = 1) } }
                Chip(if (takeOver) tr("Discard") else tr("Discarded"), !takeOver, "new-${e.id}") { choose(listOf(e.id to null), !takeOver) } } }
    }
}

internal fun Field.readable(w: String, kind: CollectionType) = when { w.isEmpty() -> tr("empty"); this == Field.GENRES -> w.asLines().joinToString(", ", transform = kind::genreLabel); this.kind == Kind.YES_NO -> tr("Yes"); else -> displayText(w) }

/** Let long texts that start the same begin only shortly before the first difference, otherwise both would look the same. */
internal fun compareText(a: String, b: String): Pair<String, String> { val correlation = a.commonPrefixWith(b).length; if (correlation < 80) return a to b
    val ab = a.lastIndexOf(' ', correlation - 30).let { if (it < 0) correlation - 30 else it + 1 }; return "… " + a.drop(ab) to "… " + b.drop(ab) }

/** One of the two values; the chosen one is outlined and ticked. */
@Composable private fun ChoiceOption(source: String, value: String, enabled: Boolean, key: String, onTap: () -> Unit) { val f = LocalPalette.current; val form = RoundedCornerShape(8.dp)
    Row(Modifier.fillMaxWidth().testTag(key).clip(form).background(f.background).border(if (enabled) 2.dp else 1.dp, if (enabled) f.accent else f.edgeLine, form).clickable(onClick = onTap).padding(10.dp, 7.dp), Arrangement.spacedBy(8.dp)) {
        Label((if (enabled) "✓ " else "") + source, Modifier.width(76.dp), 13, enabled, if (enabled) f.accent else f.muted); Label(value, Modifier.weight(1f), 14, tint = if (enabled) f.text else f.muted, rows = 4) } }

/** The first items of a list; tapping shows more. */
@Composable private fun <T> Paged(listing: List<T>, key: String, piece: @Composable (T) -> Unit) { var surplus by remember(key) { mutableStateOf(1) }; val reveal = surplus * 50 - 42
    listing.take(reveal).forEach { piece(it) }; if (listing.size > reveal) Chip(tr("{0} more", listing.size - reveal), key = "$key-more") { surplus++ } }

/** Heading and the first rows of a list. */
@Composable private fun Piece(title: String, rows: List<String>, key: String) { if (rows.isEmpty()) return;
    Column(Modifier.testTag(key), Arrangement.spacedBy(4.dp)) { Label("$title (${rows.size})", isBold = true); Paged(rows, key) { Label(it, large = 14, rows = 3) } } }
