package de.gu471.yashelf.desktop

import de.gu471.yashelf.tr
import de.gu471.yashelf.Wifi
import de.gu471.yashelf.Language
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Sync with the phone over a USB cable (TECHNIK.md): copies missing packages and covers in both
 * directions. Neither kind of file ever changes and both have unique names, so nothing gets overwritten.
 */
class PhoneSync(private val adb: Adb, private val pause: (Long) -> Unit = Thread::sleep) {
    /** [nothingFound]: No phone with the app is on the cable, so it goes over Wi-Fi. */
    class Failure(text: String, val nothingFound: Boolean = false) : Exception(text)
    private fun ja(vararg a: String, what: String) = adb.job(*a).getOrElse { throw Failure("$what (${it.message})") }

    /** [folder]: name on the phone → folder here, in this order (covers before the packages that refer to them). */
    fun synchronize(folder: Map<String, File>): String {
        fun searchFor() = adb.job("devices").getOrElse { throw Failure(tr("adb nicht gefunden"), true) }.lines().drop(1).filter { '\t' in it }
        var devices = searchFor()
        // adb remembers "no access" if it was faster after plugging in than the granting of permissions; only restarting adb helps.
        // Not while another device is connected: something might be running there.
        if (devices.any { "no permissions" in it } && devices.none { it.endsWith("\tdevice") }) { adb.job("kill-server"); pause(1000); adb.job("start-server"); pause(2000); devices = searchFor() }
        if (devices.any { "no permissions" in it }) throw Failure(tr("Kein Zugriff auf den USB-Anschluss. Kabel ab- und wieder anstecken, dann noch einmal"))
        if (devices.any { it.endsWith("\toffline") }) throw Failure(tr("Handy antwortet nicht. Handy entsperren, Kabel neu anstecken"))
        if (devices.any { it.endsWith("unauthorized") }) throw Failure(tr("Am Handy „USB-Debugging zulassen“ bestätigen, dann noch einmal"))
        // Tablet and phone can be plugged in at the same time: take the device that has the YAShelf app
        val including = devices.filter { it.endsWith("\tdevice") }.map { it.substringBefore('\t') }.filter { adb.job("-s", it, "shell", "pm", "path", PACKAGE_ID).getOrNull()?.contains("package:") == true }
        val g = when (including.size) { 1 -> including[0]; 0 -> throw Failure(if (devices.isEmpty()) tr("Kein Handy angeschlossen, oder USB-Debugging ist aus") else tr("Auf dem angeschlossenen Gerät fehlt die App YAShelf"), true); else -> throw Failure(tr("Mehrere Geräte mit App YAShelf, bitte nur eins anschließen")) }
        ja("-s", g, "shell", "input", "keyevent", "KEYCODE_HOME", what = tr("Handy antwortet nicht")); pause(1500)   // the app stores its package while doing so
        var outbound = 0; var inbound = 0
        for ((name, here) in folder) {
            val there = "$BASE/$name"; here.mkdirs()
            fun listing() = ja("-s", g, "shell", "ls", there, what = tr("App YAShelf am Handy einmal öffnen, dann noch einmal")).lines().map { it.trim() }.filter(Wifi.FILE_NAME::matches).toSet()
            val present = listing(); val own = here.list().orEmpty().filter(Wifi.FILE_NAME::matches).toSet()
            for (n in (present - own).sorted()) {
                val tmp = File(here, ".$n.tmp"); tmp.writeBytes(adb.fetch("-s", g, "exec-out", "cat", "$there/$n").getOrElse { throw Failure(tr("{0} nicht geholt ({1})", n, it.message)) })
                val expected = ja("-s", g, "shell", "stat", "-c", "%s", "$there/$n", what = tr("{0} nicht prüfbar", n)).trim().toLongOrNull()
                if (tmp.length() != expected) { tmp.delete(); throw Failure(tr("{0} unvollständig übertragen", n)) }
                if (!tmp.renameTo(File(here, n))) throw Failure(tr("{0}: Umbenennen fehlgeschlagen", n)); inbound++
            }
            for (n in (own - present).sorted()) {
                ja("-s", g, "push", File(here, n).path, "$there/$n.tmp", what = tr("{0} nicht übertragen", n)); ja("-s", g, "shell", "mv", "$there/$n.tmp", "$there/$n", what = tr("{0} nicht umbenannt", n)); outbound++ }
            val missing = own - listing(); if (missing.isNotEmpty()) throw Failure(tr("{0} Dateien fehlen am Handy nach dem Kopieren", missing.size))
        }
        ja("-s", g, "shell", "am", "force-stop", PACKAGE_ID, what = tr("App am Handy nicht beendet"))   // reloads everything the next time it is opened
        return if (outbound + inbound == 0) tr("Handy ist auf demselben Stand.") else tr("Abgeglichen: {0} Dateien zum Handy, {1} vom Handy.", outbound, inbound)
    }
    companion object {
        const val PACKAGE_ID = "de.gu471.yashelf"; const val BASE = "/sdcard/Android/data/$PACKAGE_ID/files"
    }
}

/** adb from the Android SDK, otherwise the one on the search path. A shared key for several computers works via ADB_VENDOR_KEYS. */
open class Adb {
    private val program = File(System.getenv("ANDROID_HOME") ?: (System.getProperty("user.home") + "/Android/sdk"), "platform-tools/adb").takeIf { it.canExecute() }?.path ?: "adb"
    open fun fetch(vararg a: String): Result<ByteArray> = runCatching {
        val p = ProcessBuilder(listOf(program) + a).apply { redirectError(ProcessBuilder.Redirect.PIPE) }.start()
        val errorText = StringBuilder(); val f = Thread { errorText.append(p.errorStream.bufferedReader().readText()) }.apply { start() }
        val watchdog = Thread { if (!p.waitFor(60, TimeUnit.SECONDS)) p.destroyForcibly() }.apply { isDaemon = true; start() }
        val output = p.inputStream.readBytes(); p.waitFor(); watchdog.join(1000); f.join(1000)
        if (p.exitValue() != 0) error(errorText.toString().trim().ifEmpty { "Fehlercode ${p.exitValue()}" }); output
    }
    fun job(vararg a: String): Result<String> = fetch(*a).map { it.decodeToString() }
}
