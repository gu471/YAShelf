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
        InputLine(s.title, Field.TITLE.name, "ausgabe-titel", enterModifier) { s.title = it }
        if (kind.peopleField != null) InputLine(s.person, kind.texts.person, "ausgabe-person", enterModifier) { s.person = it }
        Chip(if (s.running) tr("Sucht …") else tr("Suchen"), !s.running && s.title.isNotBlank(), "ausgabe-los") { uiScope.launch { s.go(source) } }
    }
}

@Composable private fun HitRow(a: Item, kind: CollectionType, onTap: () -> Unit, lowerEdge: @Composable () -> Unit = {}) { val f = LocalPalette.current
    Column(Modifier.fillMaxWidth().testTag("ausgabe-${a.id}").clickable(onClick = onTap)) {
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
    Header(tr("Andere Ausgabe suchen"), back)
    LazyColumn(Modifier.fillMaxSize().widthIn(max = 820.dp).testTag("ausgabenliste")) {
        item { Column(Modifier.padding(bottom = 14.dp), Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { Cover(b.cover, b.title, 110.dp); Box(Modifier.weight(1f)) { SearchFields(s, source) } }
            Label(tr("Antippen übernimmt, was noch leer ist: {0}. Alles andere gehört zur jeweiligen Ausgabe und bleibt frei.", kind.workFields.joinToString(", ") { it.name }), large = 14, tint = f.muted)
            s.outcome?.let { e -> if (e.errorText != null || e.hits.isEmpty()) Label(e.errorText?.let { tr("Keine Verbindung ({0}).", it) } ?: tr("Nichts gefunden. Titel und mehr lassen sich unter „Bearbeiten“ eintragen."), Modifier.testTag("ausgabe-stand"), isBold = true) }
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
    fun bookmark(a: Item) { val nr = kind.number(a); if (nr.isEmpty()) { createEntry(kind.withoutNumber(a, true).including(Field.WISH, "ja")); return }; if (saving) return; saving = true; wish = null
        uiScope.launch { try { val r = source.createEntry(nr, true); if (r.id != null) finished(r.id) else state = r } finally { saving = false } } }
    // With a given series, search first and move the wanted volume to the top
    LaunchedEffect(Unit) { if (start.title.isNotEmpty() && start.person.isNotEmpty()) s.go(source) }
    fun rank(a: Item) = if (start.series.isEmpty()) 0 else if (seriesForm(a.series) != seriesForm(start.series)) 2 else if (a.volume == start.volume) 0 else 1
    fun input() = Item("", mapOf(Field.TITLE to s.title.trim()) + (kind.peopleField?.let { mapOf(it to s.person.split(',', ';').map(String::trim).filter(String::isNotEmpty).joinedText()) } ?: emptyMap()) +
        mapOf(Field.SERIES to start.series, Field.BAND to start.volume).filterValues { it.isNotEmpty() } + if (start.wish) mapOf(Field.WISH to "ja") else emptyMap())
    Header(if (start.volume.isNotEmpty()) tr("{0}: Band {1} vormerken", start.series, start.volume) else if (start.wish) tr("{0} vormerken", kind.singular) else tr("{0} ohne {1}", kind.singular, kind.number.name), back)
    LazyColumn(Modifier.fillMaxSize().widthIn(max = 820.dp).testTag("ohneliste")) {
        item { Column(Modifier.padding(bottom = 14.dp), Arrangement.spacedBy(12.dp)) {
            if (camera != null) {
                Chip(if (reading) tr("Kamera aus") else tr("Mit der Kamera lesen"), reading, "ohne-kamera") { reading = !reading }
                if (reading) { camera(Modifier.fillMaxWidth().height(260.dp)) { collected.adding(it); rows = collected.rows }
                    Label(tr("Am besten die Titelseite innen: Verzierte Schrift auf dem Cover wird oft nicht erkannt."), large = 14, tint = f.muted)
                    if (rows.isNotEmpty() && kind.peopleField != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Label(tr("Antippen für:"), large = 14, tint = f.muted)
                        Chip(Field.TITLE.name, !forPerson, "fuer-titel") { forPerson = false }; Chip(kind.texts.person, forPerson, "fuer-person") { forPerson = true } }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { rows.forEachIndexed { i, z -> Chip(z, key = "zeile-$i") {
                        if (forPerson) s.person = "${s.person} $z".trim() else s.title = "${s.title} $z".trim() } } } }
            }
            SearchFields(s, source)
            state?.let { e -> Label(e.statusMessage, Modifier.testTag("ohne-stand"), isBold = true, tint = f.accent)
                if (e.duplicate) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip(tr("{0} öffnen", kind.singular), true, "ohne-oeffnen") { e.id?.let(finished) }; Chip(tr("Trotzdem anlegen"), key = "ohne-trotzdem") { wish?.let { createEntry(it, true) } } } }
            s.outcome?.let { e -> Label(when { e.errorText != null -> tr("Keine Verbindung ({0}).", e.errorText!!); e.hits.isEmpty() -> tr("Nichts gefunden."); else -> tr("{0} Treffer. Passenden antippen.", e.hits.size) }, Modifier.testTag("ausgabe-stand"), isBold = true)
                if (e.hits.size > 9) Label(tr("Zu viele? Verlag oder Jahr hinter den Titel schreiben und noch einmal suchen."), large = 14, tint = f.muted) }
            if (s.title.isNotBlank()) Chip(tr("Ohne Treffer anlegen"), key = "ohne-anlegen") { createEntry(input().let { e -> kind.withoutNumber(e, false).let { if (e.wish) it.including(Field.WISH, "ja") else it } }) }
        } }
        // Editions without a number first: your own item doesn't have one either, after all
        items(s.outcome?.hits.orEmpty().sortedWith(compareBy({ rank(it) }, { !start.wish && kind.number(it).isNotEmpty() })), { it.id }) { a -> HitRow(a, kind, { opened = if (opened == a.id) null else a.id }) {
            if (opened == a.id && start.wish) Chip(tr("Vormerken"), true, "nimm-wunsch") { bookmark(a) }
            else if (opened == a.id) Column(Modifier.padding(top = 8.dp), Arrangement.spacedBy(6.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip(tr("Genau meine Ausgabe"), true, "nimm-genau") { createEntry(kind.withoutNumber(a, true)) }; Chip(tr("Andere Ausgabe"), key = "nimm-andere") { createEntry(kind.withoutNumber(a, false)) } }
                Label(tr("Bei „Andere Ausgabe“ bleiben Verlag, Jahr und Seiten leer."), large = 13, tint = f.muted) }
        } }
    }
}
