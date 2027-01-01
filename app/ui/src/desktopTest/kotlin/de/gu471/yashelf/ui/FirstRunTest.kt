package de.gu471.yashelf.ui

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlin.test.*

@OptIn(ExperimentalTestApi::class)
class FirstRunTest {
    private class Place(override val isFixed: Boolean = false) : DataLocation { override var folder = "/h/daten"; var errorText: String? = null; val switched = mutableListOf<String>()
        override fun choose(atStart: String, finished: (String) -> Unit) = finished("/h/gewaehlt"); override fun checkNow(input: String) = if (input.startsWith("/")) Result.success(input to ("alt" in input)) else Result.failure(Exception("ganzen Pfad"))
        override suspend fun switchTo(input: String): String? { if (errorText == null) { switched += input; folder = input }; return errorText } }
    private class WhatsNew(override val canInstall: Boolean = true) : Updates { override var searchFor by mutableStateOf<Boolean?>(null); override var autoInstall by mutableStateOf(false); override var state by mutableStateOf<UpdateState>(UpdateState.Idle); var installCount = 0
        override fun configureUpdates(searchFor: Boolean, autoInstall: Boolean): String? { this.searchFor = searchFor; this.autoInstall = autoInstall; return null }
        override suspend fun checkNow(manual: Boolean) { state = UpdateState.New("9.0.0", listOf("Alles besser")) }; override suspend fun load() { state = UpdateState.Ready("9.0.0", "", canInstall) }; override fun install() { installCount++ } }

    @Test fun placeAndUpdates() = runComposeUiTest { val o = Place(); val u = WhatsNew(); var finished = 0; setContent { AppTheme { FirstRun(o, u) { finished++ } } }
        onNodeWithTag("erststart-fertig").assertDoesNotExist(); onNodeWithTag("installieren-ja").assertDoesNotExist()
        onNodeWithTag("suchen-ja").performClick(); onNodeWithTag("erststart-fertig").assertDoesNotExist(); onNodeWithTag("installieren-nein").performClick(); onNodeWithTag("ordner-waehlen").performClick(); onNodeWithTag("ordner-ziel").assertTextContains("/h/gewaehlt", substring = true)
        o.errorText = "kein Platz"; onNodeWithTag("erststart-fertig").performScrollTo().performClick(); waitForIdle(); onNodeWithTag("erststart-fehler").assertTextEquals("kein Platz"); assertEquals(0, finished); assertNull(u.searchFor)
        o.errorText = null; onNodeWithTag("erststart-fertig").performScrollTo().performClick(); waitForIdle(); assertEquals(1, finished); assertEquals(listOf("/h/gewaehlt"), o.switched); assertEquals(true, u.searchFor); assertFalse(u.autoInstall) }
    @Test fun noSecondQuestionWithoutSearch() = runComposeUiTest { val u = WhatsNew(); var finished = 0; setContent { AppTheme { FirstRun(null, u) { finished++ } } }; onNodeWithTag("ordner").assertDoesNotExist(); onNodeWithTag("suchen-nein").performClick(); onNodeWithTag("erststart-fertig").performClick(); waitForIdle(); assertEquals(1, finished); assertEquals(false, u.searchFor) }
    @Test fun folderMissing() = runComposeUiTest { var retry = 0; setContent { AppTheme { FirstRun(Place(), null, missing = true, retry = { retry++ }) {} } }; onNodeWithTag("ordner-fehlt").assertTextContains("/h/daten", substring = true); onNodeWithTag("nochmal").performClick(); assertEquals(1, retry)
        onNodeWithTag("erststart-fertig").assertDoesNotExist(); onNodeWithTag("ordner-waehlen").performClick(); onNodeWithTag("erststart-fertig").assertExists() }
    @Test fun switchFolder() = runComposeUiTest { val o = Place(); setContent { AppTheme { DataLocationPage(o) {} } }; onNodeWithTag("ordner-aendern").performClick(); onNodeWithTag("ordner").performTextClearance(); onNodeWithTag("ordner").performTextInput("x"); onNodeWithTag("ordner-fehler").assertExists()
        onNodeWithTag("ordner").performTextClearance(); onNodeWithTag("ordner").performTextInput("/alt"); onNodeWithTag("ordner-wechseln").performClick(); waitForIdle(); assertEquals(listOf("/alt"), o.switched) }
    @Test fun folderFixed() = runComposeUiTest { setContent { AppTheme { DataLocationPage(Place(true)) {} } }; onNodeWithTag("ordner-aendern").assertDoesNotExist() }
    @Test fun manualUpdate() = runComposeUiTest { val u = WhatsNew().apply { searchFor = true }; setContent { AppTheme { UpdatePage(u) {} } }; onNodeWithTag("update-suchen").performClick(); waitForIdle(); onNodeWithText("• Alles besser").assertExists(); onNodeWithTag("update-laden").performClick(); waitForIdle(); assertEquals(1, u.installCount) }
    @Test fun debOnlyDownload() = runComposeUiTest { val u = WhatsNew(false).apply { searchFor = true }; setContent { AppTheme { UpdatePage(u) {} } }; onNodeWithTag("installieren-ja").assertDoesNotExist(); onNodeWithTag("update-suchen").performClick(); waitForIdle(); onNodeWithTag("update-laden").performClick(); waitForIdle(); assertEquals(0, u.installCount); onNodeWithTag("update-jetzt").assertDoesNotExist() }
}
