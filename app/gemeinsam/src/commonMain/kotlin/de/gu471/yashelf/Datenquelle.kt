package de.gu471.yashelf

/** Holt Angaben zu einer Nummer (ISBN, EAN …) aus dem Netz. Läuft im Hintergrund, darf also warten. */
interface Datenquelle {
    /** [eintrag] = nur, was gefunden wurde. [fehler]: Quellen, die nicht erreichbar waren (nicht dasselbe wie „kein Treffer“). */
    data class Fund(val eintrag: Eintrag, val bild: ByteArray?, val fehler: List<String>) { val gedrosselt get() = fehler.any { "(429)" in it }; val leer get() = eintrag.titel.isEmpty() && bild == null }
    /** Nur holen, was gebraucht wird: Quellen drosseln nach vielen Abfragen (429). */
    fun suchen(nummer: String, mitBild: Boolean = true, mitAngaben: Boolean = true, mitText: Boolean = true): Fund
}

/** Nur leere Felder von [alt] füllen; Eigenes wird nie überschrieben. */
fun Sammlung.ergaenzt(alt: Eintrag, neu: Eintrag): Eintrag = felder.fold(alt) { b, f ->
    // Band gehört zur Reihe: nur gemeinsam übernehmen, sonst entsteht „Band 3“ ohne oder mit falscher Reihe
    if ((f == Feld.REIHE || f == Feld.BAND) && (alt.reihe.isNotEmpty() || alt.band.isNotEmpty())) b
    // „Parabel 3: Ebbe“ enthält den Untertitel schon
    else if (f == Feld.UNTERTITEL && sortierForm(neu.untertitel) in sortierForm(alt.titel.ifEmpty { neu.titel })) b
    else if (b[f].isEmpty() && neu[f].isNotEmpty()) b.mit(f, neu[f]) else b }
