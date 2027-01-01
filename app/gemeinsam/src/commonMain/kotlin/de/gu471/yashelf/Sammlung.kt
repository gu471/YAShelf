package de.gu471.yashelf

import de.gu471.yashelf.sammlung.buecher.Buecher

/** Alle Sammlungen der App. Eine neue anmelden = hier eine Zeile, dazu ihre Datenquelle in `Datenquellen.kt` (Anleitung: SAMMLUNG-BAUEN.md). */
val SAMMLUNGEN: List<Sammlung> = listOf(Buecher)

/** Erledigt oder nicht: gelesen, gesehen, gehört … */
class Zustand(val feld: Feld, private val erledigt: String, private val offen: String) { val ja get() = tr(erledigt); val nein get() = tr(offen) }

/** Beschreibt, was gesammelt wird. Der Kern (Scannen, Liste, Suche, Bearbeiten, Speicher, Abgleich) richtet sich danach und kennt selbst keine Bücher. */
abstract class Sammlung(
    /** Steht in den Dateien und darf sich nie ändern; nur a–z. */
    val schluessel: String, private val eines: String, private val viele: String) {
    val einzahl get() = tr(eines); val mehrzahl get() = tr(viele)
    /** In der Reihenfolge der Bearbeiten-Seite. Reihen, Genres und Textfoto gibt es, wenn das Feld dabei ist. */
    abstract val felder: List<Feld>
    /** Feld mit der Nummer aus dem Barcode, z. B. ISBN. */
    abstract val nummer: Feld
    /** Barcode oder Eingabe → Nummer in fester Form; null = gehört nicht hierher. */
    abstract fun nummerLesen(text: String): String?
    /** Feste Kennung: Wird dasselbe Stück auf zwei Geräten angelegt, ist es dadurch von selbst eines. */
    open fun kennung(nummer: String) = "$schluessel-$nummer"
    /** Nummer aus gelesenem Text (Kamera), auch gedruckt ohne Strichcode; null = keine dabei. Gehört zu [nummerImText]. */
    open fun nummerAusText(text: String): String? = null
    open val nummerImText = false
    /**
     * Kennung für Stücke ohne Nummer, aus Titel und Person: gleich auf allen Geräten, egal ob „Adam, Eva“ oder „Eva Adam“. Steht in den Dateien, die Rechnung
     * (FNV-1a, 64 Bit) darf sich nie ändern. Wird der Titel später korrigiert, bleibt die Kennung.
     */
    fun kennungOhneNummer(titel: String, person: String): String { var h = 0xcbf29ce484222325uL
        for (b in (sortierForm(titel) + "|" + sortierForm(person).split(' ').sorted().joinToString(" ")).encodeToByteArray()) h = (h xor b.toUByte().toULong()) * 0x100000001b3uL
        return "$schluessel-ohne-" + h.toString(16).padStart(16, '0') }
    open val zustand: Zustand? = null
    /** Wer es gemacht hat (Autoren, Interpreten); eine Liste, anklickbar, sortiert nach Nachname. */
    open val personen: Feld? = null
    /** Vorgabe für die Genre-Liste, in der App erweiterbar. */
    open val genres: List<String> = emptyList()
    /** Weitere Namen für vorgegebene Genres beim Import, als [sortierForm]. */
    open val genreWoerter: Map<String, String> = emptyMap()
    /** Import: steckt im Titel noch mehr, z. B. „Titel (Reihe, #2)“? */
    open fun titelZerlegen(titel: String): Map<Feld, String> = emptyMap()
    open val sortierungen: List<Sortierung> get() = listOf(Sortierung.TITEL)
    /** Gibt es eine Datenquelle im Netz? */
    open val ausDemNetz = false
    /** Felder, die in jeder Ausgabe gleich sind (Titel, Autor, Reihe – nicht Seiten oder Verlag). Leer = keine Suche nach anderen Ausgaben. */
    open val werkFelder: List<Feld> = emptyList()
    open val texte: Texte get() = Texte(this)

    /** Vorgegebene Genres stehen in den Dateien deutsch und werden nur bei der Anzeige übersetzt; eigene bleiben, wie sie sind. */
    fun genreName(g: String) = if (g in genres) tr(g) else g
    fun feld(schluessel: String) = felder.firstOrNull { it.schluessel == schluessel }
    fun nummer(e: Eintrag) = e[nummer]
    fun personen(e: Eintrag) = personen?.let(e::liste).orEmpty()
    fun erledigt(e: Eintrag) = zustand?.let { e[it.feld] == "ja" } ?: false
    fun name(e: Eintrag) = e.titel.ifEmpty { "${nummer.name} ${nummer(e)}" }
    /** Was bei jedem Stück da sein sollte und hier noch leer ist (Übersicht „Was fehlt“). */
    fun fehlt(e: Eintrag): List<Feld> = listOfNotNull(Feld.TITEL, personen, Feld.COVER, Feld.BESCHREIBUNG, Feld.GENRES).mapNotNull { f -> felder.firstOrNull { it == f } }.filter { e[it].isEmpty() }
    fun angabenFehlen(e: Eintrag) = fehlt(e).any { it != Feld.COVER }
    /** Kann das Netz hier helfen? Ob es sich nach der letzten Suche noch lohnt, sagt [Eintrag.gesucht]. */
    fun ergaenzbar(e: Eintrag) = ausDemNetz && nummer(e).isNotEmpty() && fehlt(e).isNotEmpty()
    /** Hilft die Suche nach einer anderen Ausgabe? Nur, wenn Titel oder Person fehlt. */
    fun ausgabeSuchbar(e: Eintrag) = werkFelder.isNotEmpty() && (e.titel.isEmpty() || personen != null && personen(e).isEmpty())
    /** Kennung der erweiterbaren Genre-Liste in den Dateien; die der Bücher ist älter als die Sammlungen. */
    val genreListe get() = if (this === SAMMLUNGEN.first()) GENRE_LISTE else "$GENRE_LISTE-$schluessel"
}

/** Beschriftungen, die von der Sammlung abhängen, auf Deutsch in `tr(…)`; Übersetzungen stehen in `sprachen/`. Die Vorgaben kommen ohne Artikel aus; eine Sammlung überschreibt, was schöner geht. */
open class Texte(private val s: Sammlung) {
    open val suche get() = tr("Titel, Tag, {0} …", s.nummer.name)
    open val leer get() = tr("Noch keine {0}.", s.mehrzahl)
    open val keinTreffer get() = tr("Nichts passt zu Suche und Filter.")
    open val person get() = s.personen?.name.orEmpty()
    open val ohnePerson get() = ""
    open val neu get() = tr("{0} anlegen", s.einzahl)
    open val neuHinweis get() = tr("{0} eingeben.", s.nummer.name)
    open val nummerBeispiel get() = ""
    open val loeschenFrage get() = tr("{0} wirklich löschen?", s.einzahl)
    /** Einmaliger Hinweis zu Inhalten aus dem Netz; gezeigt, bis man ihn wegklickt. */
    open val netzHinweis get() = tr("Bilder und Beschreibungen kommen aus dem Netz. Die Rechte daran haben andere: bitte nur für die eigene Sammlung nutzen, nicht veröffentlichen.")
    open val scanHinweis get() = tr("Barcode vor die Kamera halten, eins nach dem anderen.")
}
