package de.gu471.yashelf.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.gu471.yashelf.*
import kotlinx.coroutines.launch

/** Input and results of a search by title and person, shared by both sides. */
private class EditionSearch(title: String, person: String) {
    var title by mutableStateOf(title); var person by mutableStateOf(person); var running by mutableStateOf(false); var outcome by mutableStateOf<DataSource.Editions?>(null)
    suspend fun go(source: Source) { if (running || title.isBlank()) return; running = true; outcome = null; try { outcome = source.editions(title, person) } finally { running = false } }
}

@Composable private fun SearchFields(s: EditionSearch, source: Source) { val uiScope = rememberCoroutineScope(); val kind = source.collection
    val enterModifier = Modifier.fillMaxWidth().onPreviewKeyEvent { if (it.key == Key.Enter && it.type == KeyEventType.KeyDown) { uiScope.launch { s.go(source) }; true } else false }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        InputLine(s.title, Field.TITLE.name, "edition-title", enterModifier) { s.title = it }
        if (kind.peopleField != null) InputLine(s.person, kind.texts.person, "edition-person", enterModifier) { s.person = it }
        Chip(if (s.running) tr("Searching …") else tr("Search"), !s.running && s.title.isNotBlank(), "edition-go") { uiScope.launch { s.go(source) } }
    }
}

@Composable private fun HitRow(a: Item, kind: CollectionType, onTap: () -> Unit, lowerEdge: @Composable () -> Unit = {}) { val f = LocalPalette.current
    Column(Modifier.fillMaxWidth().testTag("edition-${a.id}").clickable(onClick = onTap)) {
        EdgeLine()
        Column(Modifier.padding(vertical = 10.dp)) {
            Label(listOf(a.title, a.subtitle).filter { it.isNotEmpty() }.joinToString(". "), large = 17, isBold = true, rows = 2)
            for (z in listOf(kind.peopleField(a).joinToString(", "), a.seriesWithVolume)) if (z.isNotEmpty()) Label(z, large = 14, rows = 2)
            val edition = kind.fields.filter { it.info && it !in kind.workFields && a[it].isNotEmpty() }.joinToString(" · ") { "${it.name}: ${it.displayText(a[it])}" }
            if (edition.isNotEmpty()) Label(edition, large = 13, tint = f.muted, rows = 2)
            lowerEdge()
        }
    }
}

/** If no source knows the number, another edition of the same work often helps. Only what is the same in every edition is taken over ([CollectionType.workFields]). */
@Composable internal fun EditionsPage(b: Item, source: Source, back: () -> Unit, adopt: (Map<Field, String>) -> Unit) {
    val kind = source.collection; val f = LocalPalette.current; val s = remember(b.id) { EditionSearch(b.title, kind.peopleField(b).firstOrNull().orEmpty()) }
    Header(tr("Find another edition"), back)
    LazyColumn(Modifier.fillMaxSize().widthIn(max = 820.dp).testTag("edition-list")) {
        item { Column(Modifier.padding(bottom = 14.dp), Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { Cover(b.cover, b.title, 110.dp); Box(Modifier.weight(1f)) { SearchFields(s, source) } }
            Label(tr("Tap to fill in what is still empty: {0}. Everything else belongs to that particular edition and is left blank.", kind.workFields.joinToString(", ") { it.name }), large = 14, tint = f.muted)
            s.outcome?.let { e -> if (e.errorText != null || e.hits.isEmpty()) Label(e.errorText?.let { tr("No connection ({0}).", it) } ?: tr("Nothing found. You can enter the title and more under \"Edit\"."), Modifier.testTag("edition-status"), isBold = true) }
        } }
        items(kind.uniqueWorks(s.outcome?.hits.orEmpty()), { it.id }) { a -> HitRow(a, kind, { adopt(kind.fromEdition(b, a)) }) }
    }
}

/** Create new without a number: type title and person or read them with the camera, then take a result or create without one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun WithoutNumberPage(start: Page.WithoutNumber, source: Source, back: () -> Unit, finished: (String) -> Unit) {
    val kind = source.collection; val f = LocalPalette.current; val uiScope = rememberCoroutineScope(); val s = remember { EditionSearch(start.title, start.person) }; val camera = LocalDevice.current.textCamera
    var reading by remember { mutableStateOf(false) }; val collected = remember { TextLines() }; var rows by remember { mutableStateOf(emptyList<String>()) }; var forPerson by remember { mutableStateOf(false) }
    var opened by remember { mutableStateOf<String?>(null) }; var state by remember { mutableStateOf<Source.ActionResult?>(null) }; var wish by remember { mutableStateOf<Item?>(null) }; var saving by remember { mutableStateOf(false) }
    fun createEntry(e: Item, anyway: Boolean = false) { if (saving) return; saving = true; wish = e
        uiScope.launch { try { val r = source.createWithoutNumber(e, anyway); if (r.id != null && !r.duplicate) finished(r.id) else state = r } finally { saving = false } } }
    /** Wish from a search result: if it has a number, that comes along so that the in-store scan recognizes it. */
    fun bookmark(a: Item) { val nr = kind.number(a); if (nr.isEmpty()) { createEntry(kind.withoutNumber(a, true).including(Field.WISH, "yes")); return }; if (saving) return; saving = true; wish = null
        uiScope.launch { try { val r = source.createEntry(nr, true); if (r.id != null) finished(r.id) else state = r } finally { saving = false } } }
    // With a given series, search first and move the searched volume to the top
    LaunchedEffect(Unit) { if (start.title.isNotEmpty() && start.person.isNotEmpty()) s.go(source) }
    fun rank(a: Item) = if (start.series.isEmpty()) 0 else if (seriesForm(a.series) != seriesForm(start.series)) 2 else if (a.volume == start.volume) 0 else 1
    fun input() = Item("", mapOf(Field.TITLE to s.title.trim()) + (kind.peopleField?.let { mapOf(it to s.person.split(',', ';').map(String::trim).filter(String::isNotEmpty).joinedText()) } ?: emptyMap()) +
        mapOf(Field.SERIES to start.series, Field.VOLUME to start.volume).filterValues { it.isNotEmpty() } + if (start.wish) mapOf(Field.WISH to "yes") else emptyMap())
    Header(if (start.volume.isNotEmpty()) tr("{0}: wish for vol. {1}", start.series, start.volume) else if (start.wish) tr("Add a {0:lower} to the wish list", kind.singular) else tr("{0} without {1}", kind.singular, kind.number.name), back)
    LazyColumn(Modifier.fillMaxSize().widthIn(max = 820.dp).testTag("without-list")) {
        item { Column(Modifier.padding(bottom = 14.dp), Arrangement.spacedBy(12.dp)) {
            if (camera != null) {
                Chip(if (reading) tr("Camera off") else tr("Read with the camera"), reading, "without-camera") { reading = !reading }
                if (reading) { camera(Modifier.fillMaxWidth().height(260.dp)) { collected.adding(it); rows = collected.rows }
                    Label(tr("The title page inside works best: decorative lettering on the cover is often not recognised."), large = 14, tint = f.muted)
                    if (rows.isNotEmpty() && kind.peopleField != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Label(tr("Tap to fill:"), large = 14, tint = f.muted)
                        Chip(Field.TITLE.name, !forPerson, "for-title") { forPerson = false }; Chip(kind.texts.person, forPerson, "for-person") { forPerson = true } }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { rows.forEachIndexed { i, z -> Chip(z, key = "line-$i") {
                        if (forPerson) s.person = "${s.person} $z".trim() else s.title = "${s.title} $z".trim() } } } }
            }
            SearchFields(s, source)
            state?.let { e -> Label(e.statusMessage, Modifier.testTag("without-status"), isBold = true, tint = f.accent)
                if (e.duplicate) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip(tr("Open {0:lower}", kind.singular), true, "without-open") { e.id?.let(finished) }; Chip(tr("Add anyway"), key = "without-anyway") { wish?.let { createEntry(it, true) } } } }
            s.outcome?.let { e -> Label(when { e.errorText != null -> tr("No connection ({0}).", e.errorText!!); e.hits.isEmpty() -> tr("Nothing found."); else -> tr("{0} results. Tap the right one.", e.hits.size) }, Modifier.testTag("edition-status"), isBold = true)
                if (e.hits.size > 9) Label(tr("Too many? Add the publisher or year after the title and search again."), large = 14, tint = f.muted) }
            if (s.title.isNotBlank()) Chip(tr("Add without a result"), key = "without-create") { createEntry(input().let { e -> kind.withoutNumber(e, false).let { if (e.wish) it.including(Field.WISH, "yes") else it } }) }
        } }
        // Editions without a number first: your own item doesn't have one either, after all
        items(s.outcome?.hits.orEmpty().sortedWith(compareBy({ rank(it) }, { !start.wish && kind.number(it).isNotEmpty() })), { it.id }) { a -> HitRow(a, kind, { opened = if (opened == a.id) null else a.id }) {
            if (opened == a.id && start.wish) Chip(tr("Add to wish list"), true, "take-wish") { bookmark(a) }
            else if (opened == a.id) Column(Modifier.padding(top = 8.dp), Arrangement.spacedBy(6.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip(tr("Exactly my edition"), true, "take-exact") { createEntry(kind.withoutNumber(a, true)) }; Chip(tr("Another edition"), key = "take-other") { createEntry(kind.withoutNumber(a, false)) } }
                Label(tr("With \"Another edition\", publisher, year and pages stay empty."), large = 13, tint = f.muted) }
        } }
    }
}
