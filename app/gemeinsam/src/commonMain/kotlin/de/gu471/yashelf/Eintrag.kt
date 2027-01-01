package de.gu471.yashelf

/** Was in einem Feld steht. Daraus ergeben sich Eingabe, Prüfung, Anzeige und Sortierung. */
enum class Art(private val erklaerung: String = "") { TEXT, MEHRZEILIG, LISTE(" (je Zeile einer)"), ZAHL, DATUM(" (JJJJ oder JJJJ-MM-TT)"), JA_NEIN, BEWERTUNG(" (0 bis 5)");
    val zusatz get() = tr(erklaerung) }

/**
 * Ein Feld einer [Sammlung]. [schluessel] steht in den Dateien und darf sich nie ändern; zwei Felder mit demselben Schlüssel sind gleich.
 * [eingabe]: auf der Bearbeiten-Seite, [info]: in der kleinen Tabelle der Detailseite, [suchbar]: von der Suche erfasst.
 */
class Feld(val schluessel: String, private val bezeichnung: String, val art: Art = Art.TEXT, val eingabe: Boolean = true, val info: Boolean = false, val suchbar: Boolean = art !in setOf(Art.ZAHL, Art.JA_NEIN, Art.BEWERTUNG)) {
    val name get() = tr(bezeichnung)
    override fun equals(other: Any?) = other is Feld && other.schluessel == schluessel
    override fun hashCode() = schluessel.hashCode()
    override fun toString() = schluessel

    /** Gespeicherte Form; Unlesbares wird leer. Listen: ein Eintrag je Zeile. */
    fun ordnen(w: String): String = when (art) {
        Art.TEXT, Art.MEHRZEILIG, Art.DATUM -> w
        Art.LISTE -> w.alsListe().alsText()
        Art.ZAHL -> w.toIntOrNull()?.toString().orEmpty()
        Art.JA_NEIN -> if (w == "ja") "ja" else ""
        Art.BEWERTUNG -> w.toDoubleOrNull()?.toString().orEmpty()
    }
    /** Eingabe prüfen: Fehlertext oder null. */
    fun pruefen(w: String): String? = when {
        w.isEmpty() -> if (this == TITEL) tr("Der Titel darf nicht leer sein.") else null
        art == Art.ZAHL && (w.toIntOrNull() ?: 0) < 1 -> tr("{0}: bitte eine Zahl.", name)
        art == Art.BEWERTUNG && (w.replace(',', '.').toDoubleOrNull() ?: -1.0) !in 0.0..5.0 -> tr("{0}: bitte 0 bis 5.", name)
        art == Art.DATUM && !Regex("""\d{4}(-\d\d-\d\d)?""").matches(w) -> tr("{0}: bitte 2024 oder 2024-05-31.", name)
        else -> null
    }
    fun anzeige(w: String): String = if (w.isEmpty()) "" else when (art) {
        Art.DATUM -> datum(w); Art.LISTE -> w.alsListe().joinToString(", "); Art.BEWERTUNG -> tr("{0} von 5", if (Sprache.deutsch) w.replace('.', ',') else w); else -> w }

    /** Felder, die der Kern selbst kennt. Eine Sammlung nimmt davon, was sie braucht; [mitName] ändert nur die Beschriftung. */
    companion object {
        val TITEL = Feld("titel", "Titel"); val UNTERTITEL = Feld("untertitel", "Untertitel")
        val REIHE = Feld("reihe", "Reihe"); val BAND = Feld("band", "Band", suchbar = false)
        val BESCHREIBUNG = Feld("beschreibung", "Beschreibung", Art.MEHRZEILIG); val ANMERKUNG = Feld("anmerkung", "Eigene Anmerkung", Art.MEHRZEILIG)
        val ERSCHIENEN = Feld("erschienen", "Erschienen", Art.DATUM, info = true); val BEWERTUNG = Feld("bewertung", "Bewertung", Art.BEWERTUNG, info = true)
        val GENRES = Feld("genres", "Genres", Art.LISTE, eingabe = false); val TAGS = Feld("tags", "Tags", Art.LISTE, eingabe = false)
        val HINZUGEFUEGT = Feld("hinzugefuegt", "Hinzugefügt", Art.DATUM, eingabe = false, info = true, suchbar = false)
        /** Dateiname im Ordner `daten/cover`. */
        val COVER = Feld("cover", "Cover", eingabe = false, suchbar = false)
        /** Schlagworte aus dem Netz, Vorschläge für Tags. */
        val SCHLAGWORTE = Feld("schlagworte", "Schlagworte", Art.LISTE, eingabe = false)
        /** Foto der Beschreibung (Ordner `daten/cover`), das am Rechner noch auf die Texterkennung wartet. */
        val TEXTFOTO = Feld("textfoto", "Textfoto", eingabe = false, suchbar = false)
        /** Tag der letzten vollständigen Suche im Netz; danach noch Fehlendes kennt keine Quelle. */
        val GESUCHT = Feld("gesucht", "Zuletzt gesucht", Art.DATUM, eingabe = false, suchbar = false)
        /** „ja“ = steht nur auf der Wunschliste, ist noch nicht da. */
        val WUNSCH = Feld("wunsch", "Wunsch", Art.JA_NEIN, eingabe = false)
        /** Reihenfolge = Reihenfolge auf der Bearbeiten-Seite. */
        val VERWALTUNG = listOf(HINZUGEFUEGT, COVER, SCHLAGWORTE, GENRES, TAGS, GESUCHT, WUNSCH)
    }
    fun mitName(name: String) = Feld(schluessel, name, art, eingabe, info, suchbar)
}

/** Ein Stück einer Sammlung, wie es sich aus allen Änderungen ergibt ([Bestand]). Nur gefüllte Felder stehen in [werte]. */
class Eintrag(val id: String, werte: Map<Feld, String>) {
    val werte: Map<Feld, String> = werte.filterValues { it.isNotEmpty() }
    operator fun get(f: Feld): String = werte[f].orEmpty()
    fun liste(f: Feld): List<String> = this[f].alsListe()
    fun mit(f: Feld, w: String) = Eintrag(id, werte + (f to f.ordnen(w)))
    override fun equals(other: Any?) = other is Eintrag && other.id == id && other.werte == werte
    override fun hashCode() = id.hashCode() * 31 + werte.hashCode()
    override fun toString() = "$id $werte"

    val titel get() = this[Feld.TITEL]; val untertitel get() = this[Feld.UNTERTITEL]; val erschienen get() = this[Feld.ERSCHIENEN]
    val reihe get() = this[Feld.REIHE]
    /** Text, weil es auch „1.5“ oder „Sammelband“ gibt; sortiert wird über [bandZahl]. */
    val band get() = this[Feld.BAND]
    val bandZahl: Double? get() = band.replace(',', '.').toDoubleOrNull()
    val reiheMitBand: String get() = if (reihe.isEmpty() || band.isEmpty()) reihe else "$reihe · " + tr("Band {0}", band)
    val beschreibung get() = this[Feld.BESCHREIBUNG]; val anmerkung get() = this[Feld.ANMERKUNG]
    val genres get() = liste(Feld.GENRES); val tags get() = liste(Feld.TAGS); val schlagworte get() = liste(Feld.SCHLAGWORTE)
    val bewertung: Double? get() = this[Feld.BEWERTUNG].toDoubleOrNull(); val hinzugefuegt get() = this[Feld.HINZUGEFUEGT]
    val cover get() = this[Feld.COVER]; val textfoto get() = this[Feld.TEXTFOTO]; val gesucht get() = this[Feld.GESUCHT]; val wunsch get() = this[Feld.WUNSCH] == "ja"
}

fun List<String>.alsText() = joinToString("\n")
fun String.alsListe() = split('\n').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
/** „2025-12-12“ → „12.12.2025“; anderes bleibt, ebenso in anderen Sprachen. */
fun datum(iso: String): String = if (!Sprache.deutsch) iso else iso.split('-').let { if (it.size == 3) "${it[2]}.${it[1]}.${it[0]}" else iso }
