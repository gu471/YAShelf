package de.gu471.yashelf.sammlung.buecher

import de.gu471.yashelf.*

/** Die Sammlung „Bücher“ – zugleich das Muster für andere. */
object Buecher : Sammlung("buecher", "Buch", "Bücher") {
    val ISBN = Feld("isbn", "ISBN", eingabe = false, info = true); val AUTOREN = Feld("autoren", "Autoren", Art.LISTE); val UEBERSETZER = Feld("uebersetzer", "Übersetzung", Art.LISTE, info = true)
    val VERLAG = Feld("verlag", "Verlag", info = true); val SEITEN = Feld("seiten", "Seiten", Art.ZAHL, info = true); val GELESEN = Feld("gelesen", "Gelesen", Art.JA_NEIN, eingabe = false)
    val SPRACHE = Feld("sprache", "Sprache", eingabe = false, suchbar = false); val FORMAT = Feld("format", "Format", eingabe = false, suchbar = false)

    override val felder = listOf(Feld.TITEL, Feld.UNTERTITEL, AUTOREN, Feld.REIHE, Feld.BAND, Feld.BESCHREIBUNG.mitName("Klappentext"), Feld.ANMERKUNG, VERLAG, Feld.ERSCHIENEN, SEITEN, UEBERSETZER,
        Feld.BEWERTUNG, ISBN, GELESEN, SPRACHE, FORMAT, Feld.TEXTFOTO) + Feld.VERWALTUNG
    override val nummer = ISBN
    override fun nummerLesen(text: String) = Isbn.lesen(text)
    override fun nummerAusText(text: String) = Isbn.ausText(text)
    override val nummerImText = true
    override fun kennung(nummer: String) = Isbn.kennung(nummer)   // älter als die Sammlungen, darf sich nicht ändern
    override val zustand = Zustand(GELESEN, "Gelesen", "Ungelesen")
    override val personen = AUTOREN
    override val genres = GENRES_VORGABE
    override val genreWoerter = mapOf("Science-Fiction" to "sci fi|scifi|sf|sciencefiction|ciencia ficción|fantascienza|ficção científica|fantastyka naukowa|bilim kurgu|научная фантастика|фантастика", "Fantasy" to "fantasía|fantasia|fantezi|fantastik|фэнтези",
        "Krimi" to "kriminalroman|policier|roman policier|novela negra|policíaca|policiaco|giallo|policial|misdaad|detective|kryminał|detektivka|deckare|krim|polisiye|детектив", "Horror" to "horreur|terror|orrore|skräck|korku|ужасы",
        "Abenteuer" to "aventure|aventures|aventura|aventuras|avventura|avontuur|przygodowa|dobrodružství|äventyr|eventyr|macera|приключения", "Klassiker" to "klassik|classic|classique|classiques|clásicos|classici|clássicos|klassiekers|klasyka|klasika|klasik|классика",
        "Sachbuch" to "sachbücher|nonfiction|no ficción|saggistica|não ficção|non fictie|literatura faktu|literatura faktu|facklitteratur|faglitteratur|sakprosa|документальная литература").flatMap { (g, n) -> n.split('|').map { sortierForm(it) to g } }.toMap()
    override fun titelZerlegen(titel: String) = if ('#' !in titel) emptyMap() else Bereinigung.titel(titel, "", "", "").let { t -> if (t.reihe.isEmpty()) emptyMap() else mapOf(Feld.TITEL to t.titel, Feld.REIHE to t.reihe, Feld.BAND to t.band) }
    override val ausDemNetz = true
    override val werkFelder = listOf(Feld.TITEL, Feld.UNTERTITEL, AUTOREN, Feld.REIHE, Feld.BAND, SPRACHE)

    val NACH_AUTOR = Sortierung.nachPerson("Autor", AUTOREN); val NACH_VERLAG = Sortierung.nach(VERLAG); val NACH_SEITEN = Sortierung.nach(SEITEN)
    override val sortierungen = listOf(Sortierung.TITEL, NACH_AUTOR, Sortierung.REIHE, NACH_VERLAG, Sortierung.ERSCHIENEN, NACH_SEITEN, Sortierung.GENRE, Sortierung.nach(GELESEN), Sortierung.BEWERTUNG, Sortierung.HINZUGEFUEGT)

    override val texte = object : Texte(this) {
        override val suche get() = tr("Titel, Autor, Reihe, Tag, ISBN …")
        override val keinTreffer get() = tr("Kein Buch passt zu Suche und Filter.")
        override val person get() = tr("Autor")
        override val ohnePerson get() = tr("Autor unbekannt")
        override val neu get() = tr("Neues Buch")
        override val neuHinweis get() = tr("ISBN eingeben, mit oder ohne Striche. Titel, Klappentext und Cover kommen aus dem Netz.")
        override val nummerBeispiel get() = "978 …"
        override val netzHinweis get() = tr("Cover und Klappentexte kommen aus dem Netz. Die Rechte liegen bei den Verlagen: bitte nur für die eigene Sammlung nutzen, nicht veröffentlichen.")
        override val loeschenFrage get() = tr("Dieses Buch wirklich löschen?")
        override val scanHinweis get() = tr("Barcode auf der Rückseite vor die Kamera halten, ein Buch nach dem anderen.")
    }
}

val GENRES_VORGABE = listOf("Science-Fiction", "Space Opera", "Fantasy", "Thriller", "Krimi", "Horror", "Abenteuer",
    "Klassiker", "Sachbuch", "True Crime", "Unterhaltung")

/** Bequemer Umgang mit Büchern im Quelltext dieses Moduls. */
typealias Buch = Eintrag

fun Buch(id: String, isbn: String = "", titel: String = "", untertitel: String = "", autoren: List<String> = emptyList(), uebersetzer: List<String> = emptyList(), verlag: String = "",
         erschienen: String = "", seiten: Int? = null, sprache: String = "", format: String = "", reihe: String = "", band: String = "", beschreibung: String = "", gelesen: Boolean = false,
         anmerkung: String = "", genres: List<String> = emptyList(), tags: List<String> = emptyList(), bewertung: Double? = null, hinzugefuegt: String = "", cover: String = "",
         schlagworte: List<String> = emptyList(), textfoto: String = ""): Buch = Eintrag(id, mapOf(
    Buecher.ISBN to isbn, Feld.TITEL to titel, Feld.UNTERTITEL to untertitel, Buecher.AUTOREN to autoren.alsText(), Buecher.UEBERSETZER to uebersetzer.alsText(), Buecher.VERLAG to verlag,
    Feld.ERSCHIENEN to erschienen, Buecher.SEITEN to (seiten?.toString() ?: ""), Buecher.SPRACHE to sprache, Buecher.FORMAT to format, Feld.REIHE to reihe, Feld.BAND to band,
    Feld.BESCHREIBUNG to beschreibung, Buecher.GELESEN to if (gelesen) "ja" else "", Feld.ANMERKUNG to anmerkung, Feld.GENRES to genres.alsText(), Feld.TAGS to tags.alsText(),
    Feld.BEWERTUNG to (bewertung?.toString() ?: ""), Feld.HINZUGEFUEGT to hinzugefuegt, Feld.COVER to cover, Feld.SCHLAGWORTE to schlagworte.alsText(), Feld.TEXTFOTO to textfoto))

val Buch.isbn get() = this[Buecher.ISBN]; val Buch.autoren get() = liste(Buecher.AUTOREN); val Buch.uebersetzer get() = liste(Buecher.UEBERSETZER); val Buch.verlag get() = this[Buecher.VERLAG]
val Buch.seiten get() = this[Buecher.SEITEN].toIntOrNull(); val Buch.gelesen get() = this[Buecher.GELESEN] == "ja"

object Isbn {
    /** ISBN-13 ohne Striche, sonst null. Nimmt auch ISBN-10 an; andere Barcodes (Preis, Zeitschrift) fallen durch. */
    fun lesen(text: String): String? {
        val z = text.filter { it.isDigit() || it == 'x' || it == 'X' }.uppercase()
        return when {
            z.length == 13 && (z.startsWith("978") || z.startsWith("979")) && 'X' !in z && pruef13(z.take(12)) == z[12] -> z
            z.length == 10 && 'X' !in z.take(9) && pruef10(z.take(9)) == z[9] -> ("978" + z.take(9)).let { it + pruef13(it) }
            else -> null
        }
    }
    private val MIT_WORT = Regex("""[I1l|]\s?SBN(?:[-\s]?1[03](?=[:\s]+\d))?[^\dOIl]{0,4}([\dOoIl|][\dOoIl|xX\s.–—-]{8,22})""")
    private val DREIZEHN = Regex("""97[89](?:[\s–—-]{0,2}\d){10}(?!\d)""")
    /** Gedruckte ISBN aus gelesenem Text. Zehnstellige nur hinter dem Wort „ISBN“, denn ihre Prüfziffer passt zufällig bei jeder elften Zahl. */
    fun ausText(text: String): String? = MIT_WORT.findAll(text).firstNotNullOfOrNull { m ->
        val z = m.groupValues[1].replace(Regex("[Oo]"), "0").replace(Regex("[Il|]"), "1").filter { it.isDigit() || it in "xX" }
        listOf(13, 10).firstNotNullOfOrNull { n -> if (z.length < n) null else lesen(z.take(n)) } } ?: DREIZEHN.findAll(text).firstNotNullOfOrNull { lesen(it.value) }
    private fun pruef13(z: String): Char = '0' + (10 - z.mapIndexed { i, c -> (c - '0') * if (i % 2 == 0) 1 else 3 }.sum() % 10) % 10
    private fun pruef10(z: String): Char = ((11 - z.mapIndexed { i, c -> (c - '0') * (10 - i) }.sum() % 11) % 11).let { if (it == 10) 'X' else '0' + it }

    /** Feste Kennung: Wird dasselbe Buch auf zwei Geräten angelegt, ist es dadurch von selbst eines. */
    fun kennung(isbn: String) = "isbn-$isbn"
}
