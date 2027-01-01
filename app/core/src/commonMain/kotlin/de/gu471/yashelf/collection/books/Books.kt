package de.gu471.yashelf.collection.books

import de.gu471.yashelf.*

/** The collection "Books" – also the template for others. */
object Books : CollectionType("buecher", "Buch", "Bücher") {
    val ISBN = Field("isbn", "ISBN", input = false, info = true); val AUTHORS = Field("autoren", "Autoren", Kind.LIST); val TRANSLATORS = Field("uebersetzer", "Übersetzung", Kind.LIST, info = true)
    val PUBLISHER = Field("verlag", "Verlag", info = true); val PAGES = Field("seiten", "Seiten", Kind.NUMERIC, info = true); val READ = Field("gelesen", "Gelesen", Kind.YES_NO, input = false)
    val LANGUAGE = Field("sprache", "Sprache", input = false, searchable = false); val FORMAT = Field("format", "Format", input = false, searchable = false)

    override val fields = listOf(Field.TITLE, Field.SUBTITLE, AUTHORS, Field.SERIES, Field.BAND, Field.DESCRIPTION.withName("Klappentext"), Field.NOTE, PUBLISHER, Field.PUBLISHED, PAGES, TRANSLATORS,
        Field.RATING, ISBN, READ, LANGUAGE, FORMAT, Field.TEXT_PHOTO) + Field.ADMIN_FIELDS
    override val number = ISBN
    override fun parseNumber(text: String) = Isbn.read(text)
    override fun numberFromText(text: String) = Isbn.fromText(text)
    override val numberInText = true
    override fun entryId(number: String) = Isbn.entryId(number)   // older than the collections, must not change
    override val statusFlag = StatusFlag(READ, "Gelesen", "Ungelesen")
    override val peopleField = AUTHORS
    override val genres = DEFAULT_GENRES
    override val genreVocabulary = mapOf("Science-Fiction" to "sci fi|scifi|sf|sciencefiction|ciencia ficción|fantascienza|ficção científica|fantastyka naukowa|bilim kurgu|научная фантастика|фантастика", "Fantasy" to "fantasía|fantasia|fantezi|fantastik|фэнтези",
        "Krimi" to "kriminalroman|policier|roman policier|novela negra|policíaca|policiaco|giallo|policial|misdaad|detective|kryminał|detektivka|deckare|krim|polisiye|детектив", "Horror" to "horreur|terror|orrore|skräck|korku|ужасы",
        "Abenteuer" to "aventure|aventures|aventura|aventuras|avventura|avontuur|przygodowa|dobrodružství|äventyr|eventyr|macera|приключения", "Klassiker" to "klassik|classic|classique|classiques|clásicos|classici|clássicos|klassiekers|klasyka|klasika|klasik|классика",
        "Sachbuch" to "sachbücher|nonfiction|no ficción|saggistica|não ficção|non fictie|literatura faktu|literatura faktu|facklitteratur|faglitteratur|sakprosa|документальная литература").flatMap { (g, n) -> n.split('|').map { sortForm(it) to g } }.toMap()
    override fun splitTitle(title: String) = if ('#' !in title) emptyMap() else Cleanup.title(title, "", "", "").let { t -> if (t.series.isEmpty()) emptyMap() else mapOf(Field.TITLE to t.title, Field.SERIES to t.series, Field.BAND to t.volume) }
    override val fromNetwork = true
    override val workFields = listOf(Field.TITLE, Field.SUBTITLE, AUTHORS, Field.SERIES, Field.BAND, LANGUAGE)

    val BY_AUTHOR = Sorting.byPerson("Autor", AUTHORS); val BY_PUBLISHER = Sorting.dest(PUBLISHER); val BY_PAGES = Sorting.dest(PAGES)
    override val sortings = listOf(Sorting.TITLE, BY_AUTHOR, Sorting.SERIES, BY_PUBLISHER, Sorting.PUBLISHED, BY_PAGES, Sorting.GENRE, Sorting.dest(READ), Sorting.RATING, Sorting.ADDED)

    override val texts = object : Wording(this) {
        override val search get() = tr("Titel, Autor, Reihe, Tag, ISBN …")
        override val noHit get() = tr("Kein Buch passt zu Suche und Filter.")
        override val person get() = tr("Autor")
        override val withoutPerson get() = tr("Autor unbekannt")
        override val newHint get() = tr("ISBN eingeben, mit oder ohne Striche. Titel, Klappentext und Cover kommen aus dem Netz.")
        override val numberExample get() = "978 …"
        override val networkNotice get() = tr("Cover und Klappentexte kommen aus dem Netz. Die Rechte liegen bei den Verlagen: bitte nur für die eigene Sammlung nutzen, nicht veröffentlichen.")
        override val deleteQuestion get() = tr("Dieses Buch wirklich löschen?")
        override val scanHintText get() = tr("Barcode auf der Rückseite vor die Kamera halten, ein Buch nach dem anderen.")
    }
}

val DEFAULT_GENRES = listOf("Science-Fiction", "Space Opera", "Fantasy", "Thriller", "Krimi", "Horror", "Abenteuer",
    "Klassiker", "Sachbuch", "True Crime", "Unterhaltung")

/** Convenient handling of books in the source code of this module. */
typealias Book = Item

fun Book(id: String, isbn: String = "", title: String = "", subtitle: String = "", authors: List<String> = emptyList(), translators: List<String> = emptyList(), publisher: String = "",
         published: String = "", pages: Int? = null, language: String = "", format: String = "", series: String = "", volume: String = "", description: String = "", isRead: Boolean = false,
         note: String = "", genres: List<String> = emptyList(), tags: List<String> = emptyList(), rating: Double? = null, added: String = "", cover: String = "",
         keywords: List<String> = emptyList(), textPhoto: String = ""): Book = Item(id, mapOf(
    Books.ISBN to isbn, Field.TITLE to title, Field.SUBTITLE to subtitle, Books.AUTHORS to authors.joinedText(), Books.TRANSLATORS to translators.joinedText(), Books.PUBLISHER to publisher,
    Field.PUBLISHED to published, Books.PAGES to (pages?.toString() ?: ""), Books.LANGUAGE to language, Books.FORMAT to format, Field.SERIES to series, Field.BAND to volume,
    Field.DESCRIPTION to description, Books.READ to if (isRead) "ja" else "", Field.NOTE to note, Field.GENRES to genres.joinedText(), Field.TAGS to tags.joinedText(),
    Field.RATING to (rating?.toString() ?: ""), Field.ADDED to added, Field.COVER to cover, Field.KEYWORDS to keywords.joinedText(), Field.TEXT_PHOTO to textPhoto))

val Book.isbn get() = this[Books.ISBN]; val Book.authors get() = listing(Books.AUTHORS); val Book.translators get() = listing(Books.TRANSLATORS); val Book.publisher get() = this[Books.PUBLISHER]
val Book.pages get() = this[Books.PAGES].toIntOrNull(); val Book.isRead get() = this[Books.READ] == "ja"

object Isbn {
    /** ISBN-13 without hyphens, otherwise null. Also accepts ISBN-10; other barcodes (price, magazine) fall through. */
    fun read(text: String): String? {
        val z = text.filter { it.isDigit() || it == 'x' || it == 'X' }.uppercase()
        return when {
            z.length == 13 && (z.startsWith("978") || z.startsWith("979")) && 'X' !in z && check13(z.take(12)) == z[12] -> z
            z.length == 10 && 'X' !in z.take(9) && check10(z.take(9)) == z[9] -> ("978" + z.take(9)).let { it + check13(it) }
            else -> null
        }
    }
    private val WITH_KEYWORD = Regex("""[I1l|]\s?SBN(?:[-\s]?1[03](?=[:\s]+\d))?[^\dOIl]{0,4}([\dOoIl|][\dOoIl|xX\s.–—-]{8,22})""")
    private val THIRTEEN = Regex("""97[89](?:[\s–—-]{0,2}\d){10}(?!\d)""")
    /** Printed ISBN from read text. Ten-digit ones only after the word "ISBN", because their check digit matches by chance for every eleventh number. */
    fun fromText(text: String): String? = WITH_KEYWORD.findAll(text).firstNotNullOfOrNull { m ->
        val z = m.groupValues[1].replace(Regex("[Oo]"), "0").replace(Regex("[Il|]"), "1").filter { it.isDigit() || it in "xX" }
        listOf(13, 10).firstNotNullOfOrNull { n -> if (z.length < n) null else read(z.take(n)) } } ?: THIRTEEN.findAll(text).firstNotNullOfOrNull { read(it.value) }
    private fun check13(z: String): Char = '0' + (10 - z.mapIndexed { i, c -> (c - '0') * if (i % 2 == 0) 1 else 3 }.sum() % 10) % 10
    private fun check10(z: String): Char = ((11 - z.mapIndexed { i, c -> (c - '0') * (10 - i) }.sum() % 11) % 11).let { if (it == 10) 'X' else '0' + it }

    /** Fixed id: if the same book is created on two devices, it is thereby automatically one. */
    fun entryId(isbn: String) = "isbn-$isbn"
}
