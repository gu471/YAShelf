package de.gu471.yashelf.desktop

import de.gu471.yashelf.*
import de.gu471.yashelf.collection.books.*
import java.io.File

/** Everything the app makes of the data in [folder] (a copy with `localDir` and `packagesDir`), as text: for comparing before and after a refactoring. */
fun dump(folder: File): String = buildString {
    val s = Store(File(folder, "lokal"), File(folder, "pakete"), "abzug"); val b = s.load(); val all = b.items
    appendLine("${all.size} Einträge, Probleme ${s.problems}"); appendLine("Genres: ${b.genres}")
    for (x in all) { appendLine("## ${x.id}"); Books.fields.sortedBy { it.secretKey }.forEach { f -> val w = x[f]; appendLine("${f.secretKey}=${w.replace("\n", "\\n")}") } }
    for (n in Books.sortings) for (ab in listOf(false, true)) appendLine("sortiert ${n.name} $ab: ${Listing.sortedItems(all, n, ab).joinToString(" ") { it.id }}")
    fun hits(name: String, f: Filter) = appendLine("$name: ${all.filter { Listing.matchesSelection(it, f, Books) }.joinToString(" ") { it.id }}")
    for (w in listOf("roman", "der mars", "978", "verlag", "sf", "tag")) hits("suche $w", Filter(w))
    hits("gelesen", Filter(done = true)); hits("ungelesen", Filter(done = false)); hits("ohne genre", Filter(genres = Selection(without = true))); hits("ohne tag", Filter(tags = Selection(without = true)))
    for (a in all.flatMap { it.authors }.distinct().sorted()) hits("autor $a", Filter(grouping = Books.AUTHORS to a))
    for (r in all.map { it.series }.filter { it.isNotEmpty() }.distinct().sorted()) { hits("reihe $r", Filter(grouping = Field.SERIES to r)); appendLine("fehlt: ${Listing.missingVolumes(all.filter { it.series == r })}") }
}
