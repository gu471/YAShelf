package de.gu471.yashelf

/** Fields that only concern the app itself. */
internal val INTERNAL_FIELDS = setOf(Field.COVER, Field.KEYWORDS, Field.TEXT_PHOTO, Field.SEARCHED)

/**
 * All entries including wishes as a table, sorted by title, columns in the order of the edit page. [CsvImport] reads it back in; the [IDENTIFIER] is at the end for that.
 * The character at the start (BOM) and the [separator] are chosen so that Excel also opens the file correctly: with German settings it expects semicolons.
 */
fun Library.toCsv(separator: Char = if (Language.isGerman) ';' else ','): String {
    val fields = collection.fields.filter { it !in INTERNAL_FIELDS } + IDENTIFIER
    fun cell(w: String): String { val s = if (FORMULA.containsMatchIn(w)) "'$w" else w; return if (s.any { it == separator || it == '"' || it == '\n' || it == '\r' }) "\"" + s.replace("\"", "\"\"") + "\"" else s }
    fun value(e: Item, f: Field) = when {
        f == IDENTIFIER -> e.id
        f == Field.GENRES -> e.genres.joinToString(", ", transform = collection::genreLabel)
        f.kind == Kind.DATE -> e[f]                                                            // YYYY-MM-DD can be sorted in any spreadsheet
        f.kind == Kind.RATING -> if (Language.isGerman) e[f].replace('.', ',') else e[f]
        f.kind == Kind.YES_NO -> if (e[f] == "yes") tr("Yes").lowercase() else ""
        else -> f.displayText(e[f]) }
    return "\uFEFF" + (listOf(fields.map { cell(it.name) }) + Listing.sortedItems(all, Sorting.TITLE).map { e -> fields.map { cell(value(e, it)) } }).joinToString("") { it.joinToString(separator.toString()) + "\r\n" }
}
/** Data from the network that a spreadsheet would execute as a formula; a leading apostrophe turns it into text. Bulleted lists (“- …”) stay. */
private val FORMULA = Regex("""^(?:[=+@\t\r]|-\S)""")
/** An apostrophe added this way, to be removed again when reading in. */
internal val APOSTROPHE = Regex("""^'(?:[=+@\t\r]|-\S)""")
