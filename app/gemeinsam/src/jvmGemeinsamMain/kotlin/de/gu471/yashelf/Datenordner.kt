package de.gu471.yashelf

import java.io.File
import java.io.IOException

/** Ordner mit `pakete/` und `cover/`: prüfen und in einen anderen kopieren. */
object Datenordner {
    private val TEILE = listOf("cover", "pakete")   // Cover zuerst, die Pakete verweisen darauf
    fun hatDaten(o: File) = File(o, "pakete").list().orEmpty().any { it.endsWith(".jsonl") }

    /** Aus der Auswahl den Ordner machen, der es wirklich wird: In einen Ordner mit fremden Dateien kommt ein Unterordner „YAShelf“. Wirft mit verständlicher Meldung. */
    fun ziel(eingabe: String, zuhause: File): File {
        val t = eingabe.trim(); val f = if (t == "~" || t.startsWith("~/")) File(zuhause, t.drop(2)) else File(t)
        if (!f.isAbsolute) throw IOException(tr("Bitte den ganzen Pfad angeben, zum Beispiel {0}", File(zuhause, "YAShelf")))
        if (f.exists() && !f.isDirectory) throw IOException(tr("{0} ist kein Ordner", f))
        val o = f.normalize(); val fremd = o.list().orEmpty().any { !it.startsWith(".") && it !in TEILE }
        return if (fremd && !File(o, "pakete").isDirectory) File(o, "YAShelf") else o
    }

    /** Anlegen und eine Probedatei schreiben. */
    fun anlegen(o: File) {
        for (d in TEILE.map { File(o, it) }) if (!d.isDirectory && !d.mkdirs()) throw IOException(tr("Ordner {0} nicht anlegbar", d))
        val p = File(o, ".probe-${System.nanoTime()}"); try { p.writeText("x") } catch (e: IOException) { throw IOException(tr("In {0} lässt sich nichts speichern", o), e) } finally { p.delete() }
    }

    /**
     * Kopiert, was in [nach] fehlt; der alte Ordner bleibt unberührt. Dateien ändern sich nie, gleicher Name heißt gleicher Inhalt.
     * Stimmt das nicht, gehören die Ordner zu verschiedenen Sammlungen: Dann wird nichts kopiert.
     */
    fun kopieren(von: File, nach: File): Int {
        if (von.canonicalFile == nach.canonicalFile) return 0
        anlegen(nach)
        val paare = TEILE.flatMap { t -> File(von, t).listFiles { f -> f.isFile && Wlan.DATEINAME.matches(f.name) }.orEmpty().sortedBy { it.name }.map { it to File(File(nach, t), it.name) } }
        paare.firstOrNull { (a, b) -> b.exists() && !(a.length() == b.length() && a.readBytes().contentEquals(b.readBytes())) }?.let { throw IOException(tr("Dort liegt schon eine andere Sammlung ({0}). Bitte einen leeren Ordner nehmen.", it.second.name)) }
        val neu = paare.filter { !it.second.exists() }
        for ((a, b) in neu) { val tmp = File(b.parentFile, ".${b.name}.tmp"); val d = a.readBytes(); tmp.outputStream().use { it.write(d); it.fd.sync() }
            if (tmp.length() != a.length() || !tmp.renameTo(b)) { tmp.delete(); throw IOException(tr("{0} nicht übertragen", b.name)) } }
        return neu.size
    }
}
