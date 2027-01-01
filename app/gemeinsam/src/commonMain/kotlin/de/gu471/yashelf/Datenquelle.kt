package de.gu471.yashelf

/** Holt Angaben zu einer Nummer (ISBN, EAN …) aus dem Netz. Läuft im Hintergrund, darf also warten. */
interface Datenquelle {
    /** [eintrag] = nur, was gefunden wurde. [fehler]: Quellen, die nicht erreichbar waren (nicht dasselbe wie „kein Treffer“). */
    data class Fund(val eintrag: Eintrag, val bild: ByteArray?, val fehler: List<String>) { val gedrosselt get() = fehler.any { "(429)" in it }; val leer get() = eintrag.titel.isEmpty() && bild == null }
    /** Nur holen, was gebraucht wird: Quellen drosseln nach vielen Abfragen (429). */
    fun suchen(nummer: String, mitBild: Boolean = true, mitAngaben: Boolean = true, mitText: Boolean = true): Fund
    /** Treffer einer Suche nach Titel und Person, also meist andere Ausgaben. [fehler] null = Quelle hat geantwortet. */
    class Ausgaben(val treffer: List<Eintrag>, val fehler: String? = null)
    /** Für Stücke, deren Nummer keine Quelle kennt; gehört zu [Sammlung.werkFelder]. */
    fun ausgaben(titel: String, person: String): Ausgaben = Ausgaben(emptyList())
}

/**
 * Neuer Eintrag ohne Nummer. [genau] = die Ausgabe liegt vor, dann stimmen auch Verlag, Jahr und Seiten; sonst nur [Sammlung.werkFelder].
 * Die Nummer des Treffers kommt nie mit: Auf dem eigenen Stück steht ja keine.
 */
fun Sammlung.ohneNummer(ausgabe: Eintrag, genau: Boolean): Eintrag =
    Eintrag(kennungOhneNummer(ausgabe.titel, personen(ausgabe).firstOrNull().orEmpty()), ausgabe.werte.filterKeys { it != nummer && (genau || it in werkFelder) })

/**
 * Zwei Einträge desselben Stücks zu einem machen. Wo beide etwas haben, gilt [bleibt]; Listen und eigene Anmerkungen werden vereint, erledigt ist es,
 * wenn es einer der beiden war, und als Tag des Hinzufügens zählt der frühere.
 */
fun Sammlung.zusammengefuehrt(bleibt: Eintrag, weg: Eintrag): Eintrag {
    var e = ergaenzt(bleibt, weg)
    for (f in listOfNotNull(Feld.TAGS, Feld.GENRES, Feld.SCHLAGWORTE).filter { it in felder }) e = e.mit(f, (bleibt.liste(f) + weg.liste(f)).distinctBy(::sortierForm).alsText())
    if (bleibt.anmerkung.isNotEmpty() && weg.anmerkung.isNotEmpty() && weg.anmerkung !in bleibt.anmerkung) e = e.mit(Feld.ANMERKUNG, bleibt.anmerkung + "\n\n" + weg.anmerkung)
    e = e.mit(Feld.WUNSCH, if (bleibt.wunsch && weg.wunsch) "ja" else "")   // eines davon ist da
    val leihe = if (bleibt.verliehenAn.isNotEmpty()) bleibt else weg; e = e.mit(Feld.VERLIEHEN_AN, leihe.verliehenAn).mit(Feld.VERLIEHEN_AM, if (leihe.verliehenAn.isEmpty()) "" else leihe.verliehenAm)   // Name und Tag gehören zusammen
    listOf(bleibt.hinzugefuegt, weg.hinzugefuegt).filter { it.isNotEmpty() }.minOrNull()?.let { e = e.mit(Feld.HINZUGEFUEGT, it) }
    return e
}

/** Jedes Werk nur einmal, in der gegebenen Reihenfolge. */
fun Sammlung.werke(treffer: List<Eintrag>) = treffer.distinctBy { e -> werkFelder.map { sortierForm(e[it]) } }

/** Was [alt] von einer anderen Ausgabe übernehmen kann: nur leere Felder, und nur solche, die in jeder Ausgabe gleich sind. */
fun Sammlung.vonAusgabe(alt: Eintrag, ausgabe: Eintrag): Map<Feld, String> {
    val neu = ergaenzt(alt, Eintrag(ausgabe.id, ausgabe.werte.filterKeys { it in werkFelder }))
    return felder.filter { neu[it] != alt[it] }.associateWith { neu[it] }
}

/** Nur leere Felder von [alt] füllen; Eigenes wird nie überschrieben. */
fun Sammlung.ergaenzt(alt: Eintrag, neu: Eintrag): Eintrag = felder.fold(alt) { b, f ->
    // Band gehört zur Reihe: nur gemeinsam übernehmen, sonst entsteht „Band 3“ ohne oder mit falscher Reihe
    if ((f == Feld.REIHE || f == Feld.BAND) && (alt.reihe.isNotEmpty() || alt.band.isNotEmpty())) b
    // „Parabel 3: Ebbe“ enthält den Untertitel schon
    else if (f == Feld.UNTERTITEL && sortierForm(neu.untertitel) in sortierForm(alt.titel.ifEmpty { neu.titel })) b
    else if (b[f].isEmpty() && neu[f].isNotEmpty()) b.mit(f, neu[f]) else b }
