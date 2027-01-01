package de.gu471.yashelf

/** Fetches data for a number (ISBN, EAN …) from the network. Runs in the background, so it may wait. */
interface DataSource {
    /** [item] = only what was found. [errorText]: sources that could not be reached (not the same as "no match"). */
    data class Found(val item: Item, val picture: ByteArray?, val errorText: List<String>) { val throttled get() = errorText.any { "(429)" in it }; val isBlankResult get() = item.title.isEmpty() && picture == null }
    /** Only fetch what is needed: sources throttle after many requests (429). */
    fun searchFor(number: String, withPicture: Boolean = true, withDetails: Boolean = true, withBlurb: Boolean = true): Found
    /** Results of a search by title and person, so mostly other editions. [errorText] null = the source answered. */
    class Editions(val hits: List<Item>, val errorText: String? = null)
    /** For items whose number no source knows; belongs to [CollectionType.workFields]. */
    fun editions(title: String, person: String): Editions = Editions(emptyList())
}

/**
 * New entry without a number. [exact] = this is the edition at hand, so publisher, year and pages are correct too; otherwise only [CollectionType.workFields].
 * The number of the result is never taken over: the item itself doesn't have one, after all.
 */
fun CollectionType.withoutNumber(edition: Item, exact: Boolean): Item =
    Item(identifierWithoutNumber(edition.title, peopleField(edition).firstOrNull().orEmpty()), edition.fieldValues.filterKeys { it != number && (exact || it in workFields) })

/**
 * Turn two entries for the same item into one. Where both have something, [keep] wins; lists and personal notes are merged, it counts as done
 * if either of them was, and the earlier date is used as the date added.
 */
fun CollectionType.mergedInto(keep: Item, removed: Item): Item {
    var e = completedWith(keep, removed)
    for (f in listOfNotNull(Field.TAGS, Field.GENRES, Field.KEYWORDS).filter { it in fields }) e = e.including(f, (keep.listing(f) + removed.listing(f)).distinctBy(::sortForm).joinedText())
    if (keep.note.isNotEmpty() && removed.note.isNotEmpty() && removed.note !in keep.note) e = e.including(Field.NOTE, keep.note + "\n\n" + removed.note)
    e = e.including(Field.WISH, if (keep.wish && removed.wish) "ja" else "")   // one of them is there
    val loanSource = if (keep.lentTo.isNotEmpty()) keep else removed; e = e.including(Field.LENT_TO, loanSource.lentTo).including(Field.LENT_ON, if (loanSource.lentTo.isEmpty()) "" else loanSource.lentOn)   // Name and date belong together
    listOf(keep.added, removed.added).filter { it.isNotEmpty() }.minOrNull()?.let { e = e.including(Field.ADDED, it) }
    return e
}

/** Each work only once, in the given order. */
fun CollectionType.uniqueWorks(hits: List<Item>) = hits.distinctBy { e -> workFields.map { sortForm(e[it]) } }

/** What [old] can take over from another edition: only empty fields, and only those that are the same in every edition. */
fun CollectionType.fromEdition(old: Item, edition: Item): Map<Field, String> {
    val new = completedWith(old, Item(edition.id, edition.fieldValues.filterKeys { it in workFields }))
    return fields.filter { new[it] != old[it] }.associateWith { new[it] }
}

/** Only fill empty fields of [old]; your own data is never overwritten. */
fun CollectionType.completedWith(old: Item, new: Item): Item = fields.fold(old) { b, f ->
    // The volume belongs to the series: only take both over together, otherwise you get "Volume 3" with no series or the wrong one
    if ((f == Field.SERIES || f == Field.BAND) && (old.series.isNotEmpty() || old.volume.isNotEmpty())) b
    // "Parabel 3: Ebbe" already contains the subtitle
    else if (f == Field.SUBTITLE && sortForm(new.subtitle) in sortForm(old.title.ifEmpty { new.title })) b
    else if (b[f].isEmpty() && new[f].isNotEmpty()) b.including(f, new[f]) else b }
