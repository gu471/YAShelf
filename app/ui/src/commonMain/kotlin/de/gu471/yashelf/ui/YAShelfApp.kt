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

private fun seriesPage(r: String) = Page.Group("Series", r, Filter(grouping = Field.SERIES to r))

@OptIn(ExperimentalLayoutApi::class)
@Composable fun YAShelfApp(source: Source, start: Page = Page.Listing) {
    val f = LocalPalette.current; val kind = source.collection
    var history by remember { mutableStateOf(listOf(Page.Listing, start).distinct()) }
    var filter by remember { mutableStateOf(Filter()) }
    var sorting by remember { mutableStateOf(Sorting.TITLE) }
    var descending by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var hint by remember { mutableStateOf<String?>(null) }      // running or last download
    var running by remember { mutableStateOf(false) }
    var wishlist by remember { mutableStateOf(false) }   // which of the two lists the start page shows
    val uiScope = rememberCoroutineScope()
    var previousSort by remember { mutableStateOf(Sorting.TITLE to false) }   // applies again when "Lent" is deselected
    var scan by remember { mutableStateOf(ScanJob(kind)) }; var shopJob by remember { mutableStateOf(ShopJob(kind)) }
    val load = { ids: List<String> -> if (!running) { running = true; errorText = null
        uiScope.launch { try { hint = source.enrich(ids) { a, b -> hint = tr("Loading: {0} of {1}", a, b) }.statusMessage } finally { running = false } } } }
    val many = remember { BulkJob(kind) }; var revertible by remember { mutableStateOf(false) }   // just changed a lot: offer a way back
    val listScrollState = rememberLazyListState()
    val close = { s: Page -> history = history + s; revertible = false; if (!running) hint = null }
    val install = { plan: Importplan, what: String, target: List<Page>, afterwards: () -> String -> if (!running) { running = true; uiScope.launch { try { errorText = source.install(plan, what)?.let { tr("Not saved: {0}", it) }
        if (errorText == null) { history = target; hint = afterwards(); revertible = source.lastOne != null } } finally { running = false } } } }
    val back = { if (history.size > 1) { history = history.dropLast(1); errorText = null } }
    val shown = if (wishlist) source.library.wishes else source.library.items
    val lent = source.library.items.count { it.lentTo.isNotEmpty() }
    // Three views, always one of them; "Lent" is only added when there is something to show
    fun viewTitle(wish: Boolean, lentOnly: Boolean) { wishlist = wish
        if (lentOnly && !filter.lent) { previousSort = sorting to descending; sorting = Sorting.LENT; descending = false }   // longest lent out first
        else if (!lentOnly && filter.lent && sorting === Sorting.LENT) { sorting = previousSort.first; descending = previousSort.second }
        filter = filter.copy(lent = lentOnly) }
    val hits = remember(source.library, wishlist, filter, sorting, descending) {
        Listing.sortedItems(shown.filter { Listing.matchesSelection(it, filter, kind) }, sorting, descending) }
    val record = { scan = ScanJob(kind, wishlist); close(Page.BatchScanner) }
    var onMenu by remember { mutableStateOf(false) }; val device = LocalDevice.current
    LaunchedEffect(device.updates) { device.updates?.checkNow(false) }
    @Composable fun menuSections(): List<MenuSection> { val b = source.library; val missing = b.items.count { kind.missing(it).isNotEmpty() }; val photos = b.items.filter { it.textPhoto.isNotEmpty() }
        return listOf(MenuSection("", listOfNotNull(MenuEntry(kind.plural, "mine", !wishlist && !filter.lent) { viewTitle(false, false) },
                MenuEntry(if (b.wishes.isEmpty()) tr("Wish list") else tr("Wish list: {0}", b.wishes.size), "wishlist", wishlist) { viewTitle(true, false) },
                if (lent > 0 || filter.lent) MenuEntry(tr("Lent: {0}", lent), "lent", filter.lent) { viewTitle(false, true) } else null)),
            MenuSection(tr("Add"), listOfNotNull(MenuEntry(tr("Add {0:lower}", kind.plural), "new", onTap = record),
                if (device.scanner != null) MenuEntry(tr("Check in store"), "in-store") { shopJob = ShopJob(kind); close(Page.Shop) } else null)),
            MenuSection(tr("Maintain"), listOfNotNull(if (missing > 0) MenuEntry(tr("Missing: {0}", missing), "what-missing") { close(Page.Missing) } else null,
                if (photos.isNotEmpty() && device.ocr != null) MenuEntry(if (photos.size == 1) tr("Check 1 blurb") else tr("Check {0} blurbs", photos.size), "check-texts") { close(Page.Single(photos.first().id)) } else null,
                if (b.all.isNotEmpty()) MenuEntry(tr("Change several"), "bulk") { many.openAction(wishlist, filter, sorting, descending); close(Page.Many) } else null,
                if (b.all.isNotEmpty()) MenuEntry(if (Field.GENRES in kind.fields) tr("Tags and genres") else tr("Tags"), "organize") { close(Page.Organize) } else null,
                if (source.lastOne != null || b.deleted.isNotEmpty()) MenuEntry(tr("Trash"), "trash-open") { close(Page.Trash) } else null)),
            MenuSection(tr("Sync and tables"), listOfNotNull(device.syncAction?.let { (name, synchronize) -> MenuEntry(name, "sync") { if (!running) { running = true; hint = tr("Syncing …")
                    uiScope.launch { try { hint = synchronize(); source.reload() } finally { running = false } } } } },
                if (device.wifi != null) MenuEntry(tr("Set up Wi-Fi"), "wlan") { close(Page.Wifi) } else null,
                if (b.all.isNotEmpty()) device.deposit?.let { deposit -> MenuEntry(tr("CSV export"), "csv") { errorText = null; deposit("yashelf-${kind.key}-${source.todayDate}.csv", source.library.toCsv().encodeToByteArray()) { r ->
                    r.onSuccess { hint = tr("Saved: {0}, {1} entries", it, source.library.all.size) }.onFailure { errorText = tr("Not saved: {0}", it.message) } } } } else null,
                device.openAction?.let { openAction -> MenuEntry(tr("CSV import"), "csv-import") { errorText = null; openAction { r -> r.mapCatching { (name, d) -> Page.Import(name, CsvImport.table(CsvImport.text(d))) }.onSuccess(close).onFailure { errorText = tr("Not read: {0}", it.message) } } } })),
            // Switching rebuilds everything and would cancel what is running
            MenuSection(tr("Settings"), listOfNotNull(if (!running) MenuEntry(tr("Interface language"), "language") { close(Page.Languages) } else null, device.dataLocation?.let { MenuEntry(tr("Data folder"), "data-folder") { close(Page.Folder) } }, device.updates?.let { MenuEntry(tr("Updates"), "updates") { close(Page.WhatsNew) } }, MenuEntry(tr("About YAShelf"), "about") { close(Page.About) }))) }
    CompositionLocalProvider(LocalPictures provides source::picture) { Box(Modifier.fillMaxSize()) { Column(Modifier.fillMaxSize().background(f.background).padding(horizontal = 16.dp)) {
        if (history.last() == Page.Listing) TopBar(if (wishlist) tr("Wish list") else if (filter.lent) tr("Lent") else null) { onMenu = true }
        (errorText ?: source.statusMessage)?.let { Label(it, Modifier.fillMaxWidth().padding(top = 12.dp).testTag("message"), isBold = true, tint = f.accent) }
        hint?.let { Label(it, Modifier.padding(top = 12.dp).testTag("notice"), tint = f.accent) }
        if (revertible && (history.last() == Page.Listing || history.last() == Page.Organize)) Row(Modifier.padding(top = 8.dp)) { Chip(tr("Undo …"), key = "back-offer") { close(Page.Trash) } }
        when (val s = history.last()) {
            Page.Listing -> {
                if (source.networkNoticeOpen) Row(Modifier.fillMaxWidth().padding(top = 12.dp).background(f.surface, RoundedCornerShape(12.dp)).padding(12.dp).testTag("net-notice"), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Label(kind.texts.networkNotice, Modifier.weight(1f), 14); Chip(tr("Got it"), key = "net-notice-remove", onTap = source::networkNoticeSeen) }
                device.updates?.let { UpdateHint(it) { close(Page.WhatsNew) } }
                SearchHeader(source.library, wishlist, filter, { filter = it }, sorting, descending, hits.size) { new -> if (new == sorting) descending = !descending else { sorting = new; descending = false } }
                if (hits.isEmpty()) Label(if (shown.isEmpty()) { if (wishlist) tr("No wishes yet.") else kind.texts.isBlankResult } else kind.texts.noHit, Modifier.padding(vertical = 24.dp), tint = f.muted)
                // offer right at the very beginning what to start with
                if (source.library.all.isEmpty()) Row(Modifier.padding(bottom = 24.dp), Arrangement.spacedBy(8.dp)) { Chip(tr("Add {0:lower}", kind.plural), true, "empty-new", record) }
                LazyColumn(Modifier.fillMaxSize().testTag("list"), listScrollState) { items(hits, { it.id }) { ItemRow(it, kind) { close(Page.Single(it.id)) } } }
            }
            is Page.Group -> {
                val all = Listing.sortedItems(source.library.items.filter { Listing.matchesSelection(it, s.filter, kind) }, if (s.kind == "Series") Sorting.SERIES else Sorting.TITLE)
                Header("${tr(s.kind)}: ${if (s.kind == "Genre") kind.genreLabel(s.name) else s.name}", back)
                val gap = if (s.kind == "Series") Listing.missingVolumes(all) else emptyList()
                Label(tr("{0} {1:lower}", all.size, if (all.size == 1) kind.singular else kind.plural) + kind.statusFlag?.let { z -> ", ${all.count(kind::done)} ${z.yesLabel.lowercase()}" }.orEmpty() +
                    if (gap.isEmpty()) "" else " · " + tr("missing: vol. {0}", gap.joinToString(", ")), Modifier.padding(bottom = 10.dp).testTag("groupinfo"), tint = f.muted)
                if (s.kind == "Series" && Field.VOLUME in kind.fields) { val wishes = source.library.wishes.filter { it.series == s.name }; val vacant = gap.filter { n -> wishes.none { it.volumeNumber == n.toDouble() } }
                    // Only preset the author if it applies to the whole series
                    val person = all.map { kind.peopleField(it).firstOrNull().orEmpty() }.distinct().singleOrNull().orEmpty()
                    if (vacant.isNotEmpty() && kind.workFields.isNotEmpty() || wishes.isNotEmpty()) FlowRow(Modifier.padding(bottom = 10.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
                        wishes.sortedBy { it.volumeNumber ?: 999.0 }.forEach { w -> Chip(tr("Wish: {0}", kind.name(w)), key = "series-wish-${w.id}") { close(Page.Single(w.id)) } }
                        if (kind.workFields.isNotEmpty()) vacant.take(12).forEach { n -> Chip(tr("Wish for vol. {0}", n), key = "wish-for-$n") { close(Page.WithoutNumber(true, s.name, person, s.name, n.toString())) } } } }
                EdgeLine()
                LazyColumn(Modifier.fillMaxSize()) { items(all, { it.id }) { ItemRow(it, kind) { close(Page.Single(it.id)) } } }
            }
            is Page.Single -> {
                val b = source.library.item(s.id)
                Header(b?.let(kind::name) ?: tr("{0} not found", kind.singular), back) { if (b != null) Chip(tr("Edit"), key = "edit") { close(Page.Edit(b.id)) } }
                if (b != null) SinglePage(b, source.library, source.todayDate, close, { errorText = source.markReceived(b.id)?.let { tr("Not saved: {0}", it) } }, { val reveal = { id: String -> history = history.dropLast(1).filter { it != Page.Single(b.id) && it != Page.Single(id) } + Page.Single(id) }
                    NumberCare(b, source, uiScope, { id -> reveal(id); load(listOf(id)) }, reveal) }, { load(listOf(b.id)) }, { picture, text -> close(Page.Cropping(b.id, picture.data, text, picture.corners)) },
                    { uiScope.launch { errorText = source.setCover(b.id, null)?.let { tr("Not saved: {0}", it) } } }) { values -> errorText = source.assign(b.id, values)?.let { tr("Not saved: {0}", it) } }
            }
            is Page.Editions -> source.library.item(s.id)?.let { b -> EditionsPage(b, source, back) { values ->
                errorText = if (values.isEmpty()) null else source.assign(b.id, values)?.let { tr("Not saved: {0}", it) }; if (errorText == null) back() } }
            is Page.WithoutNumber -> WithoutNumberPage(s, source, back) { id -> history = history.dropLast(1) + Page.Single(id) }
            Page.Missing -> MissingPage(source.library, running, back, { close(Page.Single(it)) }, load)
            Page.Wifi -> device.wifi?.let { WifiPage(it, back) }
            is Page.Import -> CsvPage(s.name, s.table, source.library, source.todayDate, back) { plan -> install(plan, "import", listOf(Page.Listing)) { tr("Imported: {0} new, {1} changed", plan.new.size, plan.changes.size) } }
            Page.Many -> ManyPage(many, source.library, back) { l -> install(Importplan(emptyList(), l, 0, emptyList(), emptyList()), "bulk", listOf(Page.Listing)) { many.resetSelection(); tr("{0} changed", l.size) } }
            Page.Languages -> LanguagePage(source, back)
            Page.Folder -> device.dataLocation?.let { DataLocationPage(it, back) }
            Page.WhatsNew -> device.updates?.let { UpdatePage(it, back) }
            Page.About -> AboutPage(back) { close(Page.License(it)) }
            is Page.License -> LicensePage(s.file, back)
            Page.Organize -> OrganizePage(source.library, back, { field, w -> close(if (field == Field.TAGS) Page.Group("Tag", w, Filter(tags = Selection(w))) else Page.Group("Genre", w, Filter(genres = Selection(w)))) }) { field, old, new -> val plan = renameValue(source.library, field, old, new); val name = if (field == Field.GENRES) kind.genreLabel(old) else old
                install(plan, "bulk", history) { // a filter on the old name would find nothing anymore
                    filter = if (field == Field.TAGS) filter.copy(tags = filter.tags.copy(values = filter.tags.values - old)) else filter.copy(genres = filter.genres.copy(values = filter.genres.values - old))
                    if (new == null) tr("“{0}” deleted, {1} changed", name, plan.changes.size) else tr("“{0}” is now “{1}”, {2} changed", name, if (field == Field.GENRES) kind.genreLabel(new) else new, plan.changes.size) } }
            Page.Trash -> TrashPage(source.library, source.lastOne, remember(source.lastOne, source.library) { source.reverts() }, back, { if (!running) { running = true; uiScope.launch { try { errorText = source.revert()?.let { tr("Not saved: {0}", it) }; if (errorText == null) hint = tr("Undone.") } finally { running = false } } } }) { id -> errorText = source.restore(id)?.let { tr("Not saved: {0}", it) } }
            Page.Shop -> ShopPage(shopJob, uiScope, source, back) { close(Page.Single(it)) }
            Page.BatchScanner -> BatchPage(scan, uiScope, source, back, { close(Page.WithoutNumber(scan.wish)) }) { close(Page.Single(it)) }
            is Page.Cropping -> CropPage(s.picture, s.text, s.corners, back) { jpeg -> uiScope.launch { errorText = (if (s.text) source.setTextPhoto(s.id, jpeg) else source.setCover(s.id, jpeg))?.let { tr("Not saved: {0}", it) }; if (errorText == null) back() } }
            is Page.Edit -> source.library.item(s.id)?.let { b ->
                EditPage(b, source.library, back, { g -> source.createGenre(g).also { errorText = it?.let { t -> tr("Not saved: {0}", t) } } == null },
                    { errorText = source.deleteEntry(b.id)?.let { tr("Not deleted: {0}", it) }; if (errorText == null) history = listOf(Page.Listing) }) { values ->
                    errorText = if (values.isEmpty()) null else source.assign(b.id, values)?.let { tr("Not saved: {0}", it) }; if (errorText == null) back() }
            }
        }
    }
        Menu(onMenu && history.last() == Page.Listing, menuSections()) { onMenu = false }
    } }
}

@Composable internal fun Header(title: String, back: () -> Unit, rightSide: @Composable () -> Unit = {}) { LocalDevice.current.backHandler(back); Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
    Chip(tr("‹ Back"), key = "back", onTap = back); Label(title, Modifier.weight(1f), 21, true, rows = 2); rightSide()
} }

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun SearchHeader(library: Library, wishlist: Boolean, filter: Filter, assign: (Filter) -> Unit, sorting: Sorting, descending: Boolean, amount: Int, onSort: (Sorting) -> Unit) {
    var opened by remember { mutableStateOf<String?>(null) }   // expanded selection: "sortieren", "genre" or "tag"
    val kind = library.collection; val items = if (wishlist) library.wishes else if (filter.lent) library.items.filter { it.lentTo.isNotEmpty() } else library.items
    val expanded = { what: String -> opened = if (opened == what) null else what }
    Column(Modifier.padding(top = 6.dp, bottom = 14.dp), Arrangement.spacedBy(10.dp)) {
        InputLine(filter.search, kind.texts.search, "search", Modifier.fillMaxWidth()) { assign(filter.copy(search = it)) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("${sorting.displayText} ${if (descending) "↓" else "↑"}", opened == "sort", "sort") { expanded("sort") }
            kind.statusFlag?.let { z -> Chip(when (filter.done) { null -> tr("All"); true -> z.yesLabel; false -> z.noLabel }, filter.done != null, "filter-read") {
                assign(filter.copy(done = when (filter.done) { null -> false; false -> true; true -> null })) } }
            if (Field.GENRES in kind.fields) Chip(when { filter.genres.without -> tr("No genre"); filter.genres.values.size > 1 -> tr("{0} genres", filter.genres.values.size); else -> filter.genres.values.firstOrNull()?.let(kind::genreLabel) ?: tr("Genre") }, filter.genres.isActive, "filter-genre") { expanded("genre") }
            val tags = items.flatMap { it.tags }.distinct().sortedBy(::sortForm)
            Chip(when { filter.tags.without -> tr("No tag"); filter.tags.values.size > 1 -> tr("{0} tags", filter.tags.values.size); else -> filter.tags.values.firstOrNull() ?: tr("Tag") }, filter.tags.isActive, "filter-tag") { expanded("tag") }
            Label(if (amount == items.size) "$amount" else tr("{0} of {1}", amount, items.size), Modifier.padding(top = 6.dp).testTag("count"), 14, tint = LocalPalette.current.muted)
            if (opened != null) Spacer(Modifier.fillMaxWidth())
            when (opened) {
                "sort" -> kind.sortings.forEach { s -> Chip(s.displayText, s == sorting, "sort-${s.name}") { onSort(s); opened = null } }
                "genre" -> MultiSelect(filter.genres, library.genres.filter { g -> items.any { g in it.genres } }, "genre", kind::genreLabel, { opened = null }) { assign(filter.copy(genres = it)) }
                "tag" -> MultiSelect(filter.tags, tags, "tag", { it }, { opened = null }) { assign(filter.copy(tags = it)) }
            }
        }
    }
    EdgeLine()
}

/** Genres or tags for filtering; stays open so that several can be tapped. Sits in a FlowRow. */
@Composable private fun MultiSelect(a: Selection, all: List<String>, kind: String, name: (String) -> String, close: () -> Unit, assign: (Selection) -> Unit) {
    (all + a.values).distinct().forEach { w -> Chip(name(w), w in a.values, "$kind-$w") { assign(a.toggle(w)) } }
    Chip(tr("none"), a.without, "$kind-without") { assign(Selection(without = !a.without)); close() }
    if (a.isActive) { Spacer(Modifier.fillMaxWidth())
        if (a.values.size > 1) { Chip(tr("all of them"), a.requireAll, "${kind}s-all") { assign(a.copy(requireAll = true)) }; Chip(tr("any of them"), !a.requireAll, "${kind}s-any") { assign(a.copy(requireAll = false)) } }
        Chip(tr("Clear"), key = "${kind}s-clear") { assign(Selection()); close() } }
}

@Composable private fun ItemRow(b: Item, kind: CollectionType, onTap: () -> Unit) {
    val f = LocalPalette.current
    Column(Modifier.fillMaxWidth().testTag("book-${b.id}").clickable(onClick = onTap)) {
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
                        if (kind.done(b)) Label("✓ ${kind.statusFlag!!.yesLabel.lowercase()}", large = 13, tint = f.accent)
                    }
                }
                if (b.series.isNotEmpty()) Label(b.seriesWithVolume, Modifier.testTag("series-${b.id}"), 14, tint = f.muted, rows = 2)
                if (b.lentTo.isNotEmpty()) Label(tr("lent to {0}", b.lentTo), Modifier.testTag("lent-${b.id}"), 14, tint = f.accent, rows = 1)
            }
        }
        EdgeLine()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun SinglePage(b: Item, library: Library, today: String, go: (Page) -> Unit, markReceived: () -> Unit, careContent: @Composable () -> Unit, load: () -> Unit, onNewPicture: (Picture, Boolean) -> Unit, removePicture: () -> Unit, assign: (Map<Field, String>) -> Unit) {
    val f = LocalPalette.current; val kind = library.collection
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).widthIn(max = 820.dp).padding(bottom = 24.dp), Arrangement.spacedBy(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Cover(b.cover, b.title, 150.dp)
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (b.subtitle.isNotEmpty()) Label(b.subtitle, large = 17, tint = f.muted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            kind.peopleField(b).forEach { a -> Chip(a, key = "person-$a") { go(Page.Group(kind.texts.person, a, Filter(grouping = kind.peopleField!! to a))) } }
            kind.statusFlag?.let { z -> val done = kind.done(b); Chip(if (done) "✓ ${z.yesLabel}" else z.noLabel, done, "read") { assign(mapOf(z.field to if (done) "" else "yes")) } }
        }
        if (b.series.isNotEmpty()) {
            Chip(b.seriesWithVolume, key = "series") { go(seriesPage(b.series)) }
            val series = Listing.sortedItems((library.items + b).distinctBy { it.id }.filter { it.series == b.series }, Sorting.SERIES); val i = series.indexOfFirst { it.id == b.id }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                series.getOrNull(i - 1)?.let { v -> Chip("‹ ${v.title}", key = "volume-before") { go(Page.Single(v.id)) } }
                series.getOrNull(i + 1)?.let { n -> Chip("${n.title} ›", key = "volume-after") { go(Page.Single(n.id)) } }
            }
        }
        if (b.genres.isNotEmpty() || b.tags.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            b.genres.forEach { g -> Chip(kind.genreLabel(g), key = "genre-$g") { go(Page.Group("Genre", g, Filter(genres = Selection(g)))) } }
            b.tags.forEach { t -> Chip("# $t", key = "tag-$t") { go(Page.Group("Tag", t, Filter(tags = Selection(t)))) } }
        }
        } }
        // One button open, its content below. Closes once saved; if saving fails, the input stays
        var opened by remember(b.id, b.cover, b.textPhoto, b.lentTo, b.lentOn) { mutableStateOf<String?>(null) }; val routes = LocalDevice.current.pictureSources; val textMissing = Field.TEXT_PHOTO in kind.fields && b.textPhoto.isEmpty() && routes.isNotEmpty()
        if (routes.isNotEmpty() || !b.wish && b.lentTo.isEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { fun um(w: String) { opened = if (opened == w) null else w }
            if (routes.isNotEmpty()) Chip(if (b.cover.isEmpty()) tr("Add a cover") else tr("Change cover"), opened == "cover", "cover-change") { um("cover") }
            if (!b.wish && b.lentTo.isEmpty()) Chip(tr("Lend"), opened == "lending", "lend") { um("lending") }
            if (textMissing) Chip(tr("Blurb"), opened == "text", "text-photo") { um("text") } }
        if (opened == "cover" || opened == "text" && textMissing) Column(Modifier.fillMaxWidth().background(f.surface, RoundedCornerShape(12.dp)).padding(12.dp), Arrangement.spacedBy(8.dp)) { val text = opened == "text"
            Label(if (text) tr("Blurb from photo") else if (b.cover.isEmpty()) tr("Add cover") else tr("Change cover"), isBold = true)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { routes.forEach { (name, removed) -> Chip(name, key = (if (text) "textsource-" else "imagesource-") + name) { removed { onNewPicture(it, text) } } }
                if (!text && b.cover.isNotEmpty()) Chip(tr("Remove"), key = "cover-remove") { opened = null; removePicture() } } }
        if (b.wish) Row(Modifier.fillMaxWidth().background(f.surface, RoundedCornerShape(12.dp)).padding(12.dp).testTag("wish"), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Label(tr("On your wish list"), Modifier.weight(1f), isBold = true); Chip(tr("I have it now"), true, "received", markReceived) }
        if (!b.wish) Lending(b, library, today, opened == "lending", { opened = if (it) "lending" else null }, assign)
        careContent()
        if (kind.completable(b)) Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { Chip(if (b.searched.isEmpty()) tr("Load missing data") else tr("Search again"), key = "store", onTap = load)
            if (b.searched.isNotEmpty()) Label(tr("Searched on {0}: {1} not found.", formatDate(b.searched), kind.missing(b).joinToString(", ") { it.name }), large = 14, tint = f.muted) }
        if (kind.editionSearchable(b)) Chip(tr("Find another edition"), key = "edition-search") { go(Page.Editions(b.id)) }
        if (b.textPhoto.isNotEmpty()) TextPhoto(b, assign)
        SelectionContainer { Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (b.note.isNotEmpty()) Column { Label(tr("Notes"), large = 13, tint = f.muted); Label(b.note, large = 16) }
            Label(b.description.ifEmpty { tr("No description yet.") }, large = 16, tint = if (b.description.isEmpty()) f.muted else f.text)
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
        Label(tr("The photo of the blurb is ready. The PC will read the text after syncing."), Modifier.weight(1f).testTag("text-waiting"), 14, tint = f.muted); Chip(tr("Discard"), key = "text-remove") { assign(mapOf(Field.TEXT_PHOTO to "")) } }; return }
    var text by remember(b.textPhoto) { mutableStateOf<String?>(null) }; var errorText by remember(b.textPhoto) { mutableStateOf<String?>(null) }
    LaunchedEffect(b.textPhoto) { try { val d = load(b.textPhoto); if (d == null) errorText = tr("The photo is not on this PC yet.") else text = recognizer(d) }
        catch (e: IllegalStateException) { if (e is kotlin.coroutines.cancellation.CancellationException) throw e; errorText = e.message } }
    Column(Modifier.fillMaxWidth().background(f.surface).padding(14.dp), Arrangement.spacedBy(10.dp)) {
        Label(tr("Blurb from photo"), isBold = true); Label(errorText ?: if (text == null) tr("Reading the text …") else if (text!!.isBlank()) tr("No text found.") else tr("Please check the text. You can change it here.") +
            if (b.description.isEmpty()) "" else " " + tr("\"Use\" replaces the description below."), Modifier.testTag("text-status"), 14, tint = if (errorText != null) f.accent else f.muted)
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { Cover(b.textPhoto, b.title, 230.dp); text?.let { t -> InputLine(t, tr("Text"), "text-recognized", Modifier.weight(1f), true) { text = it } } }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!text.isNullOrBlank()) Chip(tr("Use"), true, "text-use") { assign(mapOf(Field.DESCRIPTION to text!!.trim(), Field.TEXT_PHOTO to "")) }
            Chip(tr("Discard"), key = "text-remove") { assign(mapOf(Field.TEXT_PHOTO to "")) } }
    }
}
