package de.gu471.yashelf.desktop

import de.gu471.yashelf.*
import de.gu471.yashelf.oberflaeche.*
import java.io.File
import java.io.IOException

/** [ort]: Ordner des fertigen Programms, [art]: tar (ersetzt sich beim nächsten Start selbst, siehe linux/yashelf) oder deb (das darf nur der Paketverwalter). */
class UpdateAmRechner(einstellungen: Einstellungen, lokal: File, cache: File, private val ort: File, private val art: String, quelle: Updatequelle = Updatequelle(), zertifikat: String = UPDATE_ZERTIFIKAT, version: String = VERSION) :
    Aktualisierung(einstellungen, File(lokal, "update-gefunden"), art, if (art == "tar" && ort.canWrite()) File(cache, "update") else downloads(), quelle, zertifikat, version) {
    override val kannInstallieren = art == "tar" && ort.canWrite()

    override fun vorbereiten(datei: File, version: String): Updatestand.Bereit {
        if (!kannInstallieren) return Updatestand.Bereit(version, if (art == "deb") tr("Zum Installieren im Terminal: {0}", "sudo apt install '$datei'") else tr("Die Datei liegt hier: {0}", datei), false)
        val tmp = File(ort, "neu.tmp"); val neu = File(ort, "neu"); tmp.deleteRecursively(); neu.deleteRecursively(); if (!tmp.mkdirs()) throw IOException(tr("Ordner {0} nicht anlegbar", tmp))
        val p = ProcessBuilder("tar", "-xzf", datei.path, "-C", tmp.path, "--strip-components=1", "--no-same-owner").redirectErrorStream(true).start(); val aus = p.inputStream.bufferedReader().readText()
        if (p.waitFor() != 0) { tmp.deleteRecursively(); throw IOException(aus.trim()) }
        if (File(tmp, "VERSION").takeIf { it.isFile }?.readText()?.trim() != version || !File(tmp, "yashelf").canExecute() || !File(tmp, "lib").isDirectory) { tmp.deleteRecursively(); throw IOException(tr("{0} ist beschädigt angekommen. Bitte noch einmal versuchen.", datei.name)) }
        if (!tmp.renameTo(neu)) throw IOException(tr("Umbenennen nach {0} fehlgeschlagen", neu))
        datei.delete(); return Updatestand.Bereit(version, tr("Beim nächsten Start läuft sie."), false)
    }
    override fun einspielen() {}

    companion object {
        private fun downloads(): File { val zuhause = File(System.getProperty("user.home"))
            return runCatching { ProcessBuilder("xdg-user-dir", "DOWNLOAD").start().inputStream.bufferedReader().readText().trim() }.getOrNull()?.takeIf { it.isNotEmpty() }?.let(::File)?.takeIf { it.isDirectory } ?: File(zuhause, "Downloads") }
        /** null = selbst gebaut, also ohne Updates. */
        fun falls(einstellungen: Einstellungen, lokal: File, cache: File): UpdateAmRechner? { val ort = System.getProperty("yashelf.ort")?.let(::File) ?: return null
            val art = File(ort, "PAKET").takeIf { it.isFile }?.readText()?.trim()?.takeIf { it == "tar" || it == "deb" } ?: return null
            return UpdateAmRechner(einstellungen, lokal, cache, ort, art) }
    }
}
