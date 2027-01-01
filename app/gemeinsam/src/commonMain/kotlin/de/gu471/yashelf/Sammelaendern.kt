package de.gu471.yashelf

/** Ein Handgriff für viele Einträge: [wert] zu einer Liste dazu oder daraus weg; bei Ja/Nein-Feldern setzen oder leeren. */
class Handgriff(val feld: Feld, val dazu: Boolean, val wert: String = "") {
    /** Was sich an [e] ändert; leer = passt schon. */
    fun auf(e: Eintrag): Map<Feld, String> {
        val neu = if (feld.art == Art.LISTE) (if (dazu) e.liste(feld) + wert else e.liste(feld) - wert).distinct().alsText() else if (dazu) "ja" else ""
        return if (neu == e[feld]) emptyMap() else mapOf(feld to neu) }
}

/** Alle Handgriffe nacheinander; leer = an [e] passt schon alles. */
fun List<Handgriff>.auf(e: Eintrag): Map<Feld, String> { val neu = fold(e) { x, h -> h.auf(x).entries.fold(x) { y, (f, w) -> y.mit(f, w) } }; return map { it.feld }.distinct().filter { neu[it] != e[it] }.associateWith { neu[it] } }

/** Nimmt [h] dazu und ersetzt, was ihm widerspricht: „Gelesen“ und „Ungelesen“, denselben Tag dazu und weg. */
fun List<Handgriff>.mit(h: Handgriff) = filterNot { it.feld == h.feld && it.wert == h.wert } + h

/** Tag oder Genre [alt] überall durch [neu] ersetzen, null = wegnehmen; gibt es [neu] schon, werden beide eins. Auch bei Wünschen. */
fun umbenennen(b: Bestand, feld: Feld, alt: String, neu: String?): Importplan {
    val l = b.alle.filter { alt in it.liste(feld) }.map { e -> e to mapOf(feld to e.liste(feld).mapNotNull { if (it == alt) neu else it }.distinct().alsText()) }
    return Importplan(emptyList(), l, 0, emptyList(), emptyList(), if (feld == Feld.GENRES) listOfNotNull(alt to false, neu?.let { it to true }).toMap() else emptyMap())
}

/** Die letzte Änderung an vielen Einträgen auf diesem Gerät, solange sie sich zurücknehmen lässt. [art]: „import“ oder „viele“. */
data class Letzte(val art: String, val tag: String, val neu: Int, val geaendert: Int)

/** Eine Angabe aus der letzten großen Änderung. [feld]: Schlüssel; [GELOESCHT] = neu angelegt. [bleibt]: seitdem anders gesetzt oder schon gelöscht, wird nicht zurückgenommen. */
data class Ruecknahme(val id: String, val feld: String, val vorher: String, val jetzt: String, val bleibt: Boolean)
