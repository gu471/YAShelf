package de.gu471.yashelf.oberflaeche

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runComposeUiTest
import de.gu471.yashelf.*
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.*

/** Kleinste denkbare Sammlung: nur Name, Barcode und Felder. Zeigt, dass der Kern ohne Bücher auskommt. */
private object Brettspiele : Sammlung("brettspiele", "Brettspiel", "Brettspiele") {
    val EAN = Feld("ean", "EAN", eingabe = false, info = true); val SPIELER = Feld("spieler", "Spieler ab", Art.ZAHL, info = true)
    override val felder = listOf(Feld.TITEL, SPIELER) + listOf(EAN, Feld.HINZUGEFUEGT, Feld.TAGS, Feld.COVER)
    override val nummer = EAN
    override fun nummerLesen(text: String) = text.takeIf { it.length == 13 && it.all(Char::isDigit) && !it.startsWith("97") }
}

@OptIn(ExperimentalTestApi::class)
class AndereSammlungTest {
    private val o = createTempDirectory("sammlung").toFile(); @AfterTest fun weg() { o.deleteRecursively() }
    private fun speicher(s: Sammlung) = Speicher(File(o, "l"), File(o, "p"), "pc").also { it.sammlung = s }
    private fun quelle(s: Sammlung) = SpeicherQuelle(speicher(s), File(o, "c"), heute = { "2026-12-31" })

    @Test fun buecherUndSpieleImSelbenSpeicherGetrennt() = runBlocking {
        val spiele = quelle(Brettspiele); val e = spiele.anlegen("4002051693602"); assertEquals("brettspiele-4002051693602", e.id); assertTrue("von Hand" in e.meldung, e.meldung)
        assertNull(spiele.anlegen("9783551551672").id, "ISBN gehört zu den Büchern"); spiele.setzen(e.id!!, mapOf(Feld.TITEL to "Inselspiel", Brettspiele.SPIELER to "3")); spiele.genreAnlegen("Strategie")
        assertEquals("Inselspiel", quelle(Brettspiele).bestand.eintraege.single().titel)
        val buecher = quelle(SAMMLUNGEN.first()); assertTrue(buecher.bestand.eintraege.isEmpty()); assertFalse("Strategie" in buecher.bestand.genres)
    }
    /** Umschalten wirkt sofort auf alles und gilt auch nach einem Neustart. */
    @Test fun spracheWaehlen() = runComposeUiTest { val q = quelle(SAMMLUNGEN.first())
        try { setContent { Thema { YAShelfApp(q) } }; fun auf() { onNodeWithTag("menue").performClick(); onNodeWithTag("sprache").performScrollTo().performClick() }
            onNodeWithTag("netz-verstanden").let { if (q.netzHinweisOffen) { q.netzHinweisGelesen(); waitForIdle() } }; onNodeWithText("Noch keine Bücher.").assertExists(); auf(); onNodeWithTag("sprache-en").assertTextEquals("English").performClick(); waitForIdle()
            onNodeWithText("No books yet.").assertExists(); assertEquals("en", quelle(SAMMLUNGEN.first()).sprache); auf(); onNodeWithTag("sprache-de").assertTextEquals("Deutsch").performClick(); waitForIdle(); onNodeWithText("Noch keine Bücher.").assertExists()
            auf(); onNodeWithTag("sprache-geraet").performClick(); waitForIdle(); assertNull(quelle(SAMMLUNGEN.first()).sprache)
        } finally { Sprache.waehlen("de") } }
    @Test fun oberflaecheOhneBuchwissen() = runComposeUiTest {
        val q = quelle(Brettspiele); var melden: (String) -> Unit = {}
        setContent { CompositionLocalProvider(LocalGeraet provides Geraet(scanner = { _, m -> melden = m })) { YAShelfApp(q) } }
        onNodeWithText("Noch keine Brettspiele.").assertExists(); onNodeWithTag("filter-genre").assertDoesNotExist(); onNodeWithTag("filter-gelesen").assertDoesNotExist()
        onNodeWithTag("leer-neu").performClick(); runOnIdle { repeat(3) { melden("4002051693602") } }; waitForIdle(); onNodeWithTag("scanstand").assertTextEquals("1 neu, 0 schon vorhanden")
        onNodeWithTag("scan-0").performClick(); onNodeWithTag("bearbeiten").performClick(); onNodeWithTag("feld-seiten").assertDoesNotExist()
        onNodeWithTag("feld-titel").performTextInput("Inselspiel"); onNodeWithTag("feld-spieler").performTextInput("x"); onNodeWithTag("speichern").performClick(); onNodeWithText("Spieler ab: bitte eine Zahl.").assertExists()
        onNodeWithTag("feld-spieler").performTextReplacement("3"); onNodeWithTag("speichern").performClick(); onNodeWithText("Spieler ab").assertExists()
        assertEquals("3", q.bestand.eintraege.single()[Brettspiele.SPIELER])
    }
}
