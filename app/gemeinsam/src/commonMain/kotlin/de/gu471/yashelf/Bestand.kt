package de.gu471.yashelf

/** Eine Eingabe: Feld eines Eintrags (oder [GENRE_LISTE]) bekommt einen Wert. [geraet] + [nummer] sind eindeutig. */
data class Aenderung(val id: String, val feld: String, val wert: String, val zeit: Long, val geraet: String, val nummer: Long)

/** Kennung der erweiterbaren Genre-Liste; feld = Name des Genres, wert = „ja“ (vorhanden) oder leer (entfernt). */
const val GENRE_LISTE = "genre-liste"
/** Feld „geloescht“ = „ja“ blendet einen Eintrag aus; späteres Neuanlegen setzt es wieder auf leer. */
const val GELOESCHT = "geloescht"

/** Feld „sammlung“ = [Sammlung.schluessel]; fehlt es, ist es ein Buch (so sind alle Dateien von vor den Sammlungen). */
const val SAMMLUNG = "sammlung"

/** Einträge und Genres einer [Sammlung] aus den Änderungen aller Geräte. Je Feld gewinnt die jüngste Eingabe. */
class Bestand private constructor(val sammlung: Sammlung, /** Auch die Wünsche; zum Nachschlagen einer Kennung oder Nummer. */ val alle: List<Eintrag>, val genres: List<String>,
    /** Der Papierkorb, zuletzt Gelöschtes zuerst. */ val geloescht: List<Eintrag>) {
    /** Was wirklich da ist. Alles Zählen und Auflisten geht hiervon aus. */
    val eintraege = alle.filter { !it.wunsch }
    val wuensche = alle.filter { it.wunsch }
    fun eintrag(id: String) = alle.firstOrNull { it.id == id }
    /** Die Einträge derselben Liste wie [e]: Wünsche oder Vorhandenes. */
    fun gleicheListe(e: Eintrag) = if (e.wunsch) wuensche else eintraege
    companion object {
        internal val JUENGER = compareBy<Aenderung>({ it.zeit }, { it.geraet }, { it.nummer })

        /** Je Kennung und Feld die jüngste Eingabe. */
        fun geltende(aenderungen: Collection<Aenderung>): Map<String, Map<String, Aenderung>> { val gilt = HashMap<String, HashMap<String, Aenderung>>()
            for (a in aenderungen) gilt.getOrPut(a.id) { HashMap() }.let { f -> val alt = f[a.feld]; if (alt == null || JUENGER.compare(a, alt) > 0) f[a.feld] = a }
            return gilt }

        fun aus(aenderungen: Collection<Aenderung>, sammlung: Sammlung = SAMMLUNGEN.first()): Bestand {
            val gilt = geltende(aenderungen)
            val eigene = gilt[sammlung.genreListe].orEmpty().mapValues { it.value.wert == "ja" }
            val (weg, da) = gilt.entries.filter { (id, f) -> !id.startsWith(GENRE_LISTE) && (f[SAMMLUNG]?.wert ?: SAMMLUNGEN.first().schluessel) == sammlung.schluessel }.partition { it.value[GELOESCHT]?.wert == "ja" }
            fun eintrag(x: Map.Entry<String, Map<String, Aenderung>>) = Eintrag(x.key, x.value.values.mapNotNull { a -> sammlung.feld(a.feld)?.let { it to it.ordnen(a.wert) } }.toMap())
            val eintraege = da.map(::eintrag); val geloescht = weg.sortedWith(compareByDescending(JUENGER) { it.value.getValue(GELOESCHT) }).map(::eintrag).filter { it.titel.isNotEmpty() || sammlung.nummer(it).isNotEmpty() }
            val genres = (sammlung.genres + eigene.keys).filter { eigene[it] != false } + eintraege.flatMap { it.genres }
            return Bestand(sammlung, eintraege.sortedBy { it.id }, genres.distinct().sortedBy { sortierForm(it) }, geloescht)
        }
    }
}
