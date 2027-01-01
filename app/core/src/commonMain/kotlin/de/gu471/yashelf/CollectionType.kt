package de.gu471.yashelf

import de.gu471.yashelf.collection.books.Books

/** All collections of the app. Registering a new one = one line here, plus its data source in `DataSources.kt` (guide: BUILD-A-COLLECTION.md). */
val COLLECTIONS: List<CollectionType> = listOf(Books)

/** Done or not: read, watched, listened to … */
class StatusFlag(val field: Field, private val done: String, private val opened: String) { val yesLabel get() = tr(done); val noLabel get() = tr(opened) }

/** Describes what is being collected. The core (scanning, list, search, editing, storage, sync) follows it and knows nothing about books itself. */
abstract class CollectionType(
    /** Stored in the files and must never change; a–z only. */
    val key: String, private val singularKey: String, private val many: String) {
    val singular get() = tr(singularKey); val plural get() = tr(many)
    /** In the order of the edit page. Series, genres and text photo exist if the field is included. */
    abstract val fields: List<Field>
    /** Field with the number from the barcode, e.g. ISBN. */
    abstract val number: Field
    /** Barcode or input → number in a fixed form; null = does not belong here. */
    abstract fun parseNumber(text: String): String?
    /** Fixed id: if the same item is created on two devices, it is thereby automatically one. */
    open fun entryId(number: String) = "$key-$number"
    /** Number from read text (camera), including one printed without a barcode; null = none in it. Belongs to [numberInText]. */
    open fun numberFromText(text: String): String? = null
    open val numberInText = false
    /**
     * Id for items without a number, from title and person: the same on all devices, whether "Adam, Eva" or "Eva Adam". Stored in the files, the computation
     * (FNV-1a, 64 bit) must never change. If the title is corrected later, the id stays.
     */
    fun identifierWithoutNumber(title: String, person: String): String { var h = 0xcbf29ce484222325uL
        for (b in (sortForm(title) + "|" + sortForm(person).split(' ').sorted().joinToString(" ")).encodeToByteArray()) h = (h xor b.toUByte().toULong()) * 0x100000001b3uL
        return "$key-without-" + h.toString(16).padStart(16, '0') }
    open val statusFlag: StatusFlag? = null
    /** Who made it (authors, performers); a list, clickable, sorted by last name. */
    open val peopleField: Field? = null
    /** Default for the genre list, extendable in the app. */
    open val genres: List<String> = emptyList()
    /** Additional names for predefined genres during import, as [sortForm]. */
    open val genreVocabulary: Map<String, String> = emptyMap()
    /** Import: is there more in the title, e.g. "Titel (Reihe, #2)"? */
    open fun splitTitle(title: String): Map<Field, String> = emptyMap()
    open val sortings: List<Sorting> get() = listOf(Sorting.TITLE)
    /** Is there a data source on the network? */
    open val fromNetwork = false
    /** Fields that are the same in every edition (title, author, series – not pages or publisher). Empty = no search for other editions. */
    open val workFields: List<Field> = emptyList()
    open val texts: Wording get() = Wording(this)

    /** Predefined genres are stored in English in the files and only translated for display; your own stay as they are. */
    fun genreLabel(g: String) = if (g in genres) tr(g) else g
    fun field(key: String) = fields.firstOrNull { it.key == key }
    fun number(e: Item) = e[number]
    fun peopleField(e: Item) = peopleField?.let(e::listing).orEmpty()
    fun done(e: Item) = statusFlag?.let { e[it.field] == "yes" } ?: false
    fun name(e: Item) = e.title.ifEmpty { "${number.name} ${number(e)}" }
    /** What every item should have and is still empty here ("What is missing" overview). */
    fun missing(e: Item): List<Field> = listOfNotNull(Field.TITLE, peopleField, Field.COVER, Field.DESCRIPTION, Field.GENRES).mapNotNull { f -> fields.firstOrNull { it == f } }.filter { e[it].isEmpty() }
    fun detailsMissing(e: Item) = missing(e).any { it != Field.COVER }
    /** Can the network help here? Whether it is still worth it after the last search is told by [Item.searched]. */
    fun completable(e: Item) = fromNetwork && number(e).isNotEmpty() && missing(e).isNotEmpty()
    /** Does searching for another edition help? Only if title or person is missing. */
    fun editionSearchable(e: Item) = workFields.isNotEmpty() && (e.title.isEmpty() || peopleField != null && peopleField(e).isEmpty())
    /** Id of the extendable genre list in the files; the one for books is older than the collections. */
    val genreList get() = if (this === COLLECTIONS.first()) GENRE_LIST else "$GENRE_LIST-$key"
}

/** Labels that depend on the collection, in English in `tr(…)`; translations are in `languages/`. The defaults manage without an article; a collection overrides whatever can be worded more nicely. */
open class Wording(private val s: CollectionType) {
    open val search get() = tr("Title, tag, {0} …", s.number.name)
    open val isBlankResult get() = tr("No {0:lower} yet.", s.plural)
    open val noHit get() = tr("Nothing matches the search and filters.")
    open val person get() = s.peopleField?.name.orEmpty()
    open val withoutPerson get() = ""
    open val newHint get() = tr("Enter the {0}.", s.number.name)
    open val numberExample get() = ""
    open val deleteQuestion get() = tr("Really delete this {0:lower}?", s.singular)
    /** One-time notice about content from the network; shown until you click it away. */
    open val networkNotice get() = tr("Images and descriptions come from the internet. Others hold the rights: please use them for your own collection only and do not publish them.")
    open val scanHintText get() = tr("Hold the barcode in front of the camera, one after another.")
}
