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
        private val l = b.flatMap { x -> x.fieldValues.map { Change(x.id, it.key.secretKey, it.value, 1, "test", ++nr) } }.toMutableList()
        override var library by mutableStateOf(Library.output(l)); override val statusMessage: String? = null
        var broken = false; override var networkNoticeOpen by mutableStateOf(false); override fun networkNoticeSeen() { networkNoticeOpen = false }
        private fun adding(id: String, w: Map<String, String>): String? {
            if (broken) return "Platte voll"
            w.forEach { l += Change(id, it.key, it.value, 2, "test", ++nr) }; library = Library.output(l); return null
        }
        override fun assign(id: String, fieldValues: Map<Field, String>) = adding(id, fieldValues.mapKeys { it.key.secretKey }).also { lastSeen = fieldValues }
        var lastSeen: Map<Field, String> = emptyMap()
        override fun createGenre(name: String) = adding(GENRE_LIST, mapOf(name to "ja"))
        override fun deleteEntry(id: String) = adding(id, mapOf(DELETED to "ja"))
        var newPicture: ByteArray? = null; override suspend fun setCover(id: String, picture: ByteArray?): String? { newPicture = picture; return null }
        override suspend fun setTextPhoto(id: String, picture: ByteArray): String? = adding(id, mapOf("textfoto" to "t.jpg"))
        override suspend fun lookUp(number: String) = when (number) { "9783551551672" -> Book("", title = "Abgrund", authors = listOf("Philine Pohlmann")); "9783000002021" -> Book("", title = "Fremdes"); else -> null }
        override var lastOne by mutableStateOf<LastBatch?>(null); var pendingReverts = emptyList<Revert>(); override fun reverts() = pendingReverts; override suspend fun revert(): String? { lastOne = null; return null }; override fun restore(id: String) = adding(id, mapOf(DELETED to ""))
        override suspend fun install(plan: Importplan, kind: String): String? { if (broken) return "Platte voll"; lastOne = LastBatch(kind, todayDate, plan.new.size, plan.changes.size); plan.genreList.forEach { (g, present) -> adding(GENRE_LIST, mapOf(g to if (present) "ja" else "")) }; plan.new.forEach { e -> adding(e.id, e.fieldValues.mapKeys { it.key.secretKey }) }; plan.changes.forEach { (e, w) -> assign(e.id, w) }; return null }
        override val todayDate = "2027-01-01"; override fun reload() {}
        override suspend fun picture(file: String): ByteArray? = if (file == "t.jpg") ByteArray(9) else null
        override suspend fun createEntry(number: String, wish: Boolean): Source.ActionResult { adding("n$number", mapOf("titel" to "Neues $number", "isbn" to number, "wunsch" to if (wish) "ja" else "")); return Source.ActionResult("Angelegt", "n$number") }
        override suspend fun enrich(ids: List<String>, progressCallback: (Int, Int) -> Unit): Source.ActionResult { wantedIds = ids; return Source.ActionResult("${ids.size} geprüft") }
        var reply = DataSource.Editions(emptyList()); var asked = ""; override suspend fun editions(title: String, person: String) = reply.also { asked = "$title|$person" }
        override suspend fun createWithoutNumber(item: Item, anyway: Boolean): Source.ActionResult { if (!anyway && library.items.any { it.title == item.title }) return Source.ActionResult("Schon vorhanden", "x", true)
            adding("o${item.title}", item.fieldValues.mapKeys { it.key.secretKey }); return Source.ActionResult("Angelegt", "o${item.title}") }
        override suspend fun backfillNumber(id: String, number: String): Source.ActionResult { library.items.firstOrNull { it.isbn == number }?.let { return Source.ActionResult("Vergeben", it.id, true) }
            val b = library.items.first { it.id == id }; kotlinx.coroutines.delay(50); adding("isbn-$number", b.fieldValues.mapKeys { it.key.secretKey } + ("isbn" to number)); deleteEntry(id); kotlinx.coroutines.delay(50); return Source.ActionResult("", "isbn-$number") }   // Pauses: the page is gone in between, the process has to survive that
        override fun mergeItems(keep: String, removed: String): String? { merged = keep to removed; return if (broken) "Platte voll" else deleteEntry(removed) }; var merged: Pair<String, String>? = null
        var wantedIds: List<String> = emptyList()
    }
    /** Open the menu and tap an item or just look at it. */
    private fun ComposeUiTest.im(point: String, text: String? = null, typing: Boolean = true) { onNodeWithTag("menue").performClick(); val n = onNodeWithTag(point); if (text != null) n.assertTextEquals(text); if (typing) n.performScrollTo().performClick() else clickBeside() }
    private fun ComposeUiTest.notIn(point: String) { onNodeWithTag("menue").performClick(); onNodeWithTag("meine").assertExists(); onNodeWithTag(point).assertDoesNotExist(); clickBeside() }
    private fun ComposeUiTest.clickBeside() = onNodeWithTag("menue-daneben").performTouchInput { click(androidx.compose.ui.geometry.Offset(right - 5, 300f)) }
    private fun probe() = Sample(Book("p1", title = "Abgrund", series = "Parabel", volume = "1", authors = listOf("P. Pohlmann"), genres = listOf("Horror")),
        Book("p3", title = "Ebbe", series = "Parabel", volume = "3", authors = listOf("P. Pohlmann")), Book("x", title = "Zebra", authors = listOf("A. Adam"), genres = listOf("Horror")))

    @Test fun aboutWithLicenses() = runComposeUiTest { setContent { YAShelfApp(probe()) }
        im("ueber"); onNodeWithTag("version").assertTextEquals("Version $VERSION"); assertTrue(Regex("""\d+\.\d+\.\d+""").matches(VERSION))
        onNodeWithTag("teil-Skia").performScrollTo().performClick(); onNodeWithText("Google Inc", substring = true).assertExists()
        COMPONENTS.forEach { assertTrue(licenseText(it.file).length > 800, it.name) } }

    @Test fun searchFilterSort() = runComposeUiTest {
        setContent { YAShelfApp(probe()) }
        onNodeWithTag("anzahl").assertTextEquals("3")
        onNodeWithTag("suche").performTextInput("pohlmann"); onNodeWithTag("anzahl").assertTextEquals("2 von 3"); onNodeWithTag("buch-x").assertDoesNotExist()
        onNodeWithTag("suche").performTextClearance()
        onNodeWithTag("filter-genre").performClick(); onNodeWithTag("genre-Horror").performClick(); onNodeWithTag("anzahl").assertTextEquals("2 von 3")
        onNodeWithTag("genres-aufheben").performClick(); onNodeWithTag("anzahl").assertTextEquals("3")
        fun upperEdge(t: String) = onNodeWithTag(t).getUnclippedBoundsInRoot().top
        assertTrue(upperEdge("buch-p1") < upperEdge("buch-x"), "beim Start nach Titel"); assertTrue(onNodeWithTag("reihe-p1", useUnmergedTree = true).getUnclippedBoundsInRoot().top > upperEdge("buch-p1"))
        onNodeWithTag("sortieren").performClick(); onNodeWithTag("sort-TITEL").performClick()
        assertTrue(upperEdge("buch-x") < upperEdge("buch-p1"), "Titel absteigend")
    }
    @Test fun seriesAndRead() = runComposeUiTest {
        val q = probe(); setContent { YAShelfApp(q) }
        onNodeWithTag("buch-p1").performClick(); onNodeWithTag("band-davor").assertDoesNotExist()
        onNodeWithTag("reihe").performClick(); onNodeWithTag("gruppeninfo").assertTextEquals("2 Bücher, 0 gelesen · fehlt: Band 2")
        onNodeWithTag("zurueck").performClick(); onNodeWithTag("band-danach").performClick(); onNodeWithTag("band-davor").assertExists()
        onNodeWithTag("gelesen").performClick(); assertTrue(q.library.items.first { it.id == "p3" }.isRead)
        q.broken = true; onNodeWithTag("gelesen").performClick(); onNodeWithTag("meldung").assertTextEquals("Nicht gespeichert: Platte voll")
        repeat(2) { onNodeWithTag("zurueck").performClick() }; onNodeWithTag("liste").assertExists()
    }
    @Test fun networkNotice() = runComposeUiTest { val q = probe().apply { networkNoticeOpen = true }; setContent { YAShelfApp(q) }
        onNodeWithTag("netzhinweis").assertExists(); onNodeWithTag("netzhinweis-weg").performClick(); onNodeWithTag("netzhinweis").assertDoesNotExist(); onNodeWithTag("liste").assertExists() }
    @Test fun whatIsMissing() = runComposeUiTest {
        val q = probe(); q.assign("x", mapOf(Books.ISBN to "9783000001017", Field.SEARCHED to "2026-12-30")); q.assign("p3", mapOf(Books.ISBN to "9783551551672"))
        setContent { YAShelfApp(q) }; im("was-fehlt", "Was fehlt: 3")
        fun text(t: String) = onNodeWithTag(t, useUnmergedTree = true)
        text("luecken-p3").assertTextEquals("Fehlt: Cover, Klappentext, Genres"); text("stand-p3").assertTextEquals("Noch nicht gesucht")
        text("stand-x").assertTextEquals("Am 30.12.2026 gesucht, im Netz nicht gefunden"); text("stand-p1").assertTextEquals("Ohne ISBN, bitte von Hand ergänzen")
        onNodeWithTag("nur-genres").assertTextEquals("Genres: 1").performClick(); onNodeWithTag("fehlt-x").assertDoesNotExist(); onNodeWithTag("nur-genres").performClick()
        onNodeWithTag("offene-suchen").assertTextEquals("1 im Netz suchen").performClick(); waitForIdle(); assertTrue(q.wantedIds == listOf("p3")); onNodeWithTag("erneut-suchen").performClick(); waitForIdle(); assertTrue(q.wantedIds == listOf("x"))
        onNodeWithTag("fehlt-x").performClick(); onNodeWithTag("bearbeiten").assertExists(); onNodeWithTag("zurueck").performClick(); onNodeWithTag("fehltliste").assertExists()
    }
    @Test fun searchOtherEdition() = runComposeUiTest {
        val q = probe(); q.assign("n", mapOf(Books.ISBN to "9783000001017")); setContent { YAShelfApp(q) }
        onNodeWithTag("buch-x").performClick(); onNodeWithTag("ausgabe-suchen").assertDoesNotExist(); onNodeWithTag("zurueck").performClick()   // Title and author are there
        onNodeWithTag("buch-n").performClick(); onNodeWithTag("ausgabe-suchen").performScrollTo().performClick()
        onNodeWithTag("ausgabe-los").performClick(); waitForIdle(); assertTrue(q.asked == "", "ohne Titel keine Suche")
        onNodeWithTag("ausgabe-titel").performTextInput("Ebbe"); onNodeWithTag("ausgabe-person").performTextInput("Pohlmann"); onNodeWithTag("ausgabe-los").performClick(); waitForIdle()
        assertTrue(q.asked == "Ebbe|Pohlmann"); onNodeWithTag("ausgabe-stand").assertTextContains("Nichts gefunden", substring = true)
        q.reply = DataSource.Editions(emptyList(), "aus"); onNodeWithTag("ausgabe-los").performClick(); waitForIdle(); onNodeWithTag("ausgabe-stand").assertTextEquals("Keine Verbindung (aus).")
        q.reply = DataSource.Editions(listOf(Book("treffer-0", isbn = "9783551551672", title = "Ebbe", authors = listOf("P. Pohlmann"), series = "Parabel", volume = "3", pages = 99, publisher = "Haus")))
        onNodeWithTag("ausgabe-los").performClick(); waitForIdle(); q.broken = true; onNodeWithTag("ausgabe-treffer-0").performClick(); onNodeWithTag("meldung").assertExists(); q.broken = false
        onNodeWithTag("ausgabe-treffer-0").performClick(); onNodeWithTag("bearbeiten").assertExists(); onNodeWithTag("ausgabe-suchen").assertDoesNotExist()
        val b = q.library.items.first { it.id == "n" }; assertTrue(b.title == "Ebbe" && b.volume == "3" && b.isbn == "9783000001017" && b.pages == null && b.publisher.isEmpty(), "$b")
    }
    @Test fun createWithoutIsbn() = runComposeUiTest {
        val q = probe(); var report: (List<String>) -> Unit = {}
        setContent { CompositionLocalProvider(LocalDevice provides Device(textCamera = { _, m -> report = m })) { YAShelfApp(q) } }
        im("neu"); onNodeWithTag("ohne-nummer").performClick(); onNodeWithTag("ohne-anlegen").assertDoesNotExist()
        onNodeWithTag("ohne-kamera").performClick(); runOnIdle { repeat(2) { report(listOf("Eva Adam", "Die Probe")) } }; waitForIdle()
        onNodeWithTag("zeile-0").assertTextEquals("Die Probe").performClick(); onNodeWithTag("fuer-person").performClick(); onNodeWithTag("zeile-1").performClick(); onNodeWithTag("ohne-kamera").performClick()
        q.reply = DataSource.Editions(listOf(Book("treffer-0", isbn = "9783551551672", title = "Die Probe", authors = listOf("Eva Adam"), publisher = "Haus", pages = 99), Book("treffer-1", title = "Die Probe", authors = listOf("Eva Adam"), publisher = "Anders")))
        onNodeWithTag("ausgabe-los").performClick(); waitForIdle(); assertTrue(q.asked == "Die Probe|Eva Adam", q.asked); onNodeWithTag("ausgabe-treffer-1").assertExists()
        onNodeWithTag("ausgabe-treffer-0").performClick(); onNodeWithTag("nimm-genau").performClick(); waitForIdle(); onNodeWithTag("bearbeiten").assertExists()
        val b = q.library.items.first { it.id == "oDie Probe" }; assertTrue(b.publisher == "Haus" && b.pages == 99 && b.isbn.isEmpty(), "$b"); onNodeWithTag("zurueck").performClick()
        onNodeWithTag("ohne-nummer").performClick(); onNodeWithTag("ausgabe-titel").performTextInput("Zebra"); onNodeWithTag("ohne-anlegen").performClick(); waitForIdle(); onNodeWithTag("ohne-stand").assertTextEquals("Schon vorhanden")
        onNodeWithTag("ohne-trotzdem").performClick(); waitForIdle(); assertTrue(q.library.items.any { it.id == "oZebra" }); onNodeWithTag("bearbeiten").assertExists()
    }
    @Test fun scanPrintedIsbn() = runComposeUiTest {
        val q = probe(); var text: (List<String>) -> Unit = {}
        setContent { CompositionLocalProvider(LocalDevice provides Device(scanner = { _, _ -> }, textCamera = { _, m -> text = m })) { YAShelfApp(q) } }
        im("neu"); onNodeWithTag("lesen-text").performClick(); waitForIdle(); runOnIdle { repeat(3) { text(listOf("Haus Verlag", "ISBN 3-551-55167-7")) } }
        onNodeWithTag("scanstand").assertTextEquals("1 neu, 0 schon vorhanden"); waitForIdle(); assertTrue(q.library.items.any { it.isbn == "9783551551672" })
    }
    @Test fun backfillIsbnAndMerge() = runComposeUiTest {
        val q = probe(); var report: (String) -> Unit = {}; q.assign("m", mapOf(Field.TITLE to "Ebbe", Books.ISBN to "9783000001017"))
        setContent { CompositionLocalProvider(LocalDevice provides Device(scanner = { _, m -> report = m })) { YAShelfApp(q) } }
        onNodeWithTag("buch-x").performClick(); onNodeWithTag("doppelt").assertDoesNotExist(); onNodeWithTag("nummer-nachtragen").performScrollTo().performClick(); onNodeWithTag("nummer-kamera").performScrollTo().performClick()
        runOnIdle { report("4006381333931"); report("9783000001017") }; waitForIdle(); onNodeWithTag("nummer-feld").assertTextContains("9783000001017"); onNodeWithTag("nummer-speichern").performScrollTo().performClick(); waitForIdle()
        onNodeWithTag("nummer-fehler").assertTextEquals("Vergeben"); onNodeWithTag("doppelt").assertExists()   // same number, different title: merging is offered
        onNodeWithTag("nummer-feld").performTextReplacement("9783551551672"); onNodeWithTag("doppelt").assertDoesNotExist(); onNodeWithTag("nummer-speichern").performScrollTo().performClick(); waitForIdle()
        waitUntil { q.wantedIds == listOf("isbn-9783551551672") }; onNodeWithText("Zebra").assertExists(); onNodeWithTag("nummer-nachtragen").assertDoesNotExist(); onNodeWithTag("zurueck").performClick(); onNodeWithTag("liste").assertExists()
        onNodeWithTag("buch-p3").performClick(); onNodeWithTag("zusammenfuehren").performScrollTo().performClick(); onNodeWithTag("zusammen-nein").performClick(); assertTrue(q.merged == null)
        q.broken = true; onNodeWithTag("zusammenfuehren").performClick(); onNodeWithTag("zusammen-ja").performScrollTo().performClick(); onNodeWithTag("nummer-fehler").assertExists(); q.broken = false
        onNodeWithTag("zusammen-ja").performScrollTo().performClick(); waitForIdle(); assertTrue(q.merged == ("m" to "p3"), "${q.merged}"); onNodeWithTag("doppelt").assertDoesNotExist(); onNodeWithTag("bearbeiten").assertExists()
    }
    @Test fun wishlist() = runComposeUiTest {
        val q = probe(); var report: (String) -> Unit = {}; q.assign("w", mapOf(Field.TITLE to "Traum", Books.ISBN to "9783000001017", Field.WISH to "ja", Field.SERIES to "Parabel", Field.BAND to "4"))
        setContent { CompositionLocalProvider(LocalDevice provides Device(scanner = { _, m -> report = m })) { YAShelfApp(q) } }
        onNodeWithTag("anzahl").assertTextEquals("3"); onNodeWithTag("buch-w").assertDoesNotExist(); im("was-fehlt", "Was fehlt: 3", false)
        im("wunschliste", "Wunschliste: 1"); onNodeWithTag("anzahl").assertTextEquals("1"); onNodeWithTag("buch-x").assertDoesNotExist()
        // new from within the wishlist is a wish
        im("neu"); onNodeWithTag("lesen-tippen").performClick(); onNodeWithTag("isbn").performTextInput("77"); onNodeWithTag("anlegen").performClick(); waitForIdle(); onNodeWithTag("zurueck").performClick(); onNodeWithTag("anzahl").assertTextEquals("2")
        // Series: wishes don't count as a volume, missing ones can be noted
        im("meine"); onNodeWithTag("buch-p1").performClick(); onNodeWithTag("reihe").performClick(); onNodeWithTag("gruppeninfo").assertTextEquals("2 Bücher, 0 gelesen · fehlt: Band 2"); onNodeWithTag("reihenwunsch-w").assertExists()
        q.reply = DataSource.Editions(listOf(Book("treffer-0", isbn = "9783000002021", title = "Fern", series = "Andere", volume = "2"), Book("treffer-1", title = "Flut", authors = listOf("P. Pohlmann"), series = "Parabel-Serie", volume = "2")))
        onNodeWithTag("vormerken-2").performClick(); waitForIdle(); assertTrue(q.asked == "Parabel|P. Pohlmann", q.asked); assertTrue(onNodeWithTag("ausgabe-treffer-1").getUnclippedBoundsInRoot().top < onNodeWithTag("ausgabe-treffer-0").getUnclippedBoundsInRoot().top, "gesuchter Band oben")
        onNodeWithTag("ausgabe-treffer-1").performClick(); onNodeWithTag("nimm-wunsch").performClick(); waitForIdle(); onNodeWithTag("wunsch").assertExists(); assertTrue(q.library.wishes.any { it.title == "Flut" }); repeat(3) { onNodeWithTag("zurueck").performClick() }
        // Scanning moves nothing
        im("neu"); runOnIdle { repeat(3) { report("9783000001017") } }; onNodeWithText("Steht auf deiner Wunschliste").assertExists(); assertTrue(q.library.item("w")!!.wish); onNodeWithTag("zurueck").performClick()
        im("im-laden"); runOnIdle { repeat(3) { report("9783000001017") }; repeat(3) { report("9783000002021") } }; waitForIdle(); onNodeWithTag("urteil-9783000001017", useUnmergedTree = true).assertTextEquals("Steht auf deiner Wunschliste")
        onNodeWithTag("laden-wunsch-9783000002021").performClick(); waitForIdle(); assertTrue(q.library.wishes.any { it.isbn == "9783000002021" }); onNodeWithTag("urteil-9783000002021", useUnmergedTree = true).assertTextEquals("Steht auf deiner Wunschliste")
        onNodeWithTag("laden-erhalten-9783000001017").performClick(); assertTrue(q.library.items.any { it.id == "w" }); onNodeWithTag("urteil-9783000001017", useUnmergedTree = true).assertTextEquals("Hast du schon"); onNodeWithTag("zurueck").performClick()
        // and back via "Edit"
        onNodeWithTag("buch-w").performClick(); onNodeWithTag("wunsch").assertDoesNotExist(); onNodeWithTag("bearbeiten").performClick(); onNodeWithTag("ist-wunsch").performClick(); onNodeWithTag("speichern").performClick(); onNodeWithTag("erhalten").performClick(); onNodeWithTag("wunsch").assertDoesNotExist()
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
        im("wlan"); onNodeWithTag("koppeln").performClick(); runOnIdle { w.report("9783000001017") }; onNodeWithTag("wlan-meldung").assertTextEquals("Das ist kein Code von YAShelf."); assertTrue(w.running == 0)
        runOnIdle { w.report("CODE") }; onNodeWithTag("wlan-wartet").assertExists(); onNodeWithTag("wlan-adresse").assertTextContains("192.168.1.5", substring = true); runOnIdle { assertTrue(w.running == 1 && w.input() == "CODE"); w.reply.complete("pc") }
        waitForIdle(); onNodeWithTag("wlan-meldung").assertTextEquals("Verbunden mit pc."); onNodeWithText("Gekoppelt mit pc").assertExists(); onNodeWithTag("wlan-wartet").assertDoesNotExist()
        onNodeWithTag("aufheben").performClick(); onNodeWithTag("aufheben-nein").performClick(); onNodeWithTag("kopplung").assertExists(); onNodeWithTag("aufheben").performClick(); onNodeWithTag("aufheben-ja").performClick(); onNodeWithTag("kopplung").assertDoesNotExist()
    }
    @Test fun wifiPairOnComputer() = runComposeUiTest {
        val w = WifiFake(false); setContent { CompositionLocalProvider(LocalDevice provides Device(wifi = w)) { YAShelfApp(probe()) } }
        im("wlan"); onNodeWithTag("koppeln").performClick(); waitForIdle(); assertTrue(w.running == 1); onNodeWithTag("wlan-eingabe").performScrollTo().performTextInput("10.0.0.7"); runOnIdle { assertTrue(w.input() == "10.0.0.7") }
        onNodeWithTag("zurueck").performClick(); waitForIdle(); assertTrue(w.running == 0, "Verlassen bricht ab"); im("wlan"); onNodeWithTag("koppeln").performClick(); waitForIdle(); runOnIdle { w.reply.complete(null) }; waitForIdle(); onNodeWithTag("wlan-meldung").assertTextContains("Kein Handy", substring = true)
    }
    @Test fun lend() = runComposeUiTest {
        val q = probe(); var report: (String) -> Unit = {}; q.assign("p3", mapOf(Field.LENT_TO to "Ben", Field.LENT_ON to "2026-12-24", Books.ISBN to "9783000001017")); q.assign("w", mapOf(Field.TITLE to "Traum", Field.WISH to "ja"))
        setContent { CompositionLocalProvider(LocalDevice provides Device(scanner = { _, m -> report = m })) { YAShelfApp(q) } }
        im("verliehen", "Verliehen: 1", false); onNodeWithTag("verliehen-p3", useUnmergedTree = true).assertTextEquals("verliehen an Ben")
        onNodeWithTag("buch-x").performClick(); onNodeWithTag("verleihen").performClick(); onNodeWithTag("verleih-tag").assertTextContains("01.01.2027"); onNodeWithTag("verleih-speichern").performClick(); onNodeWithTag("verleih-fehler").assertExists()
        onNodeWithTag("verleih-an-Ben").performClick(); onNodeWithTag("verleih-name").assertTextContains("Ben"); onNodeWithTag("verleih-name").performTextReplacement(" Anna "); onNodeWithTag("verleih-tag").performTextReplacement("31.11.2026"); onNodeWithTag("verleih-speichern").performClick()
        onNodeWithTag("verleih-fehler").assertTextEquals("Bitte ein Datum wie 01.01.2027 eintragen."); onNodeWithTag("verleih-tag").performTextReplacement("30.11.2026"); q.broken = true; onNodeWithTag("verleih-speichern").performClick(); onNodeWithTag("verleih-name").assertTextContains(" Anna "); q.broken = false
        onNodeWithTag("verleih-speichern").performClick(); onNodeWithTag("verliehen-an").assertTextEquals("Verliehen an Anna seit 30.11.2026"); onNodeWithTag("verleih-name").assertDoesNotExist()
        onNodeWithTag("verleih-aendern").performClick(); onNodeWithTag("verleih-speichern").performClick(); onNodeWithTag("verleih-name").assertDoesNotExist(); onNodeWithTag("zurueck").performClick()
        // Overview: longest lent out first, afterwards as before again
        fun upperEdge(t: String) = onNodeWithTag(t).getUnclippedBoundsInRoot().top
        im("verliehen", "Verliehen: 2"); onNodeWithTag("anzahl").assertTextEquals("2"); onNodeWithTag("buch-p1").assertDoesNotExist(); assertTrue(upperEdge("buch-x") < upperEdge("buch-p3"))
        im("wunschliste"); onNodeWithTag("anzahl").assertTextEquals("1"); onNodeWithTag("buch-w").performClick(); onNodeWithTag("verleihen").assertDoesNotExist(); onNodeWithTag("zurueck").performClick(); im("meine"); onNodeWithTag("anzahl").assertTextEquals("3"); im("verliehen")
        for (i in listOf("x", "p3")) { onNodeWithTag("buch-$i").performClick(); onNodeWithTag("zurueckbekommen").performClick(); onNodeWithTag("verleihen").assertExists(); onNodeWithTag("zurueck").performClick() }
        im("verliehen", "Verliehen: 0", false); im("meine"); notIn("verliehen"); onNodeWithTag("anzahl").assertTextEquals("3"); assertTrue(upperEdge("buch-p1") < upperEdge("buch-x"), "wieder nach Titel")
        q.assign("p3", mapOf(Field.LENT_TO to "Ben")); im("im-laden"); runOnIdle { repeat(3) { report("9783000001017") } }; waitForIdle(); onNodeWithTag("urteil-9783000001017", useUnmergedTree = true).assertTextEquals("Hast du schon, verliehen an Ben")
    }
    /** Narrow like a phone: only bar, search and filter at the top, everything else in the menu. */
    @Test fun onMenu() = runComposeUiTest { var keyPress: (() -> Unit)? = null
        setContent { CompositionLocalProvider(LocalDevice provides Device(scanner = { _, _ -> }, backHandler = { z -> DisposableEffect(z) { keyPress = z; onDispose { keyPress = null } } })) { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.size(372.dp, 700.dp)) { YAShelfApp(probe()) } } }
        fun upperEdge(x: String) = onNodeWithTag(x).getUnclippedBoundsInRoot().top
        val inside = listOf("meine", "wunschliste", "neu", "im-laden", "was-fehlt", "viele", "ordnen")
        for (x in inside) onNodeWithTag(x).assertDoesNotExist(); assertTrue(upperEdge("sortieren") == upperEdge("filter-tag"), "eine Zeile"); onNodeWithTag("ansicht").assertDoesNotExist()
        onNodeWithTag("menue").performClick(); for (x in inside) onNodeWithTag(x).assertExists(); onNodeWithTag("verliehen").assertDoesNotExist(); onNodeWithTag("menue-daneben").performTouchInput { click(androidx.compose.ui.geometry.Offset(right - 5, 300f)) }; onNodeWithTag("neu").assertDoesNotExist()
        onNodeWithTag("menue").performClick(); runOnIdle { keyPress!!() }; onNodeWithTag("neu").assertDoesNotExist(); runOnIdle { assertTrue(keyPress == null, "sonst käme man nicht mehr aus der App") }
        im("wunschliste"); onNodeWithTag("neu").assertDoesNotExist(); onNodeWithTag("ansicht").assertTextEquals(" · Wunschliste"); im("neu"); onNodeWithTag("lesen-tippen").assertExists(); onNodeWithTag("zurueck").performClick(); onNodeWithTag("neu").assertDoesNotExist()
    }
    @Test fun emptyShowsStart() = runComposeUiTest { setContent { YAShelfApp(Sample()) }; onNodeWithTag("leer-neu").performClick(); onNodeWithTag("isbn").assertExists() }
    @Test fun csvExport() = runComposeUiTest {
        var received: Pair<String, ByteArray>? = null; var finished: (Result<String>) -> Unit = {}; setContent { CompositionLocalProvider(LocalDevice provides Device(deposit = { n, i, f -> received = n to i; finished = f })) { YAShelfApp(probe()) } }
        im("csv"); assertTrue(received!!.first == "yashelf-buecher-2027-01-01.csv"); assertTrue(received!!.second.decodeToString().split("\r\n").size == 5, "Kopf, drei Bücher, Ende"); onNodeWithTag("hinweis").assertDoesNotExist()
        runOnIdle { finished(Result.success("x.csv")) }; onNodeWithTag("hinweis").assertTextEquals("Gespeichert: x.csv, 3 Einträge"); im("csv"); runOnIdle { finished(Result.failure(IllegalStateException("Platte voll"))) }; onNodeWithTag("meldung").assertTextEquals("Nicht gespeichert: Platte voll")
    }
    @Test fun csvImport() = runComposeUiTest { val q = probe()
        var finished: (Result<Pair<String, ByteArray>>) -> Unit = {}; setContent { CompositionLocalProvider(LocalDevice provides Device(openAction = { finished = it })) { YAShelfApp(q) } }
        im("csv-import"); runOnIdle { finished(Result.success("t.xlsx" to "PK".encodeToByteArray())) }; onNodeWithTag("meldung").assertTextContains("als CSV speichern", substring = true)
        im("csv-import"); runOnIdle { finished(Result.success("t.csv" to "Titel;Autor;Haus;Seiten\nEbbe;P. Pohlmann;V;99\nFlut;Eva Adam;W;10\n".encodeToByteArray())) }
        onNodeWithTag("csv-stand").assertTextEquals("1 neu\n1 mit Änderungen\n0 unverändert"); assertEquals(3, q.library.all.size, "noch nichts gespeichert")
        onNodeWithTag("spalte-2").performScrollTo().performClick(); onNodeWithTag("ziel-verlag").performScrollTo().performClick(); onNodeWithTag("spalte-2").assertTextEquals("→ Verlag")
        q.broken = true; onNodeWithTag("csv-uebernehmen").performClick(); onNodeWithTag("meldung").assertTextEquals("Nicht gespeichert: Platte voll"); onNodeWithTag("csv-stand").assertExists(); q.broken = false
        onNodeWithTag("csv-uebernehmen").performClick(); onNodeWithTag("hinweis").assertTextEquals("Importiert: 1 neu, 1 geändert"); assertEquals("V", q.library.item("p3")!!.publisher); assertEquals("W", q.library.all.single { it.title == "Flut" }.publisher)
    }
    @Test fun csvCompare() = runComposeUiTest { val q = probe(); q.assign("x", mapOf(Books.PUBLISHER to "Alt", Field.LENT_TO to "Ben", Field.LENT_ON to "2026-12-01"))
        setContent { CompositionLocalProvider(LocalDevice provides Device(openAction = { it(Result.success("t.csv" to "Titel;Autor;Verlag;Seiten;Verliehen an;Verliehen am\nZebra;A. Adam;Neu;99;Eva;2026-12-31\nFlut;Eva Adam;;;;\nDüne;Eva Adam;;;;\n".encodeToByteArray())) })) { YAShelfApp(q) } }
        im("csv-import"); onNodeWithTag("app-x-verlag").assertDoesNotExist()   // Fill gaps: what already exists is not up for choice
        onNodeWithTag("csv-gilt").performClick(); onNodeWithTag("app-x-verlag").assert(hasAnyDescendant(hasText("Alt")) or hasText("Alt", substring = true)); onNodeWithTag("app-x-seiten").assert(hasText("leer", substring = true))
        onNodeWithTag("app-x-verlag").performScrollTo().performClick(); onNodeWithTag("app-x-verliehenam").performScrollTo().performClick(); onNodeWithTag("csv-stand").assertTextEquals("2 neu\n1 mit Änderungen\n0 unverändert\n3 verworfen")
        val flood = CsvImport.makePlan(CsvImport.table("Titel;Autor\nFlut;Eva Adam"), listOf(Field.TITLE, Books.AUTHORS), q.library, false, "2027-01-01").new.single().id; onNodeWithTag("neu-$flood").performScrollTo().performClick()
        onNodeWithTag("csv-uebernehmen").performClick(); onNodeWithTag("hinweis").assertTextEquals("Importiert: 1 neu, 1 geändert"); val x = q.library.item("x")!!
        assertEquals(listOf("Alt", "99", "Ben", "2026-12-01"), listOf(x.publisher, x[Books.PAGES], x.lentTo, x.lentOn)); assertEquals(listOf("Düne"), q.library.all.map { it.title }.filter { it in listOf("Düne", "Flut") })
    }
    @Test fun csvDiscardAll() = runComposeUiTest { val q = probe()
        setContent { CompositionLocalProvider(LocalDevice provides Device(openAction = { it(Result.success("t.csv" to "Titel;Autor;Verlag;Seiten\nZebra;A. Adam;Neu;99\n".encodeToByteArray())) })) { YAShelfApp(q) } }
        im("csv-import"); onNodeWithTag("verwerfen-x").performScrollTo().performClick(); onNodeWithTag("csv-uebernehmen").assertDoesNotExist()
        onNodeWithTag("aenderungen-alle").performScrollTo().performClick(); onNodeWithTag("csv-uebernehmen").assertExists()
        val longSide = "Wort ".repeat(40); val (a, b) = compareText(longSide + "eins", longSide + "zwei"); assertTrue(a.startsWith("… ") && a.endsWith("eins") && a.length < 50 && b.endsWith("zwei")); assertEquals("a" to "b", compareText("a", "b"))
    }
    @Test fun scanSeveral() = runComposeUiTest { var recognized: (String) -> Unit = {}
        val q = Sample(Book("a", isbn = "9783000000010", title = "A"), Book("b", isbn = "9783000000027", title = "B", tags = listOf("Regal 3"), isRead = true), Book("w", isbn = "9783000000034", title = "W").including(Field.WISH, "ja"), Book("o", title = "Ohne"))
        setContent { CompositionLocalProvider(LocalDevice provides Device(scanner = { _, e -> recognized = e })) { YAShelfApp(q) } }
        fun scan(nr: String) = runOnIdle { repeat(2) { recognized(nr) } }
        im("viele"); onNodeWithTag("viele-tags-dazu").performClick(); onNodeWithTag("viele-wert").performTextInput("regal 3"); onNodeWithTag("viele-wert-dazu").performClick()
        onNodeWithTag("viele-gelesen-weg").performClick(); onNodeWithTag("viele-gelesen-dazu").performClick(); onNodeWithTag("viele-tags-dazu").performClick(); onNodeWithTag("viele-wert").performTextInput("Eilig"); onNodeWithTag("viele-weiter").performClick()
        onNodeWithTag("viele-was").assertTextEquals("Tag dazu: Regal 3, Gelesen, Tag dazu: Eilig ✎").performClick(); onNodeWithTag("viele-ohne-tags-Eilig").performClick(); onNodeWithTag("viele-weiter").performClick()
        onNodeWithTag("viele-was").assertTextEquals("Tag dazu: Regal 3, Gelesen ✎")   // the existing spelling applies
        scan("9783000000034"); onNodeWithTag("viele-meldung").assertTextEquals("Steht auf deiner Wunschliste: W"); scan("9783551551672"); onNodeWithTag("viele-meldung").assertTextEquals("Nicht in der App: 9783551551672"); onNodeWithTag("viele-anwenden").assertDoesNotExist()
        scan("9783000000010"); onNodeWithTag("viele-meldung").assertTextEquals("Dazu: A"); scan("9783000000027"); onNodeWithTag("viele-anzahl").assertTextEquals("2 ausgewählt, bei 1 ist es schon so")
        onNodeWithTag("zurueck").performClick(); im("viele"); onNodeWithTag("viele-a").assertExists()   // what was scanned stays
        onNodeWithTag("viele-ankreuzen").performClick(); onNodeWithTag("viele-o").performClick(); onNodeWithTag("viele-anwenden").assertTextEquals("Auf 2 anwenden").performClick()
        onNodeWithTag("hinweis").assertTextEquals("2 geändert"); assertEquals(listOf("A", "B", "Ohne"), q.library.all.filter { "Regal 3" in it.tags && it.isRead }.map { it.title }.sorted())
        onNodeWithTag("zurueck-anbieten").performClick(); onNodeWithTag("letzte").assertTextEquals("0 neu, 2 geändert"); onNodeWithTag("rueckgaengig").performClick(); assertTrue(q.lastOne != null, "erst nach Rückfrage"); onNodeWithTag("rueckgaengig-ja").performClick(); onNodeWithTag("hinweis").assertTextEquals("Zurückgenommen."); onNodeWithTag("letzte").assertDoesNotExist()
    }
    @Test fun scanWish() = runComposeUiTest { val q = probe(); var report: (String) -> Unit = {}
        setContent { CompositionLocalProvider(LocalDevice provides Device(scanner = { _, m -> report = m })) { YAShelfApp(q) } }; im("neu"); onNodeWithTag("isbn").assertDoesNotExist(); onNodeWithTag("neu-wunsch").performClick()
        runOnIdle { repeat(3) { report("9783551551672") } }; waitForIdle(); onNodeWithText("Neu auf der Wunschliste").assertExists(); assertTrue(q.library.item("n9783551551672")!!.wish)
        // back to "I have it" and type it in: the same list, but in the owned items
        onNodeWithTag("neu-da").performClick(); onNodeWithTag("lesen-tippen").performClick(); onNodeWithTag("isbn").performTextInput("978-3-00-000202-1"); onNodeWithTag("anlegen").performClick(); waitForIdle()
        assertTrue(!q.library.item("n9783000002021")!!.wish); onNodeWithTag("scanstand").assertTextEquals("2 neu, 0 schon vorhanden"); onNodeWithTag("isbn").performTextInput("9783000002021"); onNodeWithTag("anlegen").performClick(); waitForIdle()
        onNodeWithTag("scanstand").assertTextEquals("2 neu, 1 schon vorhanden")
    }
    @Test fun manageTagsAndGenres() = runComposeUiTest { val q = Sample(Book("a", title = "A", tags = listOf("x", "y"), genres = listOf("Horror")), Book("b", title = "B", tags = listOf("x")), Book("w", title = "W", tags = listOf("x")).including(Field.WISH, "ja")); setContent { YAShelfApp(q) }
        onNodeWithTag("filter-tag").performClick(); onNodeWithTag("tag-x").performClick(); im("ordnen"); onNodeWithTag("dran-x", useUnmergedTree = true).assertTextEquals("3 Bücher"); onNodeWithTag("dran-y", useUnmergedTree = true).assertTextEquals("1 Buch")
        // renaming to an existing name merges them, with a notice
        onNodeWithTag("ordnen-y").performClick(); onNodeWithTag("ordnen-umbenennen").assertDoesNotExist(); onNodeWithTag("ordnen-name").performTextReplacement("X"); onNodeWithTag("ordnen-hinweis").assertExists(); onNodeWithTag("ordnen-umbenennen").assertTextEquals("Zusammenlegen").performClick(); waitForIdle()
        assertTrue(q.library.item("a")!!.tags == listOf("x"), "${q.library.item("a")!!.tags}"); onNodeWithTag("ordnen-y").assertDoesNotExist()
        onNodeWithTag("ordnen-x").performClick(); onNodeWithTag("ordnen-loeschen").performClick(); onNodeWithTag("ordnen-hinweis").assertTextEquals("Achtung, noch benutzt (3 Bücher): „A“, „B“, „W“ (Wunsch)"); onNodeWithTag("ordnen-loeschen-nein").performClick(); assertTrue(q.library.item("b")!!.tags == listOf("x"))
        onNodeWithTag("ordnen-loeschen").performClick(); onNodeWithTag("ordnen-loeschen-ja").performClick(); waitForIdle(); assertTrue(q.library.all.all { it.tags.isEmpty() })
        // genre without books and one with
        onNodeWithTag("ordnen-genres").performClick(); onNodeWithTag("dran-Krimi", useUnmergedTree = true).assertTextEquals("nicht benutzt"); onNodeWithTag("ordnen-liste").performScrollToNode(hasTestTag("ordnen-Horror")); onNodeWithTag("ordnen-Horror").performClick(); onNodeWithTag("ordnen-name").performTextReplacement("Grusel"); onNodeWithTag("ordnen-umbenennen").performClick(); waitForIdle()
        assertTrue(q.library.item("a")!!.genres == listOf("Grusel") && "Horror" !in q.library.genres && "Grusel" in q.library.genres)
        onNodeWithTag("zurueck").performClick(); onNodeWithTag("filter-tag").assertTextEquals("Tag"); onNodeWithTag("anzahl").assertTextEquals("2")
    }
    @Test fun trashShowsWhatChanged() = runComposeUiTest { val q = Sample(Book("a", title = "A")); q.lastOne = LastBatch("viele", "2027-01-01", 1, 7)
        q.pendingReverts = listOf(Revert("a", "tags", "x", "x\ny", false), Revert("a", "gelesen", "", "ja", true), Revert("n", DELETED, "", "", false), Revert(GENRE_LIST, "Horror", "ja", "", false)) + (1..6).map { Revert("z$it", "verlag", "", "V", false) }
        setContent { YAShelfApp(q) }; im("papierkorb-oeffnen"); val l = onNodeWithTag("papierkorb"); onNodeWithTag("war-a-tags").assertTextEquals("Tags: + y"); onNodeWithTag("war-a-gelesen").assertTextEquals("Gelesen: Nein → Ja"); onNodeWithText("Seitdem noch einmal geändert, bleibt so.").assertExists()
        onNodeWithTag("war-genres").assertTextEquals("Liste der Genres: − Horror"); l.performScrollToNode(hasTestTag("war-alle")); onNodeWithTag("war-z6").assertDoesNotExist(); onNodeWithTag("war-alle").assertTextEquals("Alle 8 zeigen").performClick(); l.performScrollToNode(hasTestTag("war-z6"))
    }
    @Test fun torchWhileScanning() = runComposeUiTest { val torch = mutableStateOf(false); setContent { CompositionLocalProvider(LocalDevice provides Device(scanner = { _, _ -> }, textCamera = { _, _ -> }, torch = torch)) { YAShelfApp(probe()) } }
        im("neu"); onNodeWithTag("kamera-licht").assertTextEquals("Licht an").performClick(); assertTrue(torch.value); onNodeWithTag("kamera-licht").assertTextEquals("Licht aus"); onNodeWithTag("lesen-text").performClick(); assertTrue(torch.value, "bleibt beim Umschalten an")
        onNodeWithTag("zurueck").performClick(); waitForIdle(); assertTrue(!torch.value, "Verlassen schaltet aus")
    }
    @Test fun buttonsSideBySide() = runComposeUiTest { setContent { CompositionLocalProvider(LocalDevice provides Device(pictureSources = listOf("Datei" to {}))) { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.size(372.dp, 700.dp)) { YAShelfApp(probe()) } } }
        onNodeWithTag("buch-x").performClick(); val upperEdge = listOf("cover-aendern", "verleihen", "text-foto").map { onNodeWithTag(it).getUnclippedBoundsInRoot().top }.toSet(); assertTrue(upperEdge.size == 1, "eine Zeile: $upperEdge")
        onNodeWithTag("cover-aendern").performClick(); onNodeWithTag("bildweg-Datei").assertExists(); onNodeWithTag("verleihen").performClick(); onNodeWithTag("bildweg-Datei").assertDoesNotExist(); onNodeWithTag("verleih-name").assertExists()
        onNodeWithTag("text-foto").performClick(); onNodeWithTag("verleih-name").assertDoesNotExist(); onNodeWithTag("textweg-Datei").assertExists(); onNodeWithTag("text-foto").performClick(); onNodeWithTag("textweg-Datei").assertDoesNotExist()
    }
    @Test fun cameraSaysWhatHappens() = runComposeUiTest { setContent { CompositionLocalProvider(LocalDevice provides Device(scanner = { _, _ -> })) { YAShelfApp(probe()) } }
        im("neu"); onNodeWithTag("kamera-was").assertTextEquals("Bücher aufnehmen"); onNodeWithTag("neu-wunsch").performClick(); onNodeWithTag("kamera-was").assertTextEquals("Auf die Wunschliste setzen"); onNodeWithTag("zurueck").performClick()
        im("im-laden"); onNodeWithTag("kamera-was").assertTextEquals("Im Laden prüfen"); onNodeWithTag("zurueck").performClick()
        im("viele"); onNodeWithTag("viele-tags-dazu").performClick(); onNodeWithTag("viele-wert").performTextInput("Regal 3"); onNodeWithTag("viele-wert-dazu").performClick(); onNodeWithTag("viele-gelesen-dazu").performClick(); onNodeWithTag("viele-weiter").performClick()
        onNodeWithTag("kamera-was").assertTextEquals("Mehrere ändern · Tag dazu: Regal 3, Gelesen")
    }
    @Test fun filterSeveralGenres() = runComposeUiTest { setContent { YAShelfApp(Sample(Book("a", title = "A", genres = listOf("Horror", "Krimi")), Book("b", title = "B", genres = listOf("Horror")), Book("c", title = "C"))) }
        onNodeWithTag("filter-genre").performClick(); onNodeWithTag("genre-Horror").performClick(); onNodeWithTag("filter-genre").assertTextEquals("Horror"); onNodeWithTag("genre-Krimi").performClick(); onNodeWithTag("anzahl").assertTextEquals("1 von 3"); onNodeWithTag("filter-genre").assertTextEquals("2 Genres")
        onNodeWithTag("genres-eines").performClick(); onNodeWithTag("anzahl").assertTextEquals("2 von 3"); onNodeWithTag("genre-ohne").performClick(); onNodeWithTag("anzahl").assertTextEquals("1 von 3"); onNodeWithTag("buch-c").assertExists()
    }
    @Test fun filterSeveralTags() = runComposeUiTest { setContent { YAShelfApp(Sample(Book("a", title = "A", tags = listOf("x", "y")), Book("b", title = "B", tags = listOf("x")), Book("c", title = "C", tags = listOf("y")), Book("d", title = "D"))) }
        onNodeWithTag("filter-tag").performClick(); onNodeWithTag("tag-x").performClick(); onNodeWithTag("anzahl").assertTextEquals("2 von 4"); onNodeWithTag("filter-tag").assertTextEquals("x"); onNodeWithTag("tags-eines").assertDoesNotExist()
        onNodeWithTag("tag-y").performClick(); onNodeWithTag("anzahl").assertTextEquals("1 von 4"); onNodeWithTag("filter-tag").assertTextEquals("2 Tags"); onNodeWithTag("tags-eines").performClick(); onNodeWithTag("anzahl").assertTextEquals("3 von 4")
        onNodeWithTag("filter-tag").performClick(); onNodeWithTag("tag-x").assertDoesNotExist(); onNodeWithTag("filter-tag").performClick(); onNodeWithTag("tag-x").performClick(); onNodeWithTag("buch-c").assertExists(); onNodeWithTag("anzahl").assertTextEquals("2 von 4")
        onNodeWithTag("tag-ohne").performClick(); onNodeWithTag("anzahl").assertTextEquals("1 von 4"); onNodeWithTag("filter-tag").performClick(); onNodeWithTag("tag-x").performClick(); onNodeWithTag("tags-aufheben").performClick(); onNodeWithTag("anzahl").assertTextEquals("4")
    }
    /** The last scanned item is at the top and visible, even if the list is longer than the screen. */
    @Test fun scanningSeveralJumpsToTop() = runComposeUiTest { var recognized: (String) -> Unit = {}
        val numbers = (0..11).map { i -> val z = "97830000" + (1000 + i); z + (10 - z.mapIndexed { n, c -> (c - '0') * if (n % 2 == 0) 1 else 3 }.sum() % 10) % 10 }; val q = Sample(*numbers.mapIndexed { i, n -> Book("s$i", isbn = n, title = "T$i") }.toTypedArray())
        setContent { CompositionLocalProvider(LocalDevice provides Device(scanner = { _, e -> recognized = e })) { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.size(372.dp, 700.dp)) { YAShelfApp(q) } } }
        im("viele"); onNodeWithTag("viele-gelesen-dazu").performClick(); onNodeWithTag("viele-weiter").performClick()
        numbers.forEachIndexed { i, n -> runOnIdle { repeat(2) { recognized(n) } }; onNodeWithTag("viele-s$i").assertIsDisplayed() }
        Thread.sleep(2600); runOnIdle { repeat(2) { recognized(numbers[0]) } }; onNodeWithTag("viele-meldung").assertTextEquals("Schon ausgewählt: T0"); onNodeWithTag("viele-s0").assertIsDisplayed(); onNodeWithTag("viele-anzahl").assertTextEquals("12 ausgewählt")
    }
    @Test fun tickSeveralOnComputer() = runComposeUiTest { val q = probe(); setContent { YAShelfApp(q) }
        onNodeWithTag("suche").performTextInput("pohlmann"); im("viele"); onNodeWithTag("viele-gelesen-dazu").performClick(); onNodeWithTag("viele-weiter").performClick(); onNodeWithTag("viele-x").assertDoesNotExist()
        onNodeWithTag("viele-alle").assertTextEquals("Alle 2 ankreuzen").performClick(); onNodeWithTag("viele-p1").performClick(); onNodeWithTag("viele-nur").performClick(); onNodeWithTag("viele-p1").assertDoesNotExist(); onNodeWithTag("viele-p3").assertExists()
        // continue searching here: what is ticked stays, even if it is no longer visible
        onNodeWithTag("suche").performTextReplacement("zebra"); onNodeWithTag("viele-p3").assertDoesNotExist(); onNodeWithTag("viele-x").performClick(); onNodeWithTag("viele-anzahl").assertTextEquals("2 ausgewählt"); onNodeWithTag("viele-x").performClick()
        onNodeWithTag("suche").performTextClearance(); onNodeWithTag("filter-genre").performClick(); onNodeWithTag("genre-Horror").performClick(); onNodeWithTag("viele-alle").assertTextEquals("Alle 2 ankreuzen"); onNodeWithTag("viele-anzahl").assertTextEquals("1 ausgewählt")
        onNodeWithTag("viele-anwenden").performClick(); onNodeWithTag("hinweis").assertTextEquals("1 geändert"); assertEquals(listOf("p3"), q.library.all.filter { it.isRead }.map { it.id })
    }
    @Test fun trash() = runComposeUiTest { val q = probe(); setContent { YAShelfApp(q) }; notIn("papierkorb-oeffnen")
        runOnIdle { q.deleteEntry("x") }; im("papierkorb-oeffnen"); onNodeWithTag("holen-x").performClick(); assertTrue(q.library.item("x") != null); onNodeWithTag("geloescht-x").assertDoesNotExist()
    }
    @Test fun genrePage() = runComposeUiTest {
        setContent { YAShelfApp(probe()) }
        onNodeWithTag("buch-x").performClick(); onNodeWithTag("genre-Horror").performClick()
        onNodeWithTag("buch-p1").assertExists(); onNodeWithTag("buch-p3").assertDoesNotExist()
    }
    @Test fun editing() = runComposeUiTest {
        val q = probe(); setContent { YAShelfApp(q) }
        onNodeWithTag("buch-x").performClick(); onNodeWithTag("bearbeiten").performClick()
        onNodeWithTag("feld-seiten").performScrollTo().performTextInput("abc"); onNodeWithTag("speichern").performClick(); onNodeWithText("Seiten: bitte eine Zahl.").assertExists()
        onNodeWithTag("feld-seiten").performTextReplacement("320"); onNodeWithTag("feld-bewertung").performScrollTo().performTextInput("4,5")
        onNodeWithTag("neu-genre").performScrollTo().performTextInput("Western"); onNodeWithTag("neu-genre-ok").performClick()
        onNodeWithTag("neu-genre").performTextInput("horror"); onNodeWithTag("neu-genre-ok").performClick()
        onNodeWithTag("neu-tag").performScrollTo().performTextInput("Aliens"); onNodeWithTag("neu-tag-ok").performClick()
        onNodeWithTag("speichern").performClick()
        val b = q.library.items.first { it.id == "x" }
        assertTrue(b.pages == 320 && b.rating == 4.5 && b.genres == listOf("Horror", "Western") && b.tags == listOf("Aliens"), "$b"); assertTrue("Western" in q.library.genres)
        assertTrue(q.lastSeen.keys == setOf(Books.PAGES, Field.RATING, Field.GENRES, Field.TAGS), "nur Geändertes: ${q.lastSeen.keys}")
        onNodeWithTag("tag-Aliens").assertExists()
    }
    @Test fun discardAsksAndFailureKeepsDraft() = runComposeUiTest {
        val q = probe(); setContent { YAShelfApp(q, Page.Edit("x")) }
        onNodeWithTag("feld-titel").performScrollTo().performTextReplacement("Y"); onNodeWithTag("zurueck").performClick(); onNodeWithTag("frage-nein").performClick()
        q.broken = true; onNodeWithTag("speichern").performClick(); onNodeWithTag("meldung").assertExists(); onNodeWithTag("feld-titel").assertTextContains("Y")
        onNodeWithTag("zurueck").performClick(); onNodeWithTag("frage-ja").performClick(); onNodeWithTag("liste").assertExists(); onNodeWithText("Zebra").assertExists()
    }
    @Test fun deleteAndNew() = runComposeUiTest {
        val q = probe(); setContent { YAShelfApp(q) }
        onNodeWithTag("buch-x").performClick(); onNodeWithTag("bearbeiten").performClick(); onNodeWithTag("loeschen").performScrollTo().performClick(); onNodeWithTag("frage-ja").performClick()
        onNodeWithTag("anzahl").assertTextEquals("2"); im("neu"); onNodeWithTag("isbn").performTextInput("123"); onNodeWithTag("anlegen").performClick()
        waitForIdle(); onNodeWithTag("scan-0").performClick(); onNodeWithText("Neues 123").assertExists()
        repeat(2) { onNodeWithTag("zurueck").performClick() }; onNodeWithTag("anzahl").assertTextEquals("3")
    }
    @Test fun batchScan() = runComposeUiTest {
        val q = probe(); var report: (String) -> Unit = {}; val tones = mutableListOf<Boolean>()
        setContent { CompositionLocalProvider(LocalDevice provides Device(scanner = { _, m -> report = m }, feedback = { tones += it })) { YAShelfApp(q) } }
        im("neu")
        runOnIdle { repeat(20) { report("9783551551672") }; repeat(5) { report("4006381333931") }; repeat(9) { report("9783423214124") } }
        onNodeWithTag("scanstand").assertTextEquals("2 neu, 0 schon vorhanden"); assertTrue(tones == listOf(true, true))
        onNodeWithTag("scan-0").performClick(); onNodeWithText("Neues 9783551551672").assertExists(); onNodeWithTag("zurueck").performClick()
        onNodeWithTag("scanstand").assertTextEquals("2 neu, 0 schon vorhanden")   // list is still there after opening
    }
    @Test fun scanListingJumpsToNewest() = runComposeUiTest {
        val q = probe(); var report: (String) -> Unit = {}
        setContent { CompositionLocalProvider(LocalDevice provides Device(scanner = { _, m -> report = m })) { YAShelfApp(q, Page.BatchScanner) } }
        fun isbn(n: Int) = "97800000$n".let { a -> (0..9).map { a + it }.first { Isbn.read(it) != null } }
        for (n in 1001..1025) { runOnIdle { repeat(3) { report(isbn(n)) } }; waitForIdle() }
        onNodeWithTag("scanstand").assertTextEquals("25 neu, 0 schon vorhanden"); onNodeWithTag("scan-24").assertIsDisplayed(); onNodeWithTag("scan-0").assertDoesNotExist()
        onNodeWithTag("scanliste").performScrollToIndex(24); onNodeWithTag("scan-24").assertDoesNotExist()
        runOnIdle { repeat(3) { report(isbn(1030)) } }; waitForIdle(); onNodeWithTag("scan-25").assertIsDisplayed()
    }
    @Test fun withoutGenreAndWithoutTag() = runComposeUiTest {
        setContent { YAShelfApp(probe()) }
        onNodeWithTag("filter-genre").performClick(); onNodeWithTag("genre-ohne").performClick(); onNodeWithTag("anzahl").assertTextEquals("1 von 3"); onNodeWithTag("buch-p3").assertExists()
        onNodeWithTag("filter-genre").performClick(); onNodeWithTag("genres-aufheben").performClick(); onNodeWithTag("anzahl").assertTextEquals("3"); onNodeWithTag("filter-tag").performClick(); onNodeWithTag("tag-ohne").performClick(); onNodeWithTag("anzahl").assertTextEquals("3")
    }
    @Test fun blurbFromPhoto() = runComposeUiTest {
        val q = probe(); q.assign("x", mapOf(Field.TEXT_PHOTO to "t.jpg", Field.DESCRIPTION to "Alt"))
        setContent { CompositionLocalProvider(LocalDevice provides Device(ocr = { "Erkannt" })) { YAShelfApp(q) } }
        im("texte-pruefen", "1 Klappentext prüfen"); onNodeWithTag("text-erkannt").performTextInput("!")
        assertTrue(q.library.items.first { it.id == "x" }.description == "Alt", "erst mit Übernehmen"); onNodeWithTag("text-uebernehmen").performScrollTo().performClick()
        val b = q.library.items.first { it.id == "x" }; assertTrue("Erkannt" in b.description && "!" in b.description && b.textPhoto.isEmpty(), "$b"); onNodeWithTag("text-erkannt").assertDoesNotExist()
    }
    @Test fun checkingInShopCreatesNothing() = runComposeUiTest {
        val q = probe(); q.assign("x", mapOf(Books.ISBN to "9783000001017")); var report: (String) -> Unit = {}; val reported = mutableListOf<Boolean>()
        setContent { CompositionLocalProvider(LocalDevice provides Device(scanner = { _, m -> report = m }, feedback = { reported += it })) { YAShelfApp(q) } }
        im("im-laden")
        for ((isbn, verdict) in listOf("9783000001017" to "Hast du schon", "9783551551672" to "Hast du schon, andere Ausgabe", "9783000002021" to "Hast du noch nicht", "9781000003031" to "Diese ISBN hast du nicht")) {
            runOnIdle { repeat(3) { report(isbn) } }; waitForIdle(); onNodeWithTag("urteil-$isbn", useUnmergedTree = true).assertTextEquals(verdict) }
        assertTrue(reported == listOf(false, true, true, true) && q.library.items.size == 3, "$reported, ${q.library.items.size}")
    }
    @Test fun loupeWhileDragging() = runComposeUiTest {
        val photo = YAShelfAppTest::class.java.getResource("/foto.png")!!.readBytes()
        setContent { AppTheme(false) { YAShelfApp(probe(), Page.Cropping("x", photo)) } }; waitForIdle()
        onNodeWithTag("lupe").assertDoesNotExist(); onNodeWithTag("ecke-0").performTouchInput { down(center); moveBy(androidx.compose.ui.geometry.Offset(30f, 30f)); moveBy(androidx.compose.ui.geometry.Offset(5f, 5f)) }
        onNodeWithTag("lupe").assertIsDisplayed()
        onNodeWithTag("ecke-0").performTouchInput { up() }; onNodeWithTag("lupe").assertDoesNotExist()
    }
    @Test fun replaceCover() = runComposeUiTest {
        val q = probe(); val picture = javaClass.getResourceAsStream("/foto.png")!!.readBytes(); var targetSize = 0 to 0
        setContent { CompositionLocalProvider(LocalDevice provides Device(pictureSources = listOf("Datei" to { f -> f(Picture(picture)) }), toJpegBytes = { p -> targetSize = p.width to p.height; byteArrayOf(7) })) { YAShelfApp(q, Page.Single("x")) } }
        onNodeWithTag("cover-aendern").performClick(); onNodeWithTag("bildweg-Datei").performClick()
        onNodeWithTag("ecke-0").performTouchInput { swipe(center, center + androidx.compose.ui.geometry.Offset(40f, 40f)) }
        onNodeWithTag("uebernehmen").performClick(); waitUntil { q.newPicture != null }
        assertTrue(q.newPicture!!.contentEquals(byteArrayOf(7)) && targetSize.first in 50..100 && targetSize.second in 80..150, "$targetSize"); onNodeWithTag("cover-aendern").assertExists()
    }
}
