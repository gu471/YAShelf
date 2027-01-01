package de.gu471.yashelf.desktop

import de.gu471.yashelf.*
import de.gu471.yashelf.ui.*
import java.io.File
import java.io.IOException

/** [place]: folder of the finished program, [kind]: tar (replaces itself on the next start, see linux/yashelf) or deb (only the package manager may do that). */
class UpdateOnComputer(settings: Settings, localDir: File, cache: File, private val place: File, private val kind: String, source: UpdateSource = UpdateSource(), certificate: String = UPDATE_CERTIFICATE, version: String = VERSION) :
    Updater(settings, File(localDir, "update-found"), kind, if (kind == "tar" && place.canWrite()) File(cache, "update") else downloadsDir(), source, certificate, version) {
    override val canInstall = kind == "tar" && place.canWrite()

    override fun prepare(file: File, version: String): UpdateState.Ready {
        if (!canInstall) return UpdateState.Ready(version, if (kind == "deb") tr("To install, run in a terminal: {0}", "sudo apt install '$file'") else tr("The file is here: {0}", file), false)
        val tmp = File(place, "new.tmp"); val new = File(place, "new"); tmp.deleteRecursively(); new.deleteRecursively(); if (!tmp.mkdirs()) throw IOException(tr("cannot create folder {0}", tmp))
        val p = ProcessBuilder("tar", "-xzf", file.path, "-C", tmp.path, "--strip-components=1", "--no-same-owner").redirectErrorStream(true).start(); val output = p.inputStream.bufferedReader().readText()
        if (p.waitFor() != 0) { tmp.deleteRecursively(); throw IOException(output.trim()) }
        if (File(tmp, "VERSION").takeIf { it.isFile }?.readText()?.trim() != version || !File(tmp, "yashelf").canExecute() || !File(tmp, "lib").isDirectory) { tmp.deleteRecursively(); throw IOException(tr("{0} arrived damaged. Please try again.", file.name)) }
        if (!tmp.renameTo(new)) throw IOException(tr("renaming to {0} failed", new))
        file.delete(); return UpdateState.Ready(version, tr("It will run from the next start."), false)
    }
    override fun install() {}

    companion object {
        private fun downloadsDir(): File { val homeDir = File(System.getProperty("user.home"))
            return runCatching { ProcessBuilder("xdg-user-dir", "DOWNLOAD").start().inputStream.bufferedReader().readText().trim() }.getOrNull()?.takeIf { it.isNotEmpty() }?.let(::File)?.takeIf { it.isDirectory } ?: File(homeDir, "Downloads") }
        /** null = self-built, so no updates. */
        fun ifSupported(settings: Settings, localDir: File, cache: File): UpdateOnComputer? { val place = System.getProperty("yashelf.home")?.let(::File) ?: return null
            val kind = File(place, "PACKAGE").takeIf { it.isFile }?.readText()?.trim()?.takeIf { it == "tar" || it == "deb" } ?: return null
            return UpdateOnComputer(settings, localDir, cache, place, kind) }
    }
}
