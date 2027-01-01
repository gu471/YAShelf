package de.gu471.yashelf.sammlung.buecher

import de.gu471.yashelf.*

import kotlinx.serialization.json.*
import org.w3c.dom.Element
import javax.xml.parsers.DocumentBuilderFactory

/** Ein MARC-Datensatz: Feldnummer → Unterfelder (Kennbuchstabe, Text). */
private typealias Satz = List<Pair<String, List<Pair<String, String>>>>

/** Angaben zu einer ISBN: Nationalbibliothek zuerst, dann füllen Open Library und K10plus (viele Sprachen, siehe DATENQUELLEN.md) die Lücken. */
class Buchdaten(private val netz: Netz = EchtesNetz) : Datenquelle {
    /** Nur holen, was gebraucht wird: Die Nationalbibliothek drosselt nach vielen Abfragen (429). */
    override fun suchen(nummer: String, mitBild: Boolean, mitAngaben: Boolean, mitText: Boolean): Datenquelle.Fund {
        val isbn = nummer
        val fehler = mutableListOf<String>()
        fun <T> versuch(quelle: String, f: () -> T?): T? = try { f() } catch (e: Exception) { fehler += "$quelle: ${e.message ?: e.javaClass.simpleName}"; null }
        val start = Buch(Isbn.kennung(isbn), isbn = isbn)
        var b = (if (!mitAngaben) null else versuch("Nationalbibliothek") {
            netz.holen("https://services.dnb.de/sru/dnb?version=1.1&operation=searchRetrieve&query=isbn%3D$isbn&recordSchema=MARC21-xml&maximumRecords=5")?.let { marcLesen(it, isbn) } }?.let { (gefunden, textAdresse) ->
                val text = textAdresse?.takeIf { mitText }?.let { a -> versuch("Klappentext") { netz.holen(a)?.decodeToString()?.let(::klappentext) } }
                gefunden.mit(Feld.BESCHREIBUNG, text.orEmpty()) }) ?: start
        var olBild: String? = null
        if (mitAngaben && (b.titel.isEmpty() || b.seiten == null || b.verlag.isEmpty())) versuch("Open Library") {
            netz.holen("https://openlibrary.org/api/books?bibkeys=ISBN:$isbn&format=json&jscmd=data")?.let { openLibraryLesen(it.decodeToString(), isbn) } }?.let { (o, bild) -> b = Buecher.ergaenzt(b, o); olBild = bild }
        if (mitAngaben && (b.titel.isEmpty() || b.autoren.isEmpty() || b.seiten == null || b.verlag.isEmpty())) versuch("K10plus") {
            netz.holen("https://sru.k10plus.de/opac-de-627?version=1.1&operation=searchRetrieve&query=pica.isb%3D$isbn&recordSchema=marcxml&maximumRecords=5")?.let { marcLesen(it, isbn, verbund = true) } }?.let { (k, textAdresse) -> b = Buecher.ergaenzt(b, k)
                if (mitText && b.beschreibung.isEmpty() && textAdresse != null) versuch("Klappentext") { netz.holen(textAdresse)?.decodeToString()?.let(::klappentext) }?.let { b = b.mit(Feld.BESCHREIBUNG, it) } }
        val bild = if (!mitBild) null else versuch("Cover Nationalbibliothek") { netz.holen("https://portal.dnb.de/opac/mvb/cover?isbn=$isbn")?.takeIf(::istBild) }
            ?: versuch("Cover Open Library") { netz.holen(olBild ?: "https://covers.openlibrary.org/b/isbn/$isbn-L.jpg?default=false")?.takeIf(::istBild) }
        return Datenquelle.Fund(b, bild, fehler)
    }

    /** Erst im Titel suchen; ohne Treffer irgendwo im Datensatz: So geht auch „Reihe: Titel“ vom Cover oder „Titel Verlag Jahr“. */
    override fun ausgaben(titel: String, person: String): Datenquelle.Ausgaben {
        fun woerter(t: String) = t.replace(Regex("""[^\p{L}\p{N}.'’-]+"""), " ").trim()
        val t = woerter(titel); val p = woerter(person); if (t.isEmpty()) return Datenquelle.Ausgaben(emptyList())
        fun fragen(feld: String): List<Buch> { val frage = "$feld all \"$t\"" + (if (p.isEmpty()) "" else " and per all \"$p\"") + " and mat=books"
            return netz.holen("https://services.dnb.de/sru/dnb?version=1.1&operation=searchRetrieve&query=${java.net.URLEncoder.encode(frage, "UTF-8")}&recordSchema=MARC21-xml&maximumRecords=$HOECHSTENS")?.let(::ausgabenLesen).orEmpty() }
        return try { Datenquelle.Ausgaben(fragen("tit").ifEmpty { fragen("woe") }) }
        catch (e: Exception) { Datenquelle.Ausgaben(emptyList(), "Nationalbibliothek: ${e.message ?: e.javaClass.simpleName}") }
    }

    companion object {
        private const val HOECHSTENS = 50
        fun istBild(d: ByteArray) = d.size > 1000 && (d[0] == 0xFF.toByte() && d[1] == 0xD8.toByte() || d[0] == 0x89.toByte() && d[1] == 'P'.code.toByte())

        /**
         * Buch und Adresse des Klappentexts aus MARC21; null = kein Datensatz mit genau dieser ISBN. [verbund] = K10plus: Rollen stehen dort oft nur
         * als Wort oder gar nicht, Verlagsreihen sind von echten Reihen nicht zu unterscheiden, und kyrillische Titel haben manchmal ein Feld mit der Originalschrift.
         */
        fun marcLesen(xml: ByteArray, isbn: String, verbund: Boolean = false): Pair<Buch, String?>? {
            val passend = saetze(xml).filter { s -> s.alle("020").any { u -> u.any { (c, w) -> c in "az9" && Isbn.lesen(w.substringBefore(' ')) == isbn } } }
            // gedruckte Ausgabe (mit Seitenzahl) vor der Online-Ausgabe
            val s = passend.maxByOrNull { (if (seiten(it) != null) 2 else 0) + (if (textVon(it) != null) 1 else 0) } ?: return null
            return buch(s, isbn, verbund)?.let { it to textVon(s) }
        }

        /** Alle Ausgaben einer Antwort, gedruckte zuerst. */
        fun ausgabenLesen(xml: ByteArray): List<Buch> = saetze(xml).sortedBy { seiten(it) == null }.mapIndexedNotNull { i, s ->
            val isbn = s.alle("020").flatten().filter { it.first in "az9" }.firstNotNullOfOrNull { Isbn.lesen(it.second.substringBefore(' ')) }.orEmpty()
            buch(s, isbn, false)?.let { Eintrag("treffer-$i", it.werte) } }.filter { it.titel.isNotEmpty() }.distinctBy { it.werte }

        private fun saetze(xml: ByteArray): List<Satz> {
            val fabrik = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true; isExpandEntityReferences = false }
            val wurzel = fabrik.newDocumentBuilder().parse(xml.inputStream()).documentElement
            fun Element.kinder(name: String) = getElementsByTagNameNS("*", name).let { l -> (0 until l.length).map { l.item(it) as Element } }
            // je Datensatz: Feldnummer → Unterfelder (Kennbuchstabe, Text)
            return wurzel.kinder("record").filter { it.kinder("datafield").isNotEmpty() && it.namespaceURI.orEmpty().contains("MARC21") }.map { r ->
                r.kinder("datafield").map { d -> d.getAttribute("tag") to d.kinder("subfield").map { it.getAttribute("code") to sauber(it.textContent) } } }.map { satz ->
                // 880 mit „245-01/Cyrl“ = Feld 245 in Originalschrift: an die Stelle der Umschrift setzen
                val original = satz.filter { it.first == "880" }.mapNotNull { (_, u) -> u.firstOrNull { it.first == "6" }?.second?.takeIf { "/Cyrl" in it }?.let { it.substringBefore('/') to u } }.toMap()
                if (original.isEmpty()) satz else satz.map { (tag, u) -> val nr = u.firstOrNull { it.first == "6" }?.second?.substringAfter('-'); tag to (original["$tag-$nr"] ?: u) } }
        }
        private fun Satz.alle(tag: String) = filter { it.first == tag }.map { it.second }
        private fun List<Pair<String, String>>.w(code: String) = firstOrNull { it.first == code }?.second.orEmpty()
        private fun textVon(s: Satz) = s.alle("856").firstOrNull { it.w("3") == "Inhaltstext" }?.w("u")?.takeIf { it.startsWith("http") }
        private fun seiten(s: Satz) = s.alle("300").firstNotNullOfOrNull { SEITEN.find(it.w("a"))?.groupValues?.get(1)?.let { z -> Regex("""\d+""").findAll(z).maxOf { n -> n.value.toInt() } } }

        private fun buch(s: Satz, isbn: String, verbund: Boolean): Buch? {
            val t = s.alle("245").firstOrNull() ?: return null
            val titel = listOf(t.w("a"), t.w("n"), t.w("p")).filter { it.isNotEmpty() }.joinToString(". ")
            val personen = s.alle("100") + s.alle("700")
            val haupt = s.alle("100")
            fun List<Pair<String, String>>.ist(rolle: String): Boolean { val codes = filter { it.first == "4" }.map { it.second }; val wort = w("e")
                return rolle in codes || verbund && rolle == "aut" && codes.isEmpty() && (wort == "VerfasserIn" || wort.isEmpty() && this in haupt) }
            fun namen(rolle: String) = personen.filter { it.ist(rolle) }.map { Bereinigung.name(umdrehen(it.w("a"))) }.distinct()
            val reihe = (s.alle("800").map { it.w("t") to it.w("v") } + (if (verbund) emptyList() else s.alle("490") + s.alle("830")).map { it.w("a") to it.w("v") })
                .firstNotNullOfOrNull { (n, v) -> Regex("""\d+""").find(v)?.value?.toInt()?.takeIf { it in 1..99 && n.isNotEmpty() }?.let { reihenname(n, haupt.firstOrNull()?.w("a").orEmpty()) to it.toString() } }
            val sauberTitel = Bereinigung.titel(titel, t.w("b"), reihe?.first.orEmpty(), reihe?.second.orEmpty())
            val v = s.alle("264").firstOrNull() ?: s.alle("260").firstOrNull().orEmpty()
            return Buch(Isbn.kennung(isbn), isbn, sauberTitel.titel, sauberTitel.untertitel, namen("aut"), namen("trl"), v.w("b").trimEnd(']', ' ').removeSurrounding("\""),
                Regex("""\d{4}""").find(v.w("c"))?.value.orEmpty(), seiten(s), SPRACHEN[s.alle("041").firstOrNull()?.w("a")].orEmpty(),
                reihe = sauberTitel.reihe, band = sauberTitel.band,
                genres = genres(s.alle("653").map { it.w("a") }, s.alle("655").map { it.w("a") }, s.alle("082").map { it.w("a") }),
                schlagworte = schlagworte(s.alle("653").map { it.w("a") }, namen("aut") + sauberTitel.titel))
        }
        /** „Adam, A. B., Die Reihe“ und „Die Reihe / A. B. Adam“ → „Die Reihe“. */
        private fun reihenname(n: String, person: String) = n.trim('[', ']', ' ').let { if (person.isEmpty()) it else it.removePrefix("$person, ").removeSuffix(" / ${umdrehen(person)}") }

        private val SPRACHEN = mapOf("ger" to "de", "eng" to "en", "fre" to "fr", "spa" to "es", "ita" to "it", "por" to "pt", "pol" to "pl", "rus" to "ru", "ukr" to "uk", "bul" to "bg", "srp" to "sr")
        /** „383 Seiten“, „431 S.“, „250 p.“, auch mit Vorspann: „280, 8 S“ */
        private val SEITEN = Regex("""(\d[\d\s,\[\]]*)(?:S\b|Seiten|pages|p\b)""")
        /** Steuerzeichen für „nicht sortieren“ (um Der/Die/Das) entfernen. */
        private fun sauber(s: String) = s.filter { it !in '\u0080'..'\u009F' }.replace(Regex("""\s+"""), " ").trim()
        private fun umdrehen(n: String) = if (", " in n) n.substringAfter(", ") + " " + n.substringBefore(", ") else n
        private val WERBUNG = Regex("""bestseller|beststeller|neuerscheinung|neuheit|^b(uch|ücher)$|verlag|^\d+$|taschenbuch|spiegel|geschenk|^e-?books?$""", RegexOption.IGNORE_CASE)
        fun schlagworte(roh: List<String>, eigene: List<String>): List<String> = roh.map { it.trim() }
            .filter { it.length in 2..40 && !it.startsWith("(") && !WERBUNG.containsMatchIn(it) && eigene.none { e -> sortierForm(e) == sortierForm(it) } }
            .distinctBy(::sortierForm).take(25)

        /**
         * Genres aus den Angaben des Verlags. Vertraut wird der Warengruppe des Buchhandels, der Gattung und dem **ersten** BISAC-Code
         * (Selbstverlage hängen oft ein Dutzend unpassende an), dazu eindeutigen Schlagworten. Nichts Eindeutiges → leer.
         */
        fun genres(f653: List<String>, f655: List<String>, ddc: List<String>): List<String> {
            val g = mutableListOf<String>()
            val gruppe = (f653.filter { it.startsWith("(VLB-WN)") } + f655).joinToString(" | ")
            if ("Science Fiction" in gruppe) g += "Science-Fiction"
            if (Regex("""\(VLB-WN\)\d132|/ ?Fantasy""").containsMatchIn(gruppe)) g += "Fantasy"
            if ("Thriller" in gruppe || "Spannung" in gruppe) g += "Thriller"
            if ("Horror" in gruppe) g += "Horror"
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
            // Sachgruppe: 8xx und „B“ = Belletristik, andere Nummern = Sachbuch
            if (g.isEmpty() && ("Sachb" in gruppe || ddc.any { d -> d.firstOrNull()?.isDigit() == true && !d.startsWith("8") })) g += "Sachbuch"
            return Bereinigung.genresOrdnen(g)
        }
        private val BISAC = listOf("FIC028" to "Science-Fiction", "FIC009" to "Fantasy", "FIC030" to "Thriller", "FIC031" to "Thriller", "FIC036" to "Thriller",
            "FIC022" to "Krimi", "FIC015" to "Horror", "FIC002" to "Abenteuer", "TRU" to "True Crime")

        fun klappentext(html: String): String = html.replace(Regex("""(?is)<(head|style|script).*?</\1>"""), "")
            .replace(Regex("""\s+"""), " ").replace(Regex("""(?i)<br\s*/?>|</p>|</div>"""), "\n").replace(Regex("<[^>]*>"), "")
            .replace(Regex("""&(#x?[0-9a-fA-F]+|\w+);""")) { m -> val k = m.groupValues[1]
                if (k[0] == '#') runCatching { String(Character.toChars(if (k[1] in "xX") k.drop(2).toInt(16) else k.drop(1).toInt())) }.getOrDefault(m.value)
                else mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "nbsp" to " ", "apos" to "'")[k] ?: m.value }
            .replace(Regex("""Quelle/Source:.*"""), "").lines().joinToString("\n") { it.trim() }.replace(Regex("""\n{3,}"""), "\n\n").trim()

        fun openLibraryLesen(json: String, isbn: String): Pair<Buch, String?>? {
            val o = Json.parseToJsonElement(json).jsonObject["ISBN:$isbn"]?.jsonObject ?: return null
            fun t(k: String) = o[k]?.jsonPrimitive?.contentOrNull.orEmpty()
            fun namen(k: String) = (o[k] as? JsonArray).orEmpty().mapNotNull { it.jsonObject["name"]?.jsonPrimitive?.contentOrNull }
            val x = Bereinigung.titel(t("title"), t("subtitle"), "", "")
            return Buch(Isbn.kennung(isbn), isbn, x.titel, x.untertitel, namen("authors").map(Bereinigung::name), verlag = namen("publishers").firstOrNull().orEmpty(),
                erschienen = Regex("""\d{4}""").find(t("publish_date"))?.value.orEmpty(), seiten = t("number_of_pages").toIntOrNull() ?: Regex("""^\d+$""").find(t("pagination"))?.value?.toInt(),
                reihe = x.reihe, band = x.band) to o["cover"]?.jsonObject?.get("large")?.jsonPrimitive?.contentOrNull
        }
    }
}
