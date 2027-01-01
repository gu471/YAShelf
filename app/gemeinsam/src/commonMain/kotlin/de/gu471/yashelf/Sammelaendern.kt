package de.gu471.yashelf

/** Ein Handgriff für viele Einträge: [wert] zu einer Liste dazu oder daraus weg; bei Ja/Nein-Feldern setzen oder leeren. */
class Handgriff(val feld: Feld, val dazu: Boolean, val wert: String = "") {
    /** Was sich an [e] ändert; leer = passt schon. */
    fun auf(e: Eintrag): Map<Feld, String> {
        val neu = if (feld.art == Art.LISTE) (if (dazu) e.liste(feld) + wert else e.liste(feld) - wert).distinct().alsText() else if (dazu) "ja" else ""
        return if (neu == e[feld]) emptyMap() else mapOf(feld to neu) }
}

/** Die letzte Änderung an vielen Einträgen auf diesem Gerät, solange sie sich zurücknehmen lässt. [art]: „import“ oder „viele“. */
data class Letzte(val art: String, val tag: String, val neu: Int, val geaendert: Int)
