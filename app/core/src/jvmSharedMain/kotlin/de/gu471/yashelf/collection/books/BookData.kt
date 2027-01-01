package de.gu471.yashelf.collection.books

import de.gu471.yashelf.*

import kotlinx.serialization.json.*
import org.w3c.dom.Element
import javax.xml.parsers.DocumentBuilderFactory

/** A MARC record: field number → subfields (code letter, text). */
private typealias MarcRecord = List<Pair<String, List<Pair<String, String>>>>

/** Data for an ISBN: national library first, then Open Library and K10plus (many languages, see DATENQUELLEN.md) fill the gaps. */
class BookData(private val network: Network = RealNetwork) : DataSource {
    /** Only fetch what is needed: the national library throttles after many requests (429). */
    override fun searchFor(number: String, withPicture: Boolean, withDetails: Boolean, withBlurb: Boolean): DataSource.Found {
        val isbn = number
        val errorText = mutableListOf<String>()
        fun <T> attempt(source: String, f: () -> T?): T? = try { f() } catch (e: Exception) { errorText += "$source: ${e.message ?: e.javaClass.simpleName}"; null }
        val start = Book(Isbn.entryId(isbn), isbn = isbn)
        var b = (if (!withDetails) null else attempt("Nationalbibliothek") {
            network.fetch("https://services.dnb.de/sru/dnb?version=1.1&operation=searchRetrieve&query=isbn%3D$isbn&recordSchema=MARC21-xml&maximumRecords=5")?.let { parseMarc(it, isbn) } }?.let { (foundMap, blurbUrl) ->
                val text = blurbUrl?.takeIf { withBlurb }?.let { a -> attempt("Klappentext") { network.fetch(a)?.decodeToString()?.let(::blurb) } }
                foundMap.including(Field.DESCRIPTION, text.orEmpty()) }) ?: start
        var openLibraryImage: String? = null
        if (withDetails && (b.title.isEmpty() || b.pages == null || b.publisher.isEmpty())) attempt("Open Library") {
            network.fetch("https://openlibrary.org/api/books?bibkeys=ISBN:$isbn&format=json&jscmd=data")?.let { parseOpenLibrary(it.decodeToString(), isbn) } }?.let { (o, picture) -> b = Books.completedWith(b, o); openLibraryImage = picture }
        if (withDetails && (b.title.isEmpty() || b.authors.isEmpty() || b.pages == null || b.publisher.isEmpty())) attempt("K10plus") {
            network.fetch("https://sru.k10plus.de/opac-de-627?version=1.1&operation=searchRetrieve&query=pica.isb%3D$isbn&recordSchema=marcxml&maximumRecords=5")?.let { parseMarc(it, isbn, unionCatalog = true) } }?.let { (k, blurbUrl) -> b = Books.completedWith(b, k)
                if (withBlurb && b.description.isEmpty() && blurbUrl != null) attempt("Klappentext") { network.fetch(blurbUrl)?.decodeToString()?.let(::blurb) }?.let { b = b.including(Field.DESCRIPTION, it) } }
        val picture = if (!withPicture) null else attempt("Cover Nationalbibliothek") { network.fetch("https://portal.dnb.de/opac/mvb/cover?isbn=$isbn")?.takeIf(::isPicture) }
            ?: attempt("Cover Open Library") { network.fetch(openLibraryImage ?: "https://covers.openlibrary.org/b/isbn/$isbn-L.jpg?default=false")?.takeIf(::isPicture) }
        return DataSource.Found(b, picture, errorText)
    }

    /** Search the title first; without a hit, anywhere in the record: this way "Reihe: Titel" from the cover or "Titel Verlag Jahr" works too. */
    override fun editions(title: String, person: String): DataSource.Editions {
        fun words(t: String) = t.replace(Regex("""[^\p{L}\p{N}.'’-]+"""), " ").trim()
        val t = words(title); val p = words(person); if (t.isEmpty()) return DataSource.Editions(emptyList())
        fun asking(field: String): List<Book> { val question = "$field all \"$t\"" + (if (p.isEmpty()) "" else " and per all \"$p\"") + " and mat=books"
            return network.fetch("https://services.dnb.de/sru/dnb?version=1.1&operation=searchRetrieve&query=${java.net.URLEncoder.encode(question, "UTF-8")}&recordSchema=MARC21-xml&maximumRecords=$AT_MOST")?.let(::parseEditions).orEmpty() }
        return try { DataSource.Editions(asking("tit").ifEmpty { asking("woe") }) }
        catch (e: Exception) { DataSource.Editions(emptyList(), "Nationalbibliothek: ${e.message ?: e.javaClass.simpleName}") }
    }

    companion object {
        private const val AT_MOST = 50
        fun isPicture(d: ByteArray) = d.size > 1000 && (d[0] == 0xFF.toByte() && d[1] == 0xD8.toByte() || d[0] == 0x89.toByte() && d[1] == 'P'.code.toByte())

        /**
         * Book and address of the blurb from MARC21; null = no record with exactly this ISBN. [unionCatalog] = K10plus: there, roles are often only given
         * as a word or not at all, publisher series cannot be told apart from real series, and Cyrillic titles sometimes have a field in the original script.
         */
        fun parseMarc(xml: ByteArray, isbn: String, unionCatalog: Boolean = false): Pair<Book, String?>? {
            val matching = marcRecords(xml).filter { s -> s.all("020").any { u -> u.any { (c, w) -> c in "az9" && Isbn.read(w.substringBefore(' ')) == isbn } } }
            // printed edition (with page count) before the online edition
            val s = matching.maxByOrNull { (if (pages(it) != null) 2 else 0) + (if (blurbOf(it) != null) 1 else 0) } ?: return null
            return book(s, isbn, unionCatalog)?.let { it to blurbOf(s) }
        }

        /** All editions in a response, printed ones first. */
        fun parseEditions(xml: ByteArray): List<Book> = marcRecords(xml).sortedBy { pages(it) == null }.mapIndexedNotNull { i, s ->
            val isbn = s.all("020").flatten().filter { it.first in "az9" }.firstNotNullOfOrNull { Isbn.read(it.second.substringBefore(' ')) }.orEmpty()
            book(s, isbn, false)?.let { Item("treffer-$i", it.fieldValues) } }.filter { it.title.isNotEmpty() }.distinctBy { it.fieldValues }

        private fun marcRecords(xml: ByteArray): List<MarcRecord> {
            val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true; isExpandEntityReferences = false }
            val root = factory.newDocumentBuilder().parse(xml.inputStream()).documentElement
            fun Element.childElements(name: String) = getElementsByTagNameNS("*", name).let { l -> (0 until l.length).map { l.item(it) as Element } }
            // per record: field number → subfields (code letter, text)
            return root.childElements("record").filter { it.childElements("datafield").isNotEmpty() && it.namespaceURI.orEmpty().contains("MARC21") }.map { r ->
                r.childElements("datafield").map { d -> d.getAttribute("tag") to d.childElements("subfield").map { it.getAttribute("code") to cleaned(it.textContent) } } }.map { marcRecord ->
                // 880 with "245-01/Cyrl" = field 245 in original script: put it in place of the transliteration
                val original = marcRecord.filter { it.first == "880" }.mapNotNull { (_, u) -> u.firstOrNull { it.first == "6" }?.second?.takeIf { "/Cyrl" in it }?.let { it.substringBefore('/') to u } }.toMap()
                if (original.isEmpty()) marcRecord else marcRecord.map { (tag, u) -> val nr = u.firstOrNull { it.first == "6" }?.second?.substringAfter('-'); tag to (original["$tag-$nr"] ?: u) } }
        }
        private fun MarcRecord.all(tag: String) = filter { it.first == tag }.map { it.second }
        private fun List<Pair<String, String>>.w(code: String) = firstOrNull { it.first == code }?.second.orEmpty()
        private fun blurbOf(s: MarcRecord) = s.all("856").firstOrNull { it.w("3") == "Inhaltstext" }?.w("u")?.takeIf { it.startsWith("http") }
        private fun pages(s: MarcRecord) = s.all("300").firstNotNullOfOrNull { PAGES.find(it.w("a"))?.groupValues?.get(1)?.let { z -> Regex("""\d+""").findAll(z).maxOf { n -> n.value.toInt() } } }

        private fun book(s: MarcRecord, isbn: String, unionCatalog: Boolean): Book? {
            val t = s.all("245").firstOrNull() ?: return null
            val title = listOf(t.w("a"), t.w("n"), t.w("p")).filter { it.isNotEmpty() }.joinToString(". ")
            val peopleField = s.all("100") + s.all("700")
            val primary = s.all("100")
            fun List<Pair<String, String>>.actual(role: String): Boolean { val codes = filter { it.first == "4" }.map { it.second }; val word = w("e")
                return role in codes || unionCatalog && role == "aut" && codes.isEmpty() && (word == "VerfasserIn" || word.isEmpty() && this in primary) }
            fun names(role: String) = peopleField.filter { it.actual(role) }.map { Cleanup.name(flipName(it.w("a"))) }.distinct()
            val series = (s.all("800").map { it.w("t") to it.w("v") } + (if (unionCatalog) emptyList() else s.all("490") + s.all("830")).map { it.w("a") to it.w("v") })
                .firstNotNullOfOrNull { (n, v) -> Regex("""\d+""").find(v)?.value?.toInt()?.takeIf { it in 1..99 && n.isNotEmpty() }?.let { seriesName(n, primary.firstOrNull()?.w("a").orEmpty()) to it.toString() } }
            val cleanedTitle = Cleanup.title(title, t.w("b"), series?.first.orEmpty(), series?.second.orEmpty())
            val v = s.all("264").firstOrNull() ?: s.all("260").firstOrNull().orEmpty()
            return Book(Isbn.entryId(isbn), isbn, cleanedTitle.title, cleanedTitle.subtitle, names("aut"), names("trl"), v.w("b").trimEnd(']', ' ').removeSurrounding("\""),
                Regex("""\d{4}""").find(v.w("c"))?.value.orEmpty(), pages(s), LANGUAGES[s.all("041").firstOrNull()?.w("a")].orEmpty(),
                series = cleanedTitle.series, volume = cleanedTitle.volume,
                genres = genres(s.all("653").map { it.w("a") }, s.all("655").map { it.w("a") }, s.all("082").map { it.w("a") }),
                keywords = keywords(s.all("653").map { it.w("a") }, names("aut") + cleanedTitle.title))
        }
        /** "Adam, A. B., Die Reihe" and "Die Reihe / A. B. Adam" → "Die Reihe". */
        private fun seriesName(n: String, person: String) = n.trim('[', ']', ' ').let { if (person.isEmpty()) it else it.removePrefix("$person, ").removeSuffix(" / ${flipName(person)}") }

        private val LANGUAGES = mapOf("ger" to "de", "eng" to "en", "fre" to "fr", "spa" to "es", "ita" to "it", "por" to "pt", "pol" to "pl", "rus" to "ru", "ukr" to "uk", "bul" to "bg", "srp" to "sr")
        /** "383 Seiten", "431 S.", "250 p.", also with a preamble: "280, 8 S" */
        private val PAGES = Regex("""(\d[\d\s,\[\]]*)(?:S\b|Seiten|pages|p\b)""")
        /** Remove control characters for "do not sort" (around Der/Die/Das). */
        private fun cleaned(s: String) = s.filter { it !in '\u0080'..'\u009F' }.replace(Regex("""\s+"""), " ").trim()
        private fun flipName(n: String) = if (", " in n) n.substringAfter(", ") + " " + n.substringBefore(", ") else n
        private val ADVERTISING = Regex("""bestseller|beststeller|neuerscheinung|neuheit|^b(uch|ücher)$|verlag|^\d+$|taschenbuch|spiegel|geschenk|^e-?books?$""", RegexOption.IGNORE_CASE)
        fun keywords(raw: List<String>, own: List<String>): List<String> = raw.map { it.trim() }
            .filter { it.length in 2..40 && !it.startsWith("(") && !ADVERTISING.containsMatchIn(it) && own.none { e -> sortForm(e) == sortForm(it) } }
            .distinctBy(::sortForm).take(25)

        /**
         * Genres from the publisher's data. We trust the book trade's product group, the literary form and the **first** BISAC code
         * (self-publishers often attach a dozen unsuitable ones), plus unambiguous subject headings. Nothing unambiguous → empty.
         */
        fun genres(f653: List<String>, f655: List<String>, ddc: List<String>): List<String> {
            val g = mutableListOf<String>()
            val grouping = (f653.filter { it.startsWith("(VLB-WN)") } + f655).joinToString(" | ")
            if ("Science Fiction" in grouping) g += "Science-Fiction"
            if (Regex("""\(VLB-WN\)\d132|/ ?Fantasy""").containsMatchIn(grouping)) g += "Fantasy"
            if ("Thriller" in grouping || "Spannung" in grouping) g += "Thriller"
            if ("Horror" in grouping) g += "Horror"
            val bisac = f653.firstOrNull { it.startsWith("(BISAC") }?.substringAfter(')').orEmpty().trim()
            BISAC.firstOrNull { bisac.startsWith(it.first) }?.let { g += it.second }
            for (w in f653.filter { !it.startsWith("(") }.map { it.lowercase().replace('-', ' ') }) {
                if (Regex("""\b(science fiction|sci ?fi|sf)\b""").containsMatchIn(w)) g += "Science-Fiction"
                if ("space opera" in w || "spaceopera" in w) g += "Space Opera"
                if ("thriller" in w) g += "Thriller"
                if ("horror" in w && "event horizon" !in w) g += "Horror"
                if (Regex("""\b(krimi|kriminalroman)\b""").containsMatchIn(w)) g += "Krimi"
                if ("true crime" in w) g += "True Crime"
                if (w == "fantasy" || w == "high fantasy") g += "Fantasy"
                if (w == "abenteuer" || w == "abenteuerroman") g += "Abenteuer"
            }
            // Subject group: 8xx and "B" = fiction, other numbers = non-fiction
            if (g.isEmpty() && ("Sachb" in grouping || ddc.any { d -> d.firstOrNull()?.isDigit() == true && !d.startsWith("8") })) g += "Sachbuch"
            return Cleanup.sortGenres(g)
        }
        private val BISAC = listOf("FIC028" to "Science-Fiction", "FIC009" to "Fantasy", "FIC030" to "Thriller", "FIC031" to "Thriller", "FIC036" to "Thriller",
            "FIC022" to "Krimi", "FIC015" to "Horror", "FIC002" to "Abenteuer", "TRU" to "True Crime")

        fun blurb(html: String): String = html.replace(Regex("""(?is)<(head|style|script).*?</\1>"""), "")
            .replace(Regex("""\s+"""), " ").replace(Regex("""(?i)<br\s*/?>|</p>|</div>"""), "\n").replace(Regex("<[^>]*>"), "")
            .replace(Regex("""&(#x?[0-9a-fA-F]+|\w+);""")) { m -> val k = m.groupValues[1]
                if (k[0] == '#') runCatching { String(Character.toChars(if (k[1] in "xX") k.drop(2).toInt(16) else k.drop(1).toInt())) }.getOrDefault(m.value)
                else mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "nbsp" to " ", "apos" to "'")[k] ?: m.value }
            .replace(Regex("""Quelle/Source:.*"""), "").lines().joinToString("\n") { it.trim() }.replace(Regex("""\n{3,}"""), "\n\n").trim()

        fun parseOpenLibrary(json: String, isbn: String): Pair<Book, String?>? {
            val o = Json.parseToJsonElement(json).jsonObject["ISBN:$isbn"]?.jsonObject ?: return null
            fun t(k: String) = o[k]?.jsonPrimitive?.contentOrNull.orEmpty()
            fun names(k: String) = (o[k] as? JsonArray).orEmpty().mapNotNull { it.jsonObject["name"]?.jsonPrimitive?.contentOrNull }
            val x = Cleanup.title(t("title"), t("subtitle"), "", "")
            return Book(Isbn.entryId(isbn), isbn, x.title, x.subtitle, names("authors").map(Cleanup::name), publisher = names("publishers").firstOrNull().orEmpty(),
                published = Regex("""\d{4}""").find(t("publish_date"))?.value.orEmpty(), pages = t("number_of_pages").toIntOrNull() ?: Regex("""^\d+$""").find(t("pagination"))?.value?.toInt(),
                series = x.series, volume = x.volume) to o["cover"]?.jsonObject?.get("large")?.jsonPrimitive?.contentOrNull
        }
    }
}
