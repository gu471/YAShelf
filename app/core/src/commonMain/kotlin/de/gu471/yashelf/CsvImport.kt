package de.gu471.yashelf

import de.gu471.yashelf.languages.COLUMNS
import de.gu471.yashelf.languages.Vocabulary

/** Id of an entry in our own export. Without it, a title without a number that was corrected in the spreadsheet would become a second item. */
val IDENTIFIER = Field("kennung", "YAShelf-ID")
/** Columns from other apps that are not a field but say something about one: "to-read", "Owned?", "deleted". */
val READ_STATUS = Field("lesestatus", "Lesestatus"); private val OWNERSHIP = Field("besitz", "Besitz"); private val REMOVED = Field("entfernt", "Gelöscht")

/** [rows]: number as in the spreadsheet program (header = 1) and cells. */
class Table(val header: List<String>, val rows: List<Pair<Int, List<String>>>)

/** What an import would do; nothing is saved until `Source.install`. [changes]: existing entry and its new values. */
class Importplan(val new: List<Item>, val changes: List<Pair<Item, Map<Field, String>>>, val unchanged: Int, /** Rows that are left out, with the reason. */ val skipped: List<String>, /** Individual values that are left out. */ val hints: List<String>,
                 /** Genre list: name and whether it should exist. */ val genreList: Map<String, Boolean> = emptyMap()) {
    val isBlankResult get() = new.isEmpty() && changes.isEmpty()
    /** Without the rejected ones: (id, field) for a value, (id, null) for a new entry. */
    fun without(discarded: Set<Pair<String, Field?>>) = Importplan(new.filter { (it.id to null) !in discarded }, changes.map { (e, w) -> e to w.filterKeys { (e.id to it) !in discarded } }.filter { it.second.isNotEmpty() }, unchanged, skipped, hints)
}

/** Reads tables from other programs and our own export ([toCsv]). Changes nothing itself. */
object CsvImport {
    class Failure(text: String) : Exception(text)
    private const val CP1252 = "€\u0081‚ƒ„…†‡ˆ‰Š‹Œ\u008DŽ\u008F\u0090‘’“”•–—˜™š›œ\u009DžŸ"

    /** UTF-8, UTF-16 with a byte order mark, otherwise Windows-1252 (that is how Excel saves). */
    fun text(d: ByteArray): String { fun b(i: Int) = d.getOrElse(i) { 0 }.toInt() and 0xff
        if (b(0) == 0x50 && b(1) == 0x4b || b(0) == 0xd0 && b(1) == 0xcf) throw Failure(tr("Das ist keine CSV-Datei, sondern eine Tabelle von Excel oder LibreOffice. Dort bitte als CSV speichern."))
        if (b(0) == 0xff && b(1) == 0xfe || b(0) == 0xfe && b(1) == 0xff) { val g = b(0) == 0xfe; return buildString { for (i in 2 until d.size - 1 step 2) append((if (g) b(i) * 256 + b(i + 1) else b(i + 1) * 256 + b(i)).toChar()) } }
        if (d.any { it == 0.toByte() }) throw Failure(tr("Das ist keine Textdatei."))
        return try { d.decodeToString(throwOnInvalidSequence = true).removePrefix("\uFEFF") } catch (e: CharacterCodingException) { buildString { for (x in d) { val c = x.toInt() and 0xff; append(if (c in 0x80..0x9f) CP1252[c - 0x80] else c.toChar()) } } } }

    /** The delimiter is whatever occurs most often in the header. Quotes in the middle of a field, which some apps don't escape, remain text. */
    fun table(text: String): Table {
        var t = text; var preset: Char? = null
        if (t.startsWith("sep=", ignoreCase = true)) { preset = t.getOrNull(4); t = t.substringAfter('\n', "") }
        var quoted = false; val amount = HashMap<Char, Int>()
        for (c in t) { if (c == '"') quoted = !quoted else if (!quoted) { if (c == '\n') break; if (c in ";\t,|") amount[c] = (amount[c] ?: 0) + 1 } }
        val separator = preset ?: ";\t,|".maxByOrNull { amount[it] ?: 0 }!!
        val rows = ArrayList<List<String>>(); var row = ArrayList<String>(); val z = StringBuilder(); var i = 0; quoted = false; var atStart = true
        fun endField() { row.add(z.toString()); z.clear(); atStart = true }
        while (i < t.length) { val c = t[i]
            if (quoted) { if (c != '"') z.append(c) else { val n = t.getOrNull(i + 1)
                if (n == '"') { z.append('"'); i++ } else if (n == null || n == separator || n == '\n' || n == '\r') quoted = false else z.append('"') } }
            else if (c == '"' && atStart) { quoted = true; atStart = false }
            else if (c == separator) endField()
            else if (c == '\n' || c == '\r') { if (c == '\r' && t.getOrNull(i + 1) == '\n') i++; endField(); rows.add(row); row = ArrayList() }
            else { z.append(c); atStart = false }
            i++ }
        if (quoted) throw Failure(tr("Die Tabelle ist beschädigt: Ein Anführungszeichen endet nicht."))
        if (z.isNotEmpty() || row.isNotEmpty()) { endField(); rows.add(row) }
        val k = rows.indexOfFirst { r -> r.any { it.isNotBlank() } }; if (k < 0) throw Failure(tr("Die Tabelle ist leer."))
        val header = rows[k].map { it.trim() }.dropLastWhile { it.isEmpty() }
        return Table(header, rows.withIndex().drop(k + 1).filter { (_, r) -> r.any { it.isNotBlank() } }.map { it.index + 1 to it.value })
    }

    /** Fields you can choose from for a column. */
    fun targetFields(s: CollectionType) = s.fields.filter { it !in INTERNAL_FIELDS } + listOfNotNull(READ_STATUS.takeIf { s.statusFlag != null })

    private fun names(s: CollectionType): Map<String, Map<String, Field>> { val all = targetFields(s) + READ_STATUS + OWNERSHIP + REMOVED + IDENTIFIER
        val m = LinkedHashMap<String, HashMap<String, Field>>()
        for (f in all) for ((language, n) in f.names) m.getOrPut(language) { HashMap() }[sortForm(n)] = f
        for ((language, t) in COLUMNS) for (x in t.split(';', '\n')) { val (k, n) = x.trim().ifEmpty { null }?.split('=') ?: continue; val f = all.firstOrNull { it.secretKey == k } ?: continue
            for (w in n.split('|')) m.getOrPut(language) { HashMap() }.getOrPut(sortForm(w)) { f } }
        return m }

    /** The field for each column, null = not recognized. The language with the most matches decides on ambiguous names. */
    fun assignColumns(t: Table, s: CollectionType): List<Field?> { val header = t.header.map(::sortForm); val n = names(s).values.sortedByDescending { m -> header.count { it in m } }
        return header.map { k -> if (k.isEmpty()) null else n.firstNotNullOfOrNull { it[k] } } }

    private val ACADEMIC = Regex("""\d(?:[.,]\d+)?E\+?\d+""", RegexOption.IGNORE_CASE); private val NUMBER = Regex("""[\dXx][\dXx –-]{7,20}[\dXx]""")
    private val THREE_PART = Regex("""(\d\d?)[/.-](\d\d?)[/.-](\d{4})(?:\D.*)?"""); private val YEAR = Regex("""(?<!\d)(?:1[4-9]|20)\d\d(?!\d)"""); private val ISO = Regex("""(\d{4})[-/.](\d\d?)[-/.](\d\d?)(?:\D.*)?""")

    /** Does the month come first in the column? Decided by days above 12; null = cannot be told. With dots the day always comes first. */
    private fun monthFirst(fieldValues: List<String>): Boolean? { val p = fieldValues.filter { '.' !in it }.mapNotNull { THREE_PART.matchEntire(it) }
        val a = p.any { it.groupValues[1].toInt() > 12 }; val b = p.any { it.groupValues[2].toInt() > 12 }; return if (a == b) null else b }
    private fun tag(w: String, monthFirst: Boolean?): String? { ISO.matchEntire(w)?.let { m -> return parseDate(m.groupValues.drop(1).joinToString("-")) }
        val (a, b, j) = (THREE_PART.matchEntire(w) ?: return null).destructured; val point = '.' in w; if (!point && monthFirst == null && a.toInt() != b.toInt()) return null
        return parseDate(if (!point && monthFirst == true) "$j-$a-$b" else "$j-$b-$a") }

    /** "Adam, Eva", "von Berg, Anna": exactly one last name before the comma, the rest after it. */
    private fun flippedName(n: String): String? { val t = n.split(',').map { it.trim() }; if (t.size != 2 || t.any { it.isEmpty() }) return null; val v = t[0].split(' ')
        return if (v.dropLast(1).all { it[0].isLowerCase() }) "${t[1]} ${t[0]}" else null }

    /** [tableWins]: overwrite filled fields too; otherwise only fill gaps. Empty cells never delete anything, and the import does not change whether an existing entry is a wish. */
    fun makePlan(t: Table, columns: List<Field?>, library: Library, tableWins: Boolean, today: String): Importplan {
        val s = library.collection; val own = IDENTIFIER in columns; val new = ArrayList<Item>(); val changes = ArrayList<Pair<Item, Map<Field, String>>>(); var correlation = 0; val output = ArrayList<String>(); val hints = ArrayList<String>()
        fun column(i: Int) = t.rows.mapNotNull { (_, z) -> z.getOrNull(i)?.trim()?.ifEmpty { null } }
        val monthColumns = columns.indices.filter { columns[it]?.kind == Kind.DATE }.associateWith { monthFirst(column(it)) }
        // "Adam, Eva" is only one person and not two if almost the whole column looks like that
        val surnameFirst = if (own) emptySet() else columns.indices.filter { columns[it] != null && columns[it] == s.peopleField && column(it).let { w -> w.isNotEmpty() && w.count { x -> flippedName(x) != null } * 10 >= w.size * 8 } }.toSet()
        val genres = s.genres.flatMap { g -> (TRANSLATIONS.values.mapNotNull { it[g] } + g).map { sortForm(it) to g } }.toMap() + s.genreVocabulary
        val byId = library.all.associateBy { it.id }; val byNumber = library.all.filter { s.number(it).isNotEmpty() }.associateBy { s.number(it) }
        fun titleForms(e: Item) = setOf(sortForm(e.title), sortForm(e.title + " " + e.subtitle)) - ""
        fun directoryIndex(l: List<Item>) = HashMap<String, MutableList<Item>>().apply { l.forEach { e -> titleForms(e).forEach { getOrPut(it) { ArrayList() }.add(e) } } }
        val existingTitles = directoryIndex(library.all); val newTitles = directoryIndex(emptyList()); val used = HashSet<String>()
        fun sameWork(v: Map<String, List<Item>>, e: Item) = Listing.otherEdition(titleForms(e).flatMap { v[it].orEmpty() }.distinct().filter { (s.number(e).isEmpty() || s.number(it).isEmpty()) && (e.volume.isEmpty() || it.volume.isEmpty() || e.volume == it.volume) }, e, s)

        rows@ for ((nr, z) in t.rows) {
            fun removed(background: String) { output.add(tr("Zeile {0}: {1}", nr, background)) }
            if (z.drop(t.header.size).any { it.isNotBlank() }) { removed(tr("mehr Zellen als Spalten")); continue }
            val w = LinkedHashMap<Field, String>(); val raw = HashMap<Field, String>(); val status = HashSet<String>(); var owned = false; var entryId = ""; var number = ""; var unreadable: String? = null; var numberUnclear: String? = null
            for ((i, f) in columns.withIndex()) { val r = z.getOrNull(i)?.trim()?.ifEmpty { null } ?: continue; if (f == null) continue
                val x = if (APOSTROPHE.containsMatchIn(r)) r.drop(1) else r; val form = sortForm(x).ifEmpty { x }
                fun text() = tr("Zeile {0}: {1} „{2}“ nicht verstanden, bleibt leer", nr, f.name, x.take(40))
                fun unclear() { hints.add(text()) }
                when {
                    f == IDENTIFIER -> entryId = x
                    f == READ_STATUS -> status += x.split(',', ';', '|').map(::sortForm)
                    f == OWNERSHIP -> if (form in Vocabulary.YES || (x.toIntOrNull() ?: 0) > 0) owned = true
                    f == REMOVED -> if (form in Vocabulary.YES) { removed(tr("in der anderen App gelöscht")); continue@rows }
                    f == s.number -> if (number.isEmpty()) { val n = x.trim('=', '"', ' ')
                        number = s.parseNumber(n) ?: NUMBER.findAll(n).firstNotNullOfOrNull { s.parseNumber(it.value) } ?: (if (n.length == 9) s.parseNumber("0$n") else null).orEmpty()   // Spreadsheets strip leading zeros
                        if (number.isEmpty() && ACADEMIC.matches(n)) unreadable = tr("{0} ist zerstört ({1}). Die Spalte in der Tabelle als Text formatieren.", f.name, n)
                        else if (number.isEmpty() && n.count { it.isDigit() } >= 8 && n.none { it.isLetter() && it !in "xX" }) numberUnclear = text() }
                    f.kind == Kind.LIST -> { val pieces = when { x.any { it in "|;\n" } -> x.split('|', ';', '\n').map { if (f == s.peopleField) flippedName(it) ?: it else it }; i in surnameFirst -> listOf(flippedName(x) ?: x); else -> x.split(',') }
                        val cleaned = pieces.map { it.trim().replace(Regex("""\s+"""), " ") }.filter { it.isNotEmpty() && (f != Field.TAGS || own || sortForm(it) !in Vocabulary.NOT_A_TAG) }.map { if (f == Field.GENRES) genres[sortForm(it)] ?: it else it }
                        if (f !in w) raw[f] = x else raw.remove(f); w[f] = (w[f].orEmpty().asLines() + cleaned).distinct().joinedText() }
                    f.kind == Kind.MULTILINE_TEXT -> { val cleaned = if ('<' in x) x.replace(Regex("""<br\s*/?>|</p>""", RegexOption.IGNORE_CASE), "\n").replace(Regex("""</?(?:b|i|u|p|em|strong|span|div|a|blockquote)(?:\s[^>]*)?>""", RegexOption.IGNORE_CASE), "").trim() else x
                        w[f] = if (f == Field.NOTE && f in w) w[f] + "\n\n" + cleaned else w[f] ?: cleaned.replace("\r\n", "\n") }
                    f.kind == Kind.YES_NO -> if (form in Vocabulary.YES || f == s.statusFlag?.field && form in Vocabulary.READ) w[f] = "ja" else if (form in Vocabulary.NO) w.getOrPut(f) { "" } else unclear()
                    f.kind == Kind.DATE -> if (w[f].isNullOrEmpty()) (if (f == Field.PUBLISHED && Regex("""\d{4}""").matches(x)) x else tag(x, monthColumns[i]) ?: if (f == Field.PUBLISHED) YEAR.findAll(x).singleOrNull()?.value else null)?.let { w[f] = it } ?: unclear()
                    f.kind == Kind.RATING -> x.replace(',', '.').toDoubleOrNull().let { n -> if (n == null || n !in 0.0..5.0) unclear() else if (n > 0) w[f] = n.toString() }
                    f.kind == Kind.NUMERIC -> (Regex("""\d[\d.,]*""").find(x)?.value?.replace(Regex("""[.,]\d{1,2}$"""), "")?.filter { it.isDigit() }?.toIntOrNull()?.takeIf { it > 0 })?.let { w[f] = it.toString() } ?: if (x != "0") unclear() else Unit
                    f !in w -> w[f] = x.replace(Regex("""\s+"""), " ")
                } }
            // Some tables have several columns for this (ISBN, ISBN13): one valid one is enough
            if (number.isEmpty()) { unreadable?.let { removed(it) }; if (unreadable != null) continue; numberUnclear?.let { hints.add(it) } }
            if (status.any { it in Vocabulary.READ }) s.statusFlag?.let { w[it.field] = "ja" }
            if (status.any { it in Vocabulary.OWNERSHIP }) owned = true
            if (Field.SERIES !in w) w[Field.TITLE]?.let { title -> w += s.splitTitle(title) }
            val e = Item("", w.filterKeys { it in s.fields } + (s.number to number)); val title = s.name(e)
            val old = byId[entryId] ?: byNumber[number] ?: (if (number.isEmpty()) null else byId[s.entryId(number)]) ?: sameWork(existingTitles, e)
            if (old != null) {
                if (!used.add(old.id)) { removed(tr("„{0}“ steht schon weiter oben", s.name(old))); continue }
                if (number.isNotEmpty() && s.number(old) != number) hints.add(if (s.number(old).isEmpty()) tr("Zeile {0}: „{1}“ steht ohne {2} in der App. Dort „{2} nachtragen“ antippen.", nr, s.name(old), s.number.name) else tr("Zeile {0}: andere {1} als in der App, bleibt wie dort", nr, s.number.name))
                fun differs(f: Field, v: String) = f.normalizeValue(v) != old[f] && f.normalizeValue(v).trim() != old[f].trim() && !(f.kind == Kind.LIST && raw[f] == old.listing(f).joinToString(", "))
                val a = w.filter { (f, v) -> f in s.fields && f != s.number && f !in SPECIAL && (if (tableWins) differs(f, v) else v.isNotEmpty() && old[f].isEmpty()) }.mapValues { it.key.normalizeValue(it.value) }.toMutableMap()
                // Name and date belong together. Not when filling gaps: an old table would lend out returned items again
                val name = w[Field.LENT_TO].orEmpty(); if (tableWins && name.isNotEmpty() && !old.wish) { val since = w[Field.LENT_ON] ?: old.lentOn.ifEmpty { today }
                    if (name != old.lentTo || since != old.lentOn) { a[Field.LENT_TO] = name; a[Field.LENT_ON] = since } }
                if (a.isEmpty()) correlation++ else changes.add(old to a); continue
            }
            if (e.title.isEmpty() && number.isEmpty()) { removed(tr("weder Titel noch {0}", s.number.name)); continue }
            val isTaken = { id: String -> id in byId || id in used }
            val id = if (number.isNotEmpty()) s.entryId(number) else if (entryId.startsWith("${s.secretKey}-ohne-") && !isTaken(entryId)) entryId else s.identifierWithoutNumber(e.title, s.peopleField(e).joinToString(", ")).let { k -> if (!isTaken(k)) k else generateSequence(2) { it + 1 }.map { "$k-$it" }.first { !isTaken(it) } }
            if (id in used || sameWork(newTitles, e) != null) { removed(tr("„{0}“ steht schon weiter oben", title)); continue }
            used.add(id)
            val wish = w[Field.WISH] == "ja" || status.any { it in Vocabulary.WISH } || !owned && w[s.statusFlag?.field] != "ja" && status.any { it in Vocabulary.BOOKMARKED }
            val lent = !wish && !w[Field.LENT_TO].isNullOrEmpty()
            val finished = Item(id, e.fieldValues.mapValues { it.key.normalizeValue(it.value) } + mapOf(Field.ADDED to (w[Field.ADDED] ?: today), Field.WISH to if (wish) "ja" else "",
                Field.LENT_TO to if (lent) w.getValue(Field.LENT_TO) else "", Field.LENT_ON to if (lent) w[Field.LENT_ON] ?: today else ""))
            new.add(finished); titleForms(finished).forEach { newTitles.getOrPut(it) { ArrayList() }.add(finished) }
        }
        return Importplan(new, changes, correlation, output, hints)
    }
    private val SPECIAL = setOf(Field.WISH, Field.LENT_TO, Field.LENT_ON)
}
