package de.gu471.yashelf.desktop

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.*
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

private val PORTAL = listOf("--session", "--dest", "org.freedesktop.portal.Desktop", "--object-path", "/org/freedesktop/portal/desktop")

/** Reply or signal from the portal: 1 = dark, 2 = light, 0 = no preference. null = not contained in it or no preference. */
internal fun darkFrom(reply: String): Boolean? = Regex("""uint32 (\d)""").find(reply)?.groupValues?.get(1)?.let { when (it) { "1" -> true; "2" -> false; else -> null } }

/** What the desktop environment is set to (GNOME, KDE and others via the portal). Compose does not evaluate this on Linux. */
internal fun systemDark(): Boolean? = runCatching { val p = ProcessBuilder(listOf("gdbus", "call") + PORTAL + listOf("--method", "org.freedesktop.portal.Settings.Read", "org.freedesktop.appearance", "color-scheme")).redirectError(ProcessBuilder.Redirect.DISCARD).start()
    if (!p.waitFor(2, TimeUnit.SECONDS)) { p.destroy(); null } else darkFrom(p.inputStream.bufferedReader().readText()) }.getOrNull()

/** Also follows the setting when it changes while the app is open, e.g. by itself in the evening. [atStart]: read at startup so nothing flashes. */
@Composable internal fun dark(atStart: Boolean?): Boolean { var state by remember { mutableStateOf(atStart) }
    DisposableEffect(Unit) { val p = runCatching { ProcessBuilder(listOf("gdbus", "monitor") + PORTAL).redirectError(ProcessBuilder.Redirect.DISCARD).start() }.getOrNull()
        val finish = Thread { p?.destroy() }; Runtime.getRuntime().addShutdownHook(finish)
        if (p != null) thread(isDaemon = true, name = "dunkel") { runCatching { p.inputStream.bufferedReader().forEachLine { if ("org.freedesktop.appearance" in it && "color-scheme" in it) state = darkFrom(it) } } }
        onDispose { p?.destroy(); runCatching { Runtime.getRuntime().removeShutdownHook(finish) } } }
    return state ?: isSystemInDarkTheme() }
