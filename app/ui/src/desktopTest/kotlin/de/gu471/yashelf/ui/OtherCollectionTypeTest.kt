package de.gu471.yashelf.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runComposeUiTest
import de.gu471.yashelf.*
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.*

/** Smallest conceivable collection: only name, barcode and fields. Shows that the core manages without books. */
private object BoardGames : CollectionType("boardgames", "Board game", "Board games") {
    val EAN = Field("ean", "EAN", input = false, info = true); val PLAYERS = Field("players", "Players from", Kind.NUMERIC, info = true)
    override val fields = listOf(Field.TITLE, PLAYERS) + listOf(EAN, Field.ADDED, Field.TAGS, Field.COVER)
    override val number = EAN
    override fun parseNumber(text: String) = text.takeIf { it.length == 13 && it.all(Char::isDigit) && !it.startsWith("97") }
}

@OptIn(ExperimentalTestApi::class)
class OtherCollectionTypeTest {
    private val o = createTempDirectory("collection").toFile(); @AfterTest fun removed() { o.deleteRecursively() }
    private fun store(s: CollectionType) = Store(File(o, "l"), File(o, "p"), "pc").also { it.collection = s }
    private fun source(s: CollectionType) = StoreSource(store(s), File(o, "c"), today = { "2026-12-31" })

    @Test fun booksAndGamesSeparateInSameStorage() = runBlocking {
        val games = source(BoardGames); val e = games.createEntry("4002051693602"); assertEquals("boardgames-4002051693602", e.id); assertTrue("by hand" in e.statusMessage, e.statusMessage)
        assertNull(games.createEntry("9783551551672").id, "ISBN belongs to the books"); games.assign(e.id!!, mapOf(Field.TITLE to "Inselspiel", BoardGames.PLAYERS to "3")); games.createGenre("Strategie")
        assertEquals("Inselspiel", source(BoardGames).library.items.single().title)
        val books = source(COLLECTIONS.first()); assertTrue(books.library.items.isEmpty()); assertFalse("Strategie" in books.library.genres)
    }
    /** Switching takes effect on everything immediately and still applies after a restart. */
    @Test fun chooseLanguage() = runComposeUiTest { val q = source(COLLECTIONS.first())
        try { setContent { AppTheme { YAShelfApp(q) } }; fun expanded() { onNodeWithTag("menu").performClick(); onNodeWithTag("language").performScrollTo().performClick() }
            onNodeWithTag("net-notice-gotit").let { if (q.networkNoticeOpen) { q.networkNoticeSeen(); waitForIdle() } }; onNodeWithText("No books yet.").assertExists(); expanded(); onNodeWithTag("language-de").assertTextEquals("Deutsch").performClick(); waitForIdle()
            onNodeWithText("Noch keine Bücher.").assertExists(); assertEquals("de", source(COLLECTIONS.first()).language); expanded(); onNodeWithTag("language-en").assertTextEquals("English").performClick(); waitForIdle(); onNodeWithText("No books yet.").assertExists()
            expanded(); onNodeWithTag("language-device").performClick(); waitForIdle(); assertNull(source(COLLECTIONS.first()).language)
        } finally { Language.choose("en") } }
    @Test fun uiWithoutBookKnowledge() = runComposeUiTest {
        val q = source(BoardGames); var report: (String) -> Unit = {}
        setContent { CompositionLocalProvider(LocalDevice provides Device(scanner = { _, m -> report = m })) { YAShelfApp(q) } }
        onNodeWithText("No board games yet.").assertExists(); onNodeWithTag("filter-genre").assertDoesNotExist(); onNodeWithTag("filter-read").assertDoesNotExist()
        onNodeWithTag("empty-new").performClick(); runOnIdle { repeat(3) { report("4002051693602") } }; waitForIdle(); onNodeWithTag("scanstatus").assertTextEquals("1 new, 0 already there")
        onNodeWithTag("scan-0").performClick(); onNodeWithTag("edit").performClick(); onNodeWithTag("field-pages").assertDoesNotExist()
        onNodeWithTag("field-title").performTextInput("Inselspiel"); onNodeWithTag("field-players").performTextInput("x"); onNodeWithTag("save").performClick(); onNodeWithText("Players from: please enter a number.").assertExists()
        onNodeWithTag("field-players").performTextReplacement("3"); onNodeWithTag("save").performClick(); onNodeWithText("Players from").assertExists()
        assertEquals("3", q.library.items.single()[BoardGames.PLAYERS])
    }
}
