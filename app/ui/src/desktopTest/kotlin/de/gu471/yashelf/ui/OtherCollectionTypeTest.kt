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
private object BoardGames : CollectionType("brettspiele", "Brettspiel", "Brettspiele") {
    val EAN = Field("ean", "EAN", input = false, info = true); val PLAYERS = Field("spieler", "Spieler ab", Kind.NUMERIC, info = true)
    override val fields = listOf(Field.TITLE, PLAYERS) + listOf(EAN, Field.ADDED, Field.TAGS, Field.COVER)
    override val number = EAN
    override fun parseNumber(text: String) = text.takeIf { it.length == 13 && it.all(Char::isDigit) && !it.startsWith("97") }
}

@OptIn(ExperimentalTestApi::class)
class OtherCollectionTypeTest {
    private val o = createTempDirectory("sammlung").toFile(); @AfterTest fun removed() { o.deleteRecursively() }
    private fun store(s: CollectionType) = Store(File(o, "l"), File(o, "p"), "pc").also { it.collection = s }
    private fun source(s: CollectionType) = StoreSource(store(s), File(o, "c"), today = { "2026-12-31" })

    @Test fun booksAndGamesSeparateInSameStorage() = runBlocking {
        val games = source(BoardGames); val e = games.createEntry("4002051693602"); assertEquals("brettspiele-4002051693602", e.id); assertTrue("von Hand" in e.statusMessage, e.statusMessage)
        assertNull(games.createEntry("9783551551672").id, "ISBN gehört zu den Büchern"); games.assign(e.id!!, mapOf(Field.TITLE to "Inselspiel", BoardGames.PLAYERS to "3")); games.createGenre("Strategie")
        assertEquals("Inselspiel", source(BoardGames).library.items.single().title)
        val books = source(COLLECTIONS.first()); assertTrue(books.library.items.isEmpty()); assertFalse("Strategie" in books.library.genres)
    }
    /** Switching takes effect on everything immediately and still applies after a restart. */
    @Test fun chooseLanguage() = runComposeUiTest { val q = source(COLLECTIONS.first())
        try { setContent { AppTheme { YAShelfApp(q) } }; fun expanded() { onNodeWithTag("menue").performClick(); onNodeWithTag("sprache").performScrollTo().performClick() }
            onNodeWithTag("netz-verstanden").let { if (q.networkNoticeOpen) { q.networkNoticeSeen(); waitForIdle() } }; onNodeWithText("Noch keine Bücher.").assertExists(); expanded(); onNodeWithTag("sprache-en").assertTextEquals("English").performClick(); waitForIdle()
            onNodeWithText("No books yet.").assertExists(); assertEquals("en", source(COLLECTIONS.first()).language); expanded(); onNodeWithTag("sprache-de").assertTextEquals("Deutsch").performClick(); waitForIdle(); onNodeWithText("Noch keine Bücher.").assertExists()
            expanded(); onNodeWithTag("sprache-geraet").performClick(); waitForIdle(); assertNull(source(COLLECTIONS.first()).language)
        } finally { Language.choose("de") } }
    @Test fun uiWithoutBookKnowledge() = runComposeUiTest {
        val q = source(BoardGames); var report: (String) -> Unit = {}
        setContent { CompositionLocalProvider(LocalDevice provides Device(scanner = { _, m -> report = m })) { YAShelfApp(q) } }
        onNodeWithText("Noch keine Brettspiele.").assertExists(); onNodeWithTag("filter-genre").assertDoesNotExist(); onNodeWithTag("filter-gelesen").assertDoesNotExist()
        onNodeWithTag("leer-neu").performClick(); runOnIdle { repeat(3) { report("4002051693602") } }; waitForIdle(); onNodeWithTag("scanstand").assertTextEquals("1 neu, 0 schon vorhanden")
        onNodeWithTag("scan-0").performClick(); onNodeWithTag("bearbeiten").performClick(); onNodeWithTag("feld-seiten").assertDoesNotExist()
        onNodeWithTag("feld-titel").performTextInput("Inselspiel"); onNodeWithTag("feld-spieler").performTextInput("x"); onNodeWithTag("speichern").performClick(); onNodeWithText("Spieler ab: bitte eine Zahl.").assertExists()
        onNodeWithTag("feld-spieler").performTextReplacement("3"); onNodeWithTag("speichern").performClick(); onNodeWithText("Spieler ab").assertExists()
        assertEquals("3", q.library.items.single()[BoardGames.PLAYERS])
    }
}
