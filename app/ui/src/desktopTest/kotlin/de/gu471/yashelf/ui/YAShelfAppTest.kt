package de.gu471.yashelf.ui

import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runComposeUiTest
import de.gu471.yashelf.*
import de.gu471.yashelf.collection.books.*
import kotlin.test.assertEquals
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class YAShelfAppTest {
    private class Sample(vararg b: Book) : Source {
        private var nr = 0L
        private val l = b.flatMap { x -> x.values.map { Change(x.id, it.key.key, it.value, 1, "test", ++nr) } }.toMutableList()
        override var library by mutableStateOf(Library.of(l)); override val statusMessage: String? = null
        var broken = false; override var networkNoticeOpen by mutableStateOf(false); override fun networkNoticeSeen() { networkNoticeOpen = false }
        private fun adding(id: String, w: Map<String, String>): String? {
            if (broken) return "Disk full"
            w.forEach { l += Change(id, it.key, it.value, 2, "test", ++nr) }; library = Library.of(l); return null
        }
        override fun assign(id: String, values: Map<Field, String>) = adding(id, values.mapKeys { it.key.key }).also { lastSeen = values }
        var lastSeen: Map<Field, String> = emptyMap()
        override fun createGenre(name: String) = adding(GENRE_LIST, mapOf(name to "yes"))
        override fun deleteEntry(id: String) = adding(id, mapOf(DELETED to "yes"))
        var newPicture: ByteArray? = null; override suspend fun setCover(id: String, picture: ByteArray?): String? { newPicture = picture; return null }
        override suspend fun setTextPhoto(id: String, picture: ByteArray): String? = adding(id, mapOf("textphoto" to "t.jpg"))
        override suspend fun lookUp(number: String) = when (number) { "9783551551672" -> Book("", title = "Abgrund", authors = listOf("Philine Pohlmann")); "9783000002021" -> Book("", title = "Fremdes"); else -> null }
        override var lastOne by mutableStateOf<LastBatch?>(null); var pendingReverts = emptyList<Revert>(); override fun reverts() = pendingReverts; override suspend fun revert(): String? { lastOne = null; return null }; override fun restore(id: String) = adding(id, mapOf(DELETED to ""))
        override suspend fun install(plan: Importplan, kind: String): String? { if (broken) return "Disk full"; lastOne = LastBatch(kind, todayDate, plan.new.size, plan.changes.size); plan.genreList.forEach { (g, present) -> adding(GENRE_LIST, mapOf(g to if (present) "yes" else "")) }; plan.new.forEach { e -> adding(e.id, e.values.mapKeys { it.key.key }) }; plan.changes.forEach { (e, w) -> assign(e.id, w) }; return null }
        override val todayDate = "2027-01-01"; override fun reload() {}
        override suspend fun picture(file: String): ByteArray? = if (file == "t.jpg") ByteArray(9) else null
        override suspend fun createEntry(number: String, wish: Boolean): Source.ActionResult { adding("n$number", mapOf("title" to "Neues $number", "isbn" to number, "wish" to if (wish) "yes" else "")); return Source.ActionResult("Added", "n$number") }
        override suspend fun enrich(ids: List<String>, progressCallback: (Int, Int) -> Unit): Source.ActionResult { wantedIds = ids; return Source.ActionResult("${ids.size} checked") }
        var reply = DataSource.Editions(emptyList()); var asked = ""; override suspend fun editions(title: String, person: String) = reply.also { asked = "$title|$person" }
        override suspend fun createWithoutNumber(item: Item, anyway: Boolean): Source.ActionResult { if (!anyway && library.items.any { it.title == item.title }) return Source.ActionResult("Already there", "x", true)
            adding("o${item.title}", item.values.mapKeys { it.key.key }); return Source.ActionResult("Added", "o${item.title}") }
        override suspend fun backfillNumber(id: String, number: String): Source.ActionResult { library.items.firstOrNull { it.isbn == number }?.let { return Source.ActionResult("Taken", it.id, true) }
            val b = library.items.first { it.id == id }; kotlinx.coroutines.delay(50); adding("isbn-$number", b.values.mapKeys { it.key.key } + ("isbn" to number)); deleteEntry(id); kotlinx.coroutines.delay(50); return Source.ActionResult("", "isbn-$number") }   // Pauses: the page is gone in between, the process has to survive that
        override fun mergeItems(keep: String, removed: String): String? { merged = keep to removed; return if (broken) "Disk full" else deleteEntry(removed) }; var merged: Pair<String, String>? = null
        var wantedIds: List<String> = emptyList()
    }
    /** Open the menu and tap an item or just look at it. */
    private fun ComposeUiTest.im(point: String, text: String? = null, typing: Boolean = true) { onNodeWithTag("menu").performClick(); val n = onNodeWithTag(point); if (text != null) n.assertTextEquals(text); if (typing) n.performScrollTo().performClick() else clickBeside() }
    private fun ComposeUiTest.notIn(point: String) { onNodeWithTag("menu").performClick(); onNodeWithTag("mine").assertExists(); onNodeWithTag(point).assertDoesNotExist(); clickBeside() }
    private fun ComposeUiTest.clickBeside() = onNodeWithTag("menu-outside").performTouchInput { click(androidx.compose.ui.geometry.Offset(right - 5, 300f)) }
    private fun probe() = Sample(Book("p1", title = "Abgrund", series = "Parabel", volume = "1", authors = listOf("P. Pohlmann"), genres = listOf("Horror")),
        Book("p3", title = "Ebbe", series = "Parabel", volume = "3", authors = listOf("P. Pohlmann")), Book("x", title = "Zebra", authors = listOf("A. Adam"), genres = listOf("Horror")))

    @Test fun aboutWithLicenses() = runComposeUiTest { setContent { YAShelfApp(probe()) }
        im("about"); onNodeWithTag("version").assertTextEquals("Version $VERSION"); assertTrue(Regex("""\d+\.\d+\.\d+""").matches(VERSION))
        onNodeWithTag("part-Skia").performScrollTo().performClick(); onNodeWithText("Google Inc", substring = true).assertExists()
        COMPONENTS.forEach { assertTrue(licenseText(it.file).length > 800, it.name) } }

    @Test fun searchFilterSort() = runComposeUiTest {
        setContent { YAShelfApp(probe()) }
        onNodeWithTag("count").assertTextEquals("3")
        onNodeWithTag("search").performTextInput("pohlmann"); onNodeWithTag("count").assertTextEquals("2 of 3"); onNodeWithTag("book-x").assertDoesNotExist()
        onNodeWithTag("search").performTextClearance()
        onNodeWithTag("filter-genre").performClick(); onNodeWithTag("genre-Horror").performClick(); onNodeWithTag("count").assertTextEquals("2 of 3")
        onNodeWithTag("genres-clear").performClick(); onNodeWithTag("count").assertTextEquals("3")
        fun upperEdge(t: String) = onNodeWithTag(t).getUnclippedBoundsInRoot().top
        assertTrue(upperEdge("book-p1") < upperEdge("book-x"), "by title at start"); assertTrue(onNodeWithTag("series-p1", useUnmergedTree = true).getUnclippedBoundsInRoot().top > upperEdge("book-p1"))
        onNodeWithTag("sort").performClick(); onNodeWithTag("sort-TITLE").performClick()
        assertTrue(upperEdge("book-x") < upperEdge("book-p1"), "title descending")
    }
    @Test fun seriesAndRead() = runComposeUiTest {
        val q = probe(); setContent { YAShelfApp(q) }
        onNodeWithTag("book-p1").performClick(); onNodeWithTag("volume-before").assertDoesNotExist()
        onNodeWithTag("series").performClick(); onNodeWithTag("groupinfo").assertTextEquals("2 books, 0 read · missing: vol. 2")
        onNodeWithTag("back").performClick(); onNodeWithTag("volume-after").performClick(); onNodeWithTag("volume-before").assertExists()
        onNodeWithTag("read").performClick(); assertTrue(q.library.items.first { it.id == "p3" }.isRead)
        q.broken = true; onNodeWithTag("read").performClick(); onNodeWithTag("message").assertTextEquals("Not saved: Disk full")
        repeat(2) { onNodeWithTag("back").performClick() }; onNodeWithTag("list").assertExists()
    }
    @Test fun networkNotice() = runComposeUiTest { val q = probe().apply { networkNoticeOpen = true }; setContent { YAShelfApp(q) }
        onNodeWithTag("net-notice").assertExists(); onNodeWithTag("net-notice-remove").performClick(); onNodeWithTag("net-notice").assertDoesNotExist(); onNodeWithTag("list").assertExists() }
    @Test fun whatIsMissing() = runComposeUiTest {
        val q = probe(); q.assign("x", mapOf(Books.ISBN to "9783000001017", Field.SEARCHED to "2026-12-30")); q.assign("p3", mapOf(Books.ISBN to "9783551551672"))
        setContent { YAShelfApp(q) }; im("what-missing", "Missing: 3")
        fun text(t: String) = onNodeWithTag(t, useUnmergedTree = true)
        text("gaps-p3").assertTextEquals("Missing: Cover, Blurb, Genres"); text("status-p3").assertTextEquals("Not searched yet")
        text("status-x").assertTextEquals("Searched on 2026-12-30, not found online"); text("status-p1").assertTextEquals("No ISBN, please fill in by hand")
        onNodeWithTag("only-genres").assertTextEquals("Genres: 1").performClick(); onNodeWithTag("missing-x").assertDoesNotExist(); onNodeWithTag("only-genres").performClick()
        onNodeWithTag("open-search").assertTextEquals("Search online for 1").performClick(); waitForIdle(); assertTrue(q.wantedIds == listOf("p3")); onNodeWithTag("search-again").performClick(); waitForIdle(); assertTrue(q.wantedIds == listOf("x"))
        onNodeWithTag("missing-x").performClick(); onNodeWithTag("edit").assertExists(); onNodeWithTag("back").performClick(); onNodeWithTag("missing-list").assertExists()
    }
    @Test fun searchOtherEdition() = runComposeUiTest {
        val q = probe(); q.assign("n", mapOf(Books.ISBN to "9783000001017")); setContent { YAShelfApp(q) }
        onNodeWithTag("book-x").performClick(); onNodeWithTag("edition-search").assertDoesNotExist(); onNodeWithTag("back").performClick()   // Title and author are there
        onNodeWithTag("book-n").performClick(); onNodeWithTag("edition-search").performScrollTo().performClick()
        onNodeWithTag("edition-go").performClick(); waitForIdle(); assertTrue(q.asked == "", "no search without title")
        onNodeWithTag("edition-title").performTextInput("Ebbe"); onNodeWithTag("edition-person").performTextInput("Pohlmann"); onNodeWithTag("edition-go").performClick(); waitForIdle()
        assertTrue(q.asked == "Ebbe|Pohlmann"); onNodeWithTag("edition-status").assertTextContains("Nothing found", substring = true)
        q.reply = DataSource.Editions(emptyList(), "off"); onNodeWithTag("edition-go").performClick(); waitForIdle(); onNodeWithTag("edition-status").assertTextEquals("No connection (off).")
        q.reply = DataSource.Editions(listOf(Book("hit-0", isbn = "9783551551672", title = "Ebbe", authors = listOf("P. Pohlmann"), series = "Parabel", volume = "3", pages = 99, publisher = "Haus")))
        onNodeWithTag("edition-go").performClick(); waitForIdle(); q.broken = true; onNodeWithTag("edition-hit-0").performClick(); onNodeWithTag("message").assertExists(); q.broken = false
        onNodeWithTag("edition-hit-0").performClick(); onNodeWithTag("edit").assertExists(); onNodeWithTag("edition-search").assertDoesNotExist()
        val b = q.library.items.first { it.id == "n" }; assertTrue(b.title == "Ebbe" && b.volume == "3" && b.isbn == "9783000001017" && b.pages == null && b.publisher.isEmpty(), "$b")
    }
    @Test fun createWithoutIsbn() = runComposeUiTest {
        val q = probe(); var report: (List<String>) -> Unit = {}
        setContent { CompositionLocalProvider(LocalDevice provides Device(textCamera = { _, m -> report = m })) { YAShelfApp(q) } }
        im("new"); onNodeWithTag("without-number").performClick(); onNodeWithTag("without-create").assertDoesNotExist()
        onNodeWithTag("without-camera").performClick(); runOnIdle { repeat(2) { report(listOf("Eva Adam", "Die Probe")) } }; waitForIdle()
        onNodeWithTag("line-0").assertTextEquals("Die Probe").performClick(); onNodeWithTag("for-person").performClick(); onNodeWithTag("line-1").performClick(); onNodeWithTag("without-camera").performClick()
        q.reply = DataSource.Editions(listOf(Book("hit-0", isbn = "9783551551672", title = "Die Probe", authors = listOf("Eva Adam"), publisher = "Haus", pages = 99), Book("hit-1", title = "Die Probe", authors = listOf("Eva Adam"), publisher = "Anders")))
        onNodeWithTag("edition-go").performClick(); waitForIdle(); assertTrue(q.asked == "Die Probe|Eva Adam", q.asked); onNodeWithTag("edition-hit-1").assertExists()
        onNodeWithTag("edition-hit-0").performClick(); onNodeWithTag("take-exact").performClick(); waitForIdle(); onNodeWithTag("edit").assertExists()
        val b = q.library.items.first { it.id == "oDie Probe" }; assertTrue(b.publisher == "Haus" && b.pages == 99 && b.isbn.isEmpty(), "$b"); onNodeWithTag("back").performClick()
        onNodeWithTag("without-number").performClick(); onNodeWithTag("edition-title").performTextInput("Zebra"); onNodeWithTag("without-create").performClick(); waitForIdle(); onNodeWithTag("without-status").assertTextEquals("Already there")
        onNodeWithTag("without-anyway").performClick(); waitForIdle(); assertTrue(q.library.items.any { it.id == "oZebra" }); onNodeWithTag("edit").assertExists()
    }
    @Test fun scanPrintedIsbn() = runComposeUiTest {
        val q = probe(); var text: (List<String>) -> Unit = {}
        setContent { CompositionLocalProvider(LocalDevice provides Device(scanner = { _, _ -> }, textCamera = { _, m -> text = m })) { YAShelfApp(q) } }
        im("new"); onNodeWithTag("read-text").performClick(); waitForIdle(); runOnIdle { repeat(3) { text(listOf("Haus Verlag", "ISBN 3-551-55167-7")) } }
        onNodeWithTag("scanstatus").assertTextEquals("1 new, 0 already there"); waitForIdle(); assertTrue(q.library.items.any { it.isbn == "9783551551672" })
    }
    @Test fun backfillIsbnAndMerge() = runComposeUiTest {
        val q = probe(); var report: (String) -> Unit = {}; q.assign("m", mapOf(Field.TITLE to "Ebbe", Books.ISBN to "9783000001017"))
        setContent { CompositionLocalProvider(LocalDevice provides Device(scanner = { _, m -> report = m })) { YAShelfApp(q) } }
        onNodeWithTag("book-x").performClick(); onNodeWithTag("duplicate").assertDoesNotExist(); onNodeWithTag("number-add").performScrollTo().performClick(); onNodeWithTag("number-camera").performScrollTo().performClick()
        runOnIdle { report("4006381333931"); report("9783000001017") }; waitForIdle(); onNodeWithTag("number-field").assertTextContains("9783000001017"); onNodeWithTag("number-save").performScrollTo().performClick(); waitForIdle()
        onNodeWithTag("number-error").assertTextEquals("Taken"); onNodeWithTag("duplicate").assertExists()   // same number, different title: merging is offered
        onNodeWithTag("number-field").performTextReplacement("9783551551672"); onNodeWithTag("duplicate").assertDoesNotExist(); onNodeWithTag("number-save").performScrollTo().performClick(); waitForIdle()
        waitUntil { q.wantedIds == listOf("isbn-9783551551672") }; onNodeWithText("Zebra").assertExists(); onNodeWithTag("number-add").assertDoesNotExist(); onNodeWithTag("back").performClick(); onNodeWithTag("list").assertExists()
        onNodeWithTag("book-p3").performClick(); onNodeWithTag("merge").performScrollTo().performClick(); onNodeWithTag("merge-no").performClick(); assertTrue(q.merged == null)
        q.broken = true; onNodeWithTag("merge").performClick(); onNodeWithTag("merge-yes").performScrollTo().performClick(); onNodeWithTag("number-error").assertExists(); q.broken = false
        onNodeWithTag("merge-yes").performScrollTo().performClick(); waitForIdle(); assertTrue(q.merged == ("m" to "p3"), "${q.merged}"); onNodeWithTag("duplicate").assertDoesNotExist(); onNodeWithTag("edit").assertExists()
    }
    @Test fun wishlist() = runComposeUiTest {
        val q = probe(); var report: (String) -> Unit = {}; q.assign("w", mapOf(Field.TITLE to "Traum", Books.ISBN to "9783000001017", Field.WISH to "yes", Field.SERIES to "Parabel", Field.VOLUME to "4"))
        setContent { CompositionLocalProvider(LocalDevice provides Device(scanner = { _, m -> report = m })) { YAShelfApp(q) } }
        onNodeWithTag("count").assertTextEquals("3"); onNodeWithTag("book-w").assertDoesNotExist(); im("what-missing", "Missing: 3", false)
        im("wishlist", "Wish list: 1"); onNodeWithTag("count").assertTextEquals("1"); onNodeWithTag("book-x").assertDoesNotExist()
        // new from within the wishlist is a wish
        im("new"); onNodeWithTag("read-type").performClick(); onNodeWithTag("isbn").performTextInput("77"); onNodeWithTag("create").performClick(); waitForIdle(); onNodeWithTag("back").performClick(); onNodeWithTag("count").assertTextEquals("2")
        // Series: wishes don't count as a volume, missing ones can be noted
        im("mine"); onNodeWithTag("book-p1").performClick(); onNodeWithTag("series").performClick(); onNodeWithTag("groupinfo").assertTextEquals("2 books, 0 read · missing: vol. 2"); onNodeWithTag("series-wish-w").assertExists()
        q.reply = DataSource.Editions(listOf(Book("hit-0", isbn = "9783000002021", title = "Fern", series = "Andere", volume = "2"), Book("hit-1", title = "Flut", authors = listOf("P. Pohlmann"), series = "Parabel-Serie", volume = "2")))
        onNodeWithTag("wish-for-2").performClick(); waitForIdle(); assertTrue(q.asked == "Parabel|P. Pohlmann", q.asked); assertTrue(onNodeWithTag("edition-hit-1").getUnclippedBoundsInRoot().top < onNodeWithTag("edition-hit-0").getUnclippedBoundsInRoot().top, "the searched volume on top")
        onNodeWithTag("edition-hit-1").performClick(); onNodeWithTag("take-wish").performClick(); waitForIdle(); onNodeWithTag("wish").assertExists(); assertTrue(q.library.wishes.any { it.title == "Flut" }); repeat(3) { onNodeWithTag("back").performClick() }
        // Scanning moves nothing
        im("new"); runOnIdle { repeat(3) { report("9783000001017") } }; onNodeWithText("On your wish list").assertExists(); assertTrue(q.library.item("w")!!.wish); onNodeWithTag("back").performClick()
        im("in-store"); runOnIdle { repeat(3) { report("9783000001017") }; repeat(3) { report("9783000002021") } }; waitForIdle(); onNodeWithTag("verdict-9783000001017", useUnmergedTree = true).assertTextEquals("On your wish list")
        onNodeWithTag("store-wish-9783000002021").performClick(); waitForIdle(); assertTrue(q.library.wishes.any { it.isbn == "9783000002021" }); onNodeWithTag("verdict-9783000002021", useUnmergedTree = true).assertTextEquals("On your wish list")
        onNodeWithTag("store-received-9783000001017").performClick(); assertTrue(q.library.items.any { it.id == "w" }); onNodeWithTag("verdict-9783000001017", useUnmergedTree = true).assertTextEquals("You have this"); onNodeWithTag("back").performClick()
        // and back via "Edit"
        onNodeWithTag("book-w").performClick(); onNodeWithTag("wish").assertDoesNotExist(); onNodeWithTag("edit").performClick(); onNodeWithTag("is-wish").performClick(); onNodeWithTag("save").performClick(); onNodeWithTag("received").performClick(); onNodeWithTag("wish").assertDoesNotExist()
    }
    private class WifiFake(val onPhone: Boolean) : WifiSync {
        override var pairings by androidx.compose.runtime.mutableStateOf(emptyList<Pairing>()); var report: (String) -> Unit = {}; var reply = kotlinx.coroutines.CompletableDeferred<String?>(); var input: () -> String = { "" }; var running = 0
        override val address = "192.168.1.5"; override val code get() = if (running > 0) List(21) { y -> BooleanArray(21) { (it + y) % 2 == 0 } } else null
        override val camera: (@androidx.compose.runtime.Composable (androidx.compose.ui.Modifier, (String) -> Unit) -> Unit)? = if (onPhone) { _, m -> report = m } else null
        override fun isCode(text: String) = text == "CODE"
        override suspend fun pair(input: () -> String): String? { this.input = input; running++; try { return reply.await()?.also { pairings = listOf(Pairing("f", it)) } } finally { running--; reply = kotlinx.coroutines.CompletableDeferred() } }
        override fun revoke(fingerprint: String) { pairings = emptyList() }
    }
    @Test fun wifiPairOnPhone() = runComposeUiTest {
        val w = WifiFake(true); setContent { CompositionLocalProvider(LocalDevice provides Device(wifi = w)) { YAShelfApp(probe()) } }
        im("wlan"); onNodeWithTag("pair").performClick(); runOnIdle { w.report("9783000001017") }; onNodeWithTag("wlan-message").assertTextEquals("This is not a YAShelf code."); assertTrue(w.running == 0)
        runOnIdle { w.report("CODE") }; onNodeWithTag("wlan-waiting").assertExists(); onNodeWithTag("wlan-address").assertTextContains("192.168.1.5", substring = true); runOnIdle { assertTrue(w.running == 1 && w.input() == "CODE"); w.reply.complete("pc") }
        waitForIdle(); onNodeWithTag("wlan-message").assertTextEquals("Connected to pc."); onNodeWithText("Paired with pc").assertExists(); onNodeWithTag("wlan-waiting").assertDoesNotExist()
        onNodeWithTag("clear").performClick(); onNodeWithTag("clear-no").performClick(); onNodeWithTag("pairing").assertExists(); onNodeWithTag("clear").performClick(); onNodeWithTag("clear-yes").performClick(); onNodeWithTag("pairing").assertDoesNotExist()
    }
    @Test fun wifiPairOnComputer() = runComposeUiTest {
        val w = WifiFake(false); setContent { CompositionLocalProvider(LocalDevice provides Device(wifi = w)) { YAShelfApp(probe()) } }
        im("wlan"); onNodeWithTag("pair").performClick(); waitForIdle(); assertTrue(w.running == 1); onNodeWithTag("wlan-input").performScrollTo().performTextInput("10.0.0.7"); runOnIdle { assertTrue(w.input() == "10.0.0.7") }
        onNodeWithTag("back").performClick(); waitForIdle(); assertTrue(w.running == 0, "leaving cancels"); im("wlan"); onNodeWithTag("pair").performClick(); waitForIdle(); runOnIdle { w.reply.complete(null) }; waitForIdle(); onNodeWithTag("wlan-message").assertTextContains("No phone", substring = true)
    }
    @Test fun lend() = runComposeUiTest {
        val q = probe(); var report: (String) -> Unit = {}; q.assign("p3", mapOf(Field.LENT_TO to "Ben", Field.LENT_ON to "2026-12-24", Books.ISBN to "9783000001017")); q.assign("w", mapOf(Field.TITLE to "Traum", Field.WISH to "yes"))
        setContent { CompositionLocalProvider(LocalDevice provides Device(scanner = { _, m -> report = m })) { YAShelfApp(q) } }
        im("lent", "Lent: 1", false); onNodeWithTag("lent-p3", useUnmergedTree = true).assertTextEquals("lent to Ben")
        onNodeWithTag("book-x").performClick(); onNodeWithTag("lend").performClick(); onNodeWithTag("lending-day").assertTextContains("2027-01-01"); onNodeWithTag("lending-save").performClick(); onNodeWithTag("lending-error").assertExists()
        onNodeWithTag("lending-to-Ben").performClick(); onNodeWithTag("lending-name").assertTextContains("Ben"); onNodeWithTag("lending-name").performTextReplacement(" Anna "); onNodeWithTag("lending-day").performTextReplacement("31.11.2026"); onNodeWithTag("lending-save").performClick()
        onNodeWithTag("lending-error").assertTextEquals("Please enter a date like 2027-01-01."); onNodeWithTag("lending-day").performTextReplacement("30.11.2026"); q.broken = true; onNodeWithTag("lending-save").performClick(); onNodeWithTag("lending-name").assertTextContains(" Anna "); q.broken = false
        onNodeWithTag("lending-save").performClick(); onNodeWithTag("lent-to").assertTextEquals("Lent to Anna since 2026-11-30"); onNodeWithTag("lending-name").assertDoesNotExist()
        onNodeWithTag("lending-change").performClick(); onNodeWithTag("lending-save").performClick(); onNodeWithTag("lending-name").assertDoesNotExist(); onNodeWithTag("back").performClick()
        // Overview: longest lent out first, afterwards as before again
        fun upperEdge(t: String) = onNodeWithTag(t).getUnclippedBoundsInRoot().top
        im("lent", "Lent: 2"); onNodeWithTag("count").assertTextEquals("2"); onNodeWithTag("book-p1").assertDoesNotExist(); assertTrue(upperEdge("book-x") < upperEdge("book-p3"))
        im("wishlist"); onNodeWithTag("count").assertTextEquals("1"); onNodeWithTag("book-w").performClick(); onNodeWithTag("lend").assertDoesNotExist(); onNodeWithTag("back").performClick(); im("mine"); onNodeWithTag("count").assertTextEquals("3"); im("lent")
        for (i in listOf("x", "p3")) { onNodeWithTag("book-$i").performClick(); onNodeWithTag("got-back").performClick(); onNodeWithTag("lend").assertExists(); onNodeWithTag("back").performClick() }
        im("lent", "Lent: 0", false); im("mine"); notIn("lent"); onNodeWithTag("count").assertTextEquals("3"); assertTrue(upperEdge("book-p1") < upperEdge("book-x"), "by title again")
        q.assign("p3", mapOf(Field.LENT_TO to "Ben")); im("in-store"); runOnIdle { repeat(3) { report("9783000001017") } }; waitForIdle(); onNodeWithTag("verdict-9783000001017", useUnmergedTree = true).assertTextEquals("You have it, lent to Ben")
    }
    /** Narrow like a phone: only bar, search and filter at the top, everything else in the menu. */
    @Test fun onMenu() = runComposeUiTest { var keyPress: (() -> Unit)? = null
        setContent { CompositionLocalProvider(LocalDevice provides Device(scanner = { _, _ -> }, backHandler = { z -> DisposableEffect(z) { keyPress = z; onDispose { keyPress = null } } })) { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.size(372.dp, 700.dp)) { YAShelfApp(probe()) } } }
        fun upperEdge(x: String) = onNodeWithTag(x).getUnclippedBoundsInRoot().top
        val inside = listOf("mine", "wishlist", "new", "in-store", "what-missing", "bulk", "organize")
        for (x in inside) onNodeWithTag(x).assertDoesNotExist(); assertTrue(upperEdge("sort") == upperEdge("filter-tag"), "one row"); onNodeWithTag("view").assertDoesNotExist()
        onNodeWithTag("menu").performClick(); for (x in inside) onNodeWithTag(x).assertExists(); onNodeWithTag("lent").assertDoesNotExist(); onNodeWithTag("menu-outside").performTouchInput { click(androidx.compose.ui.geometry.Offset(right - 5, 300f)) }; onNodeWithTag("new").assertDoesNotExist()
        onNodeWithTag("menu").performClick(); runOnIdle { keyPress!!() }; onNodeWithTag("new").assertDoesNotExist(); runOnIdle { assertTrue(keyPress == null, "otherwise you could not get out of the app") }
        im("wishlist"); onNodeWithTag("new").assertDoesNotExist(); onNodeWithTag("view").assertTextEquals(" · Wish list"); im("new"); onNodeWithTag("read-type").assertExists(); onNodeWithTag("back").performClick(); onNodeWithTag("new").assertDoesNotExist()
    }
    @Test fun emptyShowsStart() = runComposeUiTest { setContent { YAShelfApp(Sample()) }; onNodeWithTag("empty-new").performClick(); onNodeWithTag("isbn").assertExists() }
    @Test fun csvExport() = runComposeUiTest {
        var received: Pair<String, ByteArray>? = null; var finished: (Result<String>) -> Unit = {}; setContent { CompositionLocalProvider(LocalDevice provides Device(deposit = { n, i, f -> received = n to i; finished = f })) { YAShelfApp(probe()) } }
        im("csv"); assertTrue(received!!.first == "yashelf-books-2027-01-01.csv"); assertTrue(received!!.second.decodeToString().split("\r\n").size == 5, "header, three books, end"); onNodeWithTag("notice").assertDoesNotExist()
        runOnIdle { finished(Result.success("x.csv")) }; onNodeWithTag("notice").assertTextEquals("Saved: x.csv, 3 entries"); im("csv"); runOnIdle { finished(Result.failure(IllegalStateException("Disk full"))) }; onNodeWithTag("message").assertTextEquals("Not saved: Disk full")
    }
    @Test fun csvImport() = runComposeUiTest { val q = probe()
        var finished: (Result<Pair<String, ByteArray>>) -> Unit = {}; setContent { CompositionLocalProvider(LocalDevice provides Device(openAction = { finished = it })) { YAShelfApp(q) } }
        im("csv-import"); runOnIdle { finished(Result.success("t.xlsx" to "PK".encodeToByteArray())) }; onNodeWithTag("message").assertTextContains("save it as CSV", substring = true)
        im("csv-import"); runOnIdle { finished(Result.success("t.csv" to "Titel;Autor;Haus;Seiten\nEbbe;P. Pohlmann;V;99\nFlut;Eva Adam;W;10\n".encodeToByteArray())) }
        onNodeWithTag("csv-status").assertTextEquals("1 new\n1 with changes\n0 unchanged"); assertEquals(3, q.library.all.size, "nothing saved yet")
        onNodeWithTag("column-2").performScrollTo().performClick(); onNodeWithTag("target-publisher").performScrollTo().performClick(); onNodeWithTag("column-2").assertTextEquals("→ Publisher")
        q.broken = true; onNodeWithTag("csv-use").performClick(); onNodeWithTag("message").assertTextEquals("Not saved: Disk full"); onNodeWithTag("csv-status").assertExists(); q.broken = false
        onNodeWithTag("csv-use").performClick(); onNodeWithTag("notice").assertTextEquals("Imported: 1 new, 1 changed"); assertEquals("V", q.library.item("p3")!!.publisher); assertEquals("W", q.library.all.single { it.title == "Flut" }.publisher)
    }
    @Test fun csvCompare() = runComposeUiTest { val q = probe(); q.assign("x", mapOf(Books.PUBLISHER to "Alt", Field.LENT_TO to "Ben", Field.LENT_ON to "2026-12-01"))
        setContent { CompositionLocalProvider(LocalDevice provides Device(openAction = { it(Result.success("t.csv" to "Titel;Autor;Verlag;Seiten;Verliehen an;Verliehen am\nZebra;A. Adam;Neu;99;Eva;2026-12-31\nFlut;Eva Adam;;;;\nDüne;Eva Adam;;;;\n".encodeToByteArray())) })) { YAShelfApp(q) } }
        im("csv-import"); onNodeWithTag("app-x-publisher").assertDoesNotExist()   // Fill gaps: what already exists is not up for choice
        onNodeWithTag("csv-table-wins").performClick(); onNodeWithTag("app-x-publisher").assert(hasAnyDescendant(hasText("Alt")) or hasText("Alt", substring = true)); onNodeWithTag("app-x-pages").assert(hasText("empty", substring = true))
        onNodeWithTag("app-x-publisher").performScrollTo().performClick(); onNodeWithTag("app-x-lentsince").performScrollTo().performClick(); onNodeWithTag("csv-status").assertTextEquals("2 new\n1 with changes\n0 unchanged\n3 discarded")
        val flood = CsvImport.makePlan(CsvImport.table("Titel;Autor\nFlut;Eva Adam"), listOf(Field.TITLE, Books.AUTHORS), q.library, false, "2027-01-01").new.single().id; onNodeWithTag("new-$flood").performScrollTo().performClick()
        onNodeWithTag("csv-use").performClick(); onNodeWithTag("notice").assertTextEquals("Imported: 1 new, 1 changed"); val x = q.library.item("x")!!
        assertEquals(listOf("Alt", "99", "Ben", "2026-12-01"), listOf(x.publisher, x[Books.PAGES], x.lentTo, x.lentOn)); assertEquals(listOf("Düne"), q.library.all.map { it.title }.filter { it in listOf("Düne", "Flut") })
    }
    @Test fun csvDiscardAll() = runComposeUiTest { val q = probe()
        setContent { CompositionLocalProvider(LocalDevice provides Device(openAction = { it(Result.success("t.csv" to "Titel;Autor;Verlag;Seiten\nZebra;A. Adam;Neu;99\n".encodeToByteArray())) })) { YAShelfApp(q) } }
        im("csv-import"); onNodeWithTag("discard-x").performScrollTo().performClick(); onNodeWithTag("csv-use").assertDoesNotExist()
        onNodeWithTag("changes-all").performScrollTo().performClick(); onNodeWithTag("csv-use").assertExists()
        val longSide = "Wort ".repeat(40); val (a, b) = compareText(longSide + "eins", longSide + "zwei"); assertTrue(a.startsWith("… ") && a.endsWith("eins") && a.length < 50 && b.endsWith("zwei")); assertEquals("a" to "b", compareText("a", "b"))
    }
    @Test fun scanSeveral() = runComposeUiTest { var recognized: (String) -> Unit = {}
        val q = Sample(Book("a", isbn = "9783000000010", title = "A"), Book("b", isbn = "9783000000027", title = "B", tags = listOf("Regal 3"), isRead = true), Book("w", isbn = "9783000000034", title = "W").including(Field.WISH, "yes"), Book("o", title = "Ohne"))
        setContent { CompositionLocalProvider(LocalDevice provides Device(scanner = { _, e -> recognized = e })) { YAShelfApp(q) } }
        fun scan(nr: String) = runOnIdle { repeat(2) { recognized(nr) } }
        im("bulk"); onNodeWithTag("bulk-tags-add").performClick(); onNodeWithTag("bulk-value").performTextInput("regal 3"); onNodeWithTag("bulk-value-add").performClick()
        onNodeWithTag("bulk-read-remove").performClick(); onNodeWithTag("bulk-read-add").performClick(); onNodeWithTag("bulk-tags-add").performClick(); onNodeWithTag("bulk-value").performTextInput("Eilig"); onNodeWithTag("bulk-next").performClick()
        onNodeWithTag("bulk-what").assertTextEquals("Add tag: Regal 3, Read, Add tag: Eilig ✎").performClick(); onNodeWithTag("bulk-without-tags-Eilig").performClick(); onNodeWithTag("bulk-next").performClick()
        onNodeWithTag("bulk-what").assertTextEquals("Add tag: Regal 3, Read ✎")   // the existing spelling applies
        scan("9783000000034"); onNodeWithTag("bulk-message").assertTextEquals("On your wish list: W"); scan("9783551551672"); onNodeWithTag("bulk-message").assertTextEquals("Not in the app: 9783551551672"); onNodeWithTag("bulk-apply").assertDoesNotExist()
        scan("9783000000010"); onNodeWithTag("bulk-message").assertTextEquals("Added: A"); scan("9783000000027"); onNodeWithTag("bulk-count").assertTextEquals("2 selected, already so for 1")
        onNodeWithTag("back").performClick(); im("bulk"); onNodeWithTag("bulk-a").assertExists()   // what was scanned stays
        onNodeWithTag("bulk-tick").performClick(); onNodeWithTag("bulk-o").performClick(); onNodeWithTag("bulk-apply").assertTextEquals("Apply to 2").performClick()
        onNodeWithTag("notice").assertTextEquals("2 changed"); assertEquals(listOf("A", "B", "Ohne"), q.library.all.filter { "Regal 3" in it.tags && it.isRead }.map { it.title }.sorted())
        onNodeWithTag("back-offer").performClick(); onNodeWithTag("last").assertTextEquals("0 new, 2 changed"); onNodeWithTag("undo").performClick(); assertTrue(q.lastOne != null, "only after confirmation"); onNodeWithTag("undo-yes").performClick(); onNodeWithTag("notice").assertTextEquals("Undone."); onNodeWithTag("last").assertDoesNotExist()
    }
    @Test fun scanWish() = runComposeUiTest { val q = probe(); var report: (String) -> Unit = {}
        setContent { CompositionLocalProvider(LocalDevice provides Device(scanner = { _, m -> report = m })) { YAShelfApp(q) } }; im("new"); onNodeWithTag("isbn").assertDoesNotExist(); onNodeWithTag("new-wish").performClick()
        runOnIdle { repeat(3) { report("9783551551672") } }; waitForIdle(); onNodeWithText("New on the wish list").assertExists(); assertTrue(q.library.item("n9783551551672")!!.wish)
        // back to "I have it" and type it in: the same list, but in the owned items
        onNodeWithTag("new-owned").performClick(); onNodeWithTag("read-type").performClick(); onNodeWithTag("isbn").performTextInput("978-3-00-000202-1"); onNodeWithTag("create").performClick(); waitForIdle()
        assertTrue(!q.library.item("n9783000002021")!!.wish); onNodeWithTag("scanstatus").assertTextEquals("2 new, 0 already there"); onNodeWithTag("isbn").performTextInput("9783000002021"); onNodeWithTag("create").performClick(); waitForIdle()
        onNodeWithTag("scanstatus").assertTextEquals("2 new, 1 already there")
    }
    @Test fun manageTagsAndGenres() = runComposeUiTest { val q = Sample(Book("a", title = "A", tags = listOf("x", "y"), genres = listOf("Horror")), Book("b", title = "B", tags = listOf("x")), Book("w", title = "W", tags = listOf("x")).including(Field.WISH, "yes")); setContent { YAShelfApp(q) }
        onNodeWithTag("filter-tag").performClick(); onNodeWithTag("tag-x").performClick(); im("organize"); onNodeWithTag("used-x", useUnmergedTree = true).assertTextEquals("3 books"); onNodeWithTag("used-y", useUnmergedTree = true).assertTextEquals("1 book")
        // renaming to an existing name merges them, with a notice
        onNodeWithTag("organize-y").performClick(); onNodeWithTag("organize-rename").assertDoesNotExist(); onNodeWithTag("organize-name").performTextReplacement("X"); onNodeWithTag("organize-notice").assertExists(); onNodeWithTag("organize-rename").assertTextEquals("Combine").performClick(); waitForIdle()
        assertTrue(q.library.item("a")!!.tags == listOf("x"), "${q.library.item("a")!!.tags}"); onNodeWithTag("organize-y").assertDoesNotExist()
        onNodeWithTag("organize-x").performClick(); onNodeWithTag("organize-delete").performClick(); onNodeWithTag("organize-notice").assertTextEquals("Careful, still in use (3 books): „A“, „B“, „W“ (Wish)"); onNodeWithTag("organize-delete-no").performClick(); assertTrue(q.library.item("b")!!.tags == listOf("x"))
        onNodeWithTag("organize-delete").performClick(); onNodeWithTag("organize-delete-yes").performClick(); waitForIdle(); assertTrue(q.library.all.all { it.tags.isEmpty() })
        // genre without books and one with
        onNodeWithTag("organize-genres").performClick(); onNodeWithTag("used-Crime", useUnmergedTree = true).assertTextEquals("not used"); onNodeWithTag("organize-list").performScrollToNode(hasTestTag("organize-Horror")); onNodeWithTag("organize-Horror").performClick(); onNodeWithTag("organize-name").performTextReplacement("Grusel"); onNodeWithTag("organize-rename").performClick(); waitForIdle()
        assertTrue(q.library.item("a")!!.genres == listOf("Grusel") && "Horror" !in q.library.genres && "Grusel" in q.library.genres)
        onNodeWithTag("back").performClick(); onNodeWithTag("filter-tag").assertTextEquals("Tag"); onNodeWithTag("count").assertTextEquals("2")
    }
    @Test fun trashShowsWhatChanged() = runComposeUiTest { val q = Sample(Book("a", title = "A")); q.lastOne = LastBatch("bulk", "2027-01-01", 1, 7)
        q.pendingReverts = listOf(Revert("a", "tags", "x", "x\ny", false), Revert("a", "read", "", "yes", true), Revert("n", DELETED, "", "", false), Revert(GENRE_LIST, "Horror", "yes", "", false)) + (1..6).map { Revert("z$it", "publisher", "", "V", false) }
        setContent { YAShelfApp(q) }; im("trash-open"); val l = onNodeWithTag("trash"); onNodeWithTag("was-a-tags").assertTextEquals("Tags: + y"); onNodeWithTag("was-a-read").assertTextEquals("Read: No → Yes"); onNodeWithText("Changed again since, stays as it is.").assertExists()
        onNodeWithTag("was-genres").assertTextEquals("List of genres: − Horror"); l.performScrollToNode(hasTestTag("was-all")); onNodeWithTag("was-z6").assertDoesNotExist(); onNodeWithTag("was-all").assertTextEquals("Show all 8").performClick(); l.performScrollToNode(hasTestTag("was-z6"))
    }
    @Test fun torchWhileScanning() = runComposeUiTest { val torch = mutableStateOf(false); setContent { CompositionLocalProvider(LocalDevice provides Device(scanner = { _, _ -> }, textCamera = { _, _ -> }, torch = torch)) { YAShelfApp(probe()) } }
        im("new"); onNodeWithTag("camera-light").assertTextEquals("Light on").performClick(); assertTrue(torch.value); onNodeWithTag("camera-light").assertTextEquals("Light off"); onNodeWithTag("read-text").performClick(); assertTrue(torch.value, "stays on when switching")
        onNodeWithTag("back").performClick(); waitForIdle(); assertTrue(!torch.value, "leaving switches off")
    }
    @Test fun buttonsSideBySide() = runComposeUiTest { setContent { CompositionLocalProvider(LocalDevice provides Device(pictureSources = listOf("File" to {}))) { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.size(372.dp, 700.dp)) { YAShelfApp(probe()) } } }
        onNodeWithTag("book-x").performClick(); val upperEdge = listOf("cover-change", "lend", "text-photo").map { onNodeWithTag(it).getUnclippedBoundsInRoot().top }.toSet(); assertTrue(upperEdge.size == 1, "one row: $upperEdge")
        onNodeWithTag("cover-change").performClick(); onNodeWithTag("imagesource-File").assertExists(); onNodeWithTag("lend").performClick(); onNodeWithTag("imagesource-File").assertDoesNotExist(); onNodeWithTag("lending-name").assertExists()
        onNodeWithTag("text-photo").performClick(); onNodeWithTag("lending-name").assertDoesNotExist(); onNodeWithTag("textsource-File").assertExists(); onNodeWithTag("text-photo").performClick(); onNodeWithTag("textsource-File").assertDoesNotExist()
    }
    @Test fun cameraSaysWhatHappens() = runComposeUiTest { setContent { CompositionLocalProvider(LocalDevice provides Device(scanner = { _, _ -> })) { YAShelfApp(probe()) } }
        im("new"); onNodeWithTag("camera-what").assertTextEquals("Add books"); onNodeWithTag("new-wish").performClick(); onNodeWithTag("camera-what").assertTextEquals("Put on the wish list"); onNodeWithTag("back").performClick()
        im("in-store"); onNodeWithTag("camera-what").assertTextEquals("Check in store"); onNodeWithTag("back").performClick()
        im("bulk"); onNodeWithTag("bulk-tags-add").performClick(); onNodeWithTag("bulk-value").performTextInput("Regal 3"); onNodeWithTag("bulk-value-add").performClick(); onNodeWithTag("bulk-read-add").performClick(); onNodeWithTag("bulk-next").performClick()
        onNodeWithTag("camera-what").assertTextEquals("Change several · Add tag: Regal 3, Read")
    }
    @Test fun filterSeveralGenres() = runComposeUiTest { setContent { YAShelfApp(Sample(Book("a", title = "A", genres = listOf("Horror", "Crime")), Book("b", title = "B", genres = listOf("Horror")), Book("c", title = "C"))) }
        onNodeWithTag("filter-genre").performClick(); onNodeWithTag("genre-Horror").performClick(); onNodeWithTag("filter-genre").assertTextEquals("Horror"); onNodeWithTag("genre-Crime").performClick(); onNodeWithTag("count").assertTextEquals("1 of 3"); onNodeWithTag("filter-genre").assertTextEquals("2 genres")
        onNodeWithTag("genres-any").performClick(); onNodeWithTag("count").assertTextEquals("2 of 3"); onNodeWithTag("genre-without").performClick(); onNodeWithTag("count").assertTextEquals("1 of 3"); onNodeWithTag("book-c").assertExists()
    }
    @Test fun filterSeveralTags() = runComposeUiTest { setContent { YAShelfApp(Sample(Book("a", title = "A", tags = listOf("x", "y")), Book("b", title = "B", tags = listOf("x")), Book("c", title = "C", tags = listOf("y")), Book("d", title = "D"))) }
        onNodeWithTag("filter-tag").performClick(); onNodeWithTag("tag-x").performClick(); onNodeWithTag("count").assertTextEquals("2 of 4"); onNodeWithTag("filter-tag").assertTextEquals("x"); onNodeWithTag("tags-any").assertDoesNotExist()
        onNodeWithTag("tag-y").performClick(); onNodeWithTag("count").assertTextEquals("1 of 4"); onNodeWithTag("filter-tag").assertTextEquals("2 tags"); onNodeWithTag("tags-any").performClick(); onNodeWithTag("count").assertTextEquals("3 of 4")
        onNodeWithTag("filter-tag").performClick(); onNodeWithTag("tag-x").assertDoesNotExist(); onNodeWithTag("filter-tag").performClick(); onNodeWithTag("tag-x").performClick(); onNodeWithTag("book-c").assertExists(); onNodeWithTag("count").assertTextEquals("2 of 4")
        onNodeWithTag("tag-without").performClick(); onNodeWithTag("count").assertTextEquals("1 of 4"); onNodeWithTag("filter-tag").performClick(); onNodeWithTag("tag-x").performClick(); onNodeWithTag("tags-clear").performClick(); onNodeWithTag("count").assertTextEquals("4")
    }
    /** The last scanned item is at the top and visible, even if the list is longer than the screen. */
    @Test fun scanningSeveralJumpsToTop() = runComposeUiTest { var recognized: (String) -> Unit = {}
        val numbers = (0..11).map { i -> val z = "97830000" + (1000 + i); z + (10 - z.mapIndexed { n, c -> (c - '0') * if (n % 2 == 0) 1 else 3 }.sum() % 10) % 10 }; val q = Sample(*numbers.mapIndexed { i, n -> Book("s$i", isbn = n, title = "T$i") }.toTypedArray())
        setContent { CompositionLocalProvider(LocalDevice provides Device(scanner = { _, e -> recognized = e })) { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.size(372.dp, 700.dp)) { YAShelfApp(q) } } }
        im("bulk"); onNodeWithTag("bulk-read-add").performClick(); onNodeWithTag("bulk-next").performClick()
        numbers.forEachIndexed { i, n -> runOnIdle { repeat(2) { recognized(n) } }; onNodeWithTag("bulk-s$i").assertIsDisplayed() }
        Thread.sleep(2600); runOnIdle { repeat(2) { recognized(numbers[0]) } }; onNodeWithTag("bulk-message").assertTextEquals("Already selected: T0"); onNodeWithTag("bulk-s0").assertIsDisplayed(); onNodeWithTag("bulk-count").assertTextEquals("12 selected")
    }
    @Test fun tickSeveralOnComputer() = runComposeUiTest { val q = probe(); setContent { YAShelfApp(q) }
        onNodeWithTag("search").performTextInput("pohlmann"); im("bulk"); onNodeWithTag("bulk-read-add").performClick(); onNodeWithTag("bulk-next").performClick(); onNodeWithTag("bulk-x").assertDoesNotExist()
        onNodeWithTag("bulk-all").assertTextEquals("Tick all 2").performClick(); onNodeWithTag("bulk-p1").performClick(); onNodeWithTag("bulk-only").performClick(); onNodeWithTag("bulk-p1").assertDoesNotExist(); onNodeWithTag("bulk-p3").assertExists()
        // continue searching here: what is ticked stays, even if it is no longer visible
        onNodeWithTag("search").performTextReplacement("zebra"); onNodeWithTag("bulk-p3").assertDoesNotExist(); onNodeWithTag("bulk-x").performClick(); onNodeWithTag("bulk-count").assertTextEquals("2 selected"); onNodeWithTag("bulk-x").performClick()
        onNodeWithTag("search").performTextClearance(); onNodeWithTag("filter-genre").performClick(); onNodeWithTag("genre-Horror").performClick(); onNodeWithTag("bulk-all").assertTextEquals("Tick all 2"); onNodeWithTag("bulk-count").assertTextEquals("1 selected")
        onNodeWithTag("bulk-apply").performClick(); onNodeWithTag("notice").assertTextEquals("1 changed"); assertEquals(listOf("p3"), q.library.all.filter { it.isRead }.map { it.id })
    }
    @Test fun trash() = runComposeUiTest { val q = probe(); setContent { YAShelfApp(q) }; notIn("trash-open")
        runOnIdle { q.deleteEntry("x") }; im("trash-open"); onNodeWithTag("restore-x").performClick(); assertTrue(q.library.item("x") != null); onNodeWithTag("deleted-x").assertDoesNotExist()
    }
    @Test fun genrePage() = runComposeUiTest {
        setContent { YAShelfApp(probe()) }
        onNodeWithTag("book-x").performClick(); onNodeWithTag("genre-Horror").performClick()
        onNodeWithTag("book-p1").assertExists(); onNodeWithTag("book-p3").assertDoesNotExist()
    }
    @Test fun editing() = runComposeUiTest {
        val q = probe(); setContent { YAShelfApp(q) }
        onNodeWithTag("book-x").performClick(); onNodeWithTag("edit").performClick()
        onNodeWithTag("field-pages").performScrollTo().performTextInput("abc"); onNodeWithTag("save").performClick(); onNodeWithText("Pages: please enter a number.").assertExists()
        onNodeWithTag("field-pages").performTextReplacement("320"); onNodeWithTag("field-rating").performScrollTo().performTextInput("4,5")
        onNodeWithTag("new-genre").performScrollTo().performTextInput("Western"); onNodeWithTag("new-genre-ok").performClick()
        onNodeWithTag("new-genre").performTextInput("horror"); onNodeWithTag("new-genre-ok").performClick()
        onNodeWithTag("new-tag").performScrollTo().performTextInput("Aliens"); onNodeWithTag("new-tag-ok").performClick()
        onNodeWithTag("save").performClick()
        val b = q.library.items.first { it.id == "x" }
        assertTrue(b.pages == 320 && b.rating == 4.5 && b.genres == listOf("Horror", "Western") && b.tags == listOf("Aliens"), "$b"); assertTrue("Western" in q.library.genres)
        assertTrue(q.lastSeen.keys == setOf(Books.PAGES, Field.RATING, Field.GENRES, Field.TAGS), "only changed: ${q.lastSeen.keys}")
        onNodeWithTag("tag-Aliens").assertExists()
    }
    @Test fun discardAsksAndFailureKeepsDraft() = runComposeUiTest {
        val q = probe(); setContent { YAShelfApp(q, Page.Edit("x")) }
        onNodeWithTag("field-title").performScrollTo().performTextReplacement("Y"); onNodeWithTag("back").performClick(); onNodeWithTag("confirm-no").performClick()
        q.broken = true; onNodeWithTag("save").performClick(); onNodeWithTag("message").assertExists(); onNodeWithTag("field-title").assertTextContains("Y")
        onNodeWithTag("back").performClick(); onNodeWithTag("confirm-yes").performClick(); onNodeWithTag("list").assertExists(); onNodeWithText("Zebra").assertExists()
    }
    @Test fun deleteAndNew() = runComposeUiTest {
        val q = probe(); setContent { YAShelfApp(q) }
        onNodeWithTag("book-x").performClick(); onNodeWithTag("edit").performClick(); onNodeWithTag("delete").performScrollTo().performClick(); onNodeWithTag("confirm-yes").performClick()
        onNodeWithTag("count").assertTextEquals("2"); im("new"); onNodeWithTag("isbn").performTextInput("123"); onNodeWithTag("create").performClick()
        waitForIdle(); onNodeWithTag("scan-0").performClick(); onNodeWithText("Neues 123").assertExists()
        repeat(2) { onNodeWithTag("back").performClick() }; onNodeWithTag("count").assertTextEquals("3")
    }
    @Test fun batchScan() = runComposeUiTest {
        val q = probe(); var report: (String) -> Unit = {}; val tones = mutableListOf<Boolean>()
        setContent { CompositionLocalProvider(LocalDevice provides Device(scanner = { _, m -> report = m }, feedback = { tones += it })) { YAShelfApp(q) } }
        im("new")
        runOnIdle { repeat(20) { report("9783551551672") }; repeat(5) { report("4006381333931") }; repeat(9) { report("9783423214124") } }
        onNodeWithTag("scanstatus").assertTextEquals("2 new, 0 already there"); assertTrue(tones == listOf(true, true))
        onNodeWithTag("scan-0").performClick(); onNodeWithText("Neues 9783551551672").assertExists(); onNodeWithTag("back").performClick()
        onNodeWithTag("scanstatus").assertTextEquals("2 new, 0 already there")   // list is still there after opening
    }
    @Test fun scanListingJumpsToNewest() = runComposeUiTest {
        val q = probe(); var report: (String) -> Unit = {}
        setContent { CompositionLocalProvider(LocalDevice provides Device(scanner = { _, m -> report = m })) { YAShelfApp(q, Page.BatchScanner) } }
        fun isbn(n: Int) = "97800000$n".let { a -> (0..9).map { a + it }.first { Isbn.read(it) != null } }
        for (n in 1001..1025) { runOnIdle { repeat(3) { report(isbn(n)) } }; waitForIdle() }
        onNodeWithTag("scanstatus").assertTextEquals("25 new, 0 already there"); onNodeWithTag("scan-24").assertIsDisplayed(); onNodeWithTag("scan-0").assertDoesNotExist()
        onNodeWithTag("scanlist").performScrollToIndex(24); onNodeWithTag("scan-24").assertDoesNotExist()
        runOnIdle { repeat(3) { report(isbn(1030)) } }; waitForIdle(); onNodeWithTag("scan-25").assertIsDisplayed()
    }
    @Test fun withoutGenreAndWithoutTag() = runComposeUiTest {
        setContent { YAShelfApp(probe()) }
        onNodeWithTag("filter-genre").performClick(); onNodeWithTag("genre-without").performClick(); onNodeWithTag("count").assertTextEquals("1 of 3"); onNodeWithTag("book-p3").assertExists()
        onNodeWithTag("filter-genre").performClick(); onNodeWithTag("genres-clear").performClick(); onNodeWithTag("count").assertTextEquals("3"); onNodeWithTag("filter-tag").performClick(); onNodeWithTag("tag-without").performClick(); onNodeWithTag("count").assertTextEquals("3")
    }
    @Test fun blurbFromPhoto() = runComposeUiTest {
        val q = probe(); q.assign("x", mapOf(Field.TEXT_PHOTO to "t.jpg", Field.DESCRIPTION to "Alt"))
        setContent { CompositionLocalProvider(LocalDevice provides Device(ocr = { "Recognized" })) { YAShelfApp(q) } }
        im("check-texts", "Check 1 blurb"); onNodeWithTag("text-recognized").performTextInput("!")
        assertTrue(q.library.items.first { it.id == "x" }.description == "Alt", "only after Use"); onNodeWithTag("text-use").performScrollTo().performClick()
        val b = q.library.items.first { it.id == "x" }; assertTrue("Recognized" in b.description && "!" in b.description && b.textPhoto.isEmpty(), "$b"); onNodeWithTag("text-recognized").assertDoesNotExist()
    }
    @Test fun checkingInShopCreatesNothing() = runComposeUiTest {
        val q = probe(); q.assign("x", mapOf(Books.ISBN to "9783000001017")); var report: (String) -> Unit = {}; val reported = mutableListOf<Boolean>()
        setContent { CompositionLocalProvider(LocalDevice provides Device(scanner = { _, m -> report = m }, feedback = { reported += it })) { YAShelfApp(q) } }
        im("in-store")
        for ((isbn, verdict) in listOf("9783000001017" to "You have this", "9783551551672" to "You have this in another edition", "9783000002021" to "You do not have this yet", "9781000003031" to "You do not have this ISBN")) {
            runOnIdle { repeat(3) { report(isbn) } }; waitForIdle(); onNodeWithTag("verdict-$isbn", useUnmergedTree = true).assertTextEquals(verdict) }
        assertTrue(reported == listOf(false, true, true, true) && q.library.items.size == 3, "$reported, ${q.library.items.size}")
    }
    @Test fun loupeWhileDragging() = runComposeUiTest {
        val photo = YAShelfAppTest::class.java.getResource("/foto.png")!!.readBytes()
        setContent { AppTheme(false) { YAShelfApp(probe(), Page.Cropping("x", photo)) } }; waitForIdle()
        onNodeWithTag("magnifier").assertDoesNotExist(); onNodeWithTag("corner-0").performTouchInput { down(center); moveBy(androidx.compose.ui.geometry.Offset(30f, 30f)); moveBy(androidx.compose.ui.geometry.Offset(5f, 5f)) }
        onNodeWithTag("magnifier").assertIsDisplayed()
        onNodeWithTag("corner-0").performTouchInput { up() }; onNodeWithTag("magnifier").assertDoesNotExist()
    }
    @Test fun replaceCover() = runComposeUiTest {
        val q = probe(); val picture = javaClass.getResourceAsStream("/foto.png")!!.readBytes(); var targetSize = 0 to 0
        setContent { CompositionLocalProvider(LocalDevice provides Device(pictureSources = listOf("File" to { f -> f(Picture(picture)) }), toJpegBytes = { p -> targetSize = p.width to p.height; byteArrayOf(7) })) { YAShelfApp(q, Page.Single("x")) } }
        onNodeWithTag("cover-change").performClick(); onNodeWithTag("imagesource-File").performClick()
        onNodeWithTag("corner-0").performTouchInput { swipe(center, center + androidx.compose.ui.geometry.Offset(40f, 40f)) }
        onNodeWithTag("use").performClick(); waitUntil { q.newPicture != null }
        assertTrue(q.newPicture!!.contentEquals(byteArrayOf(7)) && targetSize.first in 50..100 && targetSize.second in 80..150, "$targetSize"); onNodeWithTag("cover-change").assertExists()
    }
}
