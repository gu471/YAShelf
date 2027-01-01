package de.gu471.yashelf.desktop

import de.gu471.yashelf.tr
import de.gu471.yashelf.Wlan
import de.gu471.yashelf.Sprache
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Abgleich mit dem Handy per USB-Kabel (TECHNIK.md): kopiert fehlende Pakete und Cover in beide
 * Richtungen. Beide Dateiarten ändern sich nie und haben eindeutige Namen, deshalb wird nichts überschrieben.
 */
class HandyAbgleich(private val adb: Adb, private val warten: (Long) -> Unit = Thread::sleep) {
    /** [keins]: Am Kabel hängt kein Handy mit der App, dann geht es über das WLAN. */
    class Fehler(text: String, val keins: Boolean = false) : Exception(text)
    private fun ja(vararg a: String, was: String) = adb.lauf(*a).getOrElse { throw Fehler("$was (${it.message})") }

    /** [ordner]: Name auf dem Handy → Ordner hier, in dieser Reihenfolge (Cover vor Paketen, die auf sie verweisen). */
    fun abgleichen(ordner: Map<String, File>): String {
        fun suchen() = adb.lauf("devices").getOrElse { throw Fehler(tr("adb nicht gefunden"), true) }.lines().drop(1).filter { '\t' in it }
        var geraete = suchen()
        // adb merkt sich „kein Zugriff“, wenn es nach dem Einstecken schneller war als die Rechtevergabe; nur ein Neustart von adb hilft.
        // Nicht, solange ein anderes Gerät verbunden ist: dort könnte gerade etwas laufen.
        if (geraete.any { "no permissions" in it } && geraete.none { it.endsWith("\tdevice") }) { adb.lauf("kill-server"); warten(1000); adb.lauf("start-server"); warten(2000); geraete = suchen() }
        if (geraete.any { "no permissions" in it }) throw Fehler(tr("Kein Zugriff auf den USB-Anschluss. Kabel ab- und wieder anstecken, dann noch einmal"))
        if (geraete.any { it.endsWith("\toffline") }) throw Fehler(tr("Handy antwortet nicht. Handy entsperren, Kabel neu anstecken"))
        if (geraete.any { it.endsWith("unauthorized") }) throw Fehler(tr("Am Handy „USB-Debugging zulassen“ bestätigen, dann noch einmal"))
        // Tablet und Handy können gleichzeitig stecken: das Gerät mit der App YAShelf nehmen
        val mit = geraete.filter { it.endsWith("\tdevice") }.map { it.substringBefore('\t') }.filter { adb.lauf("-s", it, "shell", "pm", "path", PAKET).getOrNull()?.contains("package:") == true }
        val g = when (mit.size) { 1 -> mit[0]; 0 -> throw Fehler(if (geraete.isEmpty()) tr("Kein Handy angeschlossen, oder USB-Debugging ist aus") else tr("Auf dem angeschlossenen Gerät fehlt die App YAShelf"), true); else -> throw Fehler(tr("Mehrere Geräte mit App YAShelf, bitte nur eins anschließen")) }
        ja("-s", g, "shell", "input", "keyevent", "KEYCODE_HOME", was = tr("Handy antwortet nicht")); warten(1500)   // App legt dabei ihr Paket ab
        var hin = 0; var her = 0
        for ((name, hier) in ordner) {
            val dort = "$BASIS/$name"; hier.mkdirs()
            fun liste() = ja("-s", g, "shell", "ls", dort, was = tr("App YAShelf am Handy einmal öffnen, dann noch einmal")).lines().map { it.trim() }.filter(Wlan.DATEINAME::matches).toSet()
            val da = liste(); val eigene = hier.list().orEmpty().filter(Wlan.DATEINAME::matches).toSet()
            for (n in (da - eigene).sorted()) {
                val tmp = File(hier, ".$n.tmp"); tmp.writeBytes(adb.holen("-s", g, "exec-out", "cat", "$dort/$n").getOrElse { throw Fehler(tr("{0} nicht geholt ({1})", n, it.message)) })
                val soll = ja("-s", g, "shell", "stat", "-c", "%s", "$dort/$n", was = tr("{0} nicht prüfbar", n)).trim().toLongOrNull()
                if (tmp.length() != soll) { tmp.delete(); throw Fehler(tr("{0} unvollständig übertragen", n)) }
                if (!tmp.renameTo(File(hier, n))) throw Fehler(tr("{0}: Umbenennen fehlgeschlagen", n)); her++
            }
            for (n in (eigene - da).sorted()) {
                ja("-s", g, "push", File(hier, n).path, "$dort/$n.tmp", was = tr("{0} nicht übertragen", n)); ja("-s", g, "shell", "mv", "$dort/$n.tmp", "$dort/$n", was = tr("{0} nicht umbenannt", n)); hin++ }
            val fehlt = eigene - liste(); if (fehlt.isNotEmpty()) throw Fehler(tr("{0} Dateien fehlen am Handy nach dem Kopieren", fehlt.size))
        }
        ja("-s", g, "shell", "am", "force-stop", PAKET, was = tr("App am Handy nicht beendet"))   // liest beim nächsten Öffnen alles neu
        return if (hin + her == 0) tr("Handy ist auf demselben Stand.") else tr("Abgeglichen: {0} Dateien zum Handy, {1} vom Handy.", hin, her)
    }
    companion object {
        const val PAKET = "de.gu471.yashelf"; const val BASIS = "/sdcard/Android/data/$PAKET/files"
    }
}

/** adb aus dem Android-SDK, sonst das im Suchpfad. Ein gemeinsamer Schlüssel für mehrere Rechner geht über ADB_VENDOR_KEYS. */
open class Adb {
    private val programm = File(System.getenv("ANDROID_HOME") ?: (System.getProperty("user.home") + "/Android/sdk"), "platform-tools/adb").takeIf { it.canExecute() }?.path ?: "adb"
    open fun holen(vararg a: String): Result<ByteArray> = runCatching {
        val p = ProcessBuilder(listOf(programm) + a).apply { redirectError(ProcessBuilder.Redirect.PIPE) }.start()
        val fehler = StringBuilder(); val f = Thread { fehler.append(p.errorStream.bufferedReader().readText()) }.apply { start() }
        val wache = Thread { if (!p.waitFor(60, TimeUnit.SECONDS)) p.destroyForcibly() }.apply { isDaemon = true; start() }
        val aus = p.inputStream.readBytes(); p.waitFor(); wache.join(1000); f.join(1000)
        if (p.exitValue() != 0) error(fehler.toString().trim().ifEmpty { "Fehlercode ${p.exitValue()}" }); aus
    }
    fun lauf(vararg a: String): Result<String> = holen(*a).map { it.decodeToString() }
}
