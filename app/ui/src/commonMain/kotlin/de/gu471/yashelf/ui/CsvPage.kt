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
    var columns by remember(table) { mutableStateOf(CsvImport.assignColumns(table, kind)) }; var effectiveMap by remember { mutableStateOf(false) }; var opened by remember { mutableStateOf<Int?>(null) }; var all by remember { mutableStateOf(false) }
    val initial = remember(table) { columns }
    val wholePlan = remember(table, library, columns, effectiveMap) { CsvImport.makePlan(table, columns, library, effectiveMap, today) }
    var discarded by remember(table) { mutableStateOf(emptySet<Pair<String, Field?>>()) }; val plan = remember(wholePlan, discarded) { wholePlan.without(discarded) }
    fun choose(what: Collection<Pair<String, Field?>>, takeOver: Boolean) { discarded = if (takeOver) discarded - what.toSet() else discarded + what }
    Header(tr("CSV-Import"), back) { if (!plan.isBlankResult) Chip(tr("Übernehmen"), true, "csv-uebernehmen") { adopt(plan) } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp), Arrangement.spacedBy(10.dp)) {
        Label(tr("{0}: {1} Zeilen. Gespeichert wird erst mit „Übernehmen“.", name, table.rows.size), tint = f.muted)
        val wishes = plan.new.count { it.wish }
        Label(listOfNotNull(if (wishes > 0) tr("{0} neu, davon {1} Wünsche", plan.new.size, wishes) else tr("{0} neu", plan.new.size), tr("{0} mit Änderungen", plan.changes.size), tr("{0} unverändert", plan.unchanged),
            if (plan.skipped.isEmpty()) null else tr("{0} ausgelassen", plan.skipped.size),
            (wholePlan.new.size - plan.new.size + wholePlan.changes.sumOf { it.second.size } - plan.changes.sumOf { it.second.size }).let { if (it == 0) null else tr("{0} verworfen", it) }).joinToString("\n"), Modifier.testTag("csv-stand"), isBold = true)
        Label(tr("Was schon in der App steht:"), tint = f.muted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Chip(tr("Nur Lücken füllen"), !effectiveMap, "csv-luecken") { effectiveMap = false }; Chip(tr("Tabelle gilt"), effectiveMap, "csv-gilt") { effectiveMap = true } }
        Label(if (effectiveMap) tr("Abweichende Angaben werden überschrieben. Leere Zellen löschen nichts.") else tr("Vorhandene Angaben bleiben, wie sie sind. „Tabelle gilt“ zeigt auch, was abweicht."), large = 13, tint = f.muted)
        Piece(tr("Ausgelassen"), plan.skipped, "csv-ausgelassen"); Piece(tr("Hinweise"), plan.hints, "csv-hinweise")

        EdgeLine(); Label(tr("Spalten"), isBold = true)
        @Composable fun column(i: Int) { val example = table.rows.firstNotNullOfOrNull { (_, z) -> z.getOrNull(i)?.trim()?.ifEmpty { null } }.orEmpty().replace('\n', ' ')
            Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) { Label("„${table.header[i]}“" + if (example.isEmpty()) "" else "  $example", large = 14, rows = 1)
                Chip("→ " + (columns[i]?.name ?: tr("weglassen")), columns[i] != null, "spalte-$i") { opened = if (opened == i) null else i }
                if (opened == i) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    fun assign(z: Field?) { columns = columns.toMutableList().also { it[i] = z }; opened = null }
                    Chip(tr("weglassen"), key = "ziel-weglassen") { assign(null) }; CsvImport.targetFields(kind).forEach { z -> Chip(z.name, key = "ziel-${z.secretKey}") { assign(z) } } } } }
        // Unknown ones first and always visible; recognized ones only on request
        val (recognized, foreign) = table.header.indices.partition { initial[it] != null }
        if (foreign.isNotEmpty()) Label(tr("Nicht erkannt. Antippen, um ein Feld zu wählen:"), tint = f.muted); foreign.forEach { column(it) }
        if (recognized.isNotEmpty()) Chip(tr("Erkannt: {0}", recognized.size), all, "csv-erkannt") { all = !all }
        if (all) recognized.forEach { column(it) }

        if (wholePlan.changes.isNotEmpty()) { EdgeLine(); val allChanges = wholePlan.changes.flatMap { (e, w) -> w.keys.map { e.id to it } }; val noneLeft = allChanges.all { it in discarded }
            Label(tr("Änderungen") + " (${wholePlan.changes.size})", isBold = true); Label(tr("Antippen, was gelten soll."), tint = f.muted)
            Chip(if (noneLeft) tr("Alle übernehmen") else tr("Alle verwerfen"), key = "aenderungen-alle") { choose(allChanges, noneLeft) } }
        Paged(wholePlan.changes, "csv-aenderungen") { (e, w) -> val fields = w.keys.map { e.id to it }; val removed = fields.all { it in discarded }
            Column(Modifier.fillMaxWidth().background(f.surface, RoundedCornerShape(12.dp)).padding(12.dp), Arrangement.spacedBy(8.dp)) { Label(kind.name(e), isBold = true)
                w.forEach { (field, new) -> val takeOver = (e.id to field) !in discarded; val (a, b) = compareText(field.readable(e[field], kind), field.readable(new, kind))
                    // Name and date of a loan only apply together
                    val including = if (field == Field.LENT_TO || field == Field.LENT_ON) fields.filter { it.second == Field.LENT_TO || it.second == Field.LENT_ON } else listOf(e.id to field)
                    Label(field.name, large = 13, tint = f.muted); ChoiceOption(tr("App"), a, !takeOver, "app-${e.id}-$field") { choose(including, false) }; ChoiceOption(tr("Tabelle"), b, takeOver, "tabelle-${e.id}-$field") { choose(including, true) } }
                if (w.size > 1) Chip(if (removed) tr("Alles übernehmen") else tr("Alles verwerfen"), key = "verwerfen-${e.id}") { choose(fields, removed) } } }

        if (wholePlan.new.isNotEmpty()) { EdgeLine(); Label(tr("Neu") + " (${wholePlan.new.size})", isBold = true) }
        Paged(wholePlan.new, "csv-neu") { e -> val takeOver = (e.id to null) !in discarded
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Label(kind.name(e), tint = if (takeOver) f.text else f.muted, rows = 2); kind.peopleField(e).joinToString(", ").let { if (it.isNotEmpty()) Label(it, large = 13, tint = f.muted, rows = 1) } }
                Chip(if (takeOver) tr("Verwerfen") else tr("Verworfen"), !takeOver, "neu-${e.id}") { choose(listOf(e.id to null), !takeOver) } } }
    }
}

internal fun Field.readable(w: String, kind: CollectionType) = when { w.isEmpty() -> tr("leer"); this == Field.GENRES -> w.asLines().joinToString(", ", transform = kind::genreLabel); this.kind == Kind.YES_NO -> tr("Ja"); else -> displayText(w) }

/** Let long texts that start the same begin only shortly before the first difference, otherwise both would look the same. */
internal fun compareText(a: String, b: String): Pair<String, String> { val correlation = a.commonPrefixWith(b).length; if (correlation < 80) return a to b
    val ab = a.lastIndexOf(' ', correlation - 30).let { if (it < 0) correlation - 30 else it + 1 }; return "… " + a.drop(ab) to "… " + b.drop(ab) }

/** One of the two values; the chosen one is outlined and ticked. */
@Composable private fun ChoiceOption(source: String, value: String, enabled: Boolean, key: String, onTap: () -> Unit) { val f = LocalPalette.current; val form = RoundedCornerShape(8.dp)
    Row(Modifier.fillMaxWidth().testTag(key).clip(form).background(f.background).border(if (enabled) 2.dp else 1.dp, if (enabled) f.accent else f.edgeLine, form).clickable(onClick = onTap).padding(10.dp, 7.dp), Arrangement.spacedBy(8.dp)) {
        Label((if (enabled) "✓ " else "") + source, Modifier.width(76.dp), 13, enabled, if (enabled) f.accent else f.muted); Label(value, Modifier.weight(1f), 14, tint = if (enabled) f.text else f.muted, rows = 4) } }

/** The first items of a list; tapping shows more. */
@Composable private fun <T> Paged(listing: List<T>, key: String, piece: @Composable (T) -> Unit) { var surplus by remember(key) { mutableStateOf(1) }; val reveal = surplus * 50 - 42
    listing.take(reveal).forEach { piece(it) }; if (listing.size > reveal) Chip(tr("{0} weitere", listing.size - reveal), key = "$key-mehr") { surplus++ } }

/** Heading and the first rows of a list. */
@Composable private fun Piece(title: String, rows: List<String>, key: String) { if (rows.isEmpty()) return;
    Column(Modifier.testTag(key), Arrangement.spacedBy(4.dp)) { Label("$title (${rows.size})", isBold = true); Paged(rows, key) { Label(it, large = 14, rows = 3) } } }
