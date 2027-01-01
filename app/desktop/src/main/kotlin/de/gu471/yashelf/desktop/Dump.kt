package de.gu471.yashelf.desktop

import de.gu471.yashelf.*
import de.gu471.yashelf.collection.books.*
import java.io.File

/** Everything the app makes of the data in [folder] (a copy with `localDir` and `packagesDir`), as text: for comparing before and after a refactoring. */
fun dump(folder: File): String = buildString {
    val s = Store(File(folder, "local"), File(folder, "packages"), "dump"); val b = s.load(); val all = b.items
    appendLine("${all.size} entries, problems ${s.problems}"); appendLine("Genres: ${b.genres}")
    for (x in all) { appendLine("## ${x.id}"); Books.fields.sortedBy { it.key }.forEach { f -> val w = x[f]; appendLine("${f.key}=${w.replace("\n", "\\n")}") } }
    for (n in Books.sortings) for (ab in listOf(false, true)) appendLine("sorted ${n.name} $ab: ${Listing.sortedItems(all, n, ab).joinToString(" ") { it.id }}")
    fun hits(name: String, f: Filter) = appendLine("$name: ${all.filter { Listing.matchesSelection(it, f, Books) }.joinToString(" ") { it.id }}")
    for (w in listOf("roman", "der mars", "978", "verlag", "sf", "tag")) hits("search $w", Filter(w))
    hits("read", Filter(done = true)); hits("unread", Filter(done = false)); hits("without genre", Filter(genres = Selection(without = true))); hits("without tag", Filter(tags = Selection(without = true)))
    for (a in all.flatMap { it.authors }.distinct().sorted()) hits("author $a", Filter(grouping = Books.AUTHORS to a))
    for (r in all.map { it.series }.filter { it.isNotEmpty() }.distinct().sorted()) { hits("series $r", Filter(grouping = Field.SERIES to r)); appendLine("missing: ${Listing.missingVolumes(all.filter { it.series == r })}") }
}
