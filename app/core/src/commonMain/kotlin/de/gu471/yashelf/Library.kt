package de.gu471.yashelf

/** One input: a field of an entry (or [GENRE_LIST]) gets a value. [device] + [number] are unique. */
data class Change(val id: String, val field: String, val value: String, val timestamp: Long, val device: String, val number: Long)

/** Id of the extendable genre list; field = name of the genre, value = "yes" (present) or empty (removed). */
const val GENRE_LIST = "genre-list"
/** Field "deleted" = "yes" hides an entry; creating it again later sets it back to empty. */
const val DELETED = "deleted"

/** Field "sammlung" = [CollectionType.key]; if it is missing, it is a book (as are all files from before collections existed). */
const val COLLECTION = "collection"

/** Entries and genres of a [CollectionType] from the changes of all devices. For each field the latest input wins. */
class Library private constructor(val collection: CollectionType, /** Wishes too; for looking up an id or number. */ val all: List<Item>, private val genreNames: List<String>,
    /** The trash, most recently deleted first. */ val deleted: List<Item>) {
    /** By the name on the screen, so the order depends on the language. */
    val genres get() = genreNames.sortedBy { sortForm(collection.genreLabel(it)) }
    /** What is really there. All counting and listing starts from this. */
    val items = all.filter { !it.wish }
    val wishes = all.filter { it.wish }
    fun item(id: String) = all.firstOrNull { it.id == id }
    /** The entries of the same list as [e]: wishes or owned items. */
    fun sameListing(e: Item) = if (e.wish) wishes else items
    companion object {
        internal val NEWER = compareBy<Change>({ it.timestamp }, { it.device }, { it.number })

        /** The latest input for each id and field. */
        fun effective(changes: Collection<Change>): Map<String, Map<String, Change>> { val effectiveMap = HashMap<String, HashMap<String, Change>>()
            for (a in changes) effectiveMap.getOrPut(a.id) { HashMap() }.let { f -> val old = f[a.field]; if (old == null || NEWER.compare(a, old) > 0) f[a.field] = a }
            return effectiveMap }

        fun of(changes: Collection<Change>, collection: CollectionType = COLLECTIONS.first()): Library {
            val effectiveMap = effective(changes)
            val own = effectiveMap[collection.genreList].orEmpty().mapValues { it.value.value == "yes" }
            val (removed, present) = effectiveMap.entries.filter { (id, f) -> !id.startsWith(GENRE_LIST) && (f[COLLECTION]?.value ?: COLLECTIONS.first().key) == collection.key }.partition { it.value[DELETED]?.value == "yes" }
            fun item(x: Map.Entry<String, Map<String, Change>>) = Item(x.key, x.value.values.mapNotNull { a -> collection.field(a.field)?.let { it to it.normalizeValue(a.value) } }.toMap())
            val items = present.map(::item); val deleted = removed.sortedWith(compareByDescending(NEWER) { it.value.getValue(DELETED) }).map(::item).filter { it.title.isNotEmpty() || collection.number(it).isNotEmpty() }
            val genres = (collection.genres + own.keys).filter { own[it] != false } + items.flatMap { it.genres }
            return Library(collection, items.sortedBy { it.id }, genres.distinct(), deleted)
        }
    }
}
