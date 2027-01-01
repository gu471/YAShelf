package de.gu471.yashelf.desktop

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.*
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

private val PORTAL = listOf("--session", "--dest", "org.freedesktop.portal.Desktop", "--object-path", "/org/freedesktop/portal/desktop")

/** Antwort oder Meldung des Portals: 1 = dunkel, 2 = hell, 0 = keine Vorgabe. null = steht nicht darin oder keine Vorgabe. */
internal fun dunkelAus(antwort: String): Boolean? = Regex("""uint32 (\d)""").find(antwort)?.groupValues?.get(1)?.let { when (it) { "1" -> true; "2" -> false; else -> null } }

/** Was die Arbeitsumgebung eingestellt hat (GNOME, KDE und andere über das Portal). Compose wertet das unter Linux nicht aus. */
internal fun systemDunkel(): Boolean? = runCatching { val p = ProcessBuilder(listOf("gdbus", "call") + PORTAL + listOf("--method", "org.freedesktop.portal.Settings.Read", "org.freedesktop.appearance", "color-scheme")).redirectError(ProcessBuilder.Redirect.DISCARD).start()
    if (!p.waitFor(2, TimeUnit.SECONDS)) { p.destroy(); null } else dunkelAus(p.inputStream.bufferedReader().readText()) }.getOrNull()

/** Folgt der Einstellung auch, wenn sie sich bei offener App ändert, etwa abends von selbst. [anfang]: beim Start gelesen, damit nichts aufblitzt. */
@Composable internal fun dunkel(anfang: Boolean?): Boolean { var stand by remember { mutableStateOf(anfang) }
    DisposableEffect(Unit) { val p = runCatching { ProcessBuilder(listOf("gdbus", "monitor") + PORTAL).redirectError(ProcessBuilder.Redirect.DISCARD).start() }.getOrNull()
        val ende = Thread { p?.destroy() }; Runtime.getRuntime().addShutdownHook(ende)
        if (p != null) thread(isDaemon = true, name = "dunkel") { runCatching { p.inputStream.bufferedReader().forEachLine { if ("org.freedesktop.appearance" in it && "color-scheme" in it) stand = dunkelAus(it) } } }
        onDispose { p?.destroy(); runCatching { Runtime.getRuntime().removeShutdownHook(ende) } } }
    return stand ?: isSystemInDarkTheme() }
