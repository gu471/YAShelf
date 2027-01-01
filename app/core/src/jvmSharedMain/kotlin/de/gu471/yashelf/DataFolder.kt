package de.gu471.yashelf

import java.io.File
import java.io.IOException

/** Folder with `packagesDir/` and `cover/`: check and copy into another one. */
object DataFolder {
    private val SUBFOLDERS = listOf("cover", "packages")   // Covers first, the packages refer to them
    fun hasData(o: File) = File(o, "packages").list().orEmpty().any { it.endsWith(".jsonl") }

    /** Turn the selection into the folder that will actually be used: a folder with foreign files gets a subfolder "YAShelf". Throws with an understandable message. */
    fun target(input: String, homeDir: File): File {
        val t = input.trim(); val f = if (t == "~" || t.startsWith("~/")) File(homeDir, t.drop(2)) else File(t)
        if (!f.isAbsolute) throw IOException(tr("Please enter the full path, for example {0}", File(homeDir, "YAShelf")))
        if (f.exists() && !f.isDirectory) throw IOException(tr("{0} is not a folder", f))
        val o = f.normalize(); val foreign = o.list().orEmpty().any { !it.startsWith(".") && it !in SUBFOLDERS }
        return if (foreign && !File(o, "packages").isDirectory) File(o, "YAShelf") else o
    }

    /** Create it and write a test file. */
    fun createEntry(o: File) {
        for (d in SUBFOLDERS.map { File(o, it) }) if (!d.isDirectory && !d.mkdirs()) throw IOException(tr("cannot create folder {0}", d))
        val p = File(o, ".probe-${System.nanoTime()}"); try { p.writeText("x") } catch (e: IOException) { throw IOException(tr("Cannot save anything in {0}", o), e) } finally { p.delete() }
    }

    /**
     * Copies what is missing in [dest]; the old folder remains untouched. Files never change, the same name means the same content.
     * If that is not true, the folders belong to different collections: then nothing is copied.
     */
    fun copyData(from: File, dest: File): Int {
        if (from.canonicalFile == dest.canonicalFile) return 0
        createEntry(dest)
        val pairsList = SUBFOLDERS.flatMap { t -> File(from, t).listFiles { f -> f.isFile && Wifi.FILE_NAME.matches(f.name) }.orEmpty().sortedBy { it.name }.map { it to File(File(dest, t), it.name) } }
        pairsList.firstOrNull { (a, b) -> b.exists() && !(a.length() == b.length() && a.readBytes().contentEquals(b.readBytes())) }?.let { throw IOException(tr("There is already a different collection there ({0}). Please use an empty folder.", it.second.name)) }
        val new = pairsList.filter { !it.second.exists() }
        for ((a, b) in new) { val tmp = File(b.parentFile, ".${b.name}.tmp"); val d = a.readBytes(); tmp.outputStream().use { it.write(d); it.fd.sync() }
            if (tmp.length() != a.length() || !tmp.renameTo(b)) { tmp.delete(); throw IOException(tr("{0} not transferred", b.name)) } }
        return new.size
    }
}
