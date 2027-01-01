package de.gu471.yashelf.collection.books

import de.gu471.yashelf.*

/**
 * Reads the export of the app "Bookshelf". The file is broken (quotes in descriptions are not
 * escaped), hence no ordinary CSV reader: books start with “"Nummer","ISBN",”, the fields up to
 * "Description" are clean, and the description extends to the date at the end.
 */
object BookshelfCsv {
    class Failure(text: String) : Exception(text)
    private val ENTRY_START = Regex("""^"\d+","(?:\d{13}|\d{9}[\dXx]|)",""", RegexOption.MULTILINE)
    private val END_MARK = Regex("""(?:"([\s\S]*)")?,"?(\d{4}-\d\d-\d\d)[^,"]*"?""")

    fun read(text: String): List<Book> {
        val t = text.removePrefix("\uFEFF").replace("\r\n", "\n")
        val columns = t.substringBefore('\n').split(',').map { it.trim('"') }
        val beforeText = columns.indexOf("Description")
        if (beforeText < 0 || columns.last() != "Date added" || beforeText != columns.size - 2) throw Failure("Not a Bookshelf export (columns do not match)")
        val rest = t.substringAfter('\n')
        val start = ENTRY_START.findAll(rest).map { it.range.first }.toList()
        if (start.isEmpty() || rest.substring(0, start[0]).isNotBlank()) throw Failure("Start of the first book not found")
        return start.mapIndexed { i, a -> book(rest.substring(a, start.getOrElse(i + 1) { rest.length }).trimEnd(), columns, beforeText, i + 1) }
    }

    private fun book(z: String, columns: List<String>, beforeText: Int, nr: Int): Book {
        val f = HashMap<String, String>(); var i = 0
        for (s in 0 until beforeText) {
            if (z.getOrNull(i) == '"') {
                val w = StringBuilder(); var j = i + 1
                while (true) {
                    if (j >= z.length) throw Failure("Book $nr: field “${columns[s]}” does not end")
                    if (z[j] == '"') { if (z.getOrNull(j + 1) == '"') { w.append('"'); j += 2; continue } else break }
                    w.append(z[j++])
                }
                if (z.getOrNull(j + 1) != ',') throw Failure("Book $nr: field “${columns[s]}” not readable")
                f[columns[s]] = w.toString(); i = j + 2
            } else {
                val j = z.indexOf(',', i); if (j < 0) throw Failure("Book $nr: fields missing")
                f[columns[s]] = z.substring(i, j); i = j + 1
            }
        }
        val e = END_MARK.matchEntire(z.substring(i)) ?: throw Failure("Book $nr: description or date not readable")
        fun w(n: String) = f[n].orEmpty().replace('\u00A0', ' ').trim()
        fun listing(n: String) = w(n).split(',').map { it.trim() }.filter { it.isNotEmpty() }
        val isbn = Isbn.read(w("ISBN")) ?: throw Failure("Book $nr: invalid ISBN")
        val t = Cleanup.title(w("Title"), w("Subtitle"), w("Series"), w("Volume"))
        return Book(
            id = Isbn.entryId(isbn), isbn = isbn, title = t.title, subtitle = t.subtitle, series = t.series, volume = t.volume,
            authors = listing("Authors").filter { it != "Unknown Author" }.map(Cleanup::name),
            translators = listing("Translators").map(Cleanup::name),
            publisher = w("Publisher"), published = w("Published At"), pages = w("Page Count").toIntOrNull()?.takeIf { it > 0 },
            language = w("Language"), format = w("Format"), isRead = w("Read") == "1", rating = w("My Rating").toDoubleOrNull()?.takeIf { it > 0 },
            note = listOf(w("Short note"), w("Advanced note"), w("Review")).filter { it.isNotEmpty() }.joinToString("\n\n"),
            genres = Cleanup.genres(w("Categories")),
            description = e.groupValues[1].replace("\"\"", "\"").trim(), added = e.groupValues[2],
        )
    }
}

/** Cleans up legacy junk in titles, names and genres. */
object Cleanup {
    data class TitleParts(val title: String, val subtitle: String, val series: String, val volume: String)
    private val EDITION = Regex("""\s*\((?:German Edition|Deutsche Ausgabe)\)""", RegexOption.IGNORE_CASE)
    private val BRACKET = Regex("""\s*\(([^()#]+?),?\s*#(\d+(?:\.\d+)?)\)\s*$""")
    private val SUFFIX = Regex("""\s+[–—-]\s+|:\s+|\s+\(""")
    /** "Roman - Das große Epos vom Autor von …": advertising, not a subtitle. */
    private val ADVERTISING = Regex("""^(?:Science[- ]Fiction[- ]Thriller|Roman|Thriller)\s+[–—-]\s.*""", RegexOption.IGNORE_CASE)
    private val STOCK_PHRASE = Regex("""^(?:Science[- ]Fiction[- ]Thriller|Roman|Thriller)$""", RegexOption.IGNORE_CASE)

    /** "Titel (Reihe, #2)" → series + volume; the German series from the title takes precedence over the English one from the column. */
    fun title(title: String, subtitle: String, series: String, volume: String): TitleParts {
        var t = title.replace(EDITION, "").trim(); var r = series; var b = volume
        BRACKET.find(t)?.let { r = it.groupValues[1].trim(); b = it.groupValues[2]; t = t.removeRange(it.range).trim() }
        val pieces = t.split(": ")
        if (pieces.size > 1 && STOCK_PHRASE.matches(pieces.last())) t = pieces.dropLast(1).joinToString(": ")
        // "Die Probe – Die Reihe": the appended series name is already in its own field
        if (r.isNotEmpty()) SUFFIX.findAll(t).firstOrNull { it.range.first > 0 && seriesForm(t.substring(it.range.last + 1)) == seriesForm(r) }?.let { t = t.substring(0, it.range.first).trim() }
        val u = subtitle.split(" ; ").filterNot { STOCK_PHRASE.matches(it) || ADVERTISING.matches(it) }.joinToString(" ; ").takeUnless { it.isEmpty() || STOCK_PHRASE.matches(it) || t.endsWith(it) }.orEmpty()
        return TitleParts(t, u, r, b)
    }

    /** "E.V. Bach" and "Philine P Pohlmann" → "E. V. Bach", "Philine P. Pohlmann". */
    fun name(n: String): String = n.replace(Regex("""\.(?=\p{L})"""), ". ").split(Regex("""\s+"""))
        .joinToString(" ") { if (it.length == 1 && it[0].isUpperCase()) "$it." else it }

    private val GENRE_RULES = listOf(
        "space opera" to "Space Opera", "science fiction" to "Science Fiction", "science-fiction" to "Science Fiction",
        "true crime" to "True Crime", "thriller" to "Thriller", "horror" to "Horror", "abenteuer" to "Adventure", "adventure" to "Adventure",
        "psychologie" to "Non-fiction", "unterhaltung" to "General fiction")

    /** Bookshelf categories onto our own list. "Science Fiction & Fantasy" is Amazon's umbrella term → science fiction only. */
    fun genres(categories: String): List<String> = categories.split(',').map { it.trim().lowercase() }.flatMap { k ->
        val hits = GENRE_RULES.filter { (pattern, _) -> pattern in k }.map { it.second }
        if (k == "fantasy") listOf("Fantasy") else if (k == "crime") listOf("Crime") else hits
    }.let(::sortGenres)

    /** Space opera is always science fiction too; same order as in the default, so that the list shows what matters most. */
    fun sortGenres(g: List<String>): List<String> = (if ("Space Opera" in g) g + "Science Fiction" else g).distinct()
        .sortedBy { x -> DEFAULT_GENRES.indexOf(x).let { if (it < 0) Int.MAX_VALUE else it } }

    /** Apply rows "ISBN⇥field⇥value⇥evidence" to the imported books. Unknown ISBN or field = error. */
    fun enrich(books: List<Book>, table: String): List<Book> {
        val b = books.associateBy { it.isbn }.toMutableMap()
        for (z in table.lines().filter { it.isNotBlank() && !it.startsWith("#") }) {
            val t = z.split('\t'); val old = b[t[0]] ?: throw BookshelfCsv.Failure("Addition: ISBN ${t[0]} not in the CSV")
            val field = Books.field(t.getOrElse(1) { "" }); if (field == null || t.size < 3) throw BookshelfCsv.Failure("Addition not readable: $z")
            b[t[0]] = if (field == Field.GENRES) old.including(Field.GENRES, sortGenres(t[2].split(',').map { it.trim() }).joinedText()) else old.including(field, t[2])
        }
        return books.map { b.getValue(it.isbn) }
    }
}
