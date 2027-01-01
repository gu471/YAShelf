package de.gu471.yashelf.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.gu471.yashelf.*
import kotlinx.coroutines.launch

sealed interface Page {
    data object Listing : Page
    data class Single(val id: String) : Page
    data class Edit(val id: String) : Page
    /** Overview of the gaps, see [CollectionType.missing]. */
    data object Missing : Page
    data object BatchScanner : Page
    /** Search for another edition by title and person. */
    data class Editions(val id: String) : Page
    /** Create new by title and person. */
    data class WithoutNumber(val wish: Boolean = false, val title: String = "", val person: String = "", val series: String = "", val volume: String = "") : Page
    /** Only check whether something is already there. */
    data object Shop : Page
    data object Wifi : Page
    /** One action for many entries. */
    data object Many : Page
    data object Trash : Page
    /** Manage tags and genres. */
    data object Organize : Page
    data object Languages : Page
    data object About : Page
    data object Folder : Page
    data object WhatsNew : Page
    data class License(val file: String) : Page
    class Import(val name: String, val table: Table) : Page
    class Cropping(val id: String, val picture: ByteArray, val text: Boolean = false, val corners: List<Corner>? = null) : Page
    /** Everything with the same genre, tag, author or series. */
    data class Group(val kind: String, val name: String, val filter: Filter) : Page
}

private fun seriesPage(r: String) = Page.Group("Reihe", r, Filter(grouping = Field.SERIES to r))

@OptIn(ExperimentalLayoutApi::class)
@Composable fun YAShelfApp(source: Source, start: Page = Page.Listing) {
    val f = LocalPalette.current; val kind = source.collection
    var history by remember { mutableStateOf(listOf(Page.Listing, start).distinct()) }
    var filter by remember { mutableStateOf(Filter()) }
    var dest by remember { mutableStateOf(Sorting.TITLE) }
    var descending by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var hint by remember { mutableStateOf<String?>(null) }      // running or last download
    var running by remember { mutableStateOf(false) }
    var wishlist by remember { mutableStateOf(false) }   // which of the two lists the start page shows
    val uiScope = rememberCoroutineScope()
    var previousSort by remember { mutableStateOf(Sorting.TITLE to false) }   // applies again when "Lent" is deselected
    var scan by remember { mutableStateOf(ScanJob(kind)) }; var shopJob by remember { mutableStateOf(ShopJob(kind)) }
    val load = { ids: List<String> -> if (!running) { running = true; errorText = null
        uiScope.launch { try { hint = source.enrich(ids) { a, b -> hint = tr("Lädt: {0} von {1}", a, b) }.statusMessage } finally { running = false } } } }
    val many = remember { BulkJob(kind) }; var revertible by remember { mutableStateOf(false) }   // just changed a lot: offer a way back
    val listScrollState = rememberLazyListState()
    val close = { s: Page -> history = history + s; revertible = false; if (!running) hint = null }
    val install = { plan: Importplan, what: String, target: List<Page>, afterwards: () -> String -> if (!running) { running = true; uiScope.launch { try { errorText = source.install(plan, what)?.let { tr("Nicht gespeichert: {0}", it) }
        if (errorText == null) { history = target; hint = afterwards(); revertible = source.lastOne != null } } finally { running = false } } } }
    val back = { if (history.size > 1) { history = history.dropLast(1); errorText = null } }
    val shown = if (wishlist) source.library.wishes else source.library.items
    val lent = source.library.items.count { it.lentTo.isNotEmpty() }
    // Three views, always one of them; "Lent" is only added when there is something to show
    fun viewTitle(wish: Boolean, lentOnly: Boolean) { wishlist = wish
        if (lentOnly && !filter.lent) { previousSort = dest to descending; dest = Sorting.LENT; descending = false }   // longest lent out first
        else if (!lentOnly && filter.lent && dest === Sorting.LENT) { dest = previousSort.first; descending = previousSort.second }
        filter = filter.copy(lent = lentOnly) }
    val hits = remember(source.library, wishlist, filter, dest, descending) {
        Listing.sortedItems(shown.filter { Listing.matchesSelection(it, filter, kind) }, dest, descending) }
    val record = { scan = ScanJob(kind, wishlist); close(Page.BatchScanner) }
    var onMenu by remember { mutableStateOf(false) }; val device = LocalDevice.current
    LaunchedEffect(device.updates) { device.updates?.checkNow(false) }
    @Composable fun menuSections(): List<MenuSection> { val b = source.library; val missing = b.items.count { kind.missing(it).isNotEmpty() }; val photos = b.items.filter { it.textPhoto.isNotEmpty() }
        return listOf(MenuSection("", listOfNotNull(MenuEntry(kind.plural, "meine", !wishlist && !filter.lent) { viewTitle(false, false) },
                MenuEntry(if (b.wishes.isEmpty()) tr("Wunschliste") else tr("Wunschliste: {0}", b.wishes.size), "wunschliste", wishlist) { viewTitle(true, false) },
                if (lent > 0 || filter.lent) MenuEntry(tr("Verliehen: {0}", lent), "verliehen", filter.lent) { viewTitle(false, true) } else null)),
            MenuSection(tr("Aufnehmen"), listOfNotNull(MenuEntry(tr("{0} aufnehmen", kind.plural), "neu", onTap = record),
                if (device.scanner != null) MenuEntry(tr("Im Laden prüfen"), "im-laden") { shopJob = ShopJob(kind); close(Page.Shop) } else null)),
            MenuSection(tr("Pflegen"), listOfNotNull(if (missing > 0) MenuEntry(tr("Was fehlt: {0}", missing), "was-fehlt") { close(Page.Missing) } else null,
                if (photos.isNotEmpty() && device.ocr != null) MenuEntry(if (photos.size == 1) tr("1 Klappentext prüfen") else tr("{0} Klappentexte prüfen", photos.size), "texte-pruefen") { close(Page.Single(photos.first().id)) } else null,
                if (b.all.isNotEmpty()) MenuEntry(tr("Mehrere ändern"), "viele") { many.openAction(wishlist, filter, dest, descending); close(Page.Many) } else null,
                if (b.all.isNotEmpty()) MenuEntry(if (Field.GENRES in kind.fields) tr("Tags und Genres") else tr("Tags"), "ordnen") { close(Page.Organize) } else null,
                if (source.lastOne != null || b.deleted.isNotEmpty()) MenuEntry(tr("Papierkorb"), "papierkorb-oeffnen") { close(Page.Trash) } else null)),
            MenuSection(tr("Abgleich und Tabellen"), listOfNotNull(device.syncAction?.let { (name, synchronize) -> MenuEntry(name, "abgleich") { if (!running) { running = true; hint = tr("Gleicht ab …")
                    uiScope.launch { try { hint = synchronize(); source.reload() } finally { running = false } } } } },
                if (device.wifi != null) MenuEntry(tr("WLAN einrichten"), "wlan") { close(Page.Wifi) } else null,
                if (b.all.isNotEmpty()) device.deposit?.let { deposit -> MenuEntry(tr("CSV-Export"), "csv") { errorText = null; deposit("yashelf-${kind.secretKey}-${source.todayDate}.csv", source.library.toCsv().encodeToByteArray()) { r ->
                    r.onSuccess { hint = tr("Gespeichert: {0}, {1} Einträge", it, source.library.all.size) }.onFailure { errorText = tr("Nicht gespeichert: {0}", it.message) } } } } else null,
                device.openAction?.let { openAction -> MenuEntry(tr("CSV-Import"), "csv-import") { errorText = null; openAction { r -> r.mapCatching { (name, d) -> Page.Import(name, CsvImport.table(CsvImport.text(d))) }.onSuccess(close).onFailure { errorText = tr("Nicht gelesen: {0}", it.message) } } } })),
            // Switching rebuilds everything and would cancel what is running
            MenuSection(tr("Einstellungen"), listOfNotNull(if (!running) MenuEntry(tr("Sprache (Language)"), "sprache") { close(Page.Languages) } else null, device.dataLocation?.let { MenuEntry(tr("Datenordner"), "datenordner") { close(Page.Folder) } }, device.updates?.let { MenuEntry(tr("Updates"), "updates") { close(Page.WhatsNew) } }, MenuEntry(tr("Über YAShelf"), "ueber") { close(Page.About) }))) }
    CompositionLocalProvider(LocalPictures provides source::picture) { Box(Modifier.fillMaxSize()) { Column(Modifier.fillMaxSize().background(f.background).padding(horizontal = 16.dp)) {
        if (history.last() == Page.Listing) TopBar(if (wishlist) tr("Wunschliste") else if (filter.lent) tr("Verliehen") else null) { onMenu = true }
        (errorText ?: source.statusMessage)?.let { Label(it, Modifier.fillMaxWidth().padding(top = 12.dp).testTag("meldung"), isBold = true, tint = f.accent) }
        hint?.let { Label(it, Modifier.padding(top = 12.dp).testTag("hinweis"), tint = f.accent) }
        if (revertible && (history.last() == Page.Listing || history.last() == Page.Organize)) Row(Modifier.padding(top = 8.dp)) { Chip(tr("Zurücknehmen …"), key = "zurueck-anbieten") { close(Page.Trash) } }
        when (val s = history.last()) {
            Page.Listing -> {
                if (source.networkNoticeOpen) Row(Modifier.fillMaxWidth().padding(top = 12.dp).background(f.surface, RoundedCornerShape(12.dp)).padding(12.dp).testTag("netzhinweis"), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Label(kind.texts.networkNotice, Modifier.weight(1f), 14); Chip(tr("Verstanden"), key = "netzhinweis-weg", onTap = source::networkNoticeSeen) }
                device.updates?.let { UpdateHint(it) { close(Page.WhatsNew) } }
                SearchHeader(source.library, wishlist, filter, { filter = it }, dest, descending, hits.size) { new -> if (new == dest) descending = !descending else { dest = new; descending = false } }
                if (hits.isEmpty()) Label(if (shown.isEmpty()) { if (wishlist) tr("Noch keine Wünsche.") else kind.texts.isBlankResult } else kind.texts.noHit, Modifier.padding(vertical = 24.dp), tint = f.muted)
                // offer right at the very beginning what to start with
                if (source.library.all.isEmpty()) Row(Modifier.padding(bottom = 24.dp), Arrangement.spacedBy(8.dp)) { Chip(tr("{0} aufnehmen", kind.plural), true, "leer-neu", record) }
                LazyColumn(Modifier.fillMaxSize().testTag("liste"), listScrollState) { items(hits, { it.id }) { ItemRow(it, kind) { close(Page.Single(it.id)) } } }
            }
            is Page.Group -> {
                val all = Listing.sortedItems(source.library.items.filter { Listing.matchesSelection(it, s.filter, kind) }, if (s.kind == "Reihe") Sorting.SERIES else Sorting.TITLE)
                Header("${tr(s.kind)}: ${if (s.kind == "Genre") kind.genreLabel(s.name) else s.name}", back)
                val gap = if (s.kind == "Reihe") Listing.missingVolumes(all) else emptyList()
                Label(tr("{0} {1}", all.size, if (all.size == 1) kind.singular else kind.plural) + kind.statusFlag?.let { z -> ", ${all.count(kind::done)} ${z.ja.lowercase()}" }.orEmpty() +
                    if (gap.isEmpty()) "" else " · " + tr("fehlt: Band {0}", gap.joinToString(", ")), Modifier.padding(bottom = 10.dp).testTag("gruppeninfo"), tint = f.muted)
                if (s.kind == "Reihe" && Field.BAND in kind.fields) { val wishes = source.library.wishes.filter { it.series == s.name }; val vacant = gap.filter { n -> wishes.none { it.volumeNumber == n.toDouble() } }
                    // Only preset the author if it applies to the whole series
                    val person = all.map { kind.peopleField(it).firstOrNull().orEmpty() }.distinct().singleOrNull().orEmpty()
                    if (vacant.isNotEmpty() && kind.workFields.isNotEmpty() || wishes.isNotEmpty()) FlowRow(Modifier.padding(bottom = 10.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
                        wishes.sortedBy { it.volumeNumber ?: 999.0 }.forEach { w -> Chip(tr("Wunsch: {0}", kind.name(w)), key = "reihenwunsch-${w.id}") { close(Page.Single(w.id)) } }
                        if (kind.workFields.isNotEmpty()) vacant.take(12).forEach { n -> Chip(tr("Band {0} vormerken", n), key = "vormerken-$n") { close(Page.WithoutNumber(true, s.name, person, s.name, n.toString())) } } } }
                EdgeLine()
                LazyColumn(Modifier.fillMaxSize()) { items(all, { it.id }) { ItemRow(it, kind) { close(Page.Single(it.id)) } } }
            }
            is Page.Single -> {
                val b = source.library.item(s.id)
                Header(b?.let(kind::name) ?: tr("{0} nicht gefunden", kind.singular), back) { if (b != null) Chip(tr("Bearbeiten"), key = "bearbeiten") { close(Page.Edit(b.id)) } }
                if (b != null) SinglePage(b, source.library, source.todayDate, close, { errorText = source.markReceived(b.id)?.let { tr("Nicht gespeichert: {0}", it) } }, { val reveal = { id: String -> history = history.dropLast(1).filter { it != Page.Single(b.id) && it != Page.Single(id) } + Page.Single(id) }
                    NumberCare(b, source, uiScope, { id -> reveal(id); load(listOf(id)) }, reveal) }, { load(listOf(b.id)) }, { picture, text -> close(Page.Cropping(b.id, picture.data, text, picture.corners)) },
                    { uiScope.launch { errorText = source.setCover(b.id, null)?.let { tr("Nicht gespeichert: {0}", it) } } }) { fieldValues -> errorText = source.assign(b.id, fieldValues)?.let { tr("Nicht gespeichert: {0}", it) } }
            }
            is Page.Editions -> source.library.item(s.id)?.let { b -> EditionsPage(b, source, back) { fieldValues ->
                errorText = if (fieldValues.isEmpty()) null else source.assign(b.id, fieldValues)?.let { tr("Nicht gespeichert: {0}", it) }; if (errorText == null) back() } }
            is Page.WithoutNumber -> WithoutNumberPage(s, source, back) { id -> history = history.dropLast(1) + Page.Single(id) }
            Page.Missing -> MissingPage(source.library, running, back, { close(Page.Single(it)) }, load)
            Page.Wifi -> device.wifi?.let { WifiPage(it, back) }
            is Page.Import -> CsvPage(s.name, s.table, source.library, source.todayDate, back) { plan -> install(plan, "import", listOf(Page.Listing)) { tr("Importiert: {0} neu, {1} geändert", plan.new.size, plan.changes.size) } }
            Page.Many -> ManyPage(many, source.library, back) { l -> install(Importplan(emptyList(), l, 0, emptyList(), emptyList()), "viele", listOf(Page.Listing)) { many.resetSelection(); tr("{0} geändert", l.size) } }
            Page.Languages -> LanguagePage(source, back)
            Page.Folder -> device.dataLocation?.let { DataLocationPage(it, back) }
            Page.WhatsNew -> device.updates?.let { UpdatePage(it, back) }
            Page.About -> AboutPage(back) { close(Page.License(it)) }
            is Page.License -> LicensePage(s.file, back)
            Page.Organize -> OrganizePage(source.library, back, { field, w -> close(if (field == Field.TAGS) Page.Group("Tag", w, Filter(tags = Selection(w))) else Page.Group("Genre", w, Filter(genres = Selection(w)))) }) { field, old, new -> val plan = renameValue(source.library, field, old, new); val name = if (field == Field.GENRES) kind.genreLabel(old) else old
                install(plan, "viele", history) { // a filter on the old name would find nothing anymore
                    filter = if (field == Field.TAGS) filter.copy(tags = filter.tags.copy(fieldValues = filter.tags.fieldValues - old)) else filter.copy(genres = filter.genres.copy(fieldValues = filter.genres.fieldValues - old))
                    if (new == null) tr("„{0}“ gelöscht, {1} geändert", name, plan.changes.size) else tr("„{0}“ heißt jetzt „{1}“, {2} geändert", name, if (field == Field.GENRES) kind.genreLabel(new) else new, plan.changes.size) } }
            Page.Trash -> TrashPage(source.library, source.lastOne, remember(source.lastOne, source.library) { source.reverts() }, back, { if (!running) { running = true; uiScope.launch { try { errorText = source.revert()?.let { tr("Nicht gespeichert: {0}", it) }; if (errorText == null) hint = tr("Zurückgenommen.") } finally { running = false } } } }) { id -> errorText = source.restore(id)?.let { tr("Nicht gespeichert: {0}", it) } }
            Page.Shop -> ShopPage(shopJob, uiScope, source, back) { close(Page.Single(it)) }
            Page.BatchScanner -> BatchPage(scan, uiScope, source, back, { close(Page.WithoutNumber(scan.wish)) }) { close(Page.Single(it)) }
            is Page.Cropping -> CropPage(s.picture, s.text, s.corners, back) { jpeg -> uiScope.launch { errorText = (if (s.text) source.setTextPhoto(s.id, jpeg) else source.setCover(s.id, jpeg))?.let { tr("Nicht gespeichert: {0}", it) }; if (errorText == null) back() } }
            is Page.Edit -> source.library.item(s.id)?.let { b ->
                EditPage(b, source.library, back, { g -> source.createGenre(g).also { errorText = it?.let { t -> tr("Nicht gespeichert: {0}", t) } } == null },
                    { errorText = source.deleteEntry(b.id)?.let { tr("Nicht gelöscht: {0}", it) }; if (errorText == null) history = listOf(Page.Listing) }) { fieldValues ->
                    errorText = if (fieldValues.isEmpty()) null else source.assign(b.id, fieldValues)?.let { tr("Nicht gespeichert: {0}", it) }; if (errorText == null) back() }
            }
        }
    }
        Menu(onMenu && history.last() == Page.Listing, menuSections()) { onMenu = false }
    } }
}

@Composable internal fun Header(title: String, back: () -> Unit, rightSide: @Composable () -> Unit = {}) { LocalDevice.current.backHandler(back); Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
    Chip(tr("‹ Zurück"), key = "zurueck", onTap = back); Label(title, Modifier.weight(1f), 21, true, rows = 2); rightSide()
} }

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun SearchHeader(library: Library, wishlist: Boolean, filter: Filter, assign: (Filter) -> Unit, dest: Sorting, descending: Boolean, amount: Int, onSort: (Sorting) -> Unit) {
    var opened by remember { mutableStateOf<String?>(null) }   // expanded selection: "sortieren", "genre" or "tag"
    val kind = library.collection; val items = if (wishlist) library.wishes else if (filter.lent) library.items.filter { it.lentTo.isNotEmpty() } else library.items
    val expanded = { what: String -> opened = if (opened == what) null else what }
    Column(Modifier.padding(top = 6.dp, bottom = 14.dp), Arrangement.spacedBy(10.dp)) {
        InputLine(filter.search, kind.texts.search, "suche", Modifier.fillMaxWidth()) { assign(filter.copy(search = it)) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("${dest.displayText} ${if (descending) "↓" else "↑"}", opened == "sortieren", "sortieren") { expanded("sortieren") }
            kind.statusFlag?.let { z -> Chip(when (filter.done) { null -> tr("Alle"); true -> z.ja; false -> z.noLabel }, filter.done != null, "filter-gelesen") {
                assign(filter.copy(done = when (filter.done) { null -> false; false -> true; true -> null })) } }
            if (Field.GENRES in kind.fields) Chip(when { filter.genres.without -> tr("Ohne Genre"); filter.genres.fieldValues.size > 1 -> tr("{0} Genres", filter.genres.fieldValues.size); else -> filter.genres.fieldValues.firstOrNull()?.let(kind::genreLabel) ?: tr("Genre") }, filter.genres.isActive, "filter-genre") { expanded("genre") }
            val tags = items.flatMap { it.tags }.distinct().sortedBy(::sortForm)
            Chip(when { filter.tags.without -> tr("Ohne Tag"); filter.tags.fieldValues.size > 1 -> tr("{0} Tags", filter.tags.fieldValues.size); else -> filter.tags.fieldValues.firstOrNull() ?: tr("Tag") }, filter.tags.isActive, "filter-tag") { expanded("tag") }
            Label(if (amount == items.size) "$amount" else tr("{0} von {1}", amount, items.size), Modifier.padding(top = 6.dp).testTag("anzahl"), 14, tint = LocalPalette.current.muted)
            if (opened != null) Spacer(Modifier.fillMaxWidth())
            when (opened) {
                "sortieren" -> kind.sortings.forEach { s -> Chip(s.displayText, s == dest, "sort-${s.name}") { onSort(s); opened = null } }
                "genre" -> MultiSelect(filter.genres, library.genres.filter { g -> items.any { g in it.genres } }, "genre", kind::genreLabel, { opened = null }) { assign(filter.copy(genres = it)) }
                "tag" -> MultiSelect(filter.tags, tags, "tag", { it }, { opened = null }) { assign(filter.copy(tags = it)) }
            }
        }
    }
    EdgeLine()
}

/** Genres or tags for filtering; stays open so that several can be tapped. Sits in a FlowRow. */
@Composable private fun MultiSelect(a: Selection, all: List<String>, kind: String, name: (String) -> String, close: () -> Unit, assign: (Selection) -> Unit) {
    (all + a.fieldValues).distinct().forEach { w -> Chip(name(w), w in a.fieldValues, "$kind-$w") { assign(a.toggle(w)) } }
    Chip(tr("ohne"), a.without, "$kind-ohne") { assign(Selection(without = !a.without)); close() }
    if (a.isActive) { Spacer(Modifier.fillMaxWidth())
        if (a.fieldValues.size > 1) { Chip(tr("alle davon"), a.anyOf, "${kind}s-alle") { assign(a.copy(anyOf = true)) }; Chip(tr("eines genügt"), !a.anyOf, "${kind}s-eines") { assign(a.copy(anyOf = false)) } }
        Chip(tr("Aufheben"), key = "${kind}s-aufheben") { assign(Selection()); close() } }
}

@Composable private fun ItemRow(b: Item, kind: CollectionType, onTap: () -> Unit) {
    val f = LocalPalette.current
    Column(Modifier.fillMaxWidth().testTag("buch-${b.id}").clickable(onClick = onTap)) {
        Row(Modifier.padding(vertical = 10.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Cover(b.cover, b.title, 44.dp)
            // two columns at the top (title + person | genre + done), the series below across the full width
            Column(Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Label(kind.name(b), large = 17, isBold = true, rows = 2)
                        Label(kind.peopleField(b).joinToString(", ").ifEmpty { kind.texts.withoutPerson }, large = 14, tint = f.muted, rows = 1)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        b.genres.take(3).chunked(2).forEach { Label(it.joinToString(", ", transform = kind::genreLabel), large = 13, tint = f.muted, rows = 1) }
                        if (kind.done(b)) Label("✓ ${kind.statusFlag!!.ja.lowercase()}", large = 13, tint = f.accent)
                    }
                }
                if (b.series.isNotEmpty()) Label(b.seriesWithVolume, Modifier.testTag("reihe-${b.id}"), 14, tint = f.muted, rows = 2)
                if (b.lentTo.isNotEmpty()) Label(tr("verliehen an {0}", b.lentTo), Modifier.testTag("verliehen-${b.id}"), 14, tint = f.accent, rows = 1)
            }
        }
        EdgeLine()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun SinglePage(b: Item, library: Library, today: String, close: (Page) -> Unit, markReceived: () -> Unit, careContent: @Composable () -> Unit, load: () -> Unit, onNewPicture: (Picture, Boolean) -> Unit, removePicture: () -> Unit, assign: (Map<Field, String>) -> Unit) {
    val f = LocalPalette.current; val kind = library.collection
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).widthIn(max = 820.dp).padding(bottom = 24.dp), Arrangement.spacedBy(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Cover(b.cover, b.title, 150.dp)
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (b.subtitle.isNotEmpty()) Label(b.subtitle, large = 17, tint = f.muted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            kind.peopleField(b).forEach { a -> Chip(a, key = "person-$a") { close(Page.Group(kind.texts.person, a, Filter(grouping = kind.peopleField!! to a))) } }
            kind.statusFlag?.let { z -> val ja = kind.done(b); Chip(if (ja) "✓ ${z.ja}" else z.noLabel, ja, "gelesen") { assign(mapOf(z.field to if (ja) "" else "ja")) } }
        }
        if (b.series.isNotEmpty()) {
            Chip(b.seriesWithVolume, key = "reihe") { close(seriesPage(b.series)) }
            val series = Listing.sortedItems((library.items + b).distinctBy { it.id }.filter { it.series == b.series }, Sorting.SERIES); val i = series.indexOfFirst { it.id == b.id }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                series.getOrNull(i - 1)?.let { v -> Chip("‹ ${v.title}", key = "band-davor") { close(Page.Single(v.id)) } }
                series.getOrNull(i + 1)?.let { n -> Chip("${n.title} ›", key = "band-danach") { close(Page.Single(n.id)) } }
            }
        }
        if (b.genres.isNotEmpty() || b.tags.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            b.genres.forEach { g -> Chip(kind.genreLabel(g), key = "genre-$g") { close(Page.Group("Genre", g, Filter(genres = Selection(g)))) } }
            b.tags.forEach { t -> Chip("# $t", key = "tag-$t") { close(Page.Group("Tag", t, Filter(tags = Selection(t)))) } }
        }
        } }
        // One button open, its content below. Closes once saved; if saving fails, the input stays
        var opened by remember(b.id, b.cover, b.textPhoto, b.lentTo, b.lentOn) { mutableStateOf<String?>(null) }; val routes = LocalDevice.current.pictureSources; val textMissing = Field.TEXT_PHOTO in kind.fields && b.textPhoto.isEmpty() && routes.isNotEmpty()
        if (routes.isNotEmpty() || !b.wish && b.lentTo.isEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { fun um(w: String) { opened = if (opened == w) null else w }
            if (routes.isNotEmpty()) Chip(if (b.cover.isEmpty()) tr("Cover dazu") else tr("Cover ändern"), opened == "cover", "cover-aendern") { um("cover") }
            if (!b.wish && b.lentTo.isEmpty()) Chip(tr("Verleihen"), opened == "verleih", "verleihen") { um("verleih") }
            if (textMissing) Chip(tr("Klappentext"), opened == "text", "text-foto") { um("text") } }
        if (opened == "cover" || opened == "text" && textMissing) Column(Modifier.fillMaxWidth().background(f.surface, RoundedCornerShape(12.dp)).padding(12.dp), Arrangement.spacedBy(8.dp)) { val text = opened == "text"
            Label(if (text) tr("Klappentext vom Foto") else if (b.cover.isEmpty()) tr("Cover hinzufügen") else tr("Cover ändern"), isBold = true)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { routes.forEach { (name, removed) -> Chip(name, key = (if (text) "textweg-" else "bildweg-") + name) { removed { onNewPicture(it, text) } } }
                if (!text && b.cover.isNotEmpty()) Chip(tr("Entfernen"), key = "cover-weg") { opened = null; removePicture() } } }
        if (b.wish) Row(Modifier.fillMaxWidth().background(f.surface, RoundedCornerShape(12.dp)).padding(12.dp).testTag("wunsch"), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Label(tr("Steht auf deiner Wunschliste"), Modifier.weight(1f), isBold = true); Chip(tr("Habe ich jetzt"), true, "erhalten", markReceived) }
        if (!b.wish) Lending(b, library, today, opened == "verleih", { opened = if (it) "verleih" else null }, assign)
        careContent()
        if (kind.completable(b)) Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { Chip(if (b.wanted.isEmpty()) tr("Fehlendes laden") else tr("Erneut suchen"), key = "laden", onTap = load)
            if (b.wanted.isNotEmpty()) Label(tr("Am {0} gesucht: {1} nicht gefunden.", formatDate(b.wanted), kind.missing(b).joinToString(", ") { it.name }), large = 14, tint = f.muted) }
        if (kind.editionSearchable(b)) Chip(tr("Andere Ausgabe suchen"), key = "ausgabe-suchen") { close(Page.Editions(b.id)) }
        if (b.textPhoto.isNotEmpty()) TextPhoto(b, assign)
        SelectionContainer { Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (b.note.isNotEmpty()) Column { Label(tr("Anmerkung"), large = 13, tint = f.muted); Label(b.note, large = 16) }
            Label(b.description.ifEmpty { tr("Noch keine Beschreibung.") }, large = 16, tint = if (b.description.isEmpty()) f.muted else f.text)
            Column { for (field in kind.fields) if (field.info && b[field].isNotEmpty())
                Row { Label(field.name, Modifier.width(120.dp), 14, tint = f.muted); Label(field.displayText(b[field]), large = 14) } }
        } }
    }
}

/** Blurb from a photo: take it (phone), recognize and proofread it (computer). Nothing is saved until "Use". */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun TextPhoto(b: Item, assign: (Map<Field, String>) -> Unit) {
    val device = LocalDevice.current; val f = LocalPalette.current; val recognizer = device.ocr; val load = LocalPictures.current
    if (recognizer == null) { Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Label(tr("Klappentext-Foto liegt bereit, der Text wird nach dem Abgleich am Rechner erkannt."), Modifier.weight(1f).testTag("text-wartet"), 14, tint = f.muted); Chip(tr("Verwerfen"), key = "text-weg") { assign(mapOf(Field.TEXT_PHOTO to "")) } }; return }
    var text by remember(b.textPhoto) { mutableStateOf<String?>(null) }; var errorText by remember(b.textPhoto) { mutableStateOf<String?>(null) }
    LaunchedEffect(b.textPhoto) { try { val d = load(b.textPhoto); if (d == null) errorText = tr("Das Foto fehlt noch auf diesem Rechner.") else text = recognizer(d) }
        catch (e: IllegalStateException) { if (e is kotlin.coroutines.cancellation.CancellationException) throw e; errorText = e.message } }
    Column(Modifier.fillMaxWidth().background(f.surface).padding(14.dp), Arrangement.spacedBy(10.dp)) {
        Label(tr("Klappentext vom Foto"), isBold = true); Label(errorText ?: if (text == null) tr("Text wird erkannt …") else if (text!!.isBlank()) tr("Kein Text erkannt.") else tr("Bitte gegenlesen, der Text lässt sich hier ändern.") +
            if (b.description.isEmpty()) "" else " " + tr("Übernehmen ersetzt die Beschreibung unten."), Modifier.testTag("text-stand"), 14, tint = if (errorText != null) f.accent else f.muted)
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { Cover(b.textPhoto, b.title, 230.dp); text?.let { t -> InputLine(t, tr("Text"), "text-erkannt", Modifier.weight(1f), true) { text = it } } }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!text.isNullOrBlank()) Chip(tr("Übernehmen"), true, "text-uebernehmen") { assign(mapOf(Field.DESCRIPTION to text!!.trim(), Field.TEXT_PHOTO to "")) }
            Chip(tr("Verwerfen"), key = "text-weg") { assign(mapOf(Field.TEXT_PHOTO to "")) } }
    }
}
