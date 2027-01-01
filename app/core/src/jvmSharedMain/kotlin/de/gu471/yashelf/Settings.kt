package de.gu471.yashelf

import java.io.File
import java.io.IOException

/** Settings of this device as lines `name⇥value`. Not synced. */
class Settings(private val file: File) {
    private val values = LinkedHashMap<String, String>().apply { if (file.isFile) file.readLines().forEach { z -> if (!z.startsWith("#") && '\t' in z) put(z.substringBefore('\t'), z.substringAfter('\t')) } }
    @Synchronized operator fun get(name: String): String? = values[name]
    @Synchronized fun assign(vararg new: Pair<String, String>) {
        new.forEach { (n, w) -> require('\n' !in w && '\t' !in n) { "Line break in $n" } }
        file.parentFile.mkdirs(); val tmp = File(file.parentFile, ".${file.name}.tmp"); val all = values + new
        tmp.outputStream().use { it.write(("# YAShelf settings on this device\n" + all.entries.joinToString("") { (n, w) -> "$n\t$w\n" }).encodeToByteArray()); it.fd.sync() }
        if (!tmp.renameTo(file)) { tmp.delete(); throw IOException(tr("renaming to {0} failed", file)) }
        values += new
    }
}
