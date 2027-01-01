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
    /** Downloaded and verified. [hint]: how to proceed; [current]: can be installed at the press of a button. */
    data class Ready(val version: String, val hint: String, val current: Boolean) : UpdateState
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
@Composable private fun YesNo(yes: Boolean?, key: String, assign: (Boolean) -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip(tr("Yes"), yes == true, "$key-yes") { assign(true) }; Chip(tr("No"), yes == false, "$key-no") { assign(false) } }

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun FolderChoice(place: DataLocation, value: String, onValueChange: (String) -> Unit) { val f = LocalPalette.current
    InputLine(value, tr("Folder"), "folder", Modifier.fillMaxWidth(), onValueChange = onValueChange)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip(tr("Choose folder"), key = "folder-choose") { place.choose(value, onValueChange) } }
    place.checkNow(value).onSuccess { (target, present) -> Label(if (present) tr("There are books here already, they will be opened: {0}", target) else tr("Books and covers go to: {0}", target), Modifier.testTag("folder-target"), 14, tint = f.muted) }
        .onFailure { Label(it.message.orEmpty(), Modifier.testTag("folder-error"), 14, true, f.accent) } }

@Composable private fun UpdateQuestions(u: Updates, searchFor: Boolean?, autoInstall: Boolean?, assign: (Boolean?, Boolean?) -> Unit) { val f = LocalPalette.current
    Label(tr("Look for updates?"), isBold = true); Label(tr("The app then asks GitLab for a new version at most once a day. Nothing about you or your books is sent. Like any website, GitLab sees your internet address."), large = 14, tint = f.muted)
    YesNo(searchFor, "check") { assign(it, if (it) autoInstall else false) }
    if (searchFor == true && u.canInstall) { Label(tr("Install updates automatically?"), isBold = true); Label(tr("Otherwise the app only tells you that there is something new and waits for you."), large = 14, tint = f.muted)
        YesNo(autoInstall, "install") { assign(searchFor, it) } } }

/** Questions before first opening. [place] or [updates] null = that is not asked about. [missing]: the configured folder is not there at the moment. */
@Composable fun FirstRun(place: DataLocation?, updates: Updates?, missing: Boolean = false, retry: () -> Unit = {}, finished: () -> Unit) { val f = LocalPalette.current; val uiScope = rememberCoroutineScope()
    var folder by remember { mutableStateOf(place?.folder.orEmpty()) }; var searchFor by remember { mutableStateOf<Boolean?>(null) }; var autoInstall by remember { mutableStateOf<Boolean?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }; var running by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(f.background).verticalScroll(rememberScrollState()).widthIn(max = 700.dp).padding(20.dp, 24.dp), Arrangement.spacedBy(12.dp)) {
        TitleParts(text = if (missing) tr("Folder not found") else tr("Welcome to YAShelf"), large = 24)
        if (missing) { Label(tr("According to your settings your books are here, but the folder is missing right now: {0}", place?.folder.orEmpty()), Modifier.testTag("folder-missing")); Label(tr("If it is on another drive, connect it. Or choose another folder below."), tint = f.muted)
            Row { Chip(tr("Check again"), true, "retry", retry) }; EdgeLine() }
        if (place != null) { Label(tr("Where should your books be stored?"), isBold = true); Label(tr("A folder that another program syncs between your PCs works too. You can change this later in the settings."), large = 14, tint = f.muted); FolderChoice(place, folder) { folder = it; errorText = null } }
        if (place != null && updates != null) EdgeLine()
        if (updates != null) UpdateQuestions(updates, searchFor, autoInstall) { s, i -> searchFor = s; autoInstall = i }
        errorText?.let { Label(it, Modifier.testTag("firstrun-error"), isBold = true, tint = f.accent) }
        val opened = updates != null && (searchFor == null || searchFor == true && updates.canInstall && autoInstall == null)
        if (opened) Label(tr("Please choose yes or no. You can change this later too."), large = 14, tint = f.muted)
        // creating the same missing folder empty would look as if all books were gone
        else if (missing && place != null && folder.trim() == place.folder) {} else Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) { Chip(if (running) tr("One moment …") else tr("Let's go"), true, "firstrun-done") { if (!running) { running = true; uiScope.launch {
            errorText = place?.switchTo(folder) ?: updates?.configureUpdates(searchFor == true, autoInstall == true); running = false; if (errorText == null) finished() } } } } }
}

@Composable internal fun DataLocationPage(place: DataLocation, back: () -> Unit) { val f = LocalPalette.current; val uiScope = rememberCoroutineScope(); var new by remember { mutableStateOf<String?>(null) }; var errorText by remember { mutableStateOf<String?>(null) }; var running by remember { mutableStateOf(false) }
    Header(tr("Data folder"), back)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).widthIn(max = 700.dp).padding(bottom = 24.dp), Arrangement.spacedBy(12.dp)) {
        Label(tr("Books and covers are here:")); Label(place.folder, Modifier.testTag("folder-current"), isBold = true)
        if (place.isFixed) Label(tr("Set by the environment variable YASHELF_DATA, so it cannot be changed here."), large = 14, tint = f.muted)
        else if (new == null) Row { Chip(tr("Use another folder"), key = "folder-change") { new = place.folder } }
        else { EdgeLine(); FolderChoice(place, new!!) { new = it; errorText = null }
            Label(tr("Everything is copied there. The old folder stays as it is and can be removed afterwards."), large = 14, tint = f.muted); errorText?.let { Label(it, Modifier.testTag("folder-switch-error"), isBold = true, tint = f.accent) }
            Row { Chip(if (running) tr("One moment …") else tr("Copy and switch"), true, "folder-switch") { if (!running) { running = true; uiScope.launch { errorText = place.switchTo(new!!); running = false; if (errorText == null) new = null } } } } } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun UpdatePage(u: Updates, back: () -> Unit) { val f = LocalPalette.current; val uiScope = rememberCoroutineScope(); var errorText by remember { mutableStateOf<String?>(null) }
    Header(tr("Updates"), back)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).widthIn(max = 700.dp).padding(bottom = 24.dp), Arrangement.spacedBy(12.dp)) {
        Label(tr("Version {0} is installed.", VERSION)); val s = u.state
        Label(when (s) { UpdateState.Idle -> ""; UpdateState.Checking -> tr("Searching …"); UpdateState.UpToDate -> tr("This is the latest."); is UpdateState.New -> tr("New: version {0}", s.version); is UpdateState.Downloading -> tr("Downloading version {0}: {1} %", s.version, s.percent)
            is UpdateState.Ready -> tr("Version {0} is downloaded and verified.", s.version) + " " + s.hint; is UpdateState.Failure -> s.text }, Modifier.testTag("update-status"), isBold = true, tint = f.accent)
        if (s is UpdateState.New) s.text.forEach { Label("• $it", large = 14) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { when { s is UpdateState.New -> Chip(if (u.canInstall) tr("Download and install") else tr("Download"), true, "update-download") { uiScope.launch { u.load(); (u.state as? UpdateState.Ready)?.let { if (it.current) u.install() } } }
            s is UpdateState.Ready && s.current -> Chip(tr("Install now"), true, "update-now", u::install); s is UpdateState.Ready || s is UpdateState.Downloading || s == UpdateState.Checking -> {}; else -> Chip(tr("Look now"), true, "update-check") { uiScope.launch { u.checkNow(true) } } } }
        EdgeLine(); UpdateQuestions(u, u.searchFor, u.autoInstall) { a, b -> errorText = u.configureUpdates(a == true, b == true) }
        errorText?.let { Label(tr("Not saved: {0}", it), isBold = true, tint = f.accent) } }
}

/** Line on the start page when there is something to do. */
@Composable internal fun UpdateHint(u: Updates, openAction: () -> Unit) { val f = LocalPalette.current; val text = when (val s = u.state) { is UpdateState.New -> tr("New: version {0}", s.version); is UpdateState.Ready -> tr("Version {0} is downloaded and verified.", s.version); else -> return }
    Row(Modifier.fillMaxWidth().padding(top = 12.dp).background(f.surface, RoundedCornerShape(12.dp)).padding(12.dp).testTag("update-notice"), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Label(text, Modifier.weight(1f), 14); Chip(tr("View"), key = "update-view", onTap = openAction) } }
