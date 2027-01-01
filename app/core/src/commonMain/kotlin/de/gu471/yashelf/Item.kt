package de.gu471.yashelf

/** What a field contains. Input, validation, display and sorting follow from this. */
enum class Kind(private val explanation: String = "") { TEXT, MULTILINE_TEXT, LIST(" (one per line)"), NUMERIC, DATE(" (YYYY or YYYY-MM-DD)"), YES_NO, RATING(" (0 to 5)");
    val extraInfo get() = tr(explanation) }

/**
 * A field of a [CollectionType]. [key] is stored in the files and must never change; two fields with the same key are equal.
 * [input]: on the edit page, [info]: in the small table of the detail page, [searchable]: covered by the search.
 */
class Field(val key: String, private val displayName: String, val kind: Kind = Kind.TEXT, val input: Boolean = true, val info: Boolean = false, val searchable: Boolean = kind !in setOf(Kind.NUMERIC, Kind.YES_NO, Kind.RATING)) {
    val name get() = tr(displayName)
    /** Name per UI language, for recognizing columns. */
    val names get() = TRANSLATIONS.mapNotNull { (k, t) -> t[displayName]?.let { k to it } } + ("en" to displayName)
    override fun equals(other: Any?) = other is Field && other.key == key
    override fun hashCode() = key.hashCode()
    override fun toString() = key

    /** Stored form; unreadable input becomes empty. Lists: one item per line. */
    fun normalizeValue(w: String): String = when (kind) {
        Kind.TEXT, Kind.MULTILINE_TEXT, Kind.DATE -> w
        Kind.LIST -> w.asLines().joinedText()
        Kind.NUMERIC -> w.toIntOrNull()?.toString().orEmpty()
        Kind.YES_NO -> if (w == "yes") "yes" else ""
        Kind.RATING -> w.toDoubleOrNull()?.toString().orEmpty()
    }
    /** Validate input: error text or null. */
    fun checkNow(w: String): String? = when {
        w.isEmpty() -> if (this == TITLE) tr("The title must not be empty.") else null
        kind == Kind.NUMERIC && (w.toIntOrNull() ?: 0) < 1 -> tr("{0}: please enter a number.", name)
        kind == Kind.RATING && (w.replace(',', '.').toDoubleOrNull() ?: -1.0) !in 0.0..5.0 -> tr("{0}: please enter 0 to 5.", name)
        kind == Kind.DATE && !Regex("""\d{4}(-\d\d-\d\d)?""").matches(w) -> tr("{0}: please enter 2024 or 2024-05-31.", name)
        else -> null
    }
    fun displayText(w: String): String = if (w.isEmpty()) "" else when (kind) {
        Kind.DATE -> formatDate(w); Kind.LIST -> w.asLines().joinToString(", "); Kind.RATING -> tr("{0} of 5", if (Language.isGerman) w.replace('.', ',') else w); else -> w }

    /** Fields the core knows itself. A collection takes the ones it needs; [withName] only changes the label. */
    companion object {
        val TITLE = Field("title", "Title"); val SUBTITLE = Field("subtitle", "Subtitle")
        val SERIES = Field("series", "Series"); val VOLUME = Field("volume", "Volume", searchable = false)
        val DESCRIPTION = Field("description", "Description", Kind.MULTILINE_TEXT); val NOTE = Field("note", "My notes", Kind.MULTILINE_TEXT)
        val PUBLISHED = Field("published", "Published", Kind.DATE, info = true); val RATING = Field("rating", "Rating", Kind.RATING, info = true)
        val GENRES = Field("genres", "Genres", Kind.LIST, input = false); val TAGS = Field("tags", "Tags", Kind.LIST, input = false)
        val ADDED = Field("added", "Added", Kind.DATE, input = false, info = true, searchable = false)
        /** File name in the folder `data/cover`. */
        val COVER = Field("cover", "Cover", input = false, searchable = false)
        /** Subject headings from the network, suggestions for tags. */
        val KEYWORDS = Field("keywords", "Keywords", Kind.LIST, input = false)
        /** Photo of the description (folder `data/cover`) still waiting for text recognition on the computer. */
        val TEXT_PHOTO = Field("textphoto", "Text photo", input = false, searchable = false)
        /** Date of the last complete online search; whatever is still missing after that is not known to any source. */
        val SEARCHED = Field("searched", "Last searched", Kind.DATE, input = false, searchable = false)
        /** "yes" = only on the wishlist, not there yet. */
        val WISH = Field("wish", "Wish", Kind.YES_NO, input = false)
        /** Who currently has the item and since when; empty = it is there. Both are only set together. */
        val LENT_TO = Field("lentto", "Lent to", input = false); val LENT_ON = Field("lentsince", "Lent on", Kind.DATE, input = false, searchable = false)
        /** Order = order on the edit page. */
        val ADMIN_FIELDS = listOf(ADDED, COVER, KEYWORDS, GENRES, TAGS, SEARCHED, WISH, LENT_TO, LENT_ON)
    }
    fun withName(name: String) = Field(key, name, kind, input, info, searchable)
}

/** An item of a collection, as it results from all changes ([Library]). Only filled fields are in [values]. */
class Item(val id: String, values: Map<Field, String>) {
    val values: Map<Field, String> = values.filterValues { it.isNotEmpty() }
    operator fun get(f: Field): String = values[f].orEmpty()
    fun listing(f: Field): List<String> = this[f].asLines()
    fun including(f: Field, w: String) = Item(id, values + (f to f.normalizeValue(w)))
    override fun equals(other: Any?) = other is Item && other.id == id && other.values == values
    override fun hashCode() = id.hashCode() * 31 + values.hashCode()
    override fun toString() = "$id $values"

    val title get() = this[Field.TITLE]; val subtitle get() = this[Field.SUBTITLE]; val published get() = this[Field.PUBLISHED]
    val series get() = this[Field.SERIES]
    /** Text, because there is also "1.5" or "omnibus"; sorting uses [volumeNumber]. */
    val volume get() = this[Field.VOLUME]
    val volumeNumber: Double? get() = volume.replace(',', '.').toDoubleOrNull()
    val seriesWithVolume: String get() = if (series.isEmpty() || volume.isEmpty()) series else "$series · " + tr("Vol. {0}", volume)
    val description get() = this[Field.DESCRIPTION]; val note get() = this[Field.NOTE]
    val genres get() = listing(Field.GENRES); val tags get() = listing(Field.TAGS); val keywords get() = listing(Field.KEYWORDS)
    val rating: Double? get() = this[Field.RATING].toDoubleOrNull(); val added get() = this[Field.ADDED]
    val cover get() = this[Field.COVER]; val textPhoto get() = this[Field.TEXT_PHOTO]; val searched get() = this[Field.SEARCHED]; val wish get() = this[Field.WISH] == "yes"
    /** Name or empty. A wish is not there and therefore never lent out. */
    val lentTo get() = if (wish) "" else this[Field.LENT_TO]; val lentOn get() = this[Field.LENT_ON]
}

fun List<String>.joinedText() = joinToString("\n")
fun String.asLines() = split('\n').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
/** Typed date, "1.1.2027" or "2027-01-01", into the stored form; null = not a valid date. */
fun parseDate(text: String): String? { val t = text.trim()
    val (j, m, d) = (Regex("""(\d{4})-(\d\d?)-(\d\d?)""").matchEntire(t)?.groupValues?.drop(1) ?: Regex("""(\d\d?)\.\s?(\d\d?)\.\s?(\d{4})""").matchEntire(t)?.groupValues?.drop(1)?.reversed() ?: return null).map { it.toInt() }
    val daysInMonth = when (m) { 2 -> if (j % 4 == 0 && (j % 100 != 0 || j % 400 == 0)) 29 else 28; 4, 6, 9, 11 -> 30; in 1..12 -> 31; else -> return null }
    return if (d in 1..daysInMonth) "$j-${m.toString().padStart(2, '0')}-${d.toString().padStart(2, '0')}" else null }
/** "2025-12-12" → "12.12.2025"; anything else stays, as it does in other languages. */
fun formatDate(iso: String): String = if (!Language.isGerman) iso else iso.split('-').let { if (it.size == 3) "${it[2]}.${it[1]}.${it[0]}" else iso }
