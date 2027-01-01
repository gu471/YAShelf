package de.gu471.yashelf.sammlung.buecher

import de.gu471.yashelf.*

/**
 * Liest den Export der App „Bookshelf“. Die Datei ist fehlerhaft (Anführungszeichen in Beschreibungen sind nicht
 * maskiert), deshalb kein gewöhnlicher CSV-Leser: Bücher beginnen mit „"Nummer","ISBN",“, die Felder bis vor
 * „Description“ sind sauber, und die Beschreibung reicht bis zum Datum am Ende.
 */
object BookshelfCsv {
    class Fehler(text: String) : Exception(text)
    private val ANFANG = Regex("""^"\d+","(?:\d{13}|\d{9}[\dXx]|)",""", RegexOption.MULTILINE)
    private val ENDE = Regex("""(?:"([\s\S]*)")?,"?(\d{4}-\d\d-\d\d)[^,"]*"?""")

    fun lesen(text: String): List<Buch> {
        val t = text.removePrefix("\uFEFF").replace("\r\n", "\n")
        val spalten = t.substringBefore('\n').split(',').map { it.trim('"') }
        val vorText = spalten.indexOf("Description")
        if (vorText < 0 || spalten.last() != "Date added" || vorText != spalten.size - 2) throw Fehler("Kein Bookshelf-Export (Spalten passen nicht)")
        val rest = t.substringAfter('\n')
        val start = ANFANG.findAll(rest).map { it.range.first }.toList()
        if (start.isEmpty() || rest.substring(0, start[0]).isNotBlank()) throw Fehler("Anfang des ersten Buchs nicht gefunden")
        return start.mapIndexed { i, a -> buch(rest.substring(a, start.getOrElse(i + 1) { rest.length }).trimEnd(), spalten, vorText, i + 1) }
    }

    private fun buch(z: String, spalten: List<String>, vorText: Int, nr: Int): Buch {
        val f = HashMap<String, String>(); var i = 0
        for (s in 0 until vorText) {
            if (z.getOrNull(i) == '"') {
                val w = StringBuilder(); var j = i + 1
                while (true) {
                    if (j >= z.length) throw Fehler("Buch $nr: Feld „${spalten[s]}“ endet nicht")
                    if (z[j] == '"') { if (z.getOrNull(j + 1) == '"') { w.append('"'); j += 2; continue } else break }
                    w.append(z[j++])
                }
                if (z.getOrNull(j + 1) != ',') throw Fehler("Buch $nr: Feld „${spalten[s]}“ nicht lesbar")
                f[spalten[s]] = w.toString(); i = j + 2
            } else {
                val j = z.indexOf(',', i); if (j < 0) throw Fehler("Buch $nr: Felder fehlen")
                f[spalten[s]] = z.substring(i, j); i = j + 1
            }
        }
        val e = ENDE.matchEntire(z.substring(i)) ?: throw Fehler("Buch $nr: Beschreibung oder Datum nicht lesbar")
        fun w(n: String) = f[n].orEmpty().replace('\u00A0', ' ').trim()
        fun liste(n: String) = w(n).split(',').map { it.trim() }.filter { it.isNotEmpty() }
        val isbn = Isbn.lesen(w("ISBN")) ?: throw Fehler("Buch $nr: ISBN ungültig")
        val t = Bereinigung.titel(w("Title"), w("Subtitle"), w("Series"), w("Volume"))
        return Buch(
            id = Isbn.kennung(isbn), isbn = isbn, titel = t.titel, untertitel = t.untertitel, reihe = t.reihe, band = t.band,
            autoren = liste("Authors").filter { it != "Unknown Author" }.map(Bereinigung::name),
            uebersetzer = liste("Translators").map(Bereinigung::name),
            verlag = w("Publisher"), erschienen = w("Published At"), seiten = w("Page Count").toIntOrNull()?.takeIf { it > 0 },
            sprache = w("Language"), format = w("Format"), gelesen = w("Read") == "1", bewertung = w("My Rating").toDoubleOrNull()?.takeIf { it > 0 },
            anmerkung = listOf(w("Short note"), w("Advanced note"), w("Review")).filter { it.isNotEmpty() }.joinToString("\n\n"),
            genres = Bereinigung.genres(w("Categories")),
            beschreibung = e.groupValues[1].replace("\"\"", "\"").trim(), hinzugefuegt = e.groupValues[2],
        )
    }
}

/** Räumt Altlasten aus Titeln, Namen und Genres auf. */
object Bereinigung {
    data class Titel(val titel: String, val untertitel: String, val reihe: String, val band: String)
    private val AUSGABE = Regex("""\s*\((?:German Edition|Deutsche Ausgabe)\)""", RegexOption.IGNORE_CASE)
    private val KLAMMER = Regex("""\s*\(([^()#]+?),?\s*#(\d+(?:\.\d+)?)\)\s*$""")
    private val ANHANG = Regex("""\s+[–—-]\s+|:\s+|\s+\(""")
    /** „Roman - Das große Epos vom Autor von …“: Werbung, kein Untertitel. */
    private val WERBUNG = Regex("""^(?:Science[- ]Fiction[- ]Thriller|Roman|Thriller)\s+[–—-]\s.*""", RegexOption.IGNORE_CASE)
    private val FLOSKEL = Regex("""^(?:Science[- ]Fiction[- ]Thriller|Roman|Thriller)$""", RegexOption.IGNORE_CASE)

    /** „Titel (Reihe, #2)“ → Reihe + Band; die deutsche Reihe aus dem Titel geht vor der englischen aus der Spalte. */
    fun titel(titel: String, untertitel: String, reihe: String, band: String): Titel {
        var t = titel.replace(AUSGABE, "").trim(); var r = reihe; var b = band
        KLAMMER.find(t)?.let { r = it.groupValues[1].trim(); b = it.groupValues[2]; t = t.removeRange(it.range).trim() }
        val teile = t.split(": ")
        if (teile.size > 1 && FLOSKEL.matches(teile.last())) t = teile.dropLast(1).joinToString(": ")
        // „Die Probe – Die Reihe“: Der angehängte Reihenname steht schon im eigenen Feld
        if (r.isNotEmpty()) ANHANG.findAll(t).firstOrNull { it.range.first > 0 && reihenForm(t.substring(it.range.last + 1)) == reihenForm(r) }?.let { t = t.substring(0, it.range.first).trim() }
        val u = untertitel.split(" ; ").filterNot { FLOSKEL.matches(it) || WERBUNG.matches(it) }.joinToString(" ; ").takeUnless { it.isEmpty() || FLOSKEL.matches(it) || t.endsWith(it) }.orEmpty()
        return Titel(t, u, r, b)
    }

    /** „E.V. Bach“ und „Philine P Pohlmann“ → „E. V. Bach“, „Philine P. Pohlmann“. */
    fun name(n: String): String = n.replace(Regex("""\.(?=\p{L})"""), ". ").split(Regex("""\s+"""))
        .joinToString(" ") { if (it.length == 1 && it[0].isUpperCase()) "$it." else it }

    private val GENRE_REGELN = listOf(
        "space opera" to "Space Opera", "science fiction" to "Science-Fiction", "science-fiction" to "Science-Fiction",
        "true crime" to "True Crime", "thriller" to "Thriller", "horror" to "Horror", "abenteuer" to "Abenteuer", "adventure" to "Abenteuer",
        "psychologie" to "Sachbuch", "unterhaltung" to "Unterhaltung")

    /** Bookshelf-Kategorien auf die eigene Liste. „Science Fiction & Fantasy“ ist Amazons Oberbegriff → nur Science-Fiction. */
    fun genres(kategorien: String): List<String> = kategorien.split(',').map { it.trim().lowercase() }.flatMap { k ->
        val treffer = GENRE_REGELN.filter { (muster, _) -> muster in k }.map { it.second }
        if (k == "fantasy") listOf("Fantasy") else if (k == "crime") listOf("Krimi") else treffer
    }.let(::genresOrdnen)

    /** Space Opera ist immer auch Science-Fiction; Reihenfolge wie in der Vorgabe, damit die Liste das Wichtigste zeigt. */
    fun genresOrdnen(g: List<String>): List<String> = (if ("Space Opera" in g) g + "Science-Fiction" else g).distinct()
        .sortedBy { x -> GENRES_VORGABE.indexOf(x).let { if (it < 0) Int.MAX_VALUE else it } }

    /** Zeilen „ISBN⇥Feld⇥Wert⇥Beleg“ auf die eingelesenen Bücher anwenden. Unbekannte ISBN oder Feld = Fehler. */
    fun ergaenzen(buecher: List<Buch>, tabelle: String): List<Buch> {
        val b = buecher.associateBy { it.isbn }.toMutableMap()
        for (z in tabelle.lines().filter { it.isNotBlank() && !it.startsWith("#") }) {
            val t = z.split('\t'); val alt = b[t[0]] ?: throw BookshelfCsv.Fehler("Ergänzung: ISBN ${t[0]} nicht in der CSV")
            val feld = Buecher.feld(t.getOrElse(1) { "" }); if (feld == null || t.size < 3) throw BookshelfCsv.Fehler("Ergänzung nicht lesbar: $z")
            b[t[0]] = if (feld == Feld.GENRES) alt.mit(Feld.GENRES, genresOrdnen(t[2].split(',').map { it.trim() }).alsText()) else alt.mit(feld, t[2])
        }
        return buecher.map { b.getValue(it.isbn) }
    }
}
