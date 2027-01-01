package de.gu471.yashelf.oberflaeche

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlin.test.*

@OptIn(ExperimentalTestApi::class)
class ErststartTest {
    private class Ort(override val fest: Boolean = false) : Datenort { override var ordner = "/h/daten"; var fehler: String? = null; val gewechselt = mutableListOf<String>()
        override fun waehlen(anfang: String, fertig: (String) -> Unit) = fertig("/h/gewaehlt"); override fun pruefen(eingabe: String) = if (eingabe.startsWith("/")) Result.success(eingabe to ("alt" in eingabe)) else Result.failure(Exception("ganzen Pfad"))
        override suspend fun wechseln(eingabe: String): String? { if (fehler == null) { gewechselt += eingabe; ordner = eingabe }; return fehler } }
    private class Neues(override val kannInstallieren: Boolean = true) : Updates { override var suchen by mutableStateOf<Boolean?>(null); override var installieren by mutableStateOf(false); override var stand by mutableStateOf<Updatestand>(Updatestand.Ruhe); var eingespielt = 0
        override fun einstellen(suchen: Boolean, installieren: Boolean): String? { this.suchen = suchen; this.installieren = installieren; return null }
        override suspend fun pruefen(vonHand: Boolean) { stand = Updatestand.Neu("9.0.0", listOf("Alles besser")) }; override suspend fun laden() { stand = Updatestand.Bereit("9.0.0", "", kannInstallieren) }; override fun einspielen() { eingespielt++ } }

    @Test fun ortUndUpdates() = runComposeUiTest { val o = Ort(); val u = Neues(); var fertig = 0; setContent { Thema { Erststart(o, u) { fertig++ } } }
        onNodeWithTag("erststart-fertig").assertDoesNotExist(); onNodeWithTag("installieren-ja").assertDoesNotExist()
        onNodeWithTag("suchen-ja").performClick(); onNodeWithTag("erststart-fertig").assertDoesNotExist(); onNodeWithTag("installieren-nein").performClick(); onNodeWithTag("ordner-waehlen").performClick(); onNodeWithTag("ordner-ziel").assertTextContains("/h/gewaehlt", substring = true)
        o.fehler = "kein Platz"; onNodeWithTag("erststart-fertig").performScrollTo().performClick(); waitForIdle(); onNodeWithTag("erststart-fehler").assertTextEquals("kein Platz"); assertEquals(0, fertig); assertNull(u.suchen)
        o.fehler = null; onNodeWithTag("erststart-fertig").performScrollTo().performClick(); waitForIdle(); assertEquals(1, fertig); assertEquals(listOf("/h/gewaehlt"), o.gewechselt); assertEquals(true, u.suchen); assertFalse(u.installieren) }
    @Test fun ohneSuchenKeineZweiteFrage() = runComposeUiTest { val u = Neues(); var fertig = 0; setContent { Thema { Erststart(null, u) { fertig++ } } }; onNodeWithTag("ordner").assertDoesNotExist(); onNodeWithTag("suchen-nein").performClick(); onNodeWithTag("erststart-fertig").performClick(); waitForIdle(); assertEquals(1, fertig); assertEquals(false, u.suchen) }
    @Test fun ordnerFehlt() = runComposeUiTest { var nochmal = 0; setContent { Thema { Erststart(Ort(), null, fehlt = true, nochmal = { nochmal++ }) {} } }; onNodeWithTag("ordner-fehlt").assertTextContains("/h/daten", substring = true); onNodeWithTag("nochmal").performClick(); assertEquals(1, nochmal)
        onNodeWithTag("erststart-fertig").assertDoesNotExist(); onNodeWithTag("ordner-waehlen").performClick(); onNodeWithTag("erststart-fertig").assertExists() }
    @Test fun ordnerWechseln() = runComposeUiTest { val o = Ort(); setContent { Thema { DatenortSeite(o) {} } }; onNodeWithTag("ordner-aendern").performClick(); onNodeWithTag("ordner").performTextClearance(); onNodeWithTag("ordner").performTextInput("x"); onNodeWithTag("ordner-fehler").assertExists()
        onNodeWithTag("ordner").performTextClearance(); onNodeWithTag("ordner").performTextInput("/alt"); onNodeWithTag("ordner-wechseln").performClick(); waitForIdle(); assertEquals(listOf("/alt"), o.gewechselt) }
    @Test fun ordnerFest() = runComposeUiTest { setContent { Thema { DatenortSeite(Ort(true)) {} } }; onNodeWithTag("ordner-aendern").assertDoesNotExist() }
    @Test fun updateVonHand() = runComposeUiTest { val u = Neues().apply { suchen = true }; setContent { Thema { UpdateSeite(u) {} } }; onNodeWithTag("update-suchen").performClick(); waitForIdle(); onNodeWithText("• Alles besser").assertExists(); onNodeWithTag("update-laden").performClick(); waitForIdle(); assertEquals(1, u.eingespielt) }
    @Test fun debNurLaden() = runComposeUiTest { val u = Neues(false).apply { suchen = true }; setContent { Thema { UpdateSeite(u) {} } }; onNodeWithTag("installieren-ja").assertDoesNotExist(); onNodeWithTag("update-suchen").performClick(); waitForIdle(); onNodeWithTag("update-laden").performClick(); waitForIdle(); assertEquals(0, u.eingespielt); onNodeWithTag("update-jetzt").assertDoesNotExist() }
}
