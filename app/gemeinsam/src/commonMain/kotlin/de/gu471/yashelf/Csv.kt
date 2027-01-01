package de.gu471.yashelf

/** Felder, die nur die App selbst etwas angehen. */
internal val INTERN = setOf(Feld.COVER, Feld.SCHLAGWORTE, Feld.TEXTFOTO, Feld.GESUCHT)

/**
 * Alle Einträge samt Wünschen als Tabelle, nach Titel sortiert, die Spalten in der Reihenfolge der Bearbeiten-Seite. [CsvImport] liest sie wieder ein; dafür steht am Ende die [KENNUNG].
 * Das Zeichen am Anfang (BOM) und der [trenner] sind so gewählt, dass auch Excel die Datei richtig öffnet: Mit deutscher Einstellung erwartet es Strichpunkte.
 */
fun Bestand.alsCsv(trenner: Char = if (Sprache.deutsch) ';' else ','): String {
    val felder = sammlung.felder.filter { it !in INTERN } + KENNUNG
    fun zelle(w: String): String { val s = if (FORMEL.containsMatchIn(w)) "'$w" else w; return if (s.any { it == trenner || it == '"' || it == '\n' || it == '\r' }) "\"" + s.replace("\"", "\"\"") + "\"" else s }
    fun wert(e: Eintrag, f: Feld) = when {
        f == KENNUNG -> e.id
        f == Feld.GENRES -> e.genres.joinToString(", ", transform = sammlung::genreName)
        f.art == Art.DATUM -> e[f]                                                            // JJJJ-MM-TT lässt sich in jeder Tabelle sortieren
        f.art == Art.BEWERTUNG -> if (Sprache.deutsch) e[f].replace('.', ',') else e[f]
        f.art == Art.JA_NEIN -> if (e[f] == "ja") tr("Ja").lowercase() else ""
        else -> f.anzeige(e[f]) }
    return "\uFEFF" + (listOf(felder.map { zelle(it.name) }) + Liste.sortiert(alle, Sortierung.TITEL).map { e -> felder.map { zelle(wert(e, it)) } }).joinToString("") { it.joinToString(trenner.toString()) + "\r\n" }
}
/** Angaben aus dem Netz, die eine Tabelle als Formel ausführen würde; ein Hochkomma davor macht sie zu Text. Aufzählungen („- …“) bleiben. */
private val FORMEL = Regex("""^(?:[=+@\t\r]|-\S)""")
/** Ein so gesetztes Hochkomma, beim Einlesen wieder zu entfernen. */
internal val HOCHKOMMA = Regex("""^'(?:[=+@\t\r]|-\S)""")
