package de.gu471.yashelf

/** Comparison form: lower case, umlauts as in everyday phone book use (ä = a, ß = ss), characters like "’" or "." don't matter. */
fun sortForm(s: String): String = buildString {
    for (c in s.lowercase()) when (c) {
        'ä', 'à', 'á', 'â' -> append('a'); 'ö', 'ó', 'ô' -> append('o'); 'ü', 'ú', 'û' -> append('u')
        'é', 'è', 'ê', 'ë' -> append('e'); 'í', 'î', 'ï' -> append('i'); 'ç' -> append('c'); 'ñ' -> append('n'); 'ß' -> append("ss")
        else -> if (c.isLetterOrDigit()) append(c) else if (isNotEmpty() && last() != ' ') append(' ')
    }
}.trim()

/** For comparing series names: "Adam's Welt-Serie" and "Adam’s Welt" are the same series. */
fun seriesForm(s: String): String = sortForm(s).let { it.removeSuffix(" serie").removeSuffix(" reihe").removeSuffix(" series").ifEmpty { it } }

/** For sorting: numbers by their value, "Parabel 2" before "Parabel 10". */
fun sortKey(s: String): String = Regex("""\d+""").replace(sortForm(s)) { it.value.padStart(8, '0') }

/** Title for sorting. If it starts with the series name, the volume number counts there: "Parabel: Am Rand" (volume 1) before "Parabel 2". */
fun titleKey(b: Item): String {
    val t = sortKey(b.title); val r = sortKey(b.series); val z = b.volumeNumber
    if (r.isEmpty() || z == null || !(t == r || t.startsWith("$r "))) return t
    return "$r ${z.toInt().toString().padStart(8, '0')} ${((z % 1) * 100).toInt().toString().padStart(2, '0')} $t"
}

/** "Philine P. Pohlmann" → "pohlmann philine p". */
fun surnameFirstForm(name: String): String = sortForm(name.substringAfterLast(' ') + " " + name.substringBeforeLast(' ', ""))

/** One way of sorting; [value] null = no value, always goes at the end. */
class Sorting(val name: String, private val labelText: () -> String, val value: (Item) -> Comparable<*>?) {
    val displayText get() = labelText()
    companion object {
        /** Sorting by a field, according to its type; lists count by their first item, predefined genres by the name on the screen. */
        fun by(f: Field, displayText: String? = null) = Sorting(f.key.uppercase(), { displayText?.let { tr(it) } ?: f.name }) { e -> when (f.kind) {
            Kind.NUMERIC -> e[f].toIntOrNull(); Kind.RATING -> e[f].toDoubleOrNull(); Kind.YES_NO -> e[f] == "yes"; Kind.DATE -> e[f].ifEmpty { null }
            Kind.LIST -> e.listing(f).firstOrNull()?.let { sortForm(if (f == Field.GENRES) tr(it) else it) }; else -> e[f].ifEmpty { null }?.let(::sortForm) } }
        fun byPerson(displayText: String, f: Field) = Sorting("PERSON", { tr(displayText) }) { e -> e.listing(f).firstOrNull()?.let(::surnameFirstForm) }
        val TITLE = Sorting("TITLE", { tr("Title") }, ::titleKey); val SERIES = Sorting("SERIES", { tr("Series and volume") }) { it.series.ifEmpty { null }?.let(::sortKey) }
        val PUBLISHED = by(Field.PUBLISHED); val GENRE = by(Field.GENRES, "Genre"); val RATING = by(Field.RATING); val ADDED = by(Field.ADDED); val LENT = by(Field.LENT_ON)
    }
}

/** Selected genres or tags. [requireAll]: all [values] must be present, otherwise one is enough. [without]: only those that have none. */
data class Selection(val values: Set<String> = emptySet(), val requireAll: Boolean = true, val without: Boolean = false) {
    constructor(value: String) : this(setOf(value))
    val isActive get() = without || values.isNotEmpty()
    fun matchesSelection(l: List<String>) = if (without) l.isEmpty() else values.isEmpty() || if (requireAll) l.containsAll(values) else l.any { it in values }
    fun toggle(w: String) = copy(values = if (w in values) values - w else values + w, without = false)
}

/** All restrictions apply together; null = don't care, for [genre] and [tag] empty = entries without. [grouping] = this value is in this field (author, series …). */
data class Filter(val search: String = "", val done: Boolean? = null, val genres: Selection = Selection(), val tags: Selection = Selection(), val grouping: Pair<Field, String>? = null, val lent: Boolean = false)

object Listing {
    /** Every search word must occur somewhere in the entry (also as part of a word). A whole number (ISBN …) works with and without hyphens. */
    fun matchesSelection(e: Item, f: Filter, s: CollectionType): Boolean {
        if (f.done != null && s.done(e) != f.done) return false
        if (!f.genres.matchesSelection(e.genres) || !f.tags.matchesSelection(e.tags)) return false
        if (f.lent && e.lentTo.isEmpty()) return false
        f.grouping?.let { (field, value) -> if (if (field.kind == Kind.LIST) value !in e.listing(field) else value != e[field]) return false }
        if (f.search.isBlank()) return true
        s.parseNumber(f.search)?.let { return s.number(e) == it }
        val text = sortForm(s.fields.filter { it.searchable && it != Field.GENRES }.joinToString(" ") { e[it] } + " " + e.genres.joinToString(" ", transform = s::genreLabel))
        return sortForm(f.search).split(' ').all { it in text }
    }

    /** Sorted; entries without a value always come last, even when descending. On a tie: series/volume, then title. */
    fun sortedItems(items: List<Item>, by: Sorting, descending: Boolean = false): List<Item> {
        val value = by.value
        val afterwards = compareBy<Item>({ sortKey(it.series) }, { it.volumeNumber ?: Double.MAX_VALUE }, { sortKey(it.title) }, { it.id })
        val (including, without) = items.partition { value(it) != null }
        @Suppress("UNCHECKED_CAST")   // for each sort order, value() always returns the same type
        val primary = Comparator<Item> { a, b -> compareValues(value(a) as Comparable<Any>, value(b) as Comparable<Any>) }
        return including.sortedWith((if (descending) primary.reversed() else primary).then(afterwards)) + without.sortedWith(afterwards)
    }

    /** The same work in another edition: same title and a shared person by last name (if missing, the title alone counts). */
    fun otherEdition(items: List<Item>, b: Item, s: CollectionType): Item? {
        fun names(x: Item) = s.peopleField(x).map { sortForm(it).substringAfterLast(' ') }.toSet()
        val t = sortForm(b.title); if (t.isEmpty()) return null
        return items.firstOrNull { x -> (sortForm(x.title) == t || x.subtitle.isNotEmpty() && sortForm(x.title + " " + x.subtitle) == t || b.subtitle.isNotEmpty() && sortForm(b.title + " " + b.subtitle) == sortForm(x.title)) &&
            (names(x).isEmpty() || names(b).isEmpty() || names(x).any { it in names(b) }) }
    }

    /** The same title by the same person, once with and once without a number: probably recorded twice. Two with numbers are different editions. */
    fun duplicate(items: List<Item>, b: Item, s: CollectionType): Item? = otherEdition(items.filter { it.id != b.id && s.number(it).isEmpty() != s.number(b).isEmpty() }, b, s)

    /** Things fetched from the network: if the series already exists under a slightly different name, the existing one applies (if several, the most frequent). */
    fun harmonizeSeries(items: List<Item>, new: Item): Item { if (new.series.isEmpty()) return new; val k = seriesForm(new.series)
        return items.filter { seriesForm(it.series) == k }.groupingBy { it.series }.eachCount().maxByOrNull { it.value }?.let { new.including(Field.SERIES, it.key) } ?: new }

    /** Gaps in a series: volumes from 1 to the highest one owned that are missing. */
    fun missingVolumes(items: List<Item>): List<Int> {
        val present = items.mapNotNull { it.volumeNumber }.filter { it % 1.0 == 0.0 }.map { it.toInt() }.toSet()
        return (1..(present.maxOrNull() ?: 0).coerceAtMost(200)).filter { it !in present }
    }
}
