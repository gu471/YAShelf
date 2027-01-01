package de.gu471.yashelf

import java.io.File
import java.io.IOException

/** Folder with `packagesDir/` and `cover/`: check and copy into another one. */
object DataFolder {
    private val SUBFOLDERS = listOf("cover", "pakete")   // Covers first, the packages refer to them
    fun hasData(o: File) = File(o, "pakete").list().orEmpty().any { it.endsWith(".jsonl") }

    /** Turn the selection into the folder that will actually be used: a folder with foreign files gets a subfolder "YAShelf". Throws with an understandable message. */
    fun target(input: String, homeDir: File): File {
        val t = input.trim(); val f = if (t == "~" || t.startsWith("~/")) File(homeDir, t.drop(2)) else File(t)
        if (!f.isAbsolute) throw IOException(tr("Bitte den ganzen Pfad angeben, zum Beispiel {0}", File(homeDir, "YAShelf")))
        if (f.exists() && !f.isDirectory) throw IOException(tr("{0} ist kein Ordner", f))
        val o = f.normalize(); val foreign = o.list().orEmpty().any { !it.startsWith(".") && it !in SUBFOLDERS }
        return if (foreign && !File(o, "pakete").isDirectory) File(o, "YAShelf") else o
    }

    /** Create it and write a test file. */
    fun createEntry(o: File) {
        for (d in SUBFOLDERS.map { File(o, it) }) if (!d.isDirectory && !d.mkdirs()) throw IOException(tr("Ordner {0} nicht anlegbar", d))
        val p = File(o, ".probe-${System.nanoTime()}"); try { p.writeText("x") } catch (e: IOException) { throw IOException(tr("In {0} lässt sich nichts speichern", o), e) } finally { p.delete() }
    }

    /**
     * Copies what is missing in [dest]; the old folder remains untouched. Files never change, the same name means the same content.
     * If that is not true, the folders belong to different collections: then nothing is copied.
     */
    fun copyData(from: File, dest: File): Int {
        if (from.canonicalFile == dest.canonicalFile) return 0
        createEntry(dest)
        val pairsList = SUBFOLDERS.flatMap { t -> File(from, t).listFiles { f -> f.isFile && Wifi.FILE_NAME.matches(f.name) }.orEmpty().sortedBy { it.name }.map { it to File(File(dest, t), it.name) } }
        pairsList.firstOrNull { (a, b) -> b.exists() && !(a.length() == b.length() && a.readBytes().contentEquals(b.readBytes())) }?.let { throw IOException(tr("Dort liegt schon eine andere Sammlung ({0}). Bitte einen leeren Ordner nehmen.", it.second.name)) }
        val new = pairsList.filter { !it.second.exists() }
        for ((a, b) in new) { val tmp = File(b.parentFile, ".${b.name}.tmp"); val d = a.readBytes(); tmp.outputStream().use { it.write(d); it.fd.sync() }
            if (tmp.length() != a.length() || !tmp.renameTo(b)) { tmp.delete(); throw IOException(tr("{0} nicht übertragen", b.name)) } }
        return new.size
    }
}
