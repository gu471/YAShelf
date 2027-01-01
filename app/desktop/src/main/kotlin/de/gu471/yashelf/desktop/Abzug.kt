package de.gu471.yashelf.desktop

import de.gu471.yashelf.*
import de.gu471.yashelf.sammlung.buecher.*
import java.io.File

/** Alles, was die App aus den Daten in [ordner] (Kopie mit `lokal` und `pakete`) macht, als Text: zum Vergleich vor und nach einem Umbau. */
fun abzug(ordner: File): String = buildString {
    val s = Speicher(File(ordner, "lokal"), File(ordner, "pakete"), "abzug"); val b = s.laden(); val alle = b.eintraege
    appendLine("${alle.size} Einträge, Probleme ${s.probleme}"); appendLine("Genres: ${b.genres}")
    for (x in alle) { appendLine("## ${x.id}"); Buecher.felder.sortedBy { it.schluessel }.forEach { f -> val w = x[f]; appendLine("${f.schluessel}=${w.replace("\n", "\\n")}") } }
    for (n in Buecher.sortierungen) for (ab in listOf(false, true)) appendLine("sortiert ${n.name} $ab: ${Liste.sortiert(alle, n, ab).joinToString(" ") { it.id }}")
    fun treffer(name: String, f: Filter) = appendLine("$name: ${alle.filter { Liste.passt(it, f, Buecher) }.joinToString(" ") { it.id }}")
    for (w in listOf("roman", "der mars", "978", "verlag", "sf", "tag")) treffer("suche $w", Filter(w))
    treffer("gelesen", Filter(erledigt = true)); treffer("ungelesen", Filter(erledigt = false)); treffer("ohne genre", Filter(genres = Auswahl(ohne = true))); treffer("ohne tag", Filter(tags = Auswahl(ohne = true)))
    for (a in alle.flatMap { it.autoren }.distinct().sorted()) treffer("autor $a", Filter(gruppe = Buecher.AUTOREN to a))
    for (r in alle.map { it.reihe }.filter { it.isNotEmpty() }.distinct().sorted()) { treffer("reihe $r", Filter(gruppe = Feld.REIHE to r)); appendLine("fehlt: ${Liste.fehlendeBaende(alle.filter { it.reihe == r })}") }
}
