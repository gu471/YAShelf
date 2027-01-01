package de.gu471.yashelf

/** Vergleichsform: klein, Umlaute wie im Telefonbuch-Alltag (ä = a, ß = ss), Zeichen wie „’“ oder „.“ egal. */
fun sortierForm(s: String): String = buildString {
    for (c in s.lowercase()) when (c) {
        'ä', 'à', 'á', 'â' -> append('a'); 'ö', 'ó', 'ô' -> append('o'); 'ü', 'ú', 'û' -> append('u')
        'é', 'è', 'ê', 'ë' -> append('e'); 'í', 'î', 'ï' -> append('i'); 'ç' -> append('c'); 'ñ' -> append('n'); 'ß' -> append("ss")
        else -> if (c.isLetterOrDigit()) append(c) else if (isNotEmpty() && last() != ' ') append(' ')
    }
}.trim()

/** Zum Vergleichen von Reihennamen: „Adam's Welt-Serie“ und „Adam’s Welt“ sind dieselbe Reihe. */
fun reihenForm(s: String): String = sortierForm(s).let { it.removeSuffix(" serie").removeSuffix(" reihe").removeSuffix(" series").ifEmpty { it } }

/** Zum Sortieren: Zahlen nach ihrem Wert, „Parabel 2“ vor „Parabel 10“. */
fun sortierSchluessel(s: String): String = Regex("""\d+""").replace(sortierForm(s)) { it.value.padStart(8, '0') }

/** Titel zum Sortieren. Beginnt er mit dem Reihennamen, zählt dort die Bandnummer: „Parabel: Am Rand“ (Band 1) vor „Parabel 2“. */
fun titelSchluessel(b: Eintrag): String {
    val t = sortierSchluessel(b.titel); val r = sortierSchluessel(b.reihe); val z = b.bandZahl
    if (r.isEmpty() || z == null || !(t == r || t.startsWith("$r "))) return t
    return "$r ${z.toInt().toString().padStart(8, '0')} ${((z % 1) * 100).toInt().toString().padStart(2, '0')} $t"
}

/** „Philine P. Pohlmann“ → „pohlmann philine p“. */
fun nachnameZuerst(name: String): String = sortierForm(name.substringAfterLast(' ') + " " + name.substringBeforeLast(' ', ""))

/** Eine Art zu sortieren; [wert] null = ohne Angabe, steht immer am Ende. */
class Sortierung(val name: String, private val beschriftung: () -> String, val wert: (Eintrag) -> Comparable<*>?) {
    val anzeige get() = beschriftung()
    companion object {
        /** Sortierung nach einem Feld, passend zu seiner Art; Listen zählen nach ihrem ersten Eintrag. */
        fun nach(f: Feld, anzeige: String? = null) = Sortierung(f.schluessel.uppercase(), { anzeige?.let { tr(it) } ?: f.name }) { e -> when (f.art) {
            Art.ZAHL -> e[f].toIntOrNull(); Art.BEWERTUNG -> e[f].toDoubleOrNull(); Art.JA_NEIN -> e[f] == "ja"; Art.DATUM -> e[f].ifEmpty { null }
            Art.LISTE -> e.liste(f).firstOrNull()?.let(::sortierForm); else -> e[f].ifEmpty { null }?.let(::sortierForm) } }
        fun nachPerson(anzeige: String, f: Feld) = Sortierung("PERSON", { tr(anzeige) }) { e -> e.liste(f).firstOrNull()?.let(::nachnameZuerst) }
        val TITEL = Sortierung("TITEL", { tr("Titel") }, ::titelSchluessel); val REIHE = Sortierung("REIHE", { tr("Reihe und Band") }) { it.reihe.ifEmpty { null }?.let(::sortierSchluessel) }
        val ERSCHIENEN = nach(Feld.ERSCHIENEN); val GENRE = nach(Feld.GENRES, "Genre"); val BEWERTUNG = nach(Feld.BEWERTUNG); val HINZUGEFUEGT = nach(Feld.HINZUGEFUEGT); val VERLIEHEN = nach(Feld.VERLIEHEN_AM)
    }
}

/** Gewählte Genres oder Tags. [jeder]: alle [werte] müssen dran sein, sonst genügt einer. [ohne]: nur, was keine hat. */
data class Auswahl(val werte: Set<String> = emptySet(), val jeder: Boolean = true, val ohne: Boolean = false) {
    constructor(wert: String) : this(setOf(wert))
    val aktiv get() = ohne || werte.isNotEmpty()
    fun passt(l: List<String>) = if (ohne) l.isEmpty() else werte.isEmpty() || if (jeder) l.containsAll(werte) else l.any { it in werte }
    fun umschalten(w: String) = copy(werte = if (w in werte) werte - w else werte + w, ohne = false)
}

/** Alle Einschränkungen gelten zusammen; null = egal, bei [genre] und [tag] leer = Einträge ohne. [gruppe] = dieser Wert steht in diesem Feld (Autor, Reihe …). */
data class Filter(val suche: String = "", val erledigt: Boolean? = null, val genres: Auswahl = Auswahl(), val tags: Auswahl = Auswahl(), val gruppe: Pair<Feld, String>? = null, val verliehen: Boolean = false)

object Liste {
    /** Jedes Suchwort muss irgendwo im Eintrag vorkommen (auch als Wortteil). Eine ganze Nummer (ISBN …) geht mit und ohne Striche. */
    fun passt(e: Eintrag, f: Filter, s: Sammlung): Boolean {
        if (f.erledigt != null && s.erledigt(e) != f.erledigt) return false
        if (!f.genres.passt(e.genres) || !f.tags.passt(e.tags)) return false
        if (f.verliehen && e.verliehenAn.isEmpty()) return false
        f.gruppe?.let { (feld, wert) -> if (if (feld.art == Art.LISTE) wert !in e.liste(feld) else wert != e[feld]) return false }
        if (f.suche.isBlank()) return true
        s.nummerLesen(f.suche)?.let { return s.nummer(e) == it }
        val text = sortierForm(s.felder.filter { it.suchbar }.joinToString(" ") { e[it] } + " " + e.genres.joinToString(" ", transform = s::genreName))
        return sortierForm(f.suche).split(' ').all { it in text }
    }

    /** Sortiert; Einträge ohne Wert stehen immer am Ende, auch absteigend. Bei Gleichstand: Reihe/Band, dann Titel. */
    fun sortiert(eintraege: List<Eintrag>, nach: Sortierung, absteigend: Boolean = false): List<Eintrag> {
        val wert = nach.wert
        val danach = compareBy<Eintrag>({ sortierSchluessel(it.reihe) }, { it.bandZahl ?: Double.MAX_VALUE }, { sortierSchluessel(it.titel) }, { it.id })
        val (mit, ohne) = eintraege.partition { wert(it) != null }
        @Suppress("UNCHECKED_CAST")   // je Sortierung liefert wert() immer denselben Typ
        val haupt = Comparator<Eintrag> { a, b -> compareValues(wert(a) as Comparable<Any>, wert(b) as Comparable<Any>) }
        return mit.sortedWith((if (absteigend) haupt.reversed() else haupt).then(danach)) + ohne.sortedWith(danach)
    }

    /** Dasselbe Werk in anderer Ausgabe: gleicher Titel und eine gemeinsame Person nach Nachname (fehlt sie, zählt der Titel allein). */
    fun andereAusgabe(eintraege: List<Eintrag>, b: Eintrag, s: Sammlung): Eintrag? {
        fun namen(x: Eintrag) = s.personen(x).map { sortierForm(it).substringAfterLast(' ') }.toSet()
        val t = sortierForm(b.titel); if (t.isEmpty()) return null
        return eintraege.firstOrNull { x -> (sortierForm(x.titel) == t || x.untertitel.isNotEmpty() && sortierForm(x.titel + " " + x.untertitel) == t || b.untertitel.isNotEmpty() && sortierForm(b.titel + " " + b.untertitel) == sortierForm(x.titel)) &&
            (namen(x).isEmpty() || namen(b).isEmpty() || namen(x).any { it in namen(b) }) }
    }

    /** Derselbe Titel von derselben Person, einmal mit und einmal ohne Nummer: wohl zweimal erfasst. Zwei mit Nummer sind verschiedene Ausgaben. */
    fun doppelt(eintraege: List<Eintrag>, b: Eintrag, s: Sammlung): Eintrag? = andereAusgabe(eintraege.filter { it.id != b.id && s.nummer(it).isEmpty() != s.nummer(b).isEmpty() }, b, s)

    /** Aus dem Netz Geholtes: Gibt es die Reihe unter etwas anderem Namen schon, gilt der vorhandene (bei mehreren der häufigste). */
    fun reiheAngleichen(eintraege: List<Eintrag>, neu: Eintrag): Eintrag { if (neu.reihe.isEmpty()) return neu; val k = reihenForm(neu.reihe)
        return eintraege.filter { reihenForm(it.reihe) == k }.groupingBy { it.reihe }.eachCount().maxByOrNull { it.value }?.let { neu.mit(Feld.REIHE, it.key) } ?: neu }

    /** Lücken einer Reihe: Bände 1 bis zum höchsten vorhandenen, die fehlen. */
    fun fehlendeBaende(eintraege: List<Eintrag>): List<Int> {
        val da = eintraege.mapNotNull { it.bandZahl }.filter { it % 1.0 == 0.0 }.map { it.toInt() }.toSet()
        return (1..(da.maxOrNull() ?: 0).coerceAtMost(200)).filter { it !in da }
    }
}
