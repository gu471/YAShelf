package de.gu471.yashelf.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.gu471.yashelf.*
import kotlinx.coroutines.launch

/** Where books and covers are on the computer. */
interface DataLocation {
    val folder: String
    /** Set via YASHELF_DATEN, cannot be changed in the app. */
    val isFixed: Boolean
    /** Selection window; cancelling reports nothing. */
    fun choose(atStart: String, finished: (String) -> Unit)
    /** The folder that will actually be used, and whether there are already books in it; or an error message. */
    fun checkNow(input: String): Result<Pair<String, Boolean>>
    /** Copies the existing data there and opens the collection there. Error text or null. */
    suspend fun switchTo(input: String): String?
}

/** What is new and how far along it is. */
sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class New(val version: String, val text: List<String>) : UpdateState
    data class Downloading(val version: String, val percent: Int) : UpdateState
    /** Downloaded and verified. [hint]: how to proceed; [nowTime]: can be installed at the press of a button. */
    data class Ready(val version: String, val hint: String, val nowTime: Boolean) : UpdateState
    data class Failure(val text: String) : UpdateState
}

/** Updates of prebuilt programs. Self-built ones have none. */
interface Updates {
    /** null = not asked yet. */
    val searchFor: Boolean?
    val autoInstall: Boolean
    /** false: the app may only notify and download (deb package). */
    val canInstall: Boolean
    val state: UpdateState
    fun configureUpdates(searchFor: Boolean, autoInstall: Boolean): String?
    /** Without [manual] at most once a day and only if switched on. Also downloads right away if it is to be installed automatically. */
    suspend fun checkNow(manual: Boolean)
    suspend fun load()
    fun install()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun YesNo(ja: Boolean?, key: String, assign: (Boolean) -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip(tr("Ja"), ja == true, "$key-ja") { assign(true) }; Chip(tr("Nein"), ja == false, "$key-nein") { assign(false) } }

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun FolderChoice(place: DataLocation, value: String, onValueChange: (String) -> Unit) { val f = LocalPalette.current
    InputLine(value, tr("Ordner"), "ordner", Modifier.fillMaxWidth(), onValueChange = onValueChange)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip(tr("Ordner wählen"), key = "ordner-waehlen") { place.choose(value, onValueChange) } }
    place.checkNow(value).onSuccess { (target, present) -> Label(if (present) tr("Hier liegen schon Bücher, sie werden geöffnet: {0}", target) else tr("Bücher und Cover kommen nach: {0}", target), Modifier.testTag("ordner-ziel"), 14, tint = f.muted) }
        .onFailure { Label(it.message.orEmpty(), Modifier.testTag("ordner-fehler"), 14, true, f.accent) } }

@Composable private fun UpdateQuestions(u: Updates, searchFor: Boolean?, autoInstall: Boolean?, assign: (Boolean?, Boolean?) -> Unit) { val f = LocalPalette.current
    Label(tr("Nach Updates suchen?"), isBold = true); Label(tr("Die App fragt dann höchstens einmal am Tag bei GitLab nach einer neuen Version. Über dich oder deine Bücher wird dabei nichts gesendet, GitLab sieht wie jede Webseite deine Internetadresse."), large = 14, tint = f.muted)
    YesNo(searchFor, "suchen") { assign(it, if (it) autoInstall else false) }
    if (searchFor == true && u.canInstall) { Label(tr("Updates automatisch installieren?"), isBold = true); Label(tr("Sonst zeigt die App nur, dass es etwas Neues gibt, und wartet auf dich."), large = 14, tint = f.muted)
        YesNo(autoInstall, "installieren") { assign(searchFor, it) } } }

/** Questions before first opening. [place] or [updates] null = that is not asked about. [missing]: the configured folder is not there at the moment. */
@Composable fun FirstRun(place: DataLocation?, updates: Updates?, missing: Boolean = false, retry: () -> Unit = {}, finished: () -> Unit) { val f = LocalPalette.current; val uiScope = rememberCoroutineScope()
    var folder by remember { mutableStateOf(place?.folder.orEmpty()) }; var searchFor by remember { mutableStateOf<Boolean?>(null) }; var autoInstall by remember { mutableStateOf<Boolean?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }; var running by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(f.background).verticalScroll(rememberScrollState()).widthIn(max = 700.dp).padding(20.dp, 24.dp), Arrangement.spacedBy(12.dp)) {
        TitleParts(text = if (missing) tr("Ordner nicht gefunden") else tr("Willkommen bei YAShelf"), large = 24)
        if (missing) { Label(tr("Deine Bücher liegen laut Einstellung hier, der Ordner ist aber gerade nicht da: {0}", place?.folder.orEmpty()), Modifier.testTag("ordner-fehlt")); Label(tr("Liegt er auf einem anderen Laufwerk, schließe es an. Oder wähle unten einen anderen Ordner."), tint = f.muted)
            Row { Chip(tr("Noch einmal nachsehen"), true, "nochmal", retry) }; EdgeLine() }
        if (place != null) { Label(tr("Wo sollen deine Bücher liegen?"), isBold = true); Label(tr("Ein Ordner, den ein anderes Programm zwischen deinen Rechnern abgleicht, geht auch. Später änderbar in den Einstellungen."), large = 14, tint = f.muted); FolderChoice(place, folder) { folder = it; errorText = null } }
        if (place != null && updates != null) EdgeLine()
        if (updates != null) UpdateQuestions(updates, searchFor, autoInstall) { s, i -> searchFor = s; autoInstall = i }
        errorText?.let { Label(it, Modifier.testTag("erststart-fehler"), isBold = true, tint = f.accent) }
        val opened = updates != null && (searchFor == null || searchFor == true && updates.canInstall && autoInstall == null)
        if (opened) Label(tr("Bitte noch Ja oder Nein wählen. Auch das lässt sich später ändern."), large = 14, tint = f.muted)
        // creating the same missing folder empty would look as if all books were gone
        else if (missing && place != null && folder.trim() == place.folder) {} else Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) { Chip(if (running) tr("Einen Moment …") else tr("Los geht's"), true, "erststart-fertig") { if (!running) { running = true; uiScope.launch {
            errorText = place?.switchTo(folder) ?: updates?.configureUpdates(searchFor == true, autoInstall == true); running = false; if (errorText == null) finished() } } } } }
}

@Composable internal fun DataLocationPage(place: DataLocation, back: () -> Unit) { val f = LocalPalette.current; val uiScope = rememberCoroutineScope(); var new by remember { mutableStateOf<String?>(null) }; var errorText by remember { mutableStateOf<String?>(null) }; var running by remember { mutableStateOf(false) }
    Header(tr("Datenordner"), back)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).widthIn(max = 700.dp).padding(bottom = 24.dp), Arrangement.spacedBy(12.dp)) {
        Label(tr("Bücher und Cover liegen hier:")); Label(place.folder, Modifier.testTag("ordner-jetzt"), isBold = true)
        if (place.isFixed) Label(tr("Vorgegeben durch die Umgebungsvariable YASHELF_DATEN, deshalb hier nicht änderbar."), large = 14, tint = f.muted)
        else if (new == null) Row { Chip(tr("Anderen Ordner nehmen"), key = "ordner-aendern") { new = place.folder } }
        else { EdgeLine(); FolderChoice(place, new!!) { new = it; errorText = null }
            Label(tr("Alles wird dorthin kopiert. Der alte Ordner bleibt, wie er ist, und kann danach weg."), large = 14, tint = f.muted); errorText?.let { Label(it, Modifier.testTag("ordner-wechselfehler"), isBold = true, tint = f.accent) }
            Row { Chip(if (running) tr("Einen Moment …") else tr("Kopieren und wechseln"), true, "ordner-wechseln") { if (!running) { running = true; uiScope.launch { errorText = place.switchTo(new!!); running = false; if (errorText == null) new = null } } } } } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun UpdatePage(u: Updates, back: () -> Unit) { val f = LocalPalette.current; val uiScope = rememberCoroutineScope(); var errorText by remember { mutableStateOf<String?>(null) }
    Header(tr("Updates"), back)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).widthIn(max = 700.dp).padding(bottom = 24.dp), Arrangement.spacedBy(12.dp)) {
        Label(tr("Installiert ist Version {0}.", VERSION)); val s = u.state
        Label(when (s) { UpdateState.Idle -> ""; UpdateState.Checking -> tr("Sucht …"); UpdateState.UpToDate -> tr("Das ist die neueste."); is UpdateState.New -> tr("Neu: Version {0}", s.version); is UpdateState.Downloading -> tr("Lädt Version {0}: {1} %", s.version, s.percent)
            is UpdateState.Ready -> tr("Version {0} ist geladen und geprüft.", s.version) + " " + s.hint; is UpdateState.Failure -> s.text }, Modifier.testTag("update-stand"), isBold = true, tint = f.accent)
        if (s is UpdateState.New) s.text.forEach { Label("• $it", large = 14) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { when { s is UpdateState.New -> Chip(if (u.canInstall) tr("Laden und installieren") else tr("Herunterladen"), true, "update-laden") { uiScope.launch { u.load(); (u.state as? UpdateState.Ready)?.let { if (it.nowTime) u.install() } } }
            s is UpdateState.Ready && s.nowTime -> Chip(tr("Jetzt installieren"), true, "update-jetzt", u::install); s is UpdateState.Ready || s is UpdateState.Downloading || s == UpdateState.Checking -> {}; else -> Chip(tr("Jetzt suchen"), true, "update-suchen") { uiScope.launch { u.checkNow(true) } } } }
        EdgeLine(); UpdateQuestions(u, u.searchFor, u.autoInstall) { a, b -> errorText = u.configureUpdates(a == true, b == true) }
        errorText?.let { Label(tr("Nicht gespeichert: {0}", it), isBold = true, tint = f.accent) } }
}

/** Line on the start page when there is something to do. */
@Composable internal fun UpdateHint(u: Updates, openAction: () -> Unit) { val f = LocalPalette.current; val text = when (val s = u.state) { is UpdateState.New -> tr("Neu: Version {0}", s.version); is UpdateState.Ready -> tr("Version {0} ist geladen und geprüft.", s.version); else -> return }
    Row(Modifier.fillMaxWidth().padding(top = 12.dp).background(f.surface, RoundedCornerShape(12.dp)).padding(12.dp).testTag("updatehinweis"), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Label(text, Modifier.weight(1f), 14); Chip(tr("Ansehen"), key = "update-ansehen", onTap = openAction) } }
