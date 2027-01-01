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

/** Die letzte Änderung an vielen Einträgen auf diesem Gerät, solange sie sich zurücknehmen lässt. [art]: „import“ oder „viele“. */
data class Letzte(val art: String, val tag: String, val neu: Int, val geaendert: Int)
