package de.gu471.yashelf.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.gu471.yashelf.*

/** Selection for "Change several". Lives longer than the page: if you go back by accident, you don't lose what you scanned. */
internal class BulkJob(kind: CollectionType) {
    val batchScanner = BatchScanner(read = kind::parseNumber); val start = kotlin.time.TimeSource.Monotonic.markNow(); val chosen = mutableStateListOf<String>()
    /** Search and filter of the list; on opening like on the start page, independent of it afterwards. [only]: show only what is already selected. */
    var wish by mutableStateOf(false); var filter by mutableStateOf(Filter()); var sorting by mutableStateOf(Sorting.TITLE); var descending by mutableStateOf(false); var only by mutableStateOf(false)
    fun openAction(wish: Boolean, filter: Filter, sorting: Sorting, descending: Boolean) { this.wish = wish; this.filter = filter; this.sorting = sorting; this.descending = descending; only = false }
    fun all(b: Library) = if (wish) b.wishes else b.items
    /** What should apply to all; [finished]: now the items are picked. */
    var bulkActions by mutableStateOf(emptyList<BulkAction>()); var finished by mutableStateOf(false)
    /** Currently open selection of a tag or genre and the text typed there. */
    var field by mutableStateOf<Field?>(null); var adding by mutableStateOf(true); var text by mutableStateOf("")
    var scanning by mutableStateOf(true); var statusMessage by mutableStateOf("")
    fun takeOver(h: BulkAction) { bulkActions = bulkActions.including(h); field = null; text = "" }
    fun resetSelection() { chosen.clear(); statusMessage = ""; bulkActions = emptyList(); finished = false; field = null; text = "" }
}

/** First say what should apply, then scan or tick the items. Saved with one button, in one go. */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun ManyPage(job: BulkJob, library: Library, back: () -> Unit, applyEdits: (List<Pair<Item, Map<Field, String>>>) -> Unit) {
    val kind = library.collection; val f = LocalPalette.current; val device = LocalDevice.current; val choosing = !job.finished || job.bulkActions.isEmpty()
    val chosen = job.chosen.mapNotNull(library::item); val changes = if (choosing) emptyList() else chosen.map { it to job.bulkActions.expanded(it) }.filter { it.second.isNotEmpty() }
    Header(tr("Change several"), back)
    fun name(field: Field, adding: Boolean) = when (field) { Field.TAGS -> if (adding) tr("Add tag") else tr("Remove tag"); Field.GENRES -> if (adding) tr("Add genre") else tr("Remove genre"); else -> kind.statusFlag!!.let { if (adding) it.yesLabel else it.noLabel } }
    fun reveal(field: Field, w: String) = if (field == Field.GENRES) kind.genreLabel(w) else w
    fun name(h: BulkAction) = name(h.field, h.adding) + if (h.value.isEmpty()) "" else ": " + reveal(h.field, h.value)
    if (choosing) {
        Label(tr("What should apply? Several at once is fine."), Modifier.padding(bottom = 10.dp), isBold = true)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { for (x in listOfNotNull(Field.TAGS, Field.GENRES.takeIf { it in kind.fields }, kind.statusFlag?.field)) for (adding in listOf(true, false))
            Chip(name(x, adding), if (x.kind == Kind.LIST) job.field == x && job.adding == adding else job.bulkActions.any { it.field == x && it.adding == adding }, "bulk-$x-${if (adding) "add" else "remove"}") {
                if (x.kind == Kind.LIST) { if (job.field == x && job.adding == adding) job.field = null else { job.field = x; job.adding = adding }; job.text = "" }
                else if (job.bulkActions.any { it.field == x && it.adding == adding }) job.bulkActions = job.bulkActions.filter { it.field != x } else job.bulkActions = job.bulkActions.including(BulkAction(x, adding)) } }
        val field = job.field; val values = if (field == null) emptyList() else if (field == Field.GENRES && job.adding) library.genres else library.all.filter { job.adding || it.wish == job.wish || it.id in job.chosen }.flatMap { it.listing(field) }.distinct().sortedBy(::sortForm)
        // the existing spelling applies: "regal 3" means "Regal 3"
        fun typed() { if (field != null && job.text.isNotBlank()) job.takeOver(BulkAction(field, job.adding, values.firstOrNull { sortForm(reveal(field, it)) == sortForm(job.text) } ?: job.text.trim())) }
        if (job.bulkActions.isNotEmpty() || job.text.isNotBlank()) Row(Modifier.fillMaxWidth().padding(top = 14.dp).background(f.surface, RoundedCornerShape(12.dp)).padding(12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            FlowRow(Modifier.weight(1f).testTag("bulk-selected"), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { job.bulkActions.forEach { h -> Chip(name(h) + " ✕", key = "bulk-without-${h.field}-${h.value}") { job.bulkActions = job.bulkActions - h } } }
            Chip(tr("Next"), true, "bulk-next") { typed(); job.field = null; job.finished = true } }
        if (field != null) {
            if (job.adding) Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { InputLine(job.text, if (field == Field.TAGS) tr("New tag, e.g. Shelf 3") else tr("New genre"), "bulk-value", Modifier.weight(1f)) { job.text = it }
                if (job.text.isNotBlank()) Chip(tr("Include"), key = "bulk-value-add") { typed() } }
            if (values.isEmpty() && !job.adding) Label(tr("Nothing to remove here."), Modifier.padding(top = 14.dp), tint = f.muted)
            FlowRow(Modifier.padding(top = 14.dp, bottom = 24.dp).verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { values.filter { job.text.isBlank() || sortForm(job.text) in sortForm(reveal(field, it)) }.forEach { w -> Chip(reveal(field, w), key = "bulk-value-$w") { job.takeOver(BulkAction(field, job.adding, w)) } } } }
        return
    }
    val camera = device.scanner != null; val scanning = camera && job.scanning
    FlowRow(Modifier.padding(bottom = 10.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        Chip(job.bulkActions.joinToString(", ") { name(it) } + " ✎", key = "bulk-what") { job.finished = false }
        if (camera) { Chip(tr("Scan"), scanning, "bulk-scan") { job.scanning = true }; Chip(tr("List"), !scanning, "bulk-tick") { job.scanning = false } } }
    if (scanning) NumberCamera(kind, tr("Change several") + " · " + job.bulkActions.joinToString(", ") { name(it) }) { code -> job.batchScanner.seen(code, job.start.elapsedNow().inWholeMilliseconds) { false }?.let { (nr, _) ->
        val e = library.all.firstOrNull { kind.number(it) == nr }; val new = e != null && !e.wish && e.id !in job.chosen; if (e != null && !e.wish) { job.chosen.remove(e.id); job.chosen.add(0, e.id) }; device.feedback(new)
        job.statusMessage = if (e == null) tr("Not in the app: {0}", nr) else if (e.wish) tr("On your wish list: {0}", kind.name(e)) else if (new) tr("Added: {0}", kind.name(e)) else tr("Already selected: {0}", kind.name(e)) } }
    if (scanning) Label(job.statusMessage.ifEmpty { tr("Hold one item after another in front of the camera. Tap to take one out again.") }, Modifier.padding(top = 10.dp).testTag("bulk-message"), tint = if (job.statusMessage.isEmpty()) f.muted else f.accent, rows = 2)
    Row(Modifier.padding(vertical = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Label(tr("{0} selected", chosen.size) + if (chosen.size > changes.size) ", " + tr("already so for {0}", chosen.size - changes.size) else "", Modifier.weight(1f).testTag("bulk-count"), isBold = true)
        if (changes.isNotEmpty()) Chip(tr("Apply to {0}", changes.size), true, "bulk-apply") { applyEdits(changes) } }
    EdgeLine()
    val hits = remember(library, job.wish, job.filter, job.sorting, job.descending) { Listing.sortedItems(job.all(library).filter { Listing.matchesSelection(it, job.filter, kind) }, job.sorting, job.descending) }
    val rows = if (scanning || job.only) chosen else hits
    // The last scanned item is at the top; without this the list would stay at the previous position
    val state = rememberLazyListState(); LaunchedEffect(scanning, job.chosen.firstOrNull()) { if (scanning && rows.isNotEmpty()) state.scrollToItem(0) }
    LazyColumn(Modifier.fillMaxSize().testTag("bulk-list"), state) {
        // scrolls along so that there is enough room left for the list on the phone
        if (!scanning) item("search") { Column(Modifier.padding(top = 6.dp)) {
            SearchHeader(library, job.wish, job.filter, { job.filter = it; job.only = false }, job.sorting, job.descending, hits.size) { n -> if (n == job.sorting) job.descending = !job.descending else { job.sorting = n; job.descending = false } }
            FlowRow(Modifier.padding(vertical = 10.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { Chip(tr("Tick all {0}", hits.size), key = "bulk-all") { job.chosen.addAll(hits.map { it.id } - job.chosen.toSet()) }
                Chip(tr("Untick all"), key = "bulk-none") { job.chosen.clear(); job.statusMessage = ""; job.only = false }
                if (chosen.isNotEmpty()) Chip(tr("Selected"), job.only, "bulk-only") { job.only = !job.only } }
            if (rows.isEmpty()) Label(kind.texts.noHit, tint = f.muted); EdgeLine() } }
 items(rows, { it.id }) { e -> val enabled = e.id in job.chosen
        Row(Modifier.fillMaxWidth().testTag("bulk-${e.id}").clickable { if (enabled) job.chosen.remove(e.id) else job.chosen.add(0, e.id) }.padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Label(if (enabled) "✓" else "", Modifier.width(18.dp), 18, true, f.accent); Cover(e.cover, e.title, 34.dp)
            Column(Modifier.weight(1f)) { Label(kind.name(e), isBold = enabled, rows = 2); kind.peopleField(e).joinToString(", ").let { if (it.isNotEmpty()) Label(it, large = 13, tint = f.muted, rows = 1) } } }
        EdgeLine() } }
}

private const val FEW = 5

/** Bring back deleted items and undo the last large change. */
@Composable internal fun TrashPage(library: Library, lastOne: LastBatch?, changes: List<Revert>, back: () -> Unit, undo: () -> Unit, fetch: (String) -> Unit) {
    val kind = library.collection; val f = LocalPalette.current; var question by remember(lastOne) { mutableStateOf(false) }
    var allChanges by remember(lastOne) { mutableStateOf(false) }; val listChanges = changes.filter { it.id == kind.genreList }
    val perItem = remember(changes) { changes.filter { it.id != kind.genreList && it.before != it.current || it.field == DELETED }.groupBy { it.id }.toList() }
    Header(tr("Trash"), back)
    LazyColumn(Modifier.fillMaxSize().testTag("trash"), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
        if (lastOne != null) item { Column(Modifier.fillMaxWidth().background(f.surface, RoundedCornerShape(12.dp)).padding(12.dp), Arrangement.spacedBy(8.dp)) {
            Label(if (lastOne.kind == "import") tr("Last import, {0}", formatDate(lastOne.tag)) else tr("Last change to several, {0}", formatDate(lastOne.tag)), isBold = true)
            Label(tr("{0} new, {1} changed", lastOne.new, lastOne.changed), Modifier.testTag("last"))
            Label(tr("Undoing restores the old details. What you changed yourself afterwards stays.") + if (lastOne.new > 0) " " + tr("New entries go to the trash.") else "", large = 13, tint = f.muted)
            if (!question) Chip(tr("Undo …"), key = "undo") { question = true }
            else Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Label(tr("Really undo?")); Chip(tr("Yes"), true, "undo-yes", undo); Chip(tr("No"), key = "undo-no") { question = false } } } }
        if (lastOne != null && perItem.size + listChanges.size > 0) { item { Label(tr("What was changed:"), isBold = true) }
            if (listChanges.isNotEmpty()) item { Label(tr("List of genres: {0}", listChanges.joinToString(", ") { (if (it.current == "yes") "+ " else "− ") + kind.genreLabel(it.field) }), Modifier.testTag("was-genres"), 14) }
            items(if (allChanges) perItem else perItem.take(FEW), { "was-${it.first}" }) { (id, what) -> val e = library.item(id) ?: library.deleted.firstOrNull { it.id == id }
                Column(Modifier.fillMaxWidth().testTag("was-$id"), Arrangement.spacedBy(2.dp)) { Label(e?.let(kind::name) ?: id, isBold = true, rows = 2)
                    for (r in what) { val field = kind.fields.firstOrNull { it.key == r.field }
                        if (r.field == DELETED) Label(if (r.keep) tr("newly added, already deleted") else tr("newly added"), large = 14)
                        else if (field != null) { fun display(w: String) = if (field.kind == Kind.YES_NO && w.isEmpty()) tr("No") else field.readable(w, kind)
                            val old = r.before.asLines(); val new = r.current.asLines(); val listOnly = field.kind == Kind.LIST && old.toSet() != new.toSet()   // Lists: only what was added or removed
                            Label(field.name + ": " + if (listOnly) ((new - old.toSet()).map { "+ " + display(it) } + (old - new.toSet()).map { "− " + display(it) }).joinToString(", ") else display(r.before) + " → " + display(r.current), Modifier.testTag("was-$id-${r.field}"), 14, rows = 4)
                            if (r.keep) Label(tr("Changed again since, stays as it is."), large = 13, tint = f.accent) } } } }
            if (perItem.size > FEW && !allChanges) item { Chip(tr("Show all {0}", perItem.size), key = "was-all") { allChanges = true } }
            item { EdgeLine() } }
        item { Label(if (library.deleted.isEmpty()) tr("Nothing deleted.") else tr("Deleted, newest first. It stays in the files and can be restored."), tint = f.muted) }
        items(library.deleted, { it.id }) { e -> val numberExists = kind.number(e).isNotEmpty() && library.all.any { kind.number(it) == kind.number(e) }
            Row(Modifier.fillMaxWidth().testTag("deleted-${e.id}"), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Cover(e.cover, e.title, 34.dp)
                Column(Modifier.weight(1f)) { Label(kind.name(e), rows = 2); kind.peopleField(e).joinToString(", ").let { if (it.isNotEmpty()) Label(it, large = 13, tint = f.muted, rows = 1) }
                    if (numberExists || Listing.otherEdition(library.all, e, kind) != null) Label(tr("Still in the app once more, for example after merging."), large = 13, tint = f.muted) }
                if (!numberExists) Chip(tr("Restore"), key = "restore-${e.id}") { fetch(e.id) } } }
    }
}
