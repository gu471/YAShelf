package de.gu471.yashelf

import java.io.File
import java.io.IOException

/** Einstellungen dieses Geräts als Zeilen `name⇥wert`. Werden nicht abgeglichen. */
class Einstellungen(private val datei: File) {
    private val werte = LinkedHashMap<String, String>().apply { if (datei.isFile) datei.readLines().forEach { z -> if (!z.startsWith("#") && '\t' in z) put(z.substringBefore('\t'), z.substringAfter('\t')) } }
    @Synchronized operator fun get(name: String): String? = werte[name]
    @Synchronized fun setzen(vararg neu: Pair<String, String>) {
        neu.forEach { (n, w) -> require('\n' !in w && '\t' !in n) { "Zeilenumbruch in $n" } }
        datei.parentFile.mkdirs(); val tmp = File(datei.parentFile, ".${datei.name}.tmp"); val alle = werte + neu
        tmp.outputStream().use { it.write(("# Einstellungen von YAShelf auf diesem Gerät\n" + alle.entries.joinToString("") { (n, w) -> "$n\t$w\n" }).encodeToByteArray()); it.fd.sync() }
        if (!tmp.renameTo(datei)) { tmp.delete(); throw IOException(tr("Umbenennen nach {0} fehlgeschlagen", datei)) }
        werte += neu
    }
}
