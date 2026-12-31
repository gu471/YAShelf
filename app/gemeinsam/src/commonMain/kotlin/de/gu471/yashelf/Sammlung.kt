package de.gu471.yashelf

import de.gu471.yashelf.sammlung.buecher.Buecher

/** Alle Sammlungen der App. Eine neue anmelden = hier eine Zeile, dazu ihre Datenquelle in `Datenquellen.kt` (Anleitung: SAMMLUNG-BAUEN.md). */
val SAMMLUNGEN: List<Sammlung> = listOf(Buecher)

/** Erledigt oder nicht: gelesen, gesehen, gehört … */
class Zustand(val feld: Feld, val ja: String, val nein: String)

/** Beschreibt, was gesammelt wird. Der Kern (Scannen, Liste, Suche, Bearbeiten, Speicher, Abgleich) richtet sich danach und kennt selbst keine Bücher. */
abstract class Sammlung(
    /** Steht in den Dateien und darf sich nie ändern; nur a–z. */
    val schluessel: String, val einzahl: String, val mehrzahl: String) {
    /** In der Reihenfolge der Bearbeiten-Seite. Reihen, Genres und Textfoto gibt es, wenn das Feld dabei ist. */
    abstract val felder: List<Feld>
    /** Feld mit der Nummer aus dem Barcode, z. B. ISBN. */
    abstract val nummer: Feld
    /** Barcode oder Eingabe → Nummer in fester Form; null = gehört nicht hierher. */
    abstract fun nummerLesen(text: String): String?
    /** Feste Kennung: Wird dasselbe Stück auf zwei Geräten angelegt, ist es dadurch von selbst eines. */
    open fun kennung(nummer: String) = "$schluessel-$nummer"
    open val zustand: Zustand? = null
    /** Wer es gemacht hat (Autoren, Interpreten); eine Liste, anklickbar, sortiert nach Nachname. */
    open val personen: Feld? = null
    /** Vorgabe für die Genre-Liste, in der App erweiterbar. */
    open val genres: List<String> = emptyList()
    open val sortierungen: List<Sortierung> get() = listOf(Sortierung.TITEL)
    /** Gibt es eine Datenquelle im Netz? */
    open val ausDemNetz = false
    open val texte: Texte get() = Texte(this)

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
    /** Kennung der erweiterbaren Genre-Liste in den Dateien; die der Bücher ist älter als die Sammlungen. */
    val genreListe get() = if (this === SAMMLUNGEN.first()) GENRE_LISTE else "$GENRE_LISTE-$schluessel"
}

/** Beschriftungen, die von der Sammlung abhängen. Die Vorgaben kommen ohne Artikel aus; eine Sammlung überschreibt, was schöner geht. */
open class Texte(s: Sammlung) {
    open val suche = "Titel, Tag, ${s.nummer.name} …"
    open val leer = "Noch keine ${s.mehrzahl}."
    open val keinTreffer = "Nichts passt zu Suche und Filter."
    open val person = s.personen?.name.orEmpty()
    open val ohnePerson = ""
    open val neu = "${s.einzahl} anlegen"
    open val neuHinweis = "${s.nummer.name} eingeben."
    open val nummerBeispiel = ""
    open val loeschenFrage = "${s.einzahl} wirklich löschen?"
    /** Einmaliger Hinweis zu Inhalten aus dem Netz; gezeigt, bis man ihn wegklickt. */
    open val netzHinweis = "Bilder und Beschreibungen kommen aus dem Netz. Die Rechte daran haben andere: bitte nur für die eigene Sammlung nutzen, nicht veröffentlichen."
    /** Für Geräte, die nicht auf Deutsch stehen: Dieser Hinweis soll für alle verständlich sein, auch solange die Oberfläche nur deutsch ist. */
    open val netzHinweisEnglisch = "Images and descriptions come from the internet. Others hold the rights: please use them for your own collection only and do not publish them."
    fun netzHinweis(sprache: String) = if (sprache == "de") netzHinweis to "Verstanden" else netzHinweisEnglisch to "Got it"
    open val scanHinweis = "Barcode vor die Kamera halten, eins nach dem anderen."
}
